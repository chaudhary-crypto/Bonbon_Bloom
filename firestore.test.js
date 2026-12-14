const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

const pastTimestamp = () => new Date(Date.now() - 1000);

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DATABASE_ID = "ai-studio-android-candycus-ab354175-b4a1-417f-a1ac-88c83a67355a";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validInitialProfile() {
  return {
    username: "Alice",
    email: "alice@example.com",
    authProvider: "GOOGLE",
    countryCode: "IN",
    avatarEmoji: "🍬",
    highestUnlockedLevel: 1,
    coins: 15,
    diamonds: 1,
    lives: 5,
    maxLives: 5,
    lastLifeUpdate: Date.now() - 60000,
    piggyBankCoins: 0,
    hammerCount: 1,
    shuffleCount: 0,
    colorBlastCount: 0,
    extraMovesCount: 0,
    magicWandCount: 0,
    cosmicBlastCount: 0,
    freeLuckySpinsCount: 1,
    isVipSubscribed: false,
    vipExpiryTimestamp: 0,
    hasRemovedAds: false,
    isAdmin: false,
    soundEnabled: true,
    musicEnabled: true,
    hapticsEnabled: true,
    languageCode: "en",
    lastCloudSyncTime: Date.now(),
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  };
}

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

function getDb(context) {
  // Single named DB target matching firebase.json
  return context.firestore();
}

test("Unauthenticated caller cannot read or write any collection", async () => {
  const unauthDb = getDb(testEnv.unauthenticatedContext());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validInitialProfile()));
  await assertFails(
    unauthDb.collection("account_deletion_requests").doc("DEL-1").set({
      requestId: "DEL-1",
      email: "a@b.com",
      status: "PENDING",
      timestamp: Date.now(),
    })
  );
});

test("Authenticated owner can create non-premium initial profile", async () => {
  const aliceDb = getDb(testEnv.authenticatedContext(ALICE_UID));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validInitialProfile()));
});

test("Client CANNOT self-grant free VIP, removeAds, admin, extra coins, or ghost fields on create", async () => {
  const aliceDb = getDb(testEnv.authenticatedContext(ALICE_UID));

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validInitialProfile(),
      isVipSubscribed: true,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validInitialProfile(),
      hasRemovedAds: true,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validInitialProfile(),
      isAdmin: true,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validInitialProfile(),
      coins: 50,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validInitialProfile(),
      diamonds: 5,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validInitialProfile(),
      coins: 99999,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validInitialProfile(),
      ghostField: "hacked",
    })
  );
});

test("Owner can update settings and monotonic level progress, but CANNOT tamper VIP/coins/diamonds/admin", async () => {
  const aliceDb = getDb(testEnv.authenticatedContext(ALICE_UID));
  const aliceDoc = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(aliceDoc.set(validInitialProfile()));

  // Allowed settings, profile name/country, monotonic level progress, and bounded gameplay coin/piggy sync
  await assertSucceeds(
    aliceDoc.update({
      username: "Alice Pro",
      countryCode: "US",
      avatarEmoji: "👑",
      soundEnabled: false,
      highestUnlockedLevel: 5,
      coins: 75,
      piggyBankCoins: 10,
      updatedAt: pastTimestamp(),
    })
  );

  // Disallowed: downgrade level
  await assertFails(
    aliceDoc.update({
      highestUnlockedLevel: 2,
      updatedAt: pastTimestamp(),
    })
  );

  // Disallowed: self-grant VIP
  await assertFails(
    aliceDoc.update({
      isVipSubscribed: true,
      updatedAt: pastTimestamp(),
    })
  );

  // Disallowed: self-grant Remove Ads
  await assertFails(
    aliceDoc.update({
      hasRemovedAds: true,
      updatedAt: pastTimestamp(),
    })
  );

  // Disallowed: inject coins
  await assertFails(
    aliceDoc.update({
      coins: 500000,
      updatedAt: pastTimestamp(),
    })
  );

  // Disallowed: self-promote admin
  await assertFails(
    aliceDoc.update({
      isAdmin: true,
      updatedAt: pastTimestamp(),
    })
  );
});

test("Cross-user isolation: Bob cannot read, update, or delete Alice profile or progress", async () => {
  const aliceDb = getDb(testEnv.authenticatedContext(ALICE_UID));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validInitialProfile()));

  const bobDb = getDb(testEnv.authenticatedContext(BOB_UID));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      username: "Hijacked",
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());
});

test("Level progress validates bounds and monotonic progression", async () => {
  const aliceDb = getDb(testEnv.authenticatedContext(ALICE_UID));
  const lvlRef = aliceDb.collection("users").doc(ALICE_UID).collection("level_progress").doc("12");

  await assertSucceeds(
    lvlRef.set({
      levelId: 12,
      stars: 2,
      highScore: 4500,
      completed: true,
      updatedAt: pastTimestamp(),
    })
  );

  // Higher score & stars succeed
  await assertSucceeds(
    lvlRef.update({
      levelId: 12,
      stars: 3,
      highScore: 8900,
      completed: true,
      updatedAt: pastTimestamp(),
    })
  );

  // Out-of-bounds stars fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("level_progress").doc("13").set({
      levelId: 13,
      stars: 5,
      highScore: 1000,
      completed: true,
      updatedAt: pastTimestamp(),
    })
  );
});

test("Purchases, ledger, and reward_requests are strictly read-only for clients (anti-free-premium)", async () => {
  const aliceDb = getDb(testEnv.authenticatedContext(ALICE_UID));
  const aliceRef = aliceDb.collection("users").doc(ALICE_UID);

  // Client attempting to forge a purchase document must fail
  await assertFails(
    aliceRef.collection("purchases").doc("fake_token_1").set({
      productId: "vip_monthly",
      purchaseToken: "fake",
      status: "VERIFIED",
    })
  );

  // Client attempting to forge a ledger entry must fail
  await assertFails(
    aliceRef.collection("ledger").doc("fake_order_1").set({
      productId: "vip_monthly",
      status: "VERIFIED_AND_CREDITED",
    })
  );

  // Client attempting to forge an SSV reward entry must fail
  await assertFails(
    aliceRef.collection("reward_requests").doc("fake_ad_1").set({
      transactionId: "fake_ad_1",
      amount: 1,
    })
  );

  // Owner CAN list/read server-written purchases and ledger records
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(ALICE_UID).collection("purchases").doc("tok_hash_1").set({
      orderId: "GPA.123",
      productId: "vip_monthly",
      status: "VERIFIED",
    });
  });

  await assertSucceeds(aliceRef.collection("purchases").get());
  await assertSucceeds(aliceRef.collection("purchases").doc("tok_hash_1").get());
});

test("Global leaderboard allows signed-in reads and owner-scoped monotonic score updates while blocking unauth, spoofing, and score lowering", async () => {
  const unauthDb = getDb(testEnv.unauthenticatedContext());
  const aliceDb = getDb(testEnv.authenticatedContext(ALICE_UID));
  const bobDb = getDb(testEnv.authenticatedContext(BOB_UID));

  const validAliceScore = {
    userId: ALICE_UID,
    displayName: "Alice",
    countryCode: "IN",
    highestScore: 14500,
    highestLevel: 12,
    updatedAt: pastTimestamp(),
  };

  // Unauthenticated caller cannot write or read leaderboard
  await assertFails(unauthDb.collection("leaderboard").doc(ALICE_UID).set(validAliceScore));
  await assertFails(unauthDb.collection("leaderboard").get());

  // Signed-in owner can create own entry (with countryCode)
  await assertSucceeds(aliceDb.collection("leaderboard").doc(ALICE_UID).set(validAliceScore));

  // Signed-in Bob can also create own entry (with countryCode) and query Top Players
  await assertSucceeds(
    bobDb.collection("leaderboard").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      countryCode: "US",
      highestScore: 25000,
      highestLevel: 18,
      updatedAt: pastTimestamp(),
    })
  );

  // Authenticated player can list ranked Top Players
  await assertSucceeds(
    aliceDb.collection("leaderboard").orderBy("highestScore", "desc").limit(50).get()
  );

  // Owner can update score monotonically upward and change displayName/countryCode
  await assertSucceeds(
    aliceDb.collection("leaderboard").doc(ALICE_UID).update({
      displayName: "Alice Star",
      countryCode: "GB",
      highestScore: 31000,
      highestLevel: 21,
      updatedAt: pastTimestamp(),
    })
  );

  // Owner CANNOT lower highestScore or highestLevel
  await assertFails(
    aliceDb.collection("leaderboard").doc(ALICE_UID).update({
      highestScore: 5000,
      highestLevel: 21,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    aliceDb.collection("leaderboard").doc(ALICE_UID).update({
      highestScore: 32000,
      highestLevel: 5,
      updatedAt: pastTimestamp(),
    })
  );

  // Bob CANNOT overwrite or delete Alice's leaderboard entry or spoof userId
  await assertFails(
    bobDb.collection("leaderboard").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Hacked",
      highestScore: 99999,
      highestLevel: 99,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(bobDb.collection("leaderboard").doc(ALICE_UID).delete());

  // Out-of-bounds score or PII/extra field rejected
  await assertFails(
    aliceDb.collection("leaderboard").doc(ALICE_UID).update({
      highestScore: 999999999,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    aliceDb.collection("leaderboard").doc(ALICE_UID).set({
      ...validAliceScore,
      highestScore: 40000,
      email: "alice@example.com",
    })
  );
});

test("Lives timer fields (maxLives, lastLifeUpdate) and legacy createdAt backfill enforce strict validation", async () => {
  const aliceDb = getDb(testEnv.authenticatedContext(ALICE_UID));
  const aliceDoc = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(aliceDoc.set(validInitialProfile()));

  // Owner can sync lives + 30-min lastLifeUpdate
  await assertSucceeds(
    aliceDoc.update({
      lives: 4,
      maxLives: 5,
      lastLifeUpdate: Date.now(),
      updatedAt: pastTimestamp(),
    })
  );

  // Out-of-bounds maxLives rejected
  await assertFails(
    aliceDoc.update({
      maxLives: 99,
      updatedAt: pastTimestamp(),
    })
  );

  // Negative lastLifeUpdate rejected
  await assertFails(
    aliceDoc.update({
      lastLifeUpdate: -10,
      updatedAt: pastTimestamp(),
    })
  );

  // Once createdAt exists, mutating it is rejected
  await assertFails(
    aliceDoc.update({
      createdAt: new Date(Date.now() - 86400000),
      updatedAt: pastTimestamp(),
    })
  );

  // Legacy doc missing createdAt can backfill it once
  const legacyUid = "legacy_user_789";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const legacyData = validInitialProfile();
    delete legacyData.createdAt;
    await ctx.firestore().collection("users").doc(legacyUid).set(legacyData);
  });
  const legacyDb = getDb(testEnv.authenticatedContext(legacyUid));
  await assertSucceeds(
    legacyDb.collection("users").doc(legacyUid).update({
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
});

test("Login history subcollection allows owner create/read/list/delete while blocking update, tampering, unauth, and cross-user access", async () => {
  const unauthDb = getDb(testEnv.unauthenticatedContext());
  const aliceDb = getDb(testEnv.authenticatedContext(ALICE_UID));
  const bobDb = getDb(testEnv.authenticatedContext(BOB_UID));

  const sessionId = "login_1700000000_1";
  const validRecord = {
    sessionId,
    eventType: "LOGIN",
    provider: "GOOGLE",
    displayName: "Alice",
    restoredLevel: 12,
    restoredCoins: 240,
    restoredLevelsCount: 11,
    syncStatus: "CLOUD_SYNCED",
    clientTimestamp: Date.now(),
    createdAt: pastTimestamp(),
  };

  const aliceEntryRef = aliceDb.collection("users").doc(ALICE_UID).collection("login_history").doc(sessionId);

  // Unauthenticated caller fails
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("login_history").doc(sessionId).set(validRecord)
  );

  // Owner create, get, and list succeed
  await assertSucceeds(aliceEntryRef.set(validRecord));
  await assertSucceeds(aliceEntryRef.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("login_history").orderBy("createdAt", "desc").limit(20).get()
  );

  // Immutable: update fails even for owner
  await assertFails(
    aliceEntryRef.update({
      restoredLevel: 99,
    })
  );

  // Invalid eventType, ghost field, or future timestamp fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("login_history").doc("bad_1").set({
      ...validRecord,
      sessionId: "bad_1",
      eventType: "HACKED",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("login_history").doc("bad_2").set({
      ...validRecord,
      sessionId: "bad_2",
      ghostField: true,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("login_history").doc("bad_3").set({
      ...validRecord,
      sessionId: "bad_3",
      createdAt: new Date(Date.now() + 600000),
    })
  );

  // Cross-user read/write/delete fails
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("login_history").doc(sessionId).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("login_history").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("login_history").doc(sessionId).delete());

  // Owner can delete on account deletion
  await assertSucceeds(aliceEntryRef.delete());
});

