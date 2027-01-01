const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function sampleSavedGame(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "Elden Ring",
    releaseDate: "Feb 25, 2022",
    releaseYear: "2022",
    developer: "FromSoftware",
    primaryGenre: "Action RPG",
    genres: ["Action RPG", "Open World"],
    platforms: ["PC", "PS5", "Xbox Series X"],
    criticScore: 96,
    userScore: 8.9,
    shortSummary: "Vast open-world fantasy RPG.",
    bookmarked: true,
    createdAt: now,
    updatedAt: now,
    lastViewedAt: now,
    ...overrides,
  };
}

test("Unauthenticated users cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("savedGames").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("savedGames")
      .doc("elden-ring")
      .set(sampleSavedGame(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("searchHistory").get()
  );
});

test("UserProfile: owner can create/update themeMode; cross-user and ghost fields rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      themeMode: "DARK",
      isPro: false,
      accentTheme: "LIME",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update of themeMode succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "LIGHT",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial update of isPro and accentTheme succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isPro: true,
      accentTheme: "CYAN",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Reject cross-user read and write (including isPro tampering)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      themeMode: "SYSTEM",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      isPro: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject root listing of users
  await assertFails(aliceDb.collection("users").get());

  // Reject invalid types/enums and ghost fields
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isPro: "yes",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accentTheme: "RAINBOW",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "NEON",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("SavedGames: Kotlin create, optional nulls, partial bookmark toggle, and list succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("savedGames");

  // Empty list query succeeds without undefined property error
  await assertSucceeds(col.orderBy("lastViewedAt", "desc").get());

  // Create with optional scores present
  await assertSucceeds(col.doc("elden-ring").set(sampleSavedGame(ALICE_UID)));

  // Create with optional scores omitted (unreleased game)
  const unreleased = sampleSavedGame(ALICE_UID, { title: "Silksong", bookmarked: false });
  delete unreleased.criticScore;
  delete unreleased.userScore;
  await assertSucceeds(col.doc("silksong").set(unreleased));

  // Partial update toggling bookmark succeeds
  await assertSucceeds(
    col.doc("elden-ring").update({
      bookmarked: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial update assigning custom list succeeds
  await assertSucceeds(
    col.doc("elden-ring").update({
      customList: "Playing",
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Reject oversized customList name (> 40 chars)
  await assertFails(
    col.doc("elden-ring").update({
      customList: "A".repeat(41),
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Read & list succeed
  await assertSucceeds(col.doc("elden-ring").get());
  await assertSucceeds(col.orderBy("lastViewedAt", "desc").get());

  // Reject @DocumentId "id" key injection on create
  await assertFails(
    col.doc("hades-2").set(sampleSavedGame(ALICE_UID, { id: "hades-2", title: "Hades II" }))
  );

  // Reject future timestamp
  await assertFails(
    col.doc("future-game").set(
      sampleSavedGame(ALICE_UID, {
        title: "Future Game",
        createdAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Reject invalid score bounds
  await assertFails(
    col.doc("bad-score").set(sampleSavedGame(ALICE_UID, { criticScore: 150 }))
  );

  // Reject immutable createdAt modification
  await assertFails(
    col.doc("elden-ring").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user isolation
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const bobRef = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("savedGames")
    .doc("elden-ring");
  await assertFails(bobRef.get());
  await assertFails(bobRef.update({ bookmarked: true }));
  await assertFails(bobRef.delete());

  // Owner delete succeeds
  await assertSucceeds(col.doc("silksong").delete());
});

test("SearchHistory: owner CRUD works; cross-user and invalid payloads rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("searchHistory");
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    col.doc("elden-ring").set({
      userId: ALICE_UID,
      query: "Elden Ring",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(col.orderBy("updatedAt", "desc").limit(12).get());

  await assertSucceeds(
    col.doc("elden-ring").update({
      query: "Elden Ring Shadow",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject empty query
  await assertFails(
    col.doc("empty").set({
      userId: ALICE_UID,
      query: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject cross-user list
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("searchHistory").get()
  );

  await assertSucceeds(col.doc("elden-ring").delete());
});

test("AppConfig/version: signed-in users can read only; unauth, list, and writes denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("app_config").doc("version").set({
      latestVersionCode: 5,
      latestVersionName: "5.0",
      whatsNew: "Bug fixes and faster covers.",
      directApkUrl: "https://example.com/ludex-v5.apk",
      forceUpdate: false,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Unauthenticated read denied
  await assertFails(unauthDb.collection("app_config").doc("version").get());
  await assertFails(unauthDb.collection("app_config").get());

  // Signed-in single doc read allowed
  await assertSucceeds(aliceDb.collection("app_config").doc("version").get());

  // Listing and all client mutations strictly denied
  await assertFails(aliceDb.collection("app_config").get());
  await assertFails(
    aliceDb.collection("app_config").doc("version").update({
      latestVersionCode: 99,
    })
  );
  await assertFails(
    aliceDb.collection("app_config").doc("version").set({
      latestVersionCode: 99,
      latestVersionName: "99.0",
      whatsNew: "Tampered",
      directApkUrl: "https://evil.example/app.apk",
      forceUpdate: true,
    })
  );
  await assertFails(aliceDb.collection("app_config").doc("version").delete());
});

test("CommunityPosts & Comments: create, like toggle, comment, author/admin delete, and spoofing denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const adminDb = testEnv.authenticatedContext("admin_uid", {
    email: "mohammedytgma@gmail.com",
    email_verified: true,
  }).firestore();
  const fakeAdminDb = testEnv.authenticatedContext("fake_admin", {
    email: "mohammedytgma@gmail.com",
    email_verified: false,
  }).firestore();

  const now = new Date(Date.now() - 2000);
  const postPayload = {
    authorId: ALICE_UID,
    authorName: "Alice",
    authorIsPro: true,
    gameTag: "Elden Ring",
    postType: "Review",
    rating: 5,
    text: "Masterpiece boss design and atmosphere.",
    likeCount: 0,
    commentCount: 0,
    likedBy: [],
    createdAt: now,
    updatedAt: now,
  };

  // Unauthenticated denied
  await assertFails(unauthDb.collection("community_posts").get());
  await assertFails(unauthDb.collection("community_posts").doc("post-1").set(postPayload));

  // Alice creates valid post
  await assertSucceeds(aliceDb.collection("community_posts").doc("post-1").set(postPayload));

  // Reject text > 400 chars or spoofing authorId or non-zero likeCount
  await assertFails(
    aliceDb.collection("community_posts").doc("post-bad-len").set({
      ...postPayload,
      text: "A".repeat(401),
    })
  );
  await assertFails(
    bobDb.collection("community_posts").doc("post-spoof").set({
      ...postPayload,
      authorId: ALICE_UID,
    })
  );
  await assertFails(
    aliceDb.collection("community_posts").doc("post-bad-like").set({
      ...postPayload,
      likeCount: 10,
    })
  );

  // Bob can read feed and toggle his own like atomically
  await assertSucceeds(bobDb.collection("community_posts").orderBy("createdAt", "desc").get());
  await assertSucceeds(
    bobDb.collection("community_posts").doc("post-1").update({
      likedBy: [BOB_UID],
      likeCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject inflating likeCount or liking on behalf of another user
  await assertFails(
    bobDb.collection("community_posts").doc("post-1").update({
      likedBy: [BOB_UID, ALICE_UID],
      likeCount: 2,
      updatedAt: new Date(Date.now() - 900),
    })
  );
  await assertFails(
    bobDb.collection("community_posts").doc("post-1").update({
      likeCount: 99,
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Reject Bob deleting Alice's post and unverified admin deleting it
  await assertFails(bobDb.collection("community_posts").doc("post-1").delete());
  await assertFails(fakeAdminDb.collection("community_posts").doc("post-1").delete());

  // Bob adds a comment and increments commentCount
  const commentPayload = {
    postId: "post-1",
    authorId: BOB_UID,
    authorName: "Bob",
    authorIsPro: false,
    text: "Agreed, Margit taught me patience!",
    createdAt: new Date(Date.now() - 800),
    updatedAt: new Date(Date.now() - 800),
  };
  await assertSucceeds(
    bobDb.collection("community_posts").doc("post-1").collection("comments").doc("c-1").set(commentPayload)
  );
  await assertSucceeds(
    bobDb.collection("community_posts").doc("post-1").update({
      commentCount: 1,
      updatedAt: new Date(Date.now() - 700),
    })
  );

  // Alice cannot delete Bob's comment; verified admin CAN delete Bob's comment and Alice's post
  await assertFails(
    aliceDb.collection("community_posts").doc("post-1").collection("comments").doc("c-1").delete()
  );
  await assertSucceeds(
    adminDb.collection("community_posts").doc("post-1").collection("comments").doc("c-1").delete()
  );
  await assertSucceeds(adminDb.collection("community_posts").doc("post-1").delete());
});

test("CommunityPosts Edit & Media: author can edit text/media; non-author, unsafe clipUrl, and oversized image denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();

  const now = new Date(Date.now() - 2000);
  const sampleB64 = Buffer.from("fake-jpeg-bytes").toString("base64");

  // Alice creates a post with compressed JPEG base64 and HTTPS YouTube Shorts link
  await assertSucceeds(
    aliceDb.collection("community_posts").doc("post-media").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      authorIsPro: true,
      gameTag: "Rocket League",
      postType: "Tip",
      rating: 4,
      text: "Check out this aerial redirect clip!",
      imageBase64: sampleB64,
      clipUrl: "https://youtube.com/shorts/dQw4w9WgXcQ",
      likeCount: 0,
      commentCount: 0,
      likedBy: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject unsafe non-HTTPS clipUrl
  await assertFails(
    aliceDb.collection("community_posts").doc("post-bad-url").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      authorIsPro: false,
      gameTag: "Elden Ring",
      postType: "Tip",
      text: "Bad link test",
      clipUrl: "javascript:alert(1)",
      likeCount: 0,
      commentCount: 0,
      likedBy: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject oversized base64 image (> 260,000 chars)
  await assertFails(
    aliceDb.collection("community_posts").doc("post-big-img").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      authorIsPro: false,
      gameTag: "Elden Ring",
      postType: "Review",
      text: "Oversized image test",
      imageBase64: "A".repeat(260001),
      likeCount: 0,
      commentCount: 0,
      likedBy: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Author can edit text, gameTag, rating, clipUrl, imageBase64, and set edited=true
  await assertSucceeds(
    aliceDb.collection("community_posts").doc("post-media").update({
      gameTag: "Elden Ring",
      postType: "Review",
      rating: 5,
      text: "Updated review after beating DLC!",
      clipUrl: "https://youtu.be/abc123def45",
      imageBase64: null,
      edited: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject author trying to tamper with likeCount during an edit
  await assertFails(
    aliceDb.collection("community_posts").doc("post-media").update({
      text: "Sneaky like boost",
      likeCount: 50,
      edited: true,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Reject non-author (Bob) editing Alice's post
  await assertFails(
    bobDb.collection("community_posts").doc("post-media").update({
      text: "Hacked by Bob",
      edited: true,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Reject setting clipUrl to http:// during edit
  await assertFails(
    aliceDb.collection("community_posts").doc("post-media").update({
      clipUrl: "http://insecure.example/clip",
      edited: true,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});



