/**
 * VideoEarn BD — Pluggable Merchant Payout Adapter Layer (bKash, Nagad, Rocket)
 *
 * SECURITY & HONESTY:
 * - Never returns fake "PAID" / "SENT" results or fake TrxIDs.
 * - Never exposes or logs credentials.
 * - Until real merchant agreements, API credentials, static outbound IP whitelisting,
 *   sandbox testing, and explicit owner approval are completed, every provider reports
 *   `PENDING_SETUP`.
 */

const PROVIDER_ENV_KEYS = {
  BKASH: ["BKASH_APP_KEY", "BKASH_APP_SECRET", "BKASH_USERNAME", "BKASH_PASSWORD"],
  NAGAD: ["NAGAD_MERCHANT_ID", "NAGAD_PUBLIC_KEY", "NAGAD_PRIVATE_KEY"],
  ROCKET: ["ROCKET_BILLER_ID", "ROCKET_API_USER", "ROCKET_API_SECRET"],
};

export function createPayoutAdapters(env = process.env) {
  function getProviderStatus(rawMethod) {
    const method = String(rawMethod || "").toUpperCase();
    const requiredKeys = PROVIDER_ENV_KEYS[method];
    if (!requiredKeys) {
      return {
        method,
        configured: false,
        liveEnabled: false,
        mode: "UNSUPPORTED",
        reason: `Unsupported payout method: ${method}`,
      };
    }
    const missingKeys = requiredKeys.filter((k) => !String(env[k] || "").trim());
    if (missingKeys.length > 0) {
      return {
        method,
        configured: false,
        liveEnabled: false,
        mode: "PENDING_SETUP",
        reason: `${method} Merchant Payout API credentials are not configured yet (${missingKeys.length} missing).`,
      };
    }
    // Even with credentials present, automated disbursement stays disabled until sandbox sign-off
    // and explicit owner approval flag ENABLE_LIVE_PAYOUTS="true" are set on the trusted server.
    const liveApproved = String(env.ENABLE_LIVE_PAYOUTS || "").trim() === "true";
    return {
      method,
      configured: true,
      liveEnabled: liveApproved,
      mode: liveApproved ? "MANUAL_VERIFIED_QUEUE" : "PENDING_SETUP",
      reason: liveApproved
        ? `${method} credentials present; queued for verified server payout review.`
        : `${method} credentials detected, awaiting sandbox approval before enabling live payout.`,
    };
  }

  function getAllProviderStatuses() {
    return Object.keys(PROVIDER_ENV_KEYS).map((m) => getProviderStatus(m));
  }

  return {
    getProviderStatus,
    getAllProviderStatuses,
  };
}
