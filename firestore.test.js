const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const ADMIN_UID = "admin_uid_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function aliceCtx() {
  return testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  });
}

function bobCtx() {
  return testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  });
}

function adminCtx() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: "diptok647@gmail.com",
    email_verified: true,
  });
}

function spoofedAdminCtx() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: "diptok647@gmail.com",
    email_verified: false,
  });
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

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("tasks").where("active", "==", true).get());
  await assertFails(unauthDb.collection("withdrawals").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("revenue_events").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("platform_config").doc("monetization").get());
});

test("User profile: valid create, bounded reward update, cross-user & inflation rejection", async () => {
  const aliceDb = aliceCtx().firestore();
  const bobDb = bobCtx().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Rahman",
      email: "alice@example.com",
      pointsBalance: 0,
      totalPointsEarned: 0,
      totalWithdrawnBdt: 0,
      tasksCompletedCount: 0,
      adsWatchedCount: 0,
      dailyStreak: 0,
      referralCode: "KPALICE1",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bounded reward earn succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      pointsBalance: 50,
      totalPointsEarned: 50,
      adsWatchedCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Arbitrarily inflating points > 5000 fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      pointsBalance: 50000,
      totalPointsEarned: 50000,
      adsWatchedCount: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Mismatched totalPointsEarned fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      pointsBalance: 100,
      totalPointsEarned: 50,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read & write fails
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Completions subcollection: owner create & list succeed, cross-user & update fail", async () => {
  const aliceDb = aliceCtx().firestore();
  const bobDb = bobCtx().firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("completions")
      .doc("comp_1")
      .set({
        userId: ALICE_UID,
        taskId: "admob_rewarded",
        taskTitle: "Watch Rewarded Video",
        taskType: "REWARDED_AD",
        pointsEarned: 50,
        estimatedRevenueBdt: 0.35,
        createdAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("completions").get()
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("completions").get()
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("completions")
      .doc("comp_1")
      .update({ pointsEarned: 999 })
  );
});

test("Tasks: admin create, user active-filtered query vs unfiltered denial, spoofed admin denial", async () => {
  const adminDb = adminCtx().firestore();
  const aliceDb = aliceCtx().firestore();
  const spoofDb = spoofedAdminCtx().firestore();
  const now = new Date(Date.now() - 2000);

  // Spoofed unverified admin cannot create tasks
  await assertFails(
    spoofDb.collection("tasks").doc("task_1").set({
      title: "Fake Task",
      description: "Spoofed",
      taskType: "SURVEY",
      rewardPoints: 100,
      estimatedPlatformRevenueBdt: 1.5,
      waitSeconds: 0,
      active: true,
      completionCount: 0,
      createdBy: "spoof_uid",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Real verified admin creates task
  await assertSucceeds(
    adminDb.collection("tasks").doc("task_1").set({
      title: "Shopping Habits Survey",
      description: "Answer 1 quick question to earn points.",
      taskType: "SURVEY",
      rewardPoints: 120,
      estimatedPlatformRevenueBdt: 1.5,
      surveyQuestion: "How often do you shop online?",
      surveyOptions: ["Daily", "Weekly", "Monthly"],
      waitSeconds: 0,
      active: true,
      completionCount: 0,
      createdBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered query succeeds for user; unfiltered fails
  await assertSucceeds(aliceDb.collection("tasks").where("active", "==", true).get());
  await assertFails(aliceDb.collection("tasks").get());

  // User can increment completionCount by +1 only
  await assertSucceeds(
    aliceDb.collection("tasks").doc("task_1").update({
      completionCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // User cannot alter rewardPoints
  await assertFails(
    aliceDb.collection("tasks").doc("task_1").update({
      rewardPoints: 5000,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Withdrawals: valid bKash create, BD phone guard, admin payout & terminal locking", async () => {
  const aliceDb = aliceCtx().firestore();
  const bobDb = bobCtx().firestore();
  const adminDb = adminCtx().firestore();
  const now = new Date(Date.now() - 2000);

  // Invalid phone number rejected
  await assertFails(
    aliceDb.collection("withdrawals").doc("wd_bad").set({
      userId: ALICE_UID,
      userName: "Alice",
      method: "BKASH",
      accountNumber: "12345",
      pointsDeducted: 5000,
      amountBdt: 50,
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Self-approved PAID rejected
  await assertFails(
    aliceDb.collection("withdrawals").doc("wd_selfpaid").set({
      userId: ALICE_UID,
      userName: "Alice",
      method: "BKASH",
      accountNumber: "01712345678",
      pointsDeducted: 5000,
      amountBdt: 50,
      status: "PAID",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid PENDING bKash request succeeds
  await assertSucceeds(
    aliceDb.collection("withdrawals").doc("wd_1").set({
      userId: ALICE_UID,
      userName: "Alice",
      userEmail: "alice@example.com",
      method: "BKASH",
      accountNumber: "01712345678",
      pointsDeducted: 5000,
      amountBdt: 50,
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Scoped user query succeeds; unfiltered query fails for regular user
  await assertSucceeds(
    aliceDb.collection("withdrawals").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("withdrawals").get());
  await assertFails(bobDb.collection("withdrawals").doc("wd_1").get());

  // User cannot approve own withdrawal
  await assertFails(
    aliceDb.collection("withdrawals").doc("wd_1").update({
      status: "PAID",
      transactionId: "FAKE123",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin can list all and mark PAID with transactionId
  await assertSucceeds(adminDb.collection("withdrawals").get());
  await assertSucceeds(
    adminDb.collection("withdrawals").doc("wd_1").update({
      status: "PAID",
      transactionId: "BKX9028192A",
      adminNote: "Sent via bKash",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state locking: once PAID, even admin cannot flip to REJECTED
  await assertFails(
    adminDb.collection("withdrawals").doc("wd_1").update({
      status: "REJECTED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Revenue events & Platform config access rules", async () => {
  const aliceDb = aliceCtx().firestore();
  const adminDb = adminCtx().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("revenue_events").doc("rev_1").set({
      userId: ALICE_UID,
      sourceType: "REWARDED_AD",
      taskId: "admob_rewarded",
      userPointsAwarded: 50,
      userRewardBdt: 0.5,
      platformGrossRevenueBdt: 0.85,
      createdAt: now,
    })
  );

  await assertFails(aliceDb.collection("revenue_events").get());
  await assertSucceeds(
    aliceDb.collection("revenue_events").where("userId", "==", ALICE_UID).get()
  );
  await assertSucceeds(adminDb.collection("revenue_events").get());

  // Platform config: admin writes, signed-in user reads single doc
  await assertFails(
    aliceDb.collection("platform_config").doc("monetization").set({
      pointsPerBdt: 100,
      minWithdrawBdt: 50,
      rewardedAdUnitId: "ca-app-pub-3940256099942544/5224354917",
      bannerAdUnitId: "ca-app-pub-3940256099942544/6300978111",
      rewardedAdPoints: 50,
      rewardedAdRevenueBdt: 0.35,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("platform_config").doc("monetization").set({
      pointsPerBdt: 100,
      minWithdrawBdt: 50,
      rewardedAdUnitId: "ca-app-pub-3940256099942544/5224354917",
      bannerAdUnitId: "ca-app-pub-3940256099942544/6300978111",
      rewardedAdPoints: 50,
      rewardedAdRevenueBdt: 0.35,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("platform_config").doc("monetization").get());
});
