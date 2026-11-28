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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated user: cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("platforms").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("platforms").doc("p1").set({
      userId: ALICE_UID,
      platformName: "Test",
      officialWebsite: "https://example.com",
      category: "AI_EVALUATION",
      freeStatus: "FREE",
      riskScore: 10,
      opportunityScore: 80,
      approvalStatus: "APPROVED",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner: valid Kotlin payloads succeed across platforms, youtubeFindings, workTasks, and researchRuns", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      targetRegion: "Pakistan",
      autoScheduleEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("platforms").doc("outlier_ai").set({
      userId: ALICE_UID,
      platformName: "Outlier AI",
      officialWebsite: "https://outlier.ai",
      category: "AI_EVALUATION",
      availableInPakistan: true,
      freeStatus: "FREE",
      zeroJoiningFee: true,
      noDepositRequired: true,
      riskScore: 15,
      opportunityScore: 82,
      approvalStatus: "APPROVED",
      urduSummary: "مفت AI ٹریننگ پلیٹ فارم",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("platforms").doc("outlier_ai").update({
      approvalStatus: "NEEDS_USER_ACTION",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // YouTube finding
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("youtubeFindings").doc("vid_1").set({
      userId: ALICE_UID,
      videoTitle: "Remote AI Evaluation Guide",
      videoUrl: "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
      platformName: "Outlier AI",
      verificationStatus: "UNVERIFIED_CLAIM",
      urduExplanation: "ویڈیو میں بتائے گئے دعووں کی تصدیق ضروری ہے۔",
      transcriptAnalyzed: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Work task + background queue lifecycle + terminal lock check
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("workTasks").doc("task_1").set({
      userId: ALICE_UID,
      platformId: "outlier_ai",
      platformName: "Outlier AI",
      taskTitle: "Verify eligibility & draft profile bio",
      taskType: "TASK_QUEUE_PREP",
      priority: "HIGH",
      executionMode: "AI_AUTOMATED_PREP",
      status: "READY",
      verifiedRewardUsd: 0.0,
      startTimeMs: 1732780000000,
      completionTimeMs: 0,
      retryCount: 0,
      errorDetails: "",
      verificationResult: "Pending verification",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("workTasks").doc("task_1").update({
      status: "RUNNING",
      retryCount: 1,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("workTasks").doc("task_1").update({
      status: "COMPLETED",
      completionTimeMs: 1732780060000,
      verificationResult: "Verified by user payout receipt",
      verifiedRewardUsd: 12.5,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal state lock: once COMPLETED, subsequent updates fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("workTasks").doc("task_1").update({
      verifiedRewardUsd: 999.0,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Research run log
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("researchRuns").doc("run_1").set({
      userId: ALICE_UID,
      cyclePhase: "MANUAL_RUN_NOW",
      newPlatformsCount: 3,
      freePlatformsCount: 2,
      rejectedScamsCount: 1,
      availableTasksCount: 2,
      completedTasksCount: 1,
      verifiedEarningsUsd: 12.5,
      pendingApprovalsCount: 1,
      urduDailySummary: "آج 2 مفت پلیٹ فارم ملے۔",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Gaming V5.0 collections: games, gameMemories, gameSessions
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("games").doc("chess_sandbox").set({
      userId: ALICE_UID,
      gameName: "NOVA Chess Engine",
      packageOrUrl: "nova://sandbox/chess",
      sourceType: "LOCAL_SANDBOX",
      category: "CHESS",
      compatibilityScore: 95,
      qaStatus: "FULLY_SUPPORTED",
      qaPassedChecks: 9,
      qaTotalChecks: 9,
      marketplaceInstalled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("gameMemories").doc("chess_sandbox").set({
      userId: ALICE_UID,
      gameId: "chess_sandbox",
      gameName: "NOVA Chess Engine",
      gamesPlayed: 1,
      gamesCompleted: 1,
      bestScore: 100.0,
      averageScore: 100.0,
      modelVersion: "v5.0-alphabeta-d3",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("gameSessions").doc("sess_1").set({
      userId: ALICE_UID,
      gameId: "chess_sandbox",
      gameName: "NOVA Chess Engine",
      category: "CHESS",
      mode: "AUTONOMOUS",
      strategyUsed: "AlphaBeta Depth-3",
      outcome: "WIN",
      score: 100.0,
      actionsTaken: 24,
      mistakesCount: 0,
      durationMs: 1450,
      verificationNote: "Verified checkmate/material advantage in controlled sandbox.",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Security invariants: cross-user isolation, shadow fields, @DocumentId id field, and future timestamps fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("platforms").doc("p_alice").set({
      userId: ALICE_UID,
      platformName: "Scale AI",
      officialWebsite: "https://scale.com",
      category: "DATA_LABELING",
      freeStatus: "FREE",
      riskScore: 12,
      opportunityScore: 84,
      approvalStatus: "APPROVED",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("platforms").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("platforms").doc("p_alice").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("platforms").doc("p_alice").update({
      approvalStatus: "REJECTED_SCAM",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject unexpected @DocumentId `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("platforms").doc("p_bad_id").set({
      id: "p_bad_id",
      userId: ALICE_UID,
      platformName: "Bad",
      officialWebsite: "https://example.com",
      category: "MICROTASK",
      freeStatus: "FREE",
      riskScore: 20,
      opportunityScore: 50,
      approvalStatus: "PENDING_REVIEW",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("platforms").doc("p_future").set({
      userId: ALICE_UID,
      platformName: "Future",
      officialWebsite: "https://example.com",
      category: "MICROTASK",
      freeStatus: "FREE",
      riskScore: 20,
      opportunityScore: 50,
      approvalStatus: "PENDING_REVIEW",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
