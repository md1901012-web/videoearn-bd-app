const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");
const {
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  getDocs,
  query,
  where,
  serverTimestamp,
  increment,
  writeBatch,
} = require("firebase/firestore");

const PROJECT_ID = "gen-lang-client-0692126933";
const DATABASE_ID = "ai-studio-android-videoear-08f9a26b-f538-47dc-b80a-3b1755c6aec1";

let testEnv;

function validUserPayload(uid, overrides = {}) {
  return {
    userId: uid,
    username: "Creator BD",
    handle: "@creator_bd",
    bio: "Short stories from Dhaka",
    avatarUrl: "https://example.com/avatar.png",
    balance: 0,
    followersCount: 0,
    followingCount: 0,
    strikeCount: 0,
    accountStatus: "ACTIVE",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

function validPostPayload(uid, overrides = {}) {
  return {
    userId: uid,
    creatorName: "Creator BD",
    creatorHandle: "@creator_bd",
    creatorAvatar: "https://example.com/avatar.png",
    title: "Dhaka Sunset",
    caption: "Evening view at Hatirjheel",
    category: "City",
    mediaUrl: "https://res.cloudinary.com/demo/video/upload/sample.mp4",
    mediaType: "VIDEO",
    durationSec: 15,
    fileSizeBytes: 2500000,
    visibility: "PUBLIC",
    status: "ACTIVE",
    moderationStatus: "APPROVED",
    likeCount: 0,
    commentCount: 0,
    shareCount: 0,
    viewCount: 0,
    sponsored: false,
    adInstallUrl: "",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      databaseId: DATABASE_ID,
      rules: fs.readFileSync("firestore.rules", "utf8"),
      host: "127.0.0.1",
      port: 8085,
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

test("Unauthenticated users cannot read or write users or posts", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore(DATABASE_ID);
  await assertFails(getDoc(doc(unauth, "users/alice")));
  await assertFails(setDoc(doc(unauth, "users/alice"), validUserPayload("alice")));
  await assertFails(getDoc(doc(unauth, "posts/post1")));
  await assertFails(setDoc(doc(unauth, "posts/post1"), validPostPayload("alice")));
});

test("User can create and partially update own profile, cannot tamper balance or strikes", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext("bob").firestore(DATABASE_ID);

  await assertSucceeds(setDoc(doc(aliceDb, "users/alice"), validUserPayload("alice")));
  // Partial update matching Kotlin updateCloudProfile (name, handle, bio, HTTPS avatarUrl)
  await assertSucceeds(
    updateDoc(doc(aliceDb, "users/alice"), {
      username: "Alice Dhaka",
      handle: "@alice.dhaka",
      bio: "Updated bio",
      avatarUrl: "https://res.cloudinary.com/demo/image/upload/avatar.jpg",
      updatedAt: serverTimestamp(),
    })
  );
  // Cannot write local file:// avatarUrl to Firestore
  await assertFails(
    updateDoc(doc(aliceDb, "users/alice"), {
      avatarUrl: "file:///data/user/0/avatar.jpg",
      updatedAt: serverTimestamp(),
    })
  );
  // Cannot spoof balance
  await assertFails(
    updateDoc(doc(aliceDb, "users/alice"), {
      balance: 99999,
      updatedAt: serverTimestamp(),
    })
  );
  // Cannot spoof strikeCount or accountStatus
  await assertFails(
    updateDoc(doc(aliceDb, "users/alice"), {
      strikeCount: 0,
      accountStatus: "BANNED",
      updatedAt: serverTimestamp(),
    })
  );
  // Bob cannot modify Alice's profile
  await assertFails(
    updateDoc(doc(bobDb, "users/alice"), {
      username: "Hacked",
      updatedAt: serverTimestamp(),
    })
  );
  // Users collection cannot be broadly listed
  await assertFails(getDocs(collection(bobDb, "users")));
});

test("Posts enforce HTTPS mediaUrl, reject @DocumentId 'id' field, and protect private posts", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext("bob").firestore(DATABASE_ID);

  // Valid HTTPS public post succeeds
  await assertSucceeds(setDoc(doc(aliceDb, "posts/p1"), validPostPayload("alice")));

  // Local file:// URI is rejected
  await assertFails(
    setDoc(
      doc(aliceDb, "posts/p_local"),
      validPostPayload("alice", { mediaUrl: "file:///storage/emulated/0/v.mp4" })
    )
  );

  // Writing document with "id" field is rejected
  await assertFails(
    setDoc(doc(aliceDb, "posts/p_with_id"), validPostPayload("alice", { id: "p_with_id" }))
  );

  // Valid private post succeeds for Alice, invisible to Bob
  await assertSucceeds(
    setDoc(doc(aliceDb, "posts/p_priv"), validPostPayload("alice", { visibility: "PRIVATE" }))
  );
  await assertSucceeds(getDoc(doc(aliceDb, "posts/p_priv")));
  await assertFails(getDoc(doc(bobDb, "posts/p_priv")));

  // Exact client queries match security rules
  const publicQuery = query(
    collection(bobDb, "posts"),
    where("visibility", "==", "PUBLIC"),
    where("status", "==", "ACTIVE"),
    where("moderationStatus", "==", "APPROVED")
  );
  const publicSnap = await assertSucceeds(getDocs(publicQuery));
  assert.equal(publicSnap.size, 1);

  const aliceMineQuery = query(collection(aliceDb, "posts"), where("userId", "==", "alice"));
  const mineSnap = await assertSucceeds(getDocs(aliceMineQuery));
  assert.equal(mineSnap.size, 2);
});

test("Two accounts can like, comment, follow, and only owner can delete their post", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext("bob").firestore(DATABASE_ID);

  await assertSucceeds(setDoc(doc(aliceDb, "posts/p1"), validPostPayload("alice")));

  // Bob likes Alice's post via batch (matching Kotlin toggleLike)
  const batch = writeBatch(bobDb);
  batch.set(doc(bobDb, "posts/p1/likes/bob"), {
    userId: "bob",
    createdAt: serverTimestamp(),
  });
  batch.update(doc(bobDb, "posts/p1"), {
    likeCount: increment(1),
    updatedAt: serverTimestamp(),
  });
  await assertSucceeds(batch.commit());

  // Bob comments on Alice's post via batch (matching Kotlin addComment)
  const commentBatch = writeBatch(bobDb);
  commentBatch.set(doc(bobDb, "posts/p1/comments/c1"), {
    userId: "bob",
    authorName: "Bob",
    authorHandle: "@bob",
    text: "দারুণ ভিডিও!",
    createdAt: serverTimestamp(),
  });
  commentBatch.update(doc(bobDb, "posts/p1"), {
    commentCount: increment(1),
    updatedAt: serverTimestamp(),
  });
  await assertSucceeds(commentBatch.commit());

  // Bob follows Alice
  await assertSucceeds(
    setDoc(doc(bobDb, "users/bob/following/alice"), {
      targetUserId: "alice",
      createdAt: serverTimestamp(),
    })
  );
  const followingSnap = await assertSucceeds(getDocs(collection(bobDb, "users/bob/following")));
  assert.equal(followingSnap.size, 1);

  // Bob cannot delete or edit Alice's post caption
  await assertFails(
    updateDoc(doc(bobDb, "posts/p1"), {
      caption: "Hacked caption",
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(deleteDoc(doc(bobDb, "posts/p1")));

  // Owner Alice can delete her own post
  await assertSucceeds(deleteDoc(doc(aliceDb, "posts/p1")));
});
