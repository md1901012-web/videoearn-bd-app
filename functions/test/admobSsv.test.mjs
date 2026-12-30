import test from "node:test";
import assert from "node:assert/strict";
import crypto from "node:crypto";
import {
  GOOGLE_TEST_REWARDED_UNIT_ID,
  getAdMobSsvConfig,
  processAdMobSsvCallbackAtomic,
} from "../src/admobSsv.mjs";

function createInMemoryFirestore() {
  const store = new Map();
  let chain = Promise.resolve();
  const keyOf = (col, id) => `${col}/${id}`;
  const runTransaction = (fn) => {
    const run = async () => {
      const staged = new Map();
      const tx = {
        async get(col, id) {
          const k = keyOf(col, id);
          return staged.has(k) ? staged.get(k) : store.get(k) || null;
        },
        async set(col, id, data) {
          staged.set(keyOf(col, id), structuredClone(data));
        },
      };
      const result = await fn(tx);
      for (const [k, v] of staged.entries()) {
        store.set(k, v);
      }
      return result;
    };
    const p = chain.then(run, run);
    chain = p.catch(() => {});
    return p;
  };
  return { store, runTransaction };
}

function generateTestKeyPair(keyId = "3335741209") {
  const { publicKey, privateKey } = crypto.generateKeyPairSync("ec", {
    namedCurve: "prime256v1",
  });
  const pem = publicKey.export({ type: "spki", format: "pem" });
  return { keyId, pem, privateKey };
}

function signSsvQuery(params, { privateKey, keyId }) {
  const parts = Object.entries(params).map(
    ([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(String(v))}`
  );
  const message = parts.join("&");
  const signature = crypto
    .sign("sha256", Buffer.from(message, "utf8"), privateKey)
    .toString("base64url");
  return `${message}&signature=${signature}&key_id=${keyId}`;
}

test("valid ECDSA-signed AdMob SSV callback credits non-cash viewer points once and ignores duplicate replay", async () => {
  const { store, runTransaction } = createInMemoryFirestore();
  const kp = generateTestKeyPair();
  const ssvConfig = getAdMobSsvConfig({
    ADMOB_REWARDED_AD_UNIT_ID: "ca-app-pub-1234567890123456/1111111111",
  });
  assert.equal(ssvConfig.configured, true);
  assert.equal(ssvConfig.mode, "PRODUCTION_CONFIGURED");

  const query = signSsvQuery(
    {
      ad_unit: "1111111111",
      custom_data: "AD-NONCE-0001",
      reward_amount: 1,
      reward_item: "points",
      timestamp: 1767100000000,
      transaction_id: "tx-admob-9876543210ab",
      user_id: "viewer_uid_1",
    },
    kp
  );

  const first = await processAdMobSsvCallbackAtomic(runTransaction, {
    rawQueryString: query,
    verifierKeys: [{ keyId: kp.keyId, pem: kp.pem }],
    ssvConfig,
    nonCashPointsPerAd: 15,
    nowMs: 1767100001000,
  });

  assert.equal(first.duplicate, false);
  assert.equal(first.status, "REWARDED_NON_CASH");
  assert.equal(first.cashConvertible, false);
  assert.equal(first.currency, "POINTS_NON_CASH");
  assert.equal(first.entry.amount, 15);
  assert.equal(first.entry.cashConvertible, false);
  assert.equal(first.wallet.viewerNonCashPoints, 15);
  assert.equal(first.wallet.creatorAvailablePaisa, 0);

  // Replay the exact same Google SSV callback -> MUST NOT double-credit
  const replay = await processAdMobSsvCallbackAtomic(runTransaction, {
    rawQueryString: query,
    verifierKeys: [{ keyId: kp.keyId, pem: kp.pem }],
    ssvConfig,
    nonCashPointsPerAd: 15,
    nowMs: 1767100002000,
  });
  assert.equal(replay.duplicate, true);
  assert.equal(replay.status, "ALREADY_REWARDED");
  assert.equal(store.get("wallets/viewer_uid_1").viewerNonCashPoints, 15);

  // Strictly no creator or owner ledger records created
  const keys = [...store.keys()];
  assert.equal(keys.some((k) => k.startsWith("creator_ledger/")), false);
  assert.equal(keys.some((k) => k.startsWith("owner_ledger/")), false);
  assert.equal(keys.filter((k) => k.startsWith("viewer_ledger/")).length, 1);
});

test("tampered SSV payload and unknown key_id are strictly rejected with 403", async () => {
  const { runTransaction } = createInMemoryFirestore();
  const kp = generateTestKeyPair("1001");
  const ssvConfig = getAdMobSsvConfig({
    ADMOB_REWARDED_AD_UNIT_ID: "ca-app-pub-1234567890123456/2222222222",
  });

  const signed = signSsvQuery(
    {
      ad_unit: "2222222222",
      reward_amount: 1,
      reward_item: "points",
      timestamp: 1767100000000,
      transaction_id: "tx-tamper-0001",
      user_id: "viewer_uid_2",
    },
    kp
  );
  const tampered = signed.replace("reward_amount=1", "reward_amount=9999");

  await assert.rejects(
    () =>
      processAdMobSsvCallbackAtomic(runTransaction, {
        rawQueryString: tampered,
        verifierKeys: [{ keyId: kp.keyId, pem: kp.pem }],
        ssvConfig,
      }),
    (err) => err.statusCode === 403 && err.code === "INVALID_SSV_SIGNATURE"
  );

  await assert.rejects(
    () =>
      processAdMobSsvCallbackAtomic(runTransaction, {
        rawQueryString: signed,
        verifierKeys: [{ keyId: "9999", pem: kp.pem }],
        ssvConfig,
      }),
    (err) => err.statusCode === 403 && err.code === "UNKNOWN_KEY_ID"
  );
});

test("unconfigured SSV returns 503 PENDING_SETUP and production mode rejects Google test ad unit", async () => {
  const { runTransaction } = createInMemoryFirestore();
  const kp = generateTestKeyPair("2002");

  // Unconfigured server env -> PENDING_SETUP
  const unconfigured = getAdMobSsvConfig({});
  assert.equal(unconfigured.configured, false);
  assert.equal(unconfigured.mode, "PENDING_SETUP");

  // Test unit without ALLOW_ADMOB_TEST_SSV -> PENDING_SETUP
  const testWithoutFlag = getAdMobSsvConfig({
    ADMOB_REWARDED_AD_UNIT_ID: GOOGLE_TEST_REWARDED_UNIT_ID,
  });
  assert.equal(testWithoutFlag.configured, false);
  assert.equal(testWithoutFlag.mode, "PENDING_SETUP");

  const validQuery = signSsvQuery(
    {
      ad_unit: "5224354917",
      reward_amount: 1,
      reward_item: "points",
      timestamp: 1767100000000,
      transaction_id: "tx-test-unit-0001",
      user_id: "viewer_uid_3",
    },
    kp
  );

  await assert.rejects(
    () =>
      processAdMobSsvCallbackAtomic(runTransaction, {
        rawQueryString: validQuery,
        verifierKeys: [{ keyId: kp.keyId, pem: kp.pem }],
        ssvConfig: unconfigured,
      }),
    (err) => err.statusCode === 503 && err.code === "PENDING_SETUP"
  );

  // Production mode must strictly reject Google's public test ad unit ID
  const prodConfig = getAdMobSsvConfig({
    ADMOB_REWARDED_AD_UNIT_ID: "ca-app-pub-1234567890123456/3333333333",
  });
  await assert.rejects(
    () =>
      processAdMobSsvCallbackAtomic(runTransaction, {
        rawQueryString: validQuery,
        verifierKeys: [{ keyId: kp.keyId, pem: kp.pem }],
        ssvConfig: prodConfig,
      }),
    (err) => err.statusCode === 403 && err.code === "TEST_AD_UNIT_REJECTED"
  );
});
