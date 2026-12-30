/**
 * VideoEarn BD — Atomic Server-Side Wallet & Withdrawal Core Engine
 *
 * All financial mutations (balance credits/debits, withdrawal holds, approvals,
 * rejections/refunds, duplicate TrxID locks, and idempotency keys) MUST execute
 * inside an ACID database transaction via this module on a trusted server.
 *
 * Local Room SQLite is NEVER authoritative for real financial balances.
 */

import crypto from "node:crypto";

export const DEFAULT_CONFIG = Object.freeze({
  coinsPerBdt: 100,
  minWithdrawalBdt: 50,
  maxWithdrawalBdt: 25_000,
});

const SUPPORTED_METHODS = new Set(["BKASH", "NAGAD", "ROCKET"]);
const BD_11_REGEX = /^01[3-9]\d{8}$/;
const ROCKET_REGEX = /^01[3-9]\d{8,9}$/;
const TRX_REGEX = /^[A-Z0-9_-]{6,24}$/;
const IDEMPOTENCY_REGEX = /^[A-Za-z0-9:_-]{12,128}$/;

export class WalletBackendError extends Error {
  constructor(statusCode, code, message) {
    super(message);
    this.name = "WalletBackendError";
    this.statusCode = statusCode;
    this.code = code;
  }
}

export function validateWalletAccount(method, rawAccount) {
  const cleanMethod = String(method || "").trim().toUpperCase();
  const digits = String(rawAccount || "").replace(/\D/g, "");
  if (!SUPPORTED_METHODS.has(cleanMethod)) return false;
  if (cleanMethod === "ROCKET") return ROCKET_REGEX.test(digits);
  return BD_11_REGEX.test(digits);
}

export function validateTrxId(rawTrxId) {
  return TRX_REGEX.test(String(rawTrxId || "").trim().toUpperCase());
}

export function validateIdempotencyKey(rawKey) {
  return IDEMPOTENCY_REGEX.test(String(rawKey || "").trim());
}

export function coinsForBdt(bdtAmount, coinsPerBdt = DEFAULT_CONFIG.coinsPerBdt) {
  const amount = Number(bdtAmount);
  if (!Number.isFinite(amount) || amount <= 0) {
    throw new WalletBackendError(400, "INVALID_AMOUNT", "Withdrawal amount must be a finite positive number.");
  }
  const safeBdt = Math.round(amount * 100) / 100;
  const rate = Math.max(1, Math.trunc(Number(coinsPerBdt) || DEFAULT_CONFIG.coinsPerBdt));
  const coinsNeeded = Math.round(safeBdt * rate);
  if (!Number.isSafeInteger(coinsNeeded) || coinsNeeded <= 0) {
    throw new WalletBackendError(400, "INVALID_AMOUNT", "Calculated coin amount is out of range.");
  }
  return { safeBdt, coinsNeeded, rate };
}

function makeRef(prefix) {
  return `${prefix}-${crypto.randomBytes(6).toString("hex").toUpperCase()}`;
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
 * Atomically submits a withdrawal request using an idempotency lock to prevent duplicates
 * and a server-side wallet balance lock to prevent double-spending.
 */
export async function submitWithdrawalAtomic(
  runTransaction,
  {
    uid,
    method,
    accountNumber,
    bdtAmount,
    idempotencyKey,
    config = DEFAULT_CONFIG,
    payoutAdapter,
    nowMs = Date.now(),
  }
) {
  const cleanUid = String(uid || "").trim();
  if (!cleanUid) {
    throw new WalletBackendError(401, "UNAUTHENTICATED", "Valid Firebase user authentication is required.");
  }

  const cleanMethod = String(method || "").trim().toUpperCase();
  if (!SUPPORTED_METHODS.has(cleanMethod)) {
    throw new WalletBackendError(400, "INVALID_METHOD", "Method must be BKASH, NAGAD, or ROCKET.");
  }

  const cleanAccount = String(accountNumber || "").replace(/\D/g, "");
  if (!validateWalletAccount(cleanMethod, cleanAccount)) {
    throw new WalletBackendError(400, "INVALID_ACCOUNT", `Invalid ${cleanMethod} account number.`);
  }

  const cleanKey = String(idempotencyKey || "").trim();
  if (!validateIdempotencyKey(cleanKey)) {
    throw new WalletBackendError(400, "INVALID_IDEMPOTENCY_KEY", "A valid 12-128 char idempotencyKey is required.");
  }

  const { safeBdt, coinsNeeded, rate } = coinsForBdt(bdtAmount, config.coinsPerBdt);
  const minBdt = Number(config.minWithdrawalBdt ?? DEFAULT_CONFIG.minWithdrawalBdt);
  const maxBdt = Number(config.maxWithdrawalBdt ?? DEFAULT_CONFIG.maxWithdrawalBdt);
  if (safeBdt < minBdt) {
    throw new WalletBackendError(400, "BELOW_MINIMUM", `Minimum withdrawal is ৳${minBdt} BDT.`);
  }
  if (safeBdt > maxBdt) {
    throw new WalletBackendError(400, "ABOVE_MAXIMUM", `Maximum withdrawal per request is ৳${maxBdt} BDT.`);
  }

  const providerStatus = payoutAdapter
    ? payoutAdapter.getProviderStatus(cleanMethod)
    : { configured: false, liveEnabled: false, mode: "PENDING_SETUP", reason: "Merchant API not configured." };

  const lockId = `wd_${cleanUid}_${cleanKey}`;

  return runTransaction(async (tx) => {
    const existingLock = await tx.get("idempotency_keys", lockId);
    if (existingLock) {
      const existingWithdrawal = await tx.get("withdrawals", existingLock.withdrawalId);
      return {
        duplicate: true,
        accepted: true,
        withdrawal: existingWithdrawal,
        payoutProviderStatus: providerStatus,
      };
    }

    const userDoc = await tx.get("users", cleanUid);
    if (userDoc && userDoc.accountStatus && userDoc.accountStatus !== "ACTIVE") {
      throw new WalletBackendError(403, "ACCOUNT_RESTRICTED", "Restricted accounts cannot submit withdrawals.");
    }

    const wallet = (await tx.get("wallets", cleanUid)) || {
      uid: cleanUid,
      availableCoins: 0,
      pendingCoins: 0,
      lifetimeEarnedCoins: 0,
      updatedAt: nowMs,
    };

    const available = Number(wallet.availableCoins || 0);
    const pending = Number(wallet.pendingCoins || 0);
    if (coinsNeeded > available) {
      throw new WalletBackendError(
        409,
        "INSUFFICIENT_BALANCE",
        `Insufficient server wallet balance. Available: ৳${(available / rate).toFixed(2)} BDT.`
      );
    }

    const reqId = makeRef("WD");
    const status = providerStatus.mode === "MANUAL_VERIFIED_QUEUE" ? "PENDING_VERIFICATION" : "PENDING_SETUP";
    const message =
      status === "PENDING_SETUP"
        ? `${cleanMethod} Merchant Payout API is Pending Setup. No money has been sent; request is safely held for verification.`
        : `Withdrawal request queued for admin TrxID verification.`;

    const withdrawal = {
      id: reqId,
      referenceId: reqId,
      uid: cleanUid,
      method: cleanMethod,
      accountNumber: cleanAccount,
      bdtAmount: safeBdt,
      coinsRequested: coinsNeeded,
      coinsPerBdt: rate,
      status,
      payoutMode: providerStatus.mode,
      trxId: "",
      providerReference: "",
      adminNote: message,
      idempotencyKey: cleanKey,
      createdAt: nowMs,
      updatedAt: nowMs,
    };

    const nextWallet = {
      ...wallet,
      uid: cleanUid,
      availableCoins: available - coinsNeeded,
      pendingCoins: pending + coinsNeeded,
      updatedAt: nowMs,
    };

    const ledgerId = makeRef("LDG");
    const ledgerEntry = {
      id: ledgerId,
      uid: cleanUid,
      type: "WITHDRAWAL_HOLD",
      amountCoins: -coinsNeeded,
      bdtEquivalent: safeBdt,
      status,
      referenceId: reqId,
      idempotencyKey: cleanKey,
      description: message,
      createdAt: nowMs,
    };

    await tx.set("wallets", cleanUid, nextWallet);
    await tx.set("withdrawals", reqId, withdrawal);
    await tx.set("ledger_entries", ledgerId, ledgerEntry);
    await tx.set("idempotency_keys", lockId, {
      id: lockId,
      uid: cleanUid,
      withdrawalId: reqId,
      createdAt: nowMs,
    });

    return {
      duplicate: false,
      accepted: true,
      withdrawal,
      wallet: nextWallet,
      payoutProviderStatus: providerStatus,
    };
  });
}

/**
 * Admin review of a withdrawal request (strictly requires server-verified admin claim).
 * Enforces unique TrxID locking on approval and atomic refund on rejection.
 */
export async function adminReviewWithdrawalAtomic(
  runTransaction,
  { actorUid, actorClaims, withdrawalId, approve, trxId = "", note = "", nowMs = Date.now() }
) {
  requireAdmin(actorClaims);
  const cleanId = String(withdrawalId || "").trim();
  if (!cleanId) {
    throw new WalletBackendError(400, "INVALID_REQUEST", "withdrawalId is required.");
  }

  const cleanTrx = String(trxId || "").trim().toUpperCase();
  if (approve && !validateTrxId(cleanTrx)) {
    throw new WalletBackendError(400, "INVALID_TRX_ID", "Valid 6-24 character TrxID is required for approval.");
  }

  return runTransaction(async (tx) => {
    const req = await tx.get("withdrawals", cleanId);
    if (!req) {
      throw new WalletBackendError(404, "NOT_FOUND", "Withdrawal request not found.");
    }
    if (req.status !== "PENDING_VERIFICATION" && req.status !== "PENDING_SETUP") {
      throw new WalletBackendError(409, "ALREADY_PROCESSED", `Withdrawal already in status ${req.status}.`);
    }

    if (approve) {
      const usedTrx = await tx.get("used_trx_ids", cleanTrx);
      if (usedTrx) {
        throw new WalletBackendError(409, "DUPLICATE_TRX_ID", "This TrxID has already been used for another payout.");
      }
    }

    const wallet = await tx.get("wallets", req.uid);
    if (!wallet) {
      throw new WalletBackendError(404, "WALLET_NOT_FOUND", "User server wallet not found.");
    }

    const coins = Number(req.coinsRequested || 0);
    const nextPending = Math.max(0, Number(wallet.pendingCoins || 0) - coins);
    const nextStatus = approve ? "APPROVED" : "REJECTED";
    const safeNote = String(note || "").trim().slice(0, 200);

    const updatedWithdrawal = {
      ...req,
      status: nextStatus,
      trxId: approve ? cleanTrx : "",
      adminNote: safeNote || (approve ? `Approved with verified TrxID ${cleanTrx}.` : "Rejected and refunded to wallet."),
      reviewedBy: actorUid,
      updatedAt: nowMs,
    };

    const nextWallet = approve
      ? { ...wallet, pendingCoins: nextPending, updatedAt: nowMs }
      : {
          ...wallet,
          availableCoins: Number(wallet.availableCoins || 0) + coins,
          pendingCoins: nextPending,
          updatedAt: nowMs,
        };

    const ledgerId = makeRef("LDG");
    await tx.set("wallets", req.uid, nextWallet);
    await tx.set("withdrawals", cleanId, updatedWithdrawal);
    if (approve) {
      await tx.set("used_trx_ids", cleanTrx, {
        trxId: cleanTrx,
        withdrawalId: cleanId,
        uid: req.uid,
        approvedBy: actorUid,
        createdAt: nowMs,
      });
    }
    await tx.set("ledger_entries", ledgerId, {
      id: ledgerId,
      uid: req.uid,
      type: approve ? "WITHDRAWAL_APPROVED" : "WITHDRAWAL_REFUND",
      amountCoins: approve ? 0 : coins,
      bdtEquivalent: req.bdtAmount,
      status: nextStatus,
      referenceId: req.referenceId,
      trxId: approve ? cleanTrx : "",
      description: updatedWithdrawal.adminNote,
      createdAt: nowMs,
    });
    const auditId = makeRef("AUD");
    await tx.set("admin_audit_logs", auditId, {
      id: auditId,
      actorUid,
      action: approve ? "WITHDRAWAL_APPROVED" : "WITHDRAWAL_REJECTED",
      targetWithdrawalId: cleanId,
      targetUid: req.uid,
      trxId: approve ? cleanTrx : "",
      note: updatedWithdrawal.adminNote,
      createdAt: nowMs,
    });

    return { withdrawal: updatedWithdrawal, wallet: nextWallet };
  });
}

/**
 * Trusted server-only wallet balance adjustment (credits/debits).
 * Never callable by regular users; enforces idempotency and non-negative balance.
 */
export async function adjustWalletBalanceServerOnly(
  runTransaction,
  { actorUid, actorClaims, targetUid, deltaCoins, idempotencyKey, reason, nowMs = Date.now() }
) {
  if (actorClaims?.admin !== true && actorClaims?.system !== true) {
    throw new WalletBackendError(
      403,
      "PERMISSION_DENIED",
      "Only trusted server/admin processes may modify wallet balances."
    );
  }
  const cleanUid = String(targetUid || "").trim();
  const delta = Math.trunc(Number(deltaCoins));
  const cleanKey = String(idempotencyKey || "").trim();
  if (!cleanUid || !Number.isSafeInteger(delta) || delta === 0 || !validateIdempotencyKey(cleanKey)) {
    throw new WalletBackendError(400, "INVALID_ADJUSTMENT", "Valid targetUid, non-zero integer deltaCoins, and idempotencyKey are required.");
  }

  const lockId = `adj_${cleanUid}_${cleanKey}`;
  return runTransaction(async (tx) => {
    const existingLock = await tx.get("idempotency_keys", lockId);
    if (existingLock) {
      return { duplicate: true, wallet: await tx.get("wallets", cleanUid) };
    }

    const wallet = (await tx.get("wallets", cleanUid)) || {
      uid: cleanUid,
      availableCoins: 0,
      pendingCoins: 0,
      lifetimeEarnedCoins: 0,
      updatedAt: nowMs,
    };
    const nextAvailable = Number(wallet.availableCoins || 0) + delta;
    if (nextAvailable < 0) {
      throw new WalletBackendError(409, "INSUFFICIENT_BALANCE", "Adjustment would make wallet balance negative.");
    }
    const nextWallet = {
      ...wallet,
      uid: cleanUid,
      availableCoins: nextAvailable,
      lifetimeEarnedCoins: Number(wallet.lifetimeEarnedCoins || 0) + (delta > 0 ? delta : 0),
      updatedAt: nowMs,
    };
    const ledgerId = makeRef("LDG");
    const auditId = makeRef("AUD");
    await tx.set("wallets", cleanUid, nextWallet);
    await tx.set("ledger_entries", ledgerId, {
      id: ledgerId,
      uid: cleanUid,
      type: delta > 0 ? "SERVER_CREDIT" : "SERVER_DEBIT",
      amountCoins: delta,
      status: "RECORDED",
      idempotencyKey: cleanKey,
      description: String(reason || "Server wallet adjustment").slice(0, 200),
      createdAt: nowMs,
    });
    await tx.set("admin_audit_logs", auditId, {
      id: auditId,
      actorUid,
      action: "WALLET_ADJUSTMENT",
      targetUid: cleanUid,
      deltaCoins: delta,
      idempotencyKey: cleanKey,
      note: String(reason || "").slice(0, 200),
      createdAt: nowMs,
    });
    await tx.set("idempotency_keys", lockId, {
      id: lockId,
      uid: cleanUid,
      ledgerId,
      createdAt: nowMs,
    });
    return { duplicate: false, wallet: nextWallet };
  });
}
