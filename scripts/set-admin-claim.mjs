/**
 * VideoEarn BD — One-Time Owner Admin Custom Claim Bootstrap Script
 *
 * SECURITY:
 * - Run ONLY from Firebase Cloud Shell or your private, trusted computer.
 * - NEVER bundle this script or any service account key inside the Android APK or GitHub.
 * - Requires `firebase-admin` installed in your local/Cloud Shell environment and
 *   Application Default Credentials (`GOOGLE_APPLICATION_CREDENTIALS` or Cloud Shell auth).
 *
 * Usage (example):
 *   TARGET_EMAIL="noyonkhan01888q@gmail.com" node scripts/set-admin-claim.mjs
 *   # or specify exact UID:
 *   TARGET_UID="<firebase-auth-uid>" node scripts/set-admin-claim.mjs
 *
 * To revoke admin access:
 *   REVOKE=true TARGET_EMAIL="noyonkhan01888q@gmail.com" node scripts/set-admin-claim.mjs
 */

import { initializeApp, applicationDefault } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";

const PROJECT_ID = process.env.FIREBASE_PROJECT_ID || "gen-lang-client-0692126933";
const targetEmail = (process.env.TARGET_EMAIL || "").trim();
const targetUid = (process.env.TARGET_UID || "").trim();
const revoke = process.env.REVOKE === "true";

if (!targetEmail && !targetUid) {
  console.error("Error: Set TARGET_EMAIL or TARGET_UID before running this script.");
  process.exit(1);
}

initializeApp({
  credential: applicationDefault(),
  projectId: PROJECT_ID,
});

const auth = getAuth();

async function main() {
  const user = targetUid
    ? await auth.getUser(targetUid)
    : await auth.getUserByEmail(targetEmail);

  const existingClaims = user.customClaims || {};
  const nextClaims = { ...existingClaims };

  if (revoke) {
    delete nextClaims.admin;
  } else {
    nextClaims.admin = true;
  }

  await auth.setCustomUserClaims(user.uid, nextClaims);
  const verified = await auth.getUser(user.uid);
  console.log(
    JSON.stringify(
      {
        projectId: PROJECT_ID,
        uid: verified.uid,
        email: verified.email || null,
        customClaims: verified.customClaims || {},
        note: "User must sign out and sign in again (or refresh ID token) for the new claim to take effect.",
      },
      null,
      2
    )
  );
}

main().catch((err) => {
  console.error("Failed to update admin custom claim:", err.message || err);
  process.exit(1);
});
