/**
 * VideoEarn BD — Separated Viewer, Creator & App Owner Earnings Ledger Engine
 *
 * STRICT RULES:
 * 1. Three completely isolated ledger collections:
 *    - `viewer_ledger`  (Non-Cash In-App Points ONLY — AdMob policy compliant, NOT cash-convertible)
 *    - `creator_ledger` (Creator BDT earnings from verified sponsorships / approved video share)
 *    - `owner_ledger`   (App Owner actual verified AdMob/platform revenue & net profit)
 * 2. Every entry carries a unique `txId`, `createdAt`, `amount`, `currency`, `status`, and `idempotencyKey`.
 * 3. Zero fictional revenue or duplicate credits: every mutation executes inside an atomic
 *    transaction guarded by an `idempotency_keys` lock.
 * 4. Owner revenue requires real AdMob Reporting API credentials; otherwise reports `PENDING_SETUP`.
 */

import crypto from "node:crypto";
import { WalletBackendError, validateIdempotencyKey } from "./walletCore.mjs";

export const LEDGER_POOLS = Object.freeze({
  VIEWER_NON_CASH: "VIEWER_NON_CASH",
  CREATOR_BDT: "CREATOR_BDT",
  OWNER_BDT: "OWNER_BDT",
});

function makeTxId(prefix) {
  return `${prefix}-${crypto.randomBytes(6).toString("hex").toUpperCase()}`;
}

function requireTrustedServer(actorClaims) {
  if (actorClaims?.admin !== true && actorClaims?.system !== true) {
    throw new WalletBackendError(
      403,
      "PERMISSION_DENIED",
      "Server-verified admin or system privilege is required for ledger mutations."
    );
  }
}

function requireAdmin(actorClaims) {
  if (actorClaims?.admin !== true) {
    throw new WalletBackendError(
      403,
      "PERMISSION_DENIED",
      "Server-verified Firebase Custom Claim (admin=true) is required."
    );
  }
}

/**
 * Checks whether real Google AdMob Reporting API credentials are present on the server.
 * Never fabricates ad revenue when missing.
 */
export function getAdMobReportingStatus(env = process.env) {
  const required = ["ADMOB_PUBLISHER_ID", "ADMOB_REPORTING_CLIENT_EMAIL"];
  const missing = required.filter((k) => !String(env[k] || "").trim());
  if (missing.length > 0) {
    return {
      configured: false,
      mode: "PENDING_SETUP",
      reason: `AdMob Reporting API credentials are not configured (${missing.length} missing). Owner revenue stays ৳0.00 until connected.`,
    };
  }
  return {
    configured: true,
    mode: "API_CONFIGURED",
    reason: "AdMob Reporting API credentials detected.",
  };
}

/**
 * Credits NON-CASH in-app points to the Viewer's isolated ledger (`viewer_ledger`).
 * Explicitly marked `cashConvertible: false` to stay compliant with Google AdMob policy.
 */
export async function recordViewerNonCashRewardAtomic(
  runTransaction,
  {
    actorClaims,
    uid,
    points,
    sourceType = "IN_APP_ACTIVITY",
    sourceRef = "",
    idempotencyKey,
    description = "Non-cash in-app reward points",
    nowMs = Date.now(),
  }
) {
  requireTrustedServer(actorClaims);
  const cleanUid = String(uid || "").trim();
  const cleanPoints = Math.trunc(Number(points));
  const cleanKey = String(idempotencyKey || "").trim();
  if (!cleanUid || !Number.isSafeInteger(cleanPoints) || cleanPoints <= 0) {
    throw new WalletBackendError(400, "INVALID_REWARD", "Valid uid and positive integer points are required.");
  }
  if (!validateIdempotencyKey(cleanKey)) {
    throw new WalletBackendError(400, "INVALID_IDEMPOTENCY_KEY", "Valid 12-128 char idempotencyKey is required.");
  }

  const lockId = `viewer_${cleanUid}_${cleanKey}`;
  return runTransaction(async (tx) => {
    const existingLock = await tx.get("idempotency_keys", lockId);
    if (existingLock) {
      return {
        duplicate: true,
        entry: await tx.get("viewer_ledger", existingLock.txId),
      };
    }

    const txId = makeTxId("VW");
    const wallet = (await tx.get("wallets", cleanUid)) || {
      uid: cleanUid,
      viewerNonCashPoints: 0,
      creatorAvailablePaisa: 0,
      creatorPendingPaisa: 0,
      creatorLifetimePaisa: 0,
      updatedAt: nowMs,
    };

    const nextWallet = {
      ...wallet,
      uid: cleanUid,
      viewerNonCashPoints: Number(wallet.viewerNonCashPoints || 0) + cleanPoints,
      updatedAt: nowMs,
    };

    const entry = {
      txId,
      uid: cleanUid,
      pool: LEDGER_POOLS.VIEWER_NON_CASH,
      currency: "POINTS_NON_CASH",
      cashConvertible: false,
      amount: cleanPoints,
      status: "RECORDED",
      sourceType: String(sourceType).slice(0, 48),
      sourceRef: String(sourceRef).slice(0, 120),
      idempotencyKey: cleanKey,
      description: String(description).slice(0, 200),
      createdAt: nowMs,
    };

    await tx.set("wallets", cleanUid, nextWallet);
    await tx.set("viewer_ledger", txId, entry);
    await tx.set("idempotency_keys", lockId, {
      id: lockId,
      pool: LEDGER_POOLS.VIEWER_NON_CASH,
      txId,
      uid: cleanUid,
      createdAt: nowMs,
    });

    return { duplicate: false, entry, wallet: nextWallet };
  });
}

/**
 * Credits verified Creator video earnings (in exact integer BDT paisa) to `creator_ledger`.
 * 100 paisa = ৳1.00 BDT. Never creates fictional earnings.
 */
export async function recordCreatorEarningAtomic(
  runTransaction,
  {
    actorUid = "system",
    actorClaims,
    creatorUid,
    videoId,
    amountPaisa,
    batchId,
    sourceType = "VERIFIED_SPONSORSHIP_SHARE",
    idempotencyKey,
    description = "Verified creator video share",
    nowMs = Date.now(),
  }
) {
  requireTrustedServer(actorClaims);
  const cleanUid = String(creatorUid || "").trim();
  const cleanPaisa = Math.trunc(Number(amountPaisa));
  const cleanKey = String(idempotencyKey || "").trim();
  if (!cleanUid || !Number.isSafeInteger(cleanPaisa) || cleanPaisa <= 0) {
    throw new WalletBackendError(400, "INVALID_CREATOR_EARNING", "Valid creatorUid and positive integer amountPaisa are required.");
  }
  if (!validateIdempotencyKey(cleanKey)) {
    throw new WalletBackendError(400, "INVALID_IDEMPOTENCY_KEY", "Valid 12-128 char idempotencyKey is required.");
  }

  const lockId = `creator_${cleanUid}_${cleanKey}`;
  return runTransaction(async (tx) => {
    const existingLock = await tx.get("idempotency_keys", lockId);
    if (existingLock) {
      return {
        duplicate: true,
        entry: await tx.get("creator_ledger", existingLock.txId),
      };
    }

    const txId = makeTxId("CR");
    const wallet = (await tx.get("wallets", cleanUid)) || {
      uid: cleanUid,
      viewerNonCashPoints: 0,
      creatorAvailablePaisa: 0,
      creatorPendingPaisa: 0,
      creatorLifetimePaisa: 0,
      updatedAt: nowMs,
    };

    const nextWallet = {
      ...wallet,
      uid: cleanUid,
      creatorAvailablePaisa: Number(wallet.creatorAvailablePaisa || 0) + cleanPaisa,
      creatorLifetimePaisa: Number(wallet.creatorLifetimePaisa || 0) + cleanPaisa,
      updatedAt: nowMs,
    };

    const entry = {
      txId,
      uid: cleanUid,
      pool: LEDGER_POOLS.CREATOR_BDT,
      currency: "BDT",
      amountPaisa: cleanPaisa,
      amountBdt: cleanPaisa / 100,
      videoId: String(videoId || "").slice(0, 120),
      batchId: String(batchId || "").slice(0, 80),
      status: "SETTLED",
      sourceType: String(sourceType).slice(0, 48),
      idempotencyKey: cleanKey,
      description: String(description).slice(0, 200),
      recordedBy: actorUid,
      createdAt: nowMs,
    };

    await tx.set("wallets", cleanUid, nextWallet);
    await tx.set("creator_ledger", txId, entry);
    await tx.set("idempotency_keys", lockId, {
      id: lockId,
      pool: LEDGER_POOLS.CREATOR_BDT,
      txId,
      uid: cleanUid,
      createdAt: nowMs,
    });

    return { duplicate: false, entry, wallet: nextWallet };
  });
}

/**
 * Records a verified App Owner AdMob revenue settlement batch into `ad_revenue_batches`
 * and `owner_ledger`.
 *
 * Refuses to invent revenue when AdMob Reporting API is not configured (`PENDING_SETUP`),
 * and enforces exact integer paisa reconciliation:
 *   verifiedRevenuePaisa === ownerNetPaisa + creatorPoolPaisa
 */
export async function recordOwnerAdRevenueBatchAtomic(
  runTransaction,
  {
    actorUid,
    actorClaims,
    dayKey,
    verifiedRevenuePaisa,
    ownerNetPaisa,
    creatorPoolPaisa,
    adMobReportRef,
    adMobReportingStatus,
    idempotencyKey,
    nowMs = Date.now(),
  }
) {
  requireAdmin(actorClaims);
  if (!adMobReportingStatus?.configured) {
    throw new WalletBackendError(
      503,
      "PENDING_SETUP",
      "AdMob Reporting API is Pending Setup. Fictional or unverified owner ad revenue cannot be recorded."
    );
  }

  const cleanDay = String(dayKey || "").trim();
  if (!/^\d{4}-\d{2}-\d{2}$/.test(cleanDay)) {
    throw new WalletBackendError(400, "INVALID_DAY_KEY", "dayKey must match YYYY-MM-DD.");
  }
  const cleanRef = String(adMobReportRef || "").trim();
  if (!cleanRef) {
    throw new WalletBackendError(400, "MISSING_REPORT_REF", "Verified AdMob report reference ID is required.");
  }
  const cleanKey = String(idempotencyKey || "").trim();
  if (!validateIdempotencyKey(cleanKey)) {
    throw new WalletBackendError(400, "INVALID_IDEMPOTENCY_KEY", "Valid 12-128 char idempotencyKey is required.");
  }

  const total = Math.trunc(Number(verifiedRevenuePaisa));
  const owner = Math.trunc(Number(ownerNetPaisa));
  const creator = Math.trunc(Number(creatorPoolPaisa));
  if (
    !Number.isSafeInteger(total) || total <= 0 ||
    !Number.isSafeInteger(owner) || owner < 0 ||
    !Number.isSafeInteger(creator) || creator < 0 ||
    owner + creator !== total
  ) {
    throw new WalletBackendError(
      400,
      "UNBALANCED_REVENUE_SPLIT",
      "Exact paisa reconciliation required: verifiedRevenuePaisa must be > 0 and equal ownerNetPaisa + creatorPoolPaisa."
    );
  }

  const lockId = `owner_batch_${cleanDay}_${cleanKey}`;
  return runTransaction(async (tx) => {
    const existingLock = await tx.get("idempotency_keys", lockId);
    if (existingLock) {
      return {
        duplicate: true,
        batch: await tx.get("ad_revenue_batches", existingLock.batchId),
        ownerEntry: await tx.get("owner_ledger", existingLock.txId),
      };
    }

    const txId = makeTxId("OW");
    const batchId = `REV-${cleanDay}`;
    const existingBatch = await tx.get("ad_revenue_batches", batchId);
    if (existingBatch) {
      throw new WalletBackendError(409, "BATCH_ALREADY_SETTLED", `Revenue batch ${batchId} is already settled.`);
    }

    const batch = {
      batchId,
      dayKey: cleanDay,
      verifiedRevenuePaisa: total,
      verifiedRevenueBdt: total / 100,
      ownerNetPaisa: owner,
      ownerNetBdt: owner / 100,
      creatorPoolPaisa: creator,
      creatorPoolBdt: creator / 100,
      adMobReportRef: cleanRef,
      status: "SETTLED",
      settledBy: actorUid,
      idempotencyKey: cleanKey,
      createdAt: nowMs,
    };

    const ownerEntry = {
      txId,
      pool: LEDGER_POOLS.OWNER_BDT,
      currency: "BDT",
      amountPaisa: owner,
      amountBdt: owner / 100,
      batchId,
      adMobReportRef: cleanRef,
      status: "SETTLED",
      sourceType: "ADMOB_VERIFIED_REPORT",
      idempotencyKey: cleanKey,
      description: `Owner net revenue share for ${cleanDay} (${cleanRef})`,
      recordedBy: actorUid,
      createdAt: nowMs,
    };

    const prevSummary = (await tx.get("owner_summary", "current")) || {
      totalVerifiedRevenuePaisa: 0,
      totalOwnerNetPaisa: 0,
      totalCreatorPoolPaisa: 0,
      batchesCount: 0,
      updatedAt: nowMs,
    };
    const nextSummary = {
      totalVerifiedRevenuePaisa: Number(prevSummary.totalVerifiedRevenuePaisa || 0) + total,
      totalOwnerNetPaisa: Number(prevSummary.totalOwnerNetPaisa || 0) + owner,
      totalCreatorPoolPaisa: Number(prevSummary.totalCreatorPoolPaisa || 0) + creator,
      batchesCount: Number(prevSummary.batchesCount || 0) + 1,
      updatedAt: nowMs,
    };

    const auditId = makeTxId("AUD");
    await tx.set("ad_revenue_batches", batchId, batch);
    await tx.set("owner_ledger", txId, ownerEntry);
    await tx.set("owner_summary", "current", nextSummary);
    await tx.set("admin_audit_logs", auditId, {
      id: auditId,
      actorUid,
      action: "OWNER_REVENUE_BATCH_SETTLED",
      batchId,
      verifiedRevenuePaisa: total,
      ownerNetPaisa: owner,
      creatorPoolPaisa: creator,
      adMobReportRef: cleanRef,
      createdAt: nowMs,
    });
    await tx.set("idempotency_keys", lockId, {
      id: lockId,
      pool: LEDGER_POOLS.OWNER_BDT,
      batchId,
      txId,
      createdAt: nowMs,
    });

    return { duplicate: false, batch, ownerEntry, summary: nextSummary };
  });
}

/**
 * Strictly restricts owner ledger reads to verified `admin === true` accounts.
 */
export function assertOwnerLedgerReadAccess(actorClaims) {
  requireAdmin(actorClaims);
}
