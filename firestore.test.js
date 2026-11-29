const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_1";
const BOB_UID = "bob_student_2";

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

function validNewProfile(uid) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    name: "Arjun Aspirant",
    email: "arjun@example.com",
    preferredLanguage: "ENGLISH",
    targetExamId: "tnpsc",
    dailyQuestionGoal: 30,
    dailyMinutesGoal: 90,
    studyBio: "",
    questionsPracticed: 0,
    testsCompleted: 0,
    xpPoints: 0,
    streakDays: 0,
    readinessScore: 0,
    studyTimeSeconds: 0,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users cannot read or write any user profile or subcollection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validNewProfile(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("test_sessions").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("mistakes").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("ai_messages").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("imported_pyqs").get());
});

test("New student profile starts at zero metrics and blocks fabricated initial XP/questions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validNewProfile(ALICE_UID)));

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validNewProfile(ALICE_UID),
      xpPoints: 5000,
      questionsPracticed: 120,
    })
  );
});

test("Cross-user isolation: Bob cannot read, update, or list Alice's profile, tests, mistakes, AI chat, or imported PYQs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validNewProfile(ALICE_UID)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("test_sessions").doc("sess_1").set({
      userId: ALICE_UID,
      examId: "tnpsc",
      testType: "DAILY_TRAINING",
      title: "Daily Training · 10 Questions",
      status: "IN_PROGRESS",
      totalQuestions: 10,
      correctCount: 0,
      score: 0,
      netScoreX100: 0,
      penaltyDeductedX100: 0,
      patternVerified: true,
      accuracy: 0,
      durationSeconds: 600,
      remainingSeconds: 600,
      questionIds: ["q1", "q2"],
      selectedAnswers: {},
      markedForReview: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ name: "Hijacked" }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("test_sessions").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("mistakes").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("revisions").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("ai_messages").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("imported_pyqs").get());
});

test("Completed test sessions are locked against tampering and immutable createdAt is enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validNewProfile(ALICE_UID)));
  const sessRef = aliceDb.collection("users").doc(ALICE_UID).collection("test_sessions").doc("sess_lock");
  await assertSucceeds(
    sessRef.set({
      userId: ALICE_UID,
      examId: "upsc",
      testType: "WEEKLY_TEST",
      title: "Week 14 Sprint",
      status: "IN_PROGRESS",
      totalQuestions: 10,
      correctCount: 0,
      score: 0,
      netScoreX100: 0,
      penaltyDeductedX100: 0,
      patternVerified: true,
      accuracy: 0,
      durationSeconds: 900,
      remainingSeconds: 900,
      questionIds: ["q1"],
      selectedAnswers: {},
      markedForReview: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    sessRef.update({
      status: "COMPLETED",
      correctCount: 8,
      score: 15,
      netScoreX100: 1466,
      penaltyDeductedX100: 134,
      patternVerified: true,
      accuracy: 80,
      remainingSeconds: 120,
      selectedAnswers: { q1: 2 },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    sessRef.update({
      score: 100,
      accuracy: 100,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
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

test("Authenticated owner can create and manage mistakes, revisions, AI messages, and imported PYQs with bounds enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("mistakes").doc("m_q1").set({
      userId: ALICE_UID,
      questionId: "q1",
      subject: "Indian Polity",
      topic: "Constitutional Amendments",
      lastWrongIndex: 1,
      mistakeCount: 1,
      mistakeReason: "Confused 44th and 61st amendment",
      masteryStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("mistakes").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("revisions").doc("rev_1").set({
      userId: ALICE_UID,
      subject: "Indian Polity",
      topic: "Article 326",
      examTag: "TNPSC",
      prompt: "Which amendment lowered voting age?",
      answer: "61st Amendment Act, 1988",
      memoryTip: "61 -> 18",
      bucket: "DUE_TODAY",
      reviewIntervalDays: 1,
      confidenceScore: 50,
      createdAt: now,
      updatedAt: now,
    })
  );

  // AI Teacher chat messages (including Google Search grounding metadata)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_messages").doc("msg_1").set({
      userId: ALICE_UID,
      role: "ASSISTANT",
      text: "Here is the step-by-step breakdown of Article 326.",
      tag: "Google Search + Gemini AI",
      language: "ENGLISH",
      examId: "tnpsc",
      isError: false,
      citations: [
        { title: "Election Commission of India", url: "https://eci.gov.in", domain: "eci.gov.in", tier: "OFFICIAL_GOV" },
      ],
      searchQueries: ["Article 326 61st amendment eci.gov.in"],
      webSearchUsed: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  // Invalid role must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_messages").doc("msg_bad").set({
      userId: ALICE_UID,
      role: "SYSTEM",
      text: "Hack",
      language: "ENGLISH",
      examId: "tnpsc",
      isError: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  // Oversized searchQueries / non-boolean webSearchUsed must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_messages").doc("msg_bad_ground").set({
      userId: ALICE_UID,
      role: "ASSISTANT",
      text: "Grounded reply",
      language: "ENGLISH",
      examId: "tnpsc",
      isError: false,
      searchQueries: ["q1", "q2", "q3", "q4", "q5", "q6", "q7"],
      webSearchUsed: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Imported PYQ
  const pyqRef = aliceDb.collection("users").doc(ALICE_UID).collection("imported_pyqs").doc("imp_1");
  await assertSucceeds(
    pyqRef.set({
      userId: ALICE_UID,
      examId: "tnpsc",
      year: 2024,
      subject: "Indian Polity",
      topic: "Fundamental Duties",
      difficulty: "Medium",
      badge: "UNVERIFIED",
      questionEn: "Which Part deals with Fundamental Duties?",
      questionTa: "Which Part deals with Fundamental Duties?",
      options: ["Part III", "Part IV", "Part IV-A", "Part V"],
      correctIndex: 2,
      explanation: "42nd Amendment 1976",
      frequencyCount: 1,
      sourcePaper: "sample_paper.txt",
      contentHash: "0123456789abcdef0123456789abcdef",
      createdAt: now,
      updatedAt: now,
    })
  );
  // Out-of-bounds correctIndex must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("imported_pyqs").doc("imp_bad").set({
      userId: ALICE_UID,
      examId: "tnpsc",
      year: 2024,
      subject: "Indian Polity",
      topic: "Fundamental Duties",
      difficulty: "Medium",
      badge: "UNVERIFIED",
      questionEn: "Bad index question?",
      questionTa: "Bad index question?",
      options: ["A", "B"],
      correctIndex: 4,
      explanation: "",
      frequencyCount: 1,
      sourcePaper: "bad.txt",
      contentHash: "0123456789abcdef0123456789abcdef",
      createdAt: now,
      updatedAt: now,
    })
  );
  // Short contentHash (<16 chars) or oversized difficulty (>24 chars) must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("imported_pyqs").doc("imp_bad_hash").set({
      userId: ALICE_UID,
      examId: "tnpsc",
      year: 2024,
      subject: "Indian Polity",
      topic: "Fundamental Duties",
      difficulty: "Medium",
      badge: "UNVERIFIED",
      questionEn: "Short hash question?",
      questionTa: "Short hash question?",
      options: ["A", "B"],
      correctIndex: 0,
      explanation: "",
      frequencyCount: 1,
      sourcePaper: "bad.txt",
      contentHash: "short",
      createdAt: now,
      updatedAt: now,
    })
  );
});
