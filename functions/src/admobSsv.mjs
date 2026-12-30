/**
 * VideoEarn BD — Google AdMob Server-Side Verification (SSV) Engine
 *
 * Implements Google's official Rewarded Ad SSV verification protocol:
 *   https://developers.google.com/admob/android/ssv
 *
 * STRICT GUARANTEES:
 * 1. Verifies ECDSA SHA-256 signature against Google's public verifier keys
 *    (https://www.gstatic.com/admob/reward/verifier-keys.json, cached <= 24h).
 * 2. Extracts the EXACT raw query substring before `&signature=` (never re-serializes).
 * 3. Rejects duplicate `transaction_id` replays using atomic `idempotency_keys`
 *    and `admob_ssv_events` records.
 * 4. Strictly separates Test Ad Units (`ca-app-pub-3940256099942544/...`) from
 *    Production Ad Units; refuses to credit Test callbacks in production mode.
 * 5. Credits ONLY Non-Cash In-App Points into `viewer_ledger` (`cashConvertible: false`,
 *    `currency: "POINTS_NON_CASH"`). NEVER touches cash, creator, or owner balances.
 * 6. Fails closed with `503 PENDING_SETUP` when production AdMob SSV is unconfigured.
 */

import crypto from "node:crypto";
import { WalletBackendError } from "./walletCore.mjs";
import { recordViewerNonCashRewardAtomic } from "./earningsLedger.mjs";

export const ADMOB_VERIFIER_KEYS_URL = "https://www.gstatic.com/admob/reward/verifier-keys.json";
export const GOOGLE_TEST_PUBLISHER_ID = "3940256099942544";
export const GOOGLE_TEST_REWARDED_UNIT_ID = "ca-app-pub-3940256099942544/5224354917";
export const MAX_KEY_CACHE_TTL_MS = 24 * 60 * 60 * 1000; // Google's max recommended 24h cache
const AD_UNIT_REGEX = /^ca-app-pub-(\d{16})\/(\d{10})$/;

let cachedKeys = null;
let cachedAtMs = 0;

/**
 * Classifies server AdMob SSV configuration without inventing fake live units.
 */
export function getAdMobSsvConfig(env = process.env) {
  const rawUnit = String(env.ADMOB_REWARDED_AD_UNIT_ID || "").trim();
  const rawEnvMode = String(env.ADMOB_SSV_MODE || "").trim().toUpperCase();
  const allowTestCallbacks = rawEnvMode === "TEST" || env.ALLOW_ADMOB_TEST_SSV === "true";

  if (!rawUnit) {
    return {
      configured: false,
      mode: "PENDING_SETUP",
      adUnitId: "",
      adUnitNumericId: "",
      allowTestCallbacks,
      reason: "ADMOB_REWARDED_AD_UNIT_ID is not configured on the server. Live SSV rewards stay Pending Setup.",
    };
  }

  const match = rawUnit.match(AD_UNIT_REGEX);
  if (!match) {
    return {
      configured: false,
      mode: "PENDING_SETUP",
      adUnitId: "",
      adUnitNumericId: "",
      allowTestCallbacks: false,
      reason: "ADMOB_REWARDED_AD_UNIT_ID format is invalid. Expected ca-app-pub-XXXXXXXXXXXXXXXX/YYYYYYYYYY.",
    };
  }

  const isTestUnit = match[1] === GOOGLE_TEST_PUBLISHER_ID;
  if (isTestUnit) {
    return {
      configured: allowTestCallbacks,
      mode: allowTestCallbacks ? "TEST_MODE" : "PENDING_SETUP",
      adUnitId: rawUnit,
      adUnitNumericId: match[2],
      isTestUnit: true,
      allowTestCallbacks,
      reason: allowTestCallbacks
        ? "Google AdMob TEST ad unit active for non-cash preview verification (zero real revenue)."
        : "Only Google test ad unit is set; live production AdMob unit approval is still Pending Setup.",
    };
  }

  return {
    configured: true,
    mode: "PRODUCTION_CONFIGURED",
    adUnitId: rawUnit,
    adUnitNumericId: match[2],
    isTestUnit: false,
    allowTestCallbacks: false,
    reason: "Production AdMob Rewarded Ad Unit configured for ECDSA SSV verification.",
  };
}

/**
 * Fetches and caches Google's public AdMob verifier keys (max 24h TTL per Google spec).
 */
export async function fetchGoogleVerifierKeys({
  fetchFn = globalThis.fetch,
  nowMs = Date.now(),
  cacheTtlMs = MAX_KEY_CACHE_TTL_MS,
} = {}) {
  const safeTtl = Math.min(Math.max(1000, cacheTtlMs), MAX_KEY_CACHE_TTL_MS);
  if (cachedKeys && nowMs - cachedAtMs < safeTtl) {
    return cachedKeys;
  }
  if (typeof fetchFn !== "function") {
    throw new WalletBackendError(503, "PENDING_SETUP", "HTTP fetch is unavailable for Google AdMob verifier keys.");
  }
  const resp = await fetchFn(ADMOB_VERIFIER_KEYS_URL);
  if (!resp.ok) {
    throw new WalletBackendError(503, "VERIFIER_KEYS_UNAVAILABLE", `Failed to fetch Google AdMob verifier keys (${resp.status}).`);
  }
  const json = await resp.json();
  if (!Array.isArray(json?.keys) || json.keys.length === 0) {
    throw new WalletBackendError(503, "VERIFIER_KEYS_INVALID", "Google AdMob verifier key payload is empty.");
  }
  cachedKeys = json.keys;
  cachedAtMs = nowMs;
  return cachedKeys;
}

export function clearVerifierKeyCacheForTesting() {
  cachedKeys = null;
  cachedAtMs = 0;
}

/**
 * Extracts raw signed message (everything before `&signature=`) and decoded parameters
 * without re-serializing or sorting query parameters.
 */
export function parseAndExtractSsvPayload(rawQueryString) {
  const cleaned = String(rawQueryString || "").replace(/^\?/, "");
  const sigMarker = "&signature=";
  const sigIdx = cleaned.indexOf(sigMarker);
  if (sigIdx <= 0) {
    throw new WalletBackendError(400, "INVALID_SSV_QUERY", "Missing signed payload or signature parameter.");
  }

  const signedMessage = cleaned.slice(0, sigIdx);
  const params = new URLSearchParams(cleaned);
  const signature = params.get("signature") || "";
  const keyId = params.get("key_id") || "";
  const transactionId = (params.get("transaction_id") || "").trim();
  const userId = (params.get("user_id") || "").trim();
  const adUnit = (params.get("ad_unit") || "").trim();
  const customData = (params.get("custom_data") || "").trim();
  const rewardItem = (params.get("reward_item") || "").trim();
  const rewardAmount = Number(params.get("reward_amount"));
  const timestampMs = Number(params.get("timestamp"));

  if (!signature || !keyId) {
    throw new WalletBackendError(400, "MISSING_SSV_SIGNATURE", "Both signature and key_id are required.");
  }
  if (!transactionId || transactionId.length < 6 || transactionId.length > 128) {
    throw new WalletBackendError(400, "INVALID_TRANSACTION_ID", "Valid AdMob transaction_id is required.");
  }
  if (!userId || userId.length > 128) {
    throw new WalletBackendError(400, "INVALID_USER_ID", "Valid user_id is required for SSV reward attribution.");
  }

  return {
    signedMessage,
    signature,
    keyId,
    transactionId,
    userId,
    adUnit,
    customData,
    rewardItem,
    rewardAmount,
    timestampMs,
  };
}

function decodeBase64Flexible(raw) {
  const normalized = String(raw || "")
    .trim()
    .replace(/-/g, "+")
    .replace(/_/g, "/");
  const padLen = (4 - (normalized.length % 4)) % 4;
  return Buffer.from(normalized + "=".repeat(padLen), "base64");
}

function resolvePemPublicKey(keyObj) {
  if (!keyObj) return null;
  if (typeof keyObj.pem === "string" && keyObj.pem.includes("BEGIN PUBLIC KEY")) {
    return keyObj.pem;
  }
  if (typeof keyObj.base64 === "string" && keyObj.base64.trim()) {
    const der = Buffer.from(keyObj.base64.trim(), "base64");
    return crypto.createPublicKey({ key: der, format: "der", type: "spki" });
  }
  return null;
}

/**
 * Cryptographically verifies Google AdMob ECDSA SHA-256 SSV signature.
 */
export function verifyAdMobSsvSignature({ rawQueryString, verifierKeys }) {
  const payload = parseAndExtractSsvPayload(rawQueryString);
  const matching = Array.isArray(verifierKeys)
    ? verifierKeys.find((k) => String(k?.keyId) === String(payload.keyId))
    : null;
  if (!matching) {
    throw new WalletBackendError(403, "UNKNOWN_KEY_ID", `AdMob verifier key_id ${payload.keyId} not found.`);
  }

  const publicKey = resolvePemPublicKey(matching);
  if (!publicKey) {
    throw new WalletBackendError(500, "INVALID_VERIFIER_KEY", "Matched verifier key cannot be parsed.");
  }

  let valid = false;
  try {
    const sigBuf = decodeBase64Flexible(payload.signature);
    valid = crypto.verify(
      "sha256",
      Buffer.from(payload.signedMessage, "utf8"),
      publicKey,
      sigBuf
    );
  } catch {
    valid = false;
  }

  if (!valid) {
    throw new WalletBackendError(403, "INVALID_SSV_SIGNATURE", "AdMob ECDSA SHA-256 signature verification failed.");
  }
  return payload;
}

/**
 * Verifies an AdMob Rewarded Ad SSV callback atomically and credits ONLY Non-Cash
 * In-App Points into `viewer_ledger` (`cashConvertible: false`).
 *
 * Duplicate `transaction_id` retries are idempotent and never double-credit.
 */
export async function processAdMobSsvCallbackAtomic(
  runTransaction,
  {
    rawQueryString,
    verifierKeys,
    ssvConfig,
    nonCashPointsPerAd = 15,
    nowMs = Date.now(),
  }
) {
  if (!ssvConfig?.configured) {
    throw new WalletBackendError(
      503,
      "PENDING_SETUP",
      ssvConfig?.reason || "AdMob SSV backend is Pending Setup. No unverified reward can be issued."
    );
  }

  const payload = verifyAdMobSsvSignature({ rawQueryString, verifierKeys });

  // Reject test ad units in production mode (strict Test vs Production separation)
  const testNumericId = GOOGLE_TEST_REWARDED_UNIT_ID.split("/")[1];
  if (
    ssvConfig.mode === "PRODUCTION_CONFIGURED" &&
    (payload.adUnit === testNumericId || payload.adUnit === GOOGLE_TEST_REWARDED_UNIT_ID)
  ) {
    throw new WalletBackendError(
      403,
      "TEST_AD_UNIT_REJECTED",
      "Test AdMob ad unit callbacks are strictly rejected in production mode."
    );
  }

  // Enforce configured ad unit match when present
  if (
    ssvConfig.adUnitNumericId &&
    payload.adUnit &&
    payload.adUnit !== ssvConfig.adUnitNumericId &&
    payload.adUnit !== ssvConfig.adUnitId
  ) {
    throw new WalletBackendError(403, "AD_UNIT_MISMATCH", "SSV callback ad_unit does not match configured unit.");
  }

  const safePoints = Math.trunc(Number(nonCashPointsPerAd));
  if (!Number.isSafeInteger(safePoints) || safePoints <= 0) {
    throw new WalletBackendError(400, "INVALID_POINTS_CONFIG", "Non-cash points per ad must be a positive integer.");
  }

  const ssvEventId = payload.transactionId;
  const ssvIdempotencyKey = `admob_ssv_${ssvEventId}`;

  // Pre-check replay lock atomically and record SSV audit document
  const replayCheck = await runTransaction(async (tx) => {
    const existingEvent = await tx.get("admob_ssv_events", ssvEventId);
    if (existingEvent) {
      return { duplicate: true, event: existingEvent };
    }
    await tx.set("admob_ssv_events", ssvEventId, {
      transactionId: ssvEventId,
      uid: payload.userId,
      adUnit: payload.adUnit,
      customData: payload.customData.slice(0, 128),
      keyId: payload.keyId,
      mode: ssvConfig.mode,
      cashConvertible: false,
      currency: "POINTS_NON_CASH",
      verifiedAt: nowMs,
      status: "VERIFIED_RECORDED",
    });
    return { duplicate: false };
  });

  if (replayCheck.duplicate) {
    return {
      duplicate: true,
      status: "ALREADY_REWARDED",
      transactionId: ssvEventId,
      cashConvertible: false,
    };
  }

  const ledgerResult = await recordViewerNonCashRewardAtomic(runTransaction, {
    actorClaims: { system: true },
    uid: payload.userId,
    points: safePoints,
    sourceType: ssvConfig.mode === "TEST_MODE" ? "ADMOB_SSV_TEST_NON_CASH" : "ADMOB_SSV_NON_CASH",
    sourceRef: ssvEventId,
    idempotencyKey: ssvIdempotencyKey,
    description:
      ssvConfig.mode === "TEST_MODE"
        ? "Verified test AdMob SSV non-cash preview points (zero real revenue)"
        : "Verified AdMob SSV non-cash in-app points (NOT cash-convertible)",
    nowMs,
  });

  return {
    duplicate: ledgerResult.duplicate,
    status: ledgerResult.duplicate ? "ALREADY_REWARDED" : "REWARDED_NON_CASH",
    transactionId: ssvEventId,
    mode: ssvConfig.mode,
    cashConvertible: false,
    currency: "POINTS_NON_CASH",
    entry: ledgerResult.entry,
    wallet: ledgerResult.wallet,
  };
}
