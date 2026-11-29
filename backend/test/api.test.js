import { test, before, after } from "node:test";
import assert from "node:assert/strict";
import { ExamnexDatabase } from "../src/db.js";
import {
  classifyBackendCitationTier,
  createExamnexServer,
  extractAndRankGroundingCitations,
} from "../src/server.js";

let server;
let baseUrl;
let db;

before(async () => {
  process.env.NODE_ENV = "test";
  process.env.ALLOWED_ORIGINS = "https://examnex.example";
  delete process.env.GEMINI_API_KEY;
  db = new ExamnexDatabase(null);
  server = createExamnexServer({
    db,
    authLimitPerMin: 100,
    aiLimitPerMin: 50,
    verifyGoogleToken: async (idToken) => {
      if (idToken === "valid_google_token_alice") {
        return {
          googleSub: "google_sub_alice_1",
          email: "alice@example.com",
          name: "Alice Google",
          photoUrl: "https://example.com/alice.png",
        };
      }
      throw new Error("Invalid Google token");
    },
    generateAiTeacherReply: async ({ prompt, examName, language }) => {
      if (prompt === "__TRIGGER_UNCONFIGURED__") {
        const err = new Error("Server GEMINI_API_KEY is not configured.");
        err.code = "AI_NOT_CONFIGURED";
        throw err;
      }
      if (prompt === "__TRIGGER_429__") {
        const err = new Error("Gemini quota rate limit exceeded. Please retry shortly.");
        err.code = "AI_RATE_LIMITED";
        err.retryAfterSeconds = 12;
        throw err;
      }
      if (prompt.includes("2026") || prompt.includes("latest")) {
        return {
          text: `Grounded Step 1 (${examName} · ${language}): Verified update for ${prompt.slice(0, 40)}.`,
          tag: `Google Search · ${examName}`,
          citations: [
            {
              title: "PIB Official Release",
              url: "https://pib.gov.in/PressReleasePage.aspx?PRID=12345",
              domain: "pib.gov.in",
              tier: "OFFICIAL_GOV",
            },
            {
              title: "NCERT Reference",
              url: "https://ncert.nic.in/textbook.php",
              domain: "ncert.nic.in",
              tier: "OFFICIAL_GOV",
            },
          ],
          searchQueries: ["latest RBI policy 2026 pib.gov.in"],
          webSearchUsed: true,
          searchEntryPointHtml: null,
        };
      }
      return {
        text: `Step 1 (${examName} · ${language}): Understanding ${prompt.slice(0, 40)}.`,
        tag: `Gemini · ${examName}`,
        citations: [],
        searchQueries: [],
        webSearchUsed: false,
        searchEntryPointHtml: null,
      };
    },
  });
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const addr = server.address();
  baseUrl = `http://127.0.0.1:${addr.port}`;
});

after(async () => {
  await new Promise((resolve) => server.close(resolve));
});

async function api(path, { method = "GET", token = null, body = null, headers = {} } = {}) {
  const reqHeaders = { ...headers };
  if (token) reqHeaders.Authorization = `Bearer ${token}`;
  if (body !== null) reqHeaders["Content-Type"] = "application/json";
  const res = await fetch(`${baseUrl}${path}`, {
    method,
    headers: reqHeaders,
    body: body !== null ? JSON.stringify(body) : undefined,
  });
  const json = await res.json().catch(() => ({}));
  return { status: res.status, headers: res.headers, json };
}

test("Registration persists, issues verification token, prevents duplicates, and initializes new users at 0 metrics", async () => {
  const reg = await api("/api/auth/register", {
    method: "POST",
    body: { name: "Alice Student", email: "alice@example.com", password: "StrongPassword123!" },
  });
  assert.equal(reg.status, 201);
  assert.ok(reg.json.token);
  assert.equal(reg.json.user.emailVerified, false);
  assert.ok(reg.json.testVerificationToken);
  assert.equal(reg.json.user.xpPoints, 0);
  assert.equal(reg.json.user.streakDays, 0);
  assert.equal(reg.headers.get("cache-control"), "no-store");
  assert.equal(reg.headers.get("x-frame-options"), "DENY");

  const verify = await api("/api/auth/verify-email", {
    method: "POST",
    body: { token: reg.json.testVerificationToken },
  });
  assert.equal(verify.status, 200);
  assert.equal(verify.json.user.emailVerified, true);

  // Token cannot be reused
  const reuse = await api("/api/auth/verify-email", {
    method: "POST",
    body: { token: reg.json.testVerificationToken },
  });
  assert.equal(reuse.status, 400);

  // Duplicate email must be rejected
  const dup = await api("/api/auth/register", {
    method: "POST",
    body: { name: "Alice Clone", email: "alice@example.com", password: "StrongPassword123!" },
  });
  assert.equal(dup.status, 409);

  // Dashboard starts at strict 0 values
  const dash = await api("/api/dashboard", { token: reg.json.token });
  assert.equal(dash.status, 200);
  assert.equal(dash.json.metrics.questionsPracticed, 0);
  assert.equal(dash.json.metrics.testsCompleted, 0);
  assert.equal(dash.json.metrics.xpPoints, 0);
  assert.equal(dash.json.metrics.streakDays, 0);
  assert.equal(dash.json.metrics.readinessScore, 0);
  assert.equal(dash.json.metrics.unlockedAchievementsCount, 0);
});

test("Google login links existing email without creating duplicate account and rejects bad tokens", async () => {
  const bad = await api("/api/auth/google", {
    method: "POST",
    body: { idToken: "tampered_google_token_1234567890" },
  });
  assert.equal(bad.status, 401);

  const gLogin = await api("/api/auth/google", {
    method: "POST",
    body: { idToken: "valid_google_token_alice" },
  });
  assert.equal(gLogin.status, 200);
  assert.equal(gLogin.json.user.email, "alice@example.com");
  assert.equal(db.users.size, 1);
});

test("Email login, password reset, profile update, and logout token revocation work", async () => {
  const login = await api("/api/auth/login", {
    method: "POST",
    body: { email: "alice@example.com", password: "StrongPassword123!" },
  });
  assert.equal(login.status, 200);
  const token = login.json.token;

  const prof = await api("/api/auth/profile", {
    method: "PATCH",
    token,
    body: { targetExamId: "upsc", dailyQuestionGoal: 45, preferredLanguage: "TAMIL" },
  });
  assert.equal(prof.status, 200);
  assert.equal(prof.json.user.targetExamId, "upsc");
  assert.equal(prof.json.user.dailyQuestionGoal, 45);
  assert.equal(prof.json.user.preferredLanguage, "TAMIL");

  // Logout revokes token
  const out = await api("/api/auth/logout", { method: "POST", token });
  assert.equal(out.status, 200);

  const afterLogout = await api("/api/auth/me", { token });
  assert.equal(afterLogout.status, 401);

  // Forgot & Reset password flow
  const forgot = await api("/api/auth/forgot-password", {
    method: "POST",
    body: { email: "alice@example.com" },
  });
  assert.equal(forgot.status, 200);
  assert.ok(forgot.json.testResetToken);

  const reset = await api("/api/auth/reset-password", {
    method: "POST",
    body: { token: forgot.json.testResetToken, newPassword: "NewStrongPassword456!" },
  });
  assert.equal(reset.status, 200);

  const loginNew = await api("/api/auth/login", {
    method: "POST",
    body: { email: "alice@example.com", password: "NewStrongPassword456!" },
  });
  assert.equal(loginNew.status, 200);
});

test("Student data isolation, negative marking, and double-submit 409 lock work accurately", async () => {
  const aliceLogin = await api("/api/auth/login", {
    method: "POST",
    body: { email: "alice@example.com", password: "NewStrongPassword456!" },
  });
  const aliceToken = aliceLogin.json.token;

  const bobReg = await api("/api/auth/register", {
    method: "POST",
    body: { name: "Bob Student", email: "bob@example.com", password: "BobPassword123!" },
  });
  const bobToken = bobReg.json.token;

  // Alice creates a UPSC test (verified +2.00 correct, -0.67 wrong)
  const createdTest = await api("/api/tests", {
    method: "POST",
    token: aliceToken,
    body: { examId: "upsc", testType: "DAILY_TRAINING", questionCount: 2 },
  });
  assert.equal(createdTest.status, 201);
  const sessionId = createdTest.json.session.id;
  assert.equal(createdTest.json.session.questionIds.length, 2);

  // Bob attempts to read, answer, or submit Alice's session
  const bobGet = await api(`/api/tests/${sessionId}`, { token: bobToken });
  assert.equal(bobGet.status, 403);
  const bobAns = await api(`/api/tests/${sessionId}/answer`, {
    method: "POST",
    token: bobToken,
    body: { questionId: createdTest.json.session.questionIds[0], selectedAnswer: 1 },
  });
  assert.equal(bobAns.status, 403);
  const bobSub = await api(`/api/tests/${sessionId}/submit`, { method: "POST", token: bobToken, body: {} });
  assert.equal(bobSub.status, 403);

  // Alice answers q3 correctly (index 1) and q4 wrongly (index 2 instead of 0)
  await api(`/api/tests/${sessionId}/answer`, {
    method: "POST",
    token: aliceToken,
    body: { questionId: createdTest.json.session.questionIds[0], selectedAnswer: 1 },
  });
  await api(`/api/tests/${sessionId}/answer`, {
    method: "POST",
    token: aliceToken,
    body: { questionId: createdTest.json.session.questionIds[1], selectedAnswer: 2 },
  });
  const submitted = await api(`/api/tests/${sessionId}/submit`, {
    method: "POST",
    token: aliceToken,
    body: { remainingSeconds: 45 },
  });
  assert.equal(submitted.status, 200);
  assert.equal(submitted.json.session.status, "COMPLETED");
  assert.equal(submitted.json.session.patternVerified, true);
  assert.equal(submitted.json.session.penaltyDeductedX100, 67);
  assert.equal(submitted.json.session.netScoreX100, 133);

  // Second submit returns 409 Conflict
  const doubleSubmit = await api(`/api/tests/${sessionId}/submit`, {
    method: "POST",
    token: aliceToken,
    body: { remainingSeconds: 40 },
  });
  assert.equal(doubleSubmit.status, 409);

  // Mistake saved for Alice, isolated from Bob
  const aliceMistakes = await api("/api/mistakes", { token: aliceToken });
  assert.ok(aliceMistakes.json.mistakes.length >= 1);
  const mistakeId = aliceMistakes.json.mistakes[0].id;

  const bobRetry = await api(`/api/mistakes/${mistakeId}/retry`, {
    method: "POST",
    token: bobToken,
    body: { selectedAnswer: 0 },
  });
  assert.equal(bobRetry.status, 403);
});

test("AI Teacher proxy persists history per user and reports 503 when unconfigured", async () => {
  const aliceLogin = await api("/api/auth/login", {
    method: "POST",
    body: { email: "alice@example.com", password: "NewStrongPassword456!" },
  });
  const aliceToken = aliceLogin.json.token;

  const bobLogin = await api("/api/auth/login", {
    method: "POST",
    body: { email: "bob@example.com", password: "BobPassword123!" },
  });
  const bobToken = bobLogin.json.token;

  const unconf = await api("/api/ai/teacher", {
    method: "POST",
    token: aliceToken,
    body: { prompt: "__TRIGGER_UNCONFIGURED__", examId: "tnpsc", language: "ENGLISH" },
  });
  assert.equal(unconf.status, 503);
  assert.equal(unconf.json.code, "AI_NOT_CONFIGURED");

  const limited = await api("/api/ai/teacher", {
    method: "POST",
    token: aliceToken,
    body: { prompt: "__TRIGGER_429__", examId: "tnpsc", language: "ENGLISH" },
  });
  assert.equal(limited.status, 429);
  assert.equal(limited.json.code, "AI_RATE_LIMITED");
  assert.equal(limited.headers.get("retry-after"), "12");

  const ask = await api("/api/ai/teacher", {
    method: "POST",
    token: aliceToken,
    body: { prompt: "Explain Article 326 step by step", examId: "tnpsc", language: "TAMIL" },
  });
  assert.equal(ask.status, 200);
  assert.ok(ask.json.assistantMessage.content.includes("TNPSC"));

  const aliceHistory = await api("/api/ai/messages", { token: aliceToken });
  assert.equal(aliceHistory.json.messages.length, 2);

  // Bob's AI history remains completely isolated
  const bobHistory = await api("/api/ai/messages", { token: bobToken });
  assert.equal(bobHistory.json.messages.length, 0);

  const cleared = await api("/api/ai/messages", { method: "DELETE", token: aliceToken });
  assert.equal(cleared.status, 200);
  const afterClear = await api("/api/ai/messages", { token: aliceToken });
  assert.equal(afterClear.json.messages.length, 0);
});

test("PYQ Import parses TXT papers, deduplicates via SHA-256, verifies badges, and updates dynamic trends", async () => {
  const aliceLogin = await api("/api/auth/login", {
    method: "POST",
    body: { email: "alice@example.com", password: "NewStrongPassword456!" },
  });
  const aliceToken = aliceLogin.json.token;

  const rawText = [
    "1. Which Part of the Indian Constitution deals with Fundamental Duties?",
    "A) Part III",
    "B) Part IV",
    "C) Part IV-A",
    "D) Part V",
    "Answer: C",
    "Explanation: Added by the 42nd Constitutional Amendment Act, 1976.",
  ].join("\n");

  const imp1 = await api("/api/pyq/import", {
    method: "POST",
    token: aliceToken,
    body: { examId: "tnpsc", fileName: "tnpsc_polity_draft.txt", rawText },
  });
  assert.equal(imp1.status, 201);
  assert.equal(imp1.json.importedCount, 1);
  assert.equal(imp1.json.duplicateCount, 0);
  const newId = imp1.json.importedQuestions[0].id;
  assert.equal(imp1.json.importedQuestions[0].badge, "UNVERIFIED");

  // Re-importing same text must skip duplicate
  const imp2 = await api("/api/pyq/import", {
    method: "POST",
    token: aliceToken,
    body: { examId: "tnpsc", fileName: "tnpsc_polity_draft_copy.txt", rawText },
  });
  assert.equal(imp2.status, 201);
  assert.equal(imp2.json.importedCount, 0);
  assert.equal(imp2.json.duplicateCount, 1);

  // Verify DTO parity and badge ownership enforcement
  const askCheck = await api("/api/ai/messages", { token: aliceToken });
  assert.equal(askCheck.status, 200);
  assert.ok(Array.isArray(imp1.json.questions));
  assert.equal(imp1.json.questions.length, 1);

  const bobLogin = await api("/api/auth/login", {
    method: "POST",
    body: { email: "bob@example.com", password: "BobPassword123!" },
  });
  const bobToken = bobLogin.json.token;

  // Bob must be blocked from mutating Alice's imported PYQ badge or catalog seed PYQ q1
  const bobVerifyAlicePyq = await api(`/api/pyq/${newId}/verify`, {
    method: "PATCH",
    token: bobToken,
    body: { badge: "VERIFIED_PYQ" },
  });
  assert.equal(bobVerifyAlicePyq.status, 403);

  const bobVerifyCatalogPyq = await api("/api/pyq/q1/verify", {
    method: "PATCH",
    token: bobToken,
    body: { badge: "UNVERIFIED" },
  });
  assert.equal(bobVerifyCatalogPyq.status, 403);

  // Alice (owner) can verify her own imported PYQ badge
  const verified = await api(`/api/pyq/${newId}/verify`, {
    method: "PATCH",
    token: aliceToken,
    body: { badge: "VERIFIED_PYQ" },
  });
  assert.equal(verified.status, 200);
  assert.equal(verified.json.question.badge, "VERIFIED_PYQ");
  assert.equal(verified.json.question.verificationStatus, "VERIFIED_PYQ");

  // Dynamic trends reflect updated total
  const trends = await api("/api/pyq/trends?examId=tnpsc");
  assert.equal(trends.status, 200);
  assert.ok(trends.json.totalQuestions >= 4);
  assert.ok(trends.json.trends.length >= 1);
});

test("Security: unauthenticated requests fail, CORS rejects unknown origins, and rate limiter enforces 429", async () => {
  const unauth = await api("/api/dashboard");
  assert.equal(unauth.status, 401);

  const corsAllowed = await api("/api/exams", { headers: { Origin: "https://examnex.example" } });
  assert.equal(corsAllowed.headers.get("access-control-allow-origin"), "https://examnex.example");

  const corsBlocked = await api("/api/exams", { headers: { Origin: "https://evil.example" } });
  assert.equal(corsBlocked.headers.get("access-control-allow-origin"), null);

  const tightServer = createExamnexServer({ db, authLimitPerMin: 2 });
  await new Promise((r) => tightServer.listen(0, "127.0.0.1", r));
  const tightPort = tightServer.address().port;
  try {
    const r1 = await fetch(`http://127.0.0.1:${tightPort}/api/auth/login`, { method: "POST", body: "{}" });
    const r2 = await fetch(`http://127.0.0.1:${tightPort}/api/auth/login`, { method: "POST", body: "{}" });
    const r3 = await fetch(`http://127.0.0.1:${tightPort}/api/auth/login`, { method: "POST", body: "{}" });
    assert.notEqual(r1.status, 429);
    assert.notEqual(r2.status, 429);
    assert.equal(r3.status, 429);
  } finally {
    await new Promise((r) => tightServer.close(r));
  }
});

test("Google Search grounding extracts, validates, and ranks official/educational citations cleanly", async () => {
  assert.equal(classifyBackendCitationTier("https://www.tnpsc.gov.in/notice", "tnpsc.gov.in", "TNPSC"), "OFFICIAL_GOV");
  assert.equal(classifyBackendCitationTier("https://nptel.ac.in/courses", "nptel.ac.in", "NPTEL"), "EDUCATIONAL_TRUSTED");
  assert.equal(classifyBackendCitationTier("https://example.com/news", "example.com", "News"), "VERIFIED_WEB");

  const ranked = extractAndRankGroundingCitations({
    groundingChunks: [
      { web: { uri: "https://blog.example.org/study", title: "Study Blog", domain: "blog.example.org" } },
      { web: { uri: "javascript:alert(1)", title: "XSS", domain: "bad.test" } },
      { web: { uri: "https://nptel.ac.in/economics", title: "NPTEL Economics", domain: "nptel.ac.in" } },
      { web: { uri: "https://vertexaisearch.cloud.google.com/grounding-api-redirect/abc", title: "RBI Press Release", domain: "rbi.org.in" } },
    ],
  });

  assert.equal(ranked.length, 3);
  assert.equal(ranked[0].tier, "OFFICIAL_GOV");
  assert.equal(ranked[0].domain, "rbi.org.in");
  assert.equal(ranked[1].tier, "EDUCATIONAL_TRUSTED");
  assert.equal(ranked[2].tier, "VERIFIED_WEB");

  // End-to-end API grounding response + persisted citations per authenticated student
  const aliceLogin = await api("/api/auth/login", {
    method: "POST",
    body: { email: "alice@example.com", password: "NewStrongPassword456!" },
  });
  const aliceToken = aliceLogin.json.token;

  const groundedAsk = await api("/api/ai/teacher", {
    method: "POST",
    token: aliceToken,
    body: { prompt: "What is the latest 2026 RBI policy decision?", examId: "banking", language: "ENGLISH" },
  });
  assert.equal(groundedAsk.status, 200);
  assert.equal(groundedAsk.json.webSearchUsed, true);
  assert.equal(groundedAsk.json.citations.length, 2);
  assert.equal(groundedAsk.json.citations[0].tier, "OFFICIAL_GOV");
  assert.deepEqual(groundedAsk.json.searchQueries, ["latest RBI policy 2026 pib.gov.in"]);

  const aliceHistory = await api("/api/ai/messages", { token: aliceToken });
  const assistantTurn = aliceHistory.json.messages.at(-1);
  assert.equal(assistantTurn.webSearchUsed, true);
  assert.equal(assistantTurn.citations.length, 2);
});

