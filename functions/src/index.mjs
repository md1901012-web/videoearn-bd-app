/**
 * VideoEarn BD — Firebase Cloud Functions (2nd Gen) HTTP Entrypoint
 *
 * NOTE: Not deployed from this workspace. Deploying requires owner approval
 * and Firebase Blaze billing. Uses the project's named Firestore database.
 */

import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";
import { onRequest } from "firebase-functions/v2/https";
import { createPayoutAdapters } from "./payoutAdapters.mjs";
import {
  WalletBackendError,
  adminReviewWithdrawalAtomic,
  submitWithdrawalAtomic,
} from "./walletCore.mjs";
import {
  assertOwnerLedgerReadAccess,
  getAdMobReportingStatus,
  recordOwnerAdRevenueBatchAtomic,
} from "./earningsLedger.mjs";
import {
  fetchGoogleVerifierKeys,
  getAdMobSsvConfig,
  processAdMobSsvCallbackAtomic,
} from "./admobSsv.mjs";

const FIRESTORE_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-videoear-08f9a26b-f538-47dc-b80a-3b1755c6aec1";

initializeApp();
const db = getFirestore(FIRESTORE_DATABASE_ID);
const auth = getAuth();
const payoutAdapter = createPayoutAdapters(process.env);
const adMobReportingStatus = getAdMobReportingStatus(process.env);
const adMobSsvConfig = getAdMobSsvConfig(process.env);

function runFirestoreTx(fn) {
  return db.runTransaction(async (t) => {
    const adapter = {
      async get(collection, id) {
        const snap = await t.get(db.collection(collection).doc(id));
        return snap.exists ? snap.data() : null;
      },
      async set(collection, id, data) {
        t.set(db.collection(collection).doc(id), data);
      },
    };
    return fn(adapter);
  });
}

async function verifyBearerToken(req) {
  const header = String(req.headers?.authorization || "");
  if (!header.startsWith("Bearer ")) {
    throw new WalletBackendError(401, "UNAUTHENTICATED", "Missing Bearer Firebase ID token.");
  }
  const token = header.slice("Bearer ".length).trim();
  if (!token) {
    throw new WalletBackendError(401, "UNAUTHENTICATED", "Empty Bearer token.");
  }
  return auth.verifyIdToken(token, true);
}

function sendError(res, err) {
  if (err instanceof WalletBackendError) {
    res.status(err.statusCode).json({ ok: false, code: err.code, message: err.message });
    return;
  }
  console.error("Wallet API error:", err?.message || err);
  res.status(500).json({ ok: false, code: "INTERNAL_ERROR", message: "Unexpected server error." });
}

export const walletApi = onRequest({ region: "asia-southeast1", cors: false }, async (req, res) => {
  try {
    const path = String(req.path || "/").replace(/\/+$/, "") || "/";

    if (req.method === "GET" && path === "/v1/health") {
      res.status(200).json({
        ok: true,
        service: "videoearn-bd-wallet-api",
        providers: payoutAdapter.getAllProviderStatuses(),
        adMobReporting: adMobReportingStatus,
        adMobSsv: adMobSsvConfig,
      });
      return;
    }

    if (req.method === "GET" && path === "/v1/admob/ssv") {
      if (!adMobSsvConfig.configured) {
        res.status(503).json({
          ok: false,
          code: "PENDING_SETUP",
          message: adMobSsvConfig.reason,
        });
        return;
      }
      const originalUrl = String(req.originalUrl || req.url || "");
      const qIdx = originalUrl.indexOf("?");
      const rawQuery = qIdx >= 0 ? originalUrl.slice(qIdx + 1) : "";
      const verifierKeys = await fetchGoogleVerifierKeys();
      const nonCashPoints = Number(process.env.ADMOB_NON_CASH_POINTS_PER_AD || 15);
      const result = await processAdMobSsvCallbackAtomic(runFirestoreTx, {
        rawQueryString: rawQuery,
        verifierKeys,
        ssvConfig: adMobSsvConfig,
        nonCashPointsPerAd: nonCashPoints,
      });
      res.status(200).json({ ok: true, ...result });
      return;
    }

    if (req.method === "GET" && path === "/v1/wallet/me") {
      const decoded = await verifyBearerToken(req);
      const walletSnap = await db.collection("wallets").doc(decoded.uid).get();
      const wallet = walletSnap.exists
        ? walletSnap.data()
        : {
            uid: decoded.uid,
            availableCoins: 0,
            pendingCoins: 0,
            lifetimeEarnedCoins: 0,
            viewerNonCashPoints: 0,
            creatorAvailablePaisa: 0,
            creatorPendingPaisa: 0,
            creatorLifetimePaisa: 0,
          };
      const wdSnap = await db
        .collection("withdrawals")
        .where("uid", "==", decoded.uid)
        .orderBy("createdAt", "desc")
        .limit(30)
        .get();
      res.status(200).json({
        ok: true,
        wallet,
        withdrawals: wdSnap.docs.map((d) => d.data()),
        providers: payoutAdapter.getAllProviderStatuses(),
        adMobReporting: adMobReportingStatus,
        adMobSsv: adMobSsvConfig,
      });
      return;
    }

    if (req.method === "GET" && path === "/v1/ledgers/me") {
      const decoded = await verifyBearerToken(req);
      const [viewerSnap, creatorSnap] = await Promise.all([
        db.collection("viewer_ledger").where("uid", "==", decoded.uid).orderBy("createdAt", "desc").limit(50).get(),
        db.collection("creator_ledger").where("uid", "==", decoded.uid).orderBy("createdAt", "desc").limit(50).get(),
      ]);
      res.status(200).json({
        ok: true,
        viewerLedger: viewerSnap.docs.map((d) => d.data()),
        creatorLedger: creatorSnap.docs.map((d) => d.data()),
        adMobReporting: adMobReportingStatus,
      });
      return;
    }

    if (req.method === "GET" && path === "/v1/admin/ledgers/owner") {
      const decoded = await verifyBearerToken(req);
      assertOwnerLedgerReadAccess(decoded);
      const [summarySnap, ledgerSnap, batchSnap] = await Promise.all([
        db.collection("owner_summary").doc("current").get(),
        db.collection("owner_ledger").orderBy("createdAt", "desc").limit(50).get(),
        db.collection("ad_revenue_batches").orderBy("createdAt", "desc").limit(30).get(),
      ]);
      res.status(200).json({
        ok: true,
        adMobReporting: adMobReportingStatus,
        summary: summarySnap.exists
          ? summarySnap.data()
          : { totalVerifiedRevenuePaisa: 0, totalOwnerNetPaisa: 0, totalCreatorPoolPaisa: 0, batchesCount: 0 },
        ownerLedger: ledgerSnap.docs.map((d) => d.data()),
        revenueBatches: batchSnap.docs.map((d) => d.data()),
      });
      return;
    }

    if (req.method === "POST" && path === "/v1/admin/revenue/settle") {
      const decoded = await verifyBearerToken(req);
      const body = req.body || {};
      const result = await recordOwnerAdRevenueBatchAtomic(runFirestoreTx, {
        actorUid: decoded.uid,
        actorClaims: decoded,
        dayKey: body.dayKey,
        verifiedRevenuePaisa: body.verifiedRevenuePaisa,
        ownerNetPaisa: body.ownerNetPaisa,
        creatorPoolPaisa: body.creatorPoolPaisa,
        adMobReportRef: body.adMobReportRef,
        adMobReportingStatus,
        idempotencyKey: body.idempotencyKey || req.headers?.["x-idempotency-key"],
      });
      res.status(result.duplicate ? 200 : 201).json({ ok: true, ...result });
      return;
    }

    if (req.method === "POST" && path === "/v1/payouts/request") {
      const decoded = await verifyBearerToken(req);
      const body = req.body || {};
      const result = await submitWithdrawalAtomic(runFirestoreTx, {
        uid: decoded.uid,
        method: body.method,
        accountNumber: body.accountNumber,
        bdtAmount: body.bdtAmount,
        idempotencyKey: body.idempotencyKey || req.headers?.["x-idempotency-key"],
        payoutAdapter,
      });
      res.status(result.duplicate ? 200 : 201).json({
        accepted: true,
        duplicate: result.duplicate,
        status: result.withdrawal.status,
        payoutMode: result.withdrawal.payoutMode,
        providerReference: result.withdrawal.referenceId,
        message: result.withdrawal.adminNote,
        withdrawal: result.withdrawal,
      });
      return;
    }

    if (req.method === "POST" && path === "/v1/admin/payouts/review") {
      const decoded = await verifyBearerToken(req);
      const body = req.body || {};
      const result = await adminReviewWithdrawalAtomic(runFirestoreTx, {
        actorUid: decoded.uid,
        actorClaims: decoded,
        withdrawalId: body.withdrawalId,
        approve: body.approve === true,
        trxId: body.trxId || "",
        note: body.note || "",
      });
      res.status(200).json({ ok: true, ...result });
      return;
    }

    res.status(404).json({ ok: false, code: "NOT_FOUND", message: "Endpoint not found." });
  } catch (err) {
    sendError(res, err);
  }
});
