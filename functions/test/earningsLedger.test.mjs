import assert from "node:assert/strict";
import test from "node:test";
import {
  LEDGER_POOLS,
  assertOwnerLedgerReadAccess,
  getAdMobReportingStatus,
  recordCreatorEarningAtomic,
  recordOwnerAdRevenueBatchAtomic,
  recordViewerNonCashRewardAtomic,
} from "../src/earningsLedger.mjs";
import { WalletBackendError } from "../src/walletCore.mjs";

function createMemoryTxStore() {
  const db = new Map();
  let chain = Promise.resolve();
  function runTransaction(fn) {
    const next = chain.then(async () => {
      const staged = [];
      const tx = {
        async get(col, id) {
          const found = staged.find((s) => s.col === col && s.id === id);
          if (found) return structuredClone(found.data);
          const colMap = db.get(col);
          return colMap && colMap.has(id) ? structuredClone(colMap.get(id)) : null;
        },
        async set(col, id, data) {
          staged.push({ col, id, data: structuredClone(data) });
        },
      };
      const result = await fn(tx);
      for (const op of staged) {
        if (!db.has(op.col)) db.set(op.col, new Map());
        db.get(op.col).set(op.id, op.data);
      }
      return result;
    });
    chain = next.catch(() => {});
    return next;
  }
  return {
    runTransaction,
    peek: (col, id) => db.get(col)?.get(id) ?? null,
    count: (col) => db.get(col)?.size ?? 0,
  };
}

test("viewer, creator, and owner ledgers stay strictly isolated with unique TxIDs and zero duplicate credits", async () => {
  const store = createMemoryTxStore();

  // 1. Viewer Non-Cash reward (idempotent)
  const v1 = await recordViewerNonCashRewardAtomic(store.runTransaction, {
    actorClaims: { system: true },
    uid: "viewer_1",
    points: 25,
    sourceType: "STREAK_BADGE",
    idempotencyKey: "vw-reward-000001",
  });
  const vDup = await recordViewerNonCashRewardAtomic(store.runTransaction, {
    actorClaims: { system: true },
    uid: "viewer_1",
    points: 25,
    sourceType: "STREAK_BADGE",
    idempotencyKey: "vw-reward-000001",
  });
  assert.equal(v1.duplicate, false);
  assert.equal(vDup.duplicate, true);
  assert.equal(v1.entry.pool, LEDGER_POOLS.VIEWER_NON_CASH);
  assert.equal(v1.entry.currency, "POINTS_NON_CASH");
  assert.equal(v1.entry.cashConvertible, false);
  assert.match(v1.entry.txId, /^VW-[A-F0-9]{12}$/);
  assert.equal(store.count("viewer_ledger"), 1);
  assert.equal(store.peek("wallets", "viewer_1").viewerNonCashPoints, 25);

  // 2. Creator BDT video share (idempotent, exact paisa)
  const c1 = await recordCreatorEarningAtomic(store.runTransaction, {
    actorClaims: { admin: true },
    actorUid: "owner_1",
    creatorUid: "creator_1",
    videoId: "post_42",
    amountPaisa: 12550, // ৳125.50
    batchId: "REV-2026-12-30",
    idempotencyKey: "cr-earning-00001",
  });
  const cDup = await recordCreatorEarningAtomic(store.runTransaction, {
    actorClaims: { admin: true },
    actorUid: "owner_1",
    creatorUid: "creator_1",
    videoId: "post_42",
    amountPaisa: 12550,
    batchId: "REV-2026-12-30",
    idempotencyKey: "cr-earning-00001",
  });
  assert.equal(c1.duplicate, false);
  assert.equal(cDup.duplicate, true);
  assert.equal(c1.entry.pool, LEDGER_POOLS.CREATOR_BDT);
  assert.equal(c1.entry.currency, "BDT");
  assert.equal(c1.entry.amountBdt, 125.5);
  assert.match(c1.entry.txId, /^CR-[A-F0-9]{12}$/);
  assert.equal(store.count("creator_ledger"), 1);
  assert.equal(store.peek("wallets", "creator_1").creatorAvailablePaisa, 12550);
  // Viewer balance was NOT affected by Creator credit
  assert.equal(store.peek("wallets", "viewer_1").creatorAvailablePaisa || 0, 0);
  assert.equal(store.peek("wallets", "creator_1").viewerNonCashPoints || 0, 0);

  // 3. Owner verified AdMob settlement batch (reconciled paisa)
  const admobConfigured = getAdMobReportingStatus({
    ADMOB_PUBLISHER_ID: "pub-test-only",
    ADMOB_REPORTING_CLIENT_EMAIL: "report@example.iam.gserviceaccount.com",
  });
  assert.equal(admobConfigured.configured, true);

  const o1 = await recordOwnerAdRevenueBatchAtomic(store.runTransaction, {
    actorUid: "owner_1",
    actorClaims: { admin: true },
    dayKey: "2026-12-30",
    verifiedRevenuePaisa: 50000, // ৳500.00
    ownerNetPaisa: 37450,        // ৳374.50
    creatorPoolPaisa: 12550,     // ৳125.50
    adMobReportRef: "ADMOB-REP-20261230",
    adMobReportingStatus: admobConfigured,
    idempotencyKey: "ow-batch-0000001",
  });
  assert.equal(o1.duplicate, false);
  assert.equal(o1.ownerEntry.pool, LEDGER_POOLS.OWNER_BDT);
  assert.match(o1.ownerEntry.txId, /^OW-[A-F0-9]{12}$/);
  assert.equal(o1.summary.totalOwnerNetPaisa, 37450);
  assert.equal(store.count("owner_ledger"), 1);
});

test("unconfigured AdMob Reporting API blocks fictional owner revenue with PENDING_SETUP", async () => {
  const store = createMemoryTxStore();
  const status = getAdMobReportingStatus({});
  assert.equal(status.configured, false);
  assert.equal(status.mode, "PENDING_SETUP");

  await assert.rejects(
    () =>
      recordOwnerAdRevenueBatchAtomic(store.runTransaction, {
        actorUid: "owner_1",
        actorClaims: { admin: true },
        dayKey: "2026-12-30",
        verifiedRevenuePaisa: 10000,
        ownerNetPaisa: 10000,
        creatorPoolPaisa: 0,
        adMobReportRef: "FAKE-REF",
        adMobReportingStatus: status,
        idempotencyKey: "ow-fake-00000001",
      }),
    (err) => err instanceof WalletBackendError && err.code === "PENDING_SETUP" && err.statusCode === 503
  );
  assert.equal(store.count("owner_ledger"), 0);
  assert.equal(store.count("ad_revenue_batches"), 0);
});

test("unbalanced revenue split and non-admin access are strictly rejected", async () => {
  const store = createMemoryTxStore();
  const admobConfigured = getAdMobReportingStatus({
    ADMOB_PUBLISHER_ID: "pub-test-only",
    ADMOB_REPORTING_CLIENT_EMAIL: "report@example.iam.gserviceaccount.com",
  });

  // Regular user cannot read owner ledger
  assert.throws(
    () => assertOwnerLedgerReadAccess({ admin: false }),
    (err) => err instanceof WalletBackendError && err.statusCode === 403
  );
  // Regular user cannot mutate viewer/creator/owner ledgers
  await assert.rejects(
    () =>
      recordViewerNonCashRewardAtomic(store.runTransaction, {
        actorClaims: {},
        uid: "u1",
        points: 100,
        idempotencyKey: "evil-vw-00000001",
      }),
    (err) => err instanceof WalletBackendError && err.statusCode === 403
  );
  await assert.rejects(
    () =>
      recordCreatorEarningAtomic(store.runTransaction, {
        actorClaims: { admin: false },
        creatorUid: "u1",
        videoId: "v1",
        amountPaisa: 5000,
        idempotencyKey: "evil-cr-00000001",
      }),
    (err) => err instanceof WalletBackendError && err.statusCode === 403
  );
  // Unbalanced revenue split (owner + creator != total) must fail
  await assert.rejects(
    () =>
      recordOwnerAdRevenueBatchAtomic(store.runTransaction, {
        actorUid: "owner_1",
        actorClaims: { admin: true },
        dayKey: "2026-12-30",
        verifiedRevenuePaisa: 10000,
        ownerNetPaisa: 7000,
        creatorPoolPaisa: 4000,
        adMobReportRef: "ADMOB-REP-ERR",
        adMobReportingStatus: admobConfigured,
        idempotencyKey: "ow-unbal-0000001",
      }),
    (err) => err instanceof WalletBackendError && err.code === "UNBALANCED_REVENUE_SPLIT"
  );
});
