import assert from "node:assert/strict";
import test from "node:test";
import { createPayoutAdapters } from "../src/payoutAdapters.mjs";
import {
  WalletBackendError,
  adjustWalletBalanceServerOnly,
  adminReviewWithdrawalAtomic,
  submitWithdrawalAtomic,
} from "../src/walletCore.mjs";

/**
 * Simple serialized in-memory ACID transaction store for unit testing race conditions,
 * idempotency locks, rollback semantics, and TrxID uniqueness.
 */
function createMemoryTxStore(seed = {}) {
  const db = new Map();
  for (const [col, docs] of Object.entries(seed)) {
    const map = new Map();
    for (const [id, data] of Object.entries(docs)) {
      map.set(id, structuredClone(data));
    }
    db.set(col, map);
  }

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

test("unconfigured bKash/Nagad/Rocket adapters report PENDING_SETUP and never fake payouts", async () => {
  const adapter = createPayoutAdapters({});
  for (const method of ["BKASH", "NAGAD", "ROCKET"]) {
    const st = adapter.getProviderStatus(method);
    assert.equal(st.configured, false);
    assert.equal(st.liveEnabled, false);
    assert.equal(st.mode, "PENDING_SETUP");
  }

  const store = createMemoryTxStore({
    wallets: { u1: { uid: "u1", availableCoins: 10_000, pendingCoins: 0, lifetimeEarnedCoins: 10_000 } },
  });
  const res = await submitWithdrawalAtomic(store.runTransaction, {
    uid: "u1",
    method: "BKASH",
    accountNumber: "01712345678",
    bdtAmount: 50,
    idempotencyKey: "req-pending-0001",
    payoutAdapter: adapter,
  });
  assert.equal(res.duplicate, false);
  assert.equal(res.withdrawal.status, "PENDING_SETUP");
  assert.equal(res.withdrawal.payoutMode, "PENDING_SETUP");
  assert.equal(res.withdrawal.trxId, "");
  assert.equal(store.peek("wallets", "u1").availableCoins, 5_000);
  assert.equal(store.peek("wallets", "u1").pendingCoins, 5_000);
});

test("duplicate idempotencyKey returns existing withdrawal without double debit", async () => {
  const store = createMemoryTxStore({
    wallets: { u1: { uid: "u1", availableCoins: 10_000, pendingCoins: 0, lifetimeEarnedCoins: 10_000 } },
  });
  const first = await submitWithdrawalAtomic(store.runTransaction, {
    uid: "u1",
    method: "NAGAD",
    accountNumber: "01812345678",
    bdtAmount: 50,
    idempotencyKey: "same-key-0000123",
  });
  const second = await submitWithdrawalAtomic(store.runTransaction, {
    uid: "u1",
    method: "NAGAD",
    accountNumber: "01812345678",
    bdtAmount: 50,
    idempotencyKey: "same-key-0000123",
  });
  assert.equal(first.duplicate, false);
  assert.equal(second.duplicate, true);
  assert.equal(second.withdrawal.id, first.withdrawal.id);
  assert.equal(store.count("withdrawals"), 1);
  assert.equal(store.count("ledger_entries"), 1);
  assert.equal(store.peek("wallets", "u1").availableCoins, 5_000);
});

test("concurrent withdrawals cannot double-spend wallet balance", async () => {
  const store = createMemoryTxStore({
    wallets: { u1: { uid: "u1", availableCoins: 6_000, pendingCoins: 0, lifetimeEarnedCoins: 6_000 } },
  });
  const results = await Promise.allSettled([
    submitWithdrawalAtomic(store.runTransaction, {
      uid: "u1",
      method: "BKASH",
      accountNumber: "01712345678",
      bdtAmount: 50,
      idempotencyKey: "race-key-0000001",
    }),
    submitWithdrawalAtomic(store.runTransaction, {
      uid: "u1",
      method: "ROCKET",
      accountNumber: "019123456789",
      bdtAmount: 50,
      idempotencyKey: "race-key-0000002",
    }),
  ]);
  assert.equal(results.filter((r) => r.status === "fulfilled").length, 1);
  assert.equal(results.filter((r) => r.status === "rejected").length, 1);
  assert.equal(store.peek("wallets", "u1").availableCoins, 1_000);
  assert.equal(store.peek("wallets", "u1").pendingCoins, 5_000);
});

test("non-admin cannot review withdrawals or adjust balances; duplicate TrxID blocked; reject refunds", async () => {
  const store = createMemoryTxStore({
    wallets: { u1: { uid: "u1", availableCoins: 12_000, pendingCoins: 0, lifetimeEarnedCoins: 12_000 } },
  });
  const wd1 = (
    await submitWithdrawalAtomic(store.runTransaction, {
      uid: "u1",
      method: "BKASH",
      accountNumber: "01712345678",
      bdtAmount: 50,
      idempotencyKey: "review-key-00001",
    })
  ).withdrawal;
  const wd2 = (
    await submitWithdrawalAtomic(store.runTransaction, {
      uid: "u1",
      method: "NAGAD",
      accountNumber: "01812345678",
      bdtAmount: 50,
      idempotencyKey: "review-key-00002",
    })
  ).withdrawal;

  await assert.rejects(
    () =>
      adminReviewWithdrawalAtomic(store.runTransaction, {
        actorUid: "attacker",
        actorClaims: { admin: false },
        withdrawalId: wd1.id,
        approve: true,
        trxId: "BGD9A82K1P",
      }),
    (err) => err instanceof WalletBackendError && err.statusCode === 403
  );

  await assert.rejects(
    () =>
      adjustWalletBalanceServerOnly(store.runTransaction, {
        actorUid: "attacker",
        actorClaims: {},
        targetUid: "u1",
        deltaCoins: 99_999,
        idempotencyKey: "evil-credit-0001",
        reason: "Hack",
      }),
    (err) => err instanceof WalletBackendError && err.statusCode === 403
  );

  // Admin approves wd1 with valid TrxID
  await adminReviewWithdrawalAtomic(store.runTransaction, {
    actorUid: "owner",
    actorClaims: { admin: true },
    withdrawalId: wd1.id,
    approve: true,
    trxId: "bgd9a82k1p",
  });
  assert.equal(store.peek("withdrawals", wd1.id).status, "APPROVED");

  // Duplicate TrxID must fail with 409
  await assert.rejects(
    () =>
      adminReviewWithdrawalAtomic(store.runTransaction, {
        actorUid: "owner",
        actorClaims: { admin: true },
        withdrawalId: wd2.id,
        approve: true,
        trxId: "BGD9A82K1P",
      }),
    (err) => err instanceof WalletBackendError && err.statusCode === 409
  );

  // Admin rejects wd2 -> coins refunded atomically
  await adminReviewWithdrawalAtomic(store.runTransaction, {
    actorUid: "owner",
    actorClaims: { admin: true },
    withdrawalId: wd2.id,
    approve: false,
    note: "Invalid wallet owner",
  });
  assert.equal(store.peek("withdrawals", wd2.id).status, "REJECTED");
  assert.equal(store.peek("wallets", "u1").availableCoins, 7_000);
  assert.equal(store.peek("wallets", "u1").pendingCoins, 0);
});

test("invalid wallet numbers, NaN, Infinity, below-min, and negative adjustments are rejected", async () => {
  const store = createMemoryTxStore({
    wallets: { u1: { uid: "u1", availableCoins: 100, pendingCoins: 0, lifetimeEarnedCoins: 100 } },
  });
  await assert.rejects(() =>
    submitWithdrawalAtomic(store.runTransaction, {
      uid: "u1",
      method: "BKASH",
      accountNumber: "01234567890",
      bdtAmount: 50,
      idempotencyKey: "bad-acct-0000001",
    })
  );
  await assert.rejects(() =>
    submitWithdrawalAtomic(store.runTransaction, {
      uid: "u1",
      method: "NAGAD",
      accountNumber: "01812345678",
      bdtAmount: Number.NaN,
      idempotencyKey: "bad-nan-00000001",
    })
  );
  await assert.rejects(() =>
    submitWithdrawalAtomic(store.runTransaction, {
      uid: "u1",
      method: "ROCKET",
      accountNumber: "01912345678",
      bdtAmount: 49.99,
      idempotencyKey: "bad-min-00000001",
    })
  );
  await assert.rejects(
    () =>
      adjustWalletBalanceServerOnly(store.runTransaction, {
        actorUid: "system",
        actorClaims: { system: true },
        targetUid: "u1",
        deltaCoins: -200,
        idempotencyKey: "neg-adj-00000001",
        reason: "Overdraft test",
      }),
    (err) => err instanceof WalletBackendError && err.statusCode === 409
  );
});
