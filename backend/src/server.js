import http from "node:http";
import crypto from "node:crypto";
import { pathToFileURL } from "node:url";
import { ExamnexDatabase } from "./db.js";
import {
  SlidingWindowRateLimiter,
  buildSecurityHeaders,
  hashPassword,
  resolveCorsOrigin,
  signAuthToken,
  validateEmail,
  validateIntRange,
  validateString,
  verifyAuthToken,
  verifyGoogleIdTokenOnline,
  verifyPassword,
} from "./security.js";

function sendJson(res, statusCode, payload, { corsOrigin = null, sensitive = false } = {}) {
  const headers = buildSecurityHeaders({ corsOrigin, sensitive });
  res.writeHead(statusCode, headers);
  res.end(JSON.stringify(payload));
}

async function readJsonBody(req, maxBytes = 2_000_000) {
  const chunks = [];
  let totalSize = 0;
  for await (const chunk of req) {
    totalSize += chunk.length;
    if (totalSize > maxBytes) {
      throw new Error("Payload too large");
    }
    chunks.push(chunk);
  }
  if (chunks.length === 0) return {};
  try {
    return JSON.parse(Buffer.concat(chunks).toString("utf8"));
  } catch {
    throw new Error("Invalid JSON payload");
  }
}

function sanitizePublicUser(user) {
  return {
    id: user.id,
    name: user.name,
    email: user.email,
    emailVerified: Boolean(user.emailVerified),
    photoUrl: user.photoUrl || null,
    preferredLanguage: user.preferredLanguage,
    targetExamId: user.targetExamId,
    dailyQuestionGoal: user.dailyQuestionGoal,
    dailyMinutesGoal: user.dailyMinutesGoal,
    studyBio: user.studyBio || "",
    streakDays: user.streakDays,
    xpPoints: user.xpPoints,
    createdAt: user.createdAt,
  };
}

/**
 * Deterministic MCQ block parser for structured plain-text question papers.
 */
export function parseStructuredQuestionsFromText(rawText, defaultExamId = "tnpsc", defaultSource = "Uploaded TXT") {
  if (typeof rawText !== "string" || rawText.trim().length < 20) return [];
  const lines = rawText.replace(/\r\n/g, "\n").split("\n").map((l) => l.trim());
  const parsed = [];
  let current = null;

  const flush = () => {
    if (current && current.questionEn.length >= 10 && current.options.length >= 2) {
      const idx = Math.max(0, Math.min(current.options.length - 1, current.correctIndex ?? 0));
      parsed.push({
        examId: defaultExamId,
        year: current.year || new Date().getFullYear(),
        subject: current.subject || "General Studies",
        topic: current.topic || "Imported PYQ",
        difficulty: "Medium",
        badge: "UNVERIFIED",
        questionEn: current.questionEn,
        questionTa: current.questionEn,
        options: current.options.slice(0, 6),
        correctIndex: idx,
        explanation: current.explanation || "Imported from uploaded text file. Review & verify answer key.",
        source: defaultSource,
      });
    }
    current = null;
  };

  for (const line of lines) {
    if (!line) continue;
    const qMatch = line.match(/^(?:Q(?:uestion)?\s*\d*[\).:\-]|\d+[\).])\s+(.+)/i);
    if (qMatch) {
      flush();
      current = { questionEn: qMatch[1].trim(), options: [], correctIndex: 0, explanation: "", subject: "General Studies", topic: "Imported PYQ" };
      continue;
    }
    if (!current) continue;
    const optMatch = line.match(/^(?:[\(\[]?([A-Da-d1-4])[\)\].:\-])\s+(.+)/);
    if (optMatch) {
      current.options.push(optMatch[2].trim());
      continue;
    }
    const ansMatch = line.match(/^(?:Answer|Ans|Correct)\s*[:\-]\s*([A-Da-d1-4])/i);
    if (ansMatch) {
      const ch = ansMatch[1].toUpperCase();
      current.correctIndex = ch >= "A" && ch <= "D" ? ch.charCodeAt(0) - 65 : Math.max(0, Number(ch) - 1);
      continue;
    }
    const expMatch = line.match(/^(?:Explanation|Note)\s*[:\-]\s*(.+)/i);
    if (expMatch) {
      current.explanation = expMatch[1].trim();
      continue;
    }
    if (current.options.length === 0) {
      current.questionEn = `${current.questionEn} ${line}`.trim();
    }
  }
  flush();
  return parsed;
}

const OFFICIAL_GOV_DOMAINS = [
  ".gov.in",
  ".nic.in",
  ".gov",
  ".mil",
  "rbi.org.in",
  "pib.gov.in",
  "india.gov.in",
  "tnpsc.gov.in",
  "upsc.gov.in",
  "ssc.gov.in",
  "ibps.in",
  "nta.ac.in",
  "ugc.gov.in",
  "ncert.nic.in",
  "who.int",
  "un.org",
];

const TRUSTED_EDU_DOMAINS = [
  ".ac.in",
  ".edu",
  ".edu.in",
  "ncert",
  "nios.ac.in",
  "ignou.ac.in",
  "swayam.gov.in",
  "wikipedia.org",
  "britannica.com",
];

export function classifyBackendCitationTier(url, domain, title) {
  const signals = [domain, title, url].map((s) => String(s || "").toLowerCase());
  if (signals.some((s) => OFFICIAL_GOV_DOMAINS.some((d) => s.includes(d)))) {
    return "OFFICIAL_GOV";
  }
  if (signals.some((s) => TRUSTED_EDU_DOMAINS.some((d) => s.includes(d)))) {
    return "EDUCATIONAL_TRUSTED";
  }
  return "VERIFIED_WEB";
}

export function extractAndRankGroundingCitations(groundingMetadata) {
  const chunks = Array.isArray(groundingMetadata?.groundingChunks)
    ? groundingMetadata.groundingChunks
    : [];
  const tierRank = { OFFICIAL_GOV: 0, EDUCATIONAL_TRUSTED: 1, VERIFIED_WEB: 2 };
  const deduped = new Map();

  for (const chunk of chunks) {
    const web = chunk?.web;
    const rawUrl = String(web?.uri || "").trim();
    if (!rawUrl.startsWith("https://") && !rawUrl.startsWith("http://")) continue;
    let host = "";
    try {
      host = new URL(rawUrl).hostname.replace(/^www\./i, "");
    } catch {
      host = "";
    }
    const domain = String(web?.domain || host || "web").replace(/^www\./i, "").slice(0, 120);
    const title = String(web?.title || domain || "Verified Source").trim().slice(0, 160);
    const tier = classifyBackendCitationTier(rawUrl, domain, title);
    const item = { title, url: rawUrl, domain, tier };
    const existing = deduped.get(rawUrl);
    if (!existing || tierRank[tier] < tierRank[existing.tier]) {
      deduped.set(rawUrl, item);
    }
  }

  return [...deduped.values()]
    .sort((a, b) => tierRank[a.tier] - tierRank[b.tier] || a.domain.localeCompare(b.domain))
    .slice(0, 6);
}

async function callServerGeminiAiTeacher({ prompt, history = [], examName = "TNPSC", language = "ENGLISH" }) {
  const apiKey = process.env.GEMINI_API_KEY?.trim();
  if (!apiKey) {
    const err = new Error("Server GEMINI_API_KEY is not configured.");
    err.code = "AI_NOT_CONFIGURED";
    throw err;
  }
  const configuredModel = (process.env.GEMINI_MODEL || "gemini-3.8-flash").trim();
  const modelChain = configuredModel === "gemini-3.5-flash-lite"
    ? [configuredModel]
    : [configuredModel, "gemini-3.5-flash-lite"];

  const langRule = language === "TAMIL"
    ? "Respond clearly in Tamil (தமிழ்) using simple Tamil explanations alongside key official/exam English terms where helpful."
    : "Respond clearly in English with structured steps and an exam example.";

  const systemInstruction = [
    "You are EXAMNEX AI Teacher, a rigorous and supportive competitive-exam coach in India.",
    `Active target exam: ${examName}. ${langRule}`,
    "You have live Google Search grounding. Automatically search the web for current affairs, recent notifications, exam dates, RBI/budget policies, constitutional updates, and facts needing verification.",
    "Prioritize official Indian government and statutory portals (.gov.in, .nic.in, rbi.org.in, pib.gov.in, tnpsc.gov.in, upsc.gov.in, ssc.gov.in, nta.ac.in) and trusted educational sources (.ac.in, .edu, ncert.nic.in).",
    "Never invent fake URLs, search results, historical years, statistics, or constitutional articles; if uncertain, say so transparently.",
  ].join("\n");

  const contents = [
    ...history.slice(-8).map((m) => ({
      role: m.role === "USER" ? "user" : "model",
      parts: [{ text: String(m.content || "").slice(0, 1400) }],
    })),
    { role: "user", parts: [{ text: prompt }] },
  ];

  let lastError = null;
  for (const model of modelChain) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 55_000);
    try {
      const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`;
      const res = await fetch(url, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": apiKey,
        },
        body: JSON.stringify({
          system_instruction: { parts: [{ text: systemInstruction }] },
          contents,
          tools: [{ google_search: {} }],
          generationConfig: { temperature: 0.35, maxOutputTokens: 1200 },
        }),
        signal: controller.signal,
      });

      if (res.status === 429) {
        const errBody = await res.text().catch(() => "");
        const retryHeader = Number(res.headers?.get?.("retry-after") || 0);
        const err = new Error(
          errBody.toLowerCase().includes("limit: 0")
            ? "Gemini project quota is currently unavailable."
            : "Gemini quota rate limit exceeded. Please retry shortly."
        );
        err.code = errBody.toLowerCase().includes("limit: 0") ? "AI_QUOTA_RESTRICTED" : "AI_RATE_LIMITED";
        err.retryAfterSeconds = Number.isFinite(retryHeader) && retryHeader > 0 ? Math.min(60, Math.ceil(retryHeader)) : 10;
        lastError = err;
        if (err.code === "AI_QUOTA_RESTRICTED") throw err;
        if (retryHeader > 0 && retryHeader <= 3) {
          await new Promise((r) => setTimeout(r, retryHeader * 1000));
        }
        continue;
      }

      if (res.status === 404) {
        const err = new Error(`Model ${model} unavailable.`);
        err.code = "AI_MODEL_UNAVAILABLE";
        lastError = err;
        continue;
      }

      if (!res.ok) {
        const err = new Error(`Gemini service returned HTTP ${res.status}.`);
        err.code = "AI_UPSTREAM_ERROR";
        throw err;
      }

      const payload = await res.json();
      const candidate = payload?.candidates?.[0];
      const replyText = candidate?.content?.parts?.map((p) => p.text || "").join("\n").trim();
      if (!replyText) {
        const err = new Error("Gemini returned an empty response.");
        err.code = "AI_EMPTY_RESPONSE";
        throw err;
      }

      const groundingMetadata = candidate?.groundingMetadata || null;
      const citations = extractAndRankGroundingCitations(groundingMetadata);
      const searchQueries = Array.isArray(groundingMetadata?.webSearchQueries)
        ? groundingMetadata.webSearchQueries.map((q) => String(q).trim()).filter(Boolean).slice(0, 5)
        : [];
      const webSearchUsed = citations.length > 0 || searchQueries.length > 0;
      const searchEntryPointHtml = groundingMetadata?.searchEntryPoint?.renderedContent || null;
      const tag = webSearchUsed
        ? (language === "TAMIL" ? "Google தேடல் + Gemini AI" : "Google Search + Gemini AI")
        : `Gemini · ${examName}`;

      return {
        text: replyText,
        tag,
        citations,
        searchQueries,
        webSearchUsed,
        searchEntryPointHtml,
      };
    } finally {
      clearTimeout(timer);
    }
  }
  throw lastError || Object.assign(new Error("Gemini service temporarily unavailable."), { code: "AI_UPSTREAM_ERROR" });
}

export function createExamnexServer({
  db,
  verifyGoogleToken = verifyGoogleIdTokenOnline,
  generateAiTeacherReply = callServerGeminiAiTeacher,
  extractPyqsFromDocument = null,
  authLimitPerMin = 25,
  apiLimitPerMin = 180,
  aiLimitPerMin = 20,
} = {}) {
  const authLimiter = new SlidingWindowRateLimiter({ windowMs: 60_000, maxRequests: authLimitPerMin });
  const apiLimiter = new SlidingWindowRateLimiter({ windowMs: 60_000, maxRequests: apiLimitPerMin });
  const aiLimiter = new SlidingWindowRateLimiter({ windowMs: 60_000, maxRequests: aiLimitPerMin });

  async function authenticate(req) {
    const authHeader = req.headers.authorization || "";
    if (!authHeader.startsWith("Bearer ")) return null;
    const token = authHeader.slice(7).trim();
    const claims = verifyAuthToken(token);
    if (!claims) return null;
    if (await db.isTokenRevoked(claims.jti)) return null;
    const user = await db.findUserById(claims.sub);
    if (!user) return null;
    return { user, claims };
  }

  return http.createServer(async (req, res) => {
    const corsOrigin = resolveCorsOrigin(req.headers.origin);
    if (req.method === "OPTIONS") {
      return sendJson(res, 204, {}, { corsOrigin });
    }

    const urlObj = new URL(req.url, "http://localhost");
    const path = urlObj.pathname;
    const clientIp = req.socket?.remoteAddress || "unknown";
    const isAuthPath = path.startsWith("/api/auth/");
    const isAiPath = path.startsWith("/api/ai/");
    const sensitive = isAuthPath || isAiPath;

    try {
      if (path === "/api/health" && req.method === "GET") {
        return sendJson(
          res,
          200,
          {
            status: "ok",
            service: "examnex-ai-backend",
            aiConfigured: Boolean(process.env.GEMINI_API_KEY?.trim()),
          },
          { corsOrigin }
        );
      }

      // Rate limiting
      const limitCheck = (isAuthPath ? authLimiter : isAiPath ? aiLimiter : apiLimiter)
        .check(`${clientIp}:${isAuthPath ? "auth" : isAiPath ? "ai" : "api"}`);
      if (!limitCheck.allowed) {
        return sendJson(
          res,
          429,
          { error: "Too many requests. Please wait before retrying." },
          { corsOrigin, sensitive }
        );
      }

      // --- AUTH ROUTES ---
      if (path === "/api/auth/register" && req.method === "POST") {
        const body = await readJsonBody(req);
        if (!validateString(body.name, 2, 100) || !validateEmail(body.email) || !validateString(body.password, 8, 128)) {
          return sendJson(res, 400, { error: "Valid name (2-100 chars), email, and password (8+ chars) are required." }, { corsOrigin, sensitive });
        }
        const existing = await db.findUserByEmail(body.email);
        if (existing) {
          return sendJson(res, 409, { error: "An account with this email already exists." }, { corsOrigin, sensitive });
        }
        const passwordHash = await hashPassword(body.password);
        const user = await db.createUser({
          name: body.name,
          email: body.email,
          passwordHash,
          emailVerified: false,
        });
        const rawVerifyToken = crypto.randomBytes(24).toString("hex");
        const verifyHash = crypto.createHash("sha256").update(rawVerifyToken).digest("hex");
        await db.createEmailVerificationToken(user.id, verifyHash);
        const { token } = signAuthToken(user);
        return sendJson(
          res,
          201,
          {
            token,
            user: sanitizePublicUser(user),
            ...(process.env.NODE_ENV === "test" ? { testVerificationToken: rawVerifyToken } : {}),
          },
          { corsOrigin, sensitive }
        );
      }

      if (path === "/api/auth/verify-email" && req.method === "POST") {
        const body = await readJsonBody(req);
        if (!validateString(body.token, 16, 256)) {
          return sendJson(res, 400, { error: "Valid email verification token is required." }, { corsOrigin, sensitive });
        }
        const tokenHash = crypto.createHash("sha256").update(body.token).digest("hex");
        const updatedUser = await db.consumeEmailVerificationToken(tokenHash);
        if (!updatedUser) {
          return sendJson(res, 400, { error: "Invalid or expired verification token." }, { corsOrigin, sensitive });
        }
        return sendJson(res, 200, { message: "Email verified successfully.", user: sanitizePublicUser(updatedUser) }, { corsOrigin, sensitive });
      }

      if (path === "/api/auth/login" && req.method === "POST") {
        const body = await readJsonBody(req);
        if (!validateEmail(body.email) || typeof body.password !== "string" || body.password.length === 0) {
          return sendJson(res, 400, { error: "Email and password are required." }, { corsOrigin, sensitive });
        }
        const user = await db.findUserByEmail(body.email);
        if (!user || !user.passwordHash || !(await verifyPassword(body.password, user.passwordHash))) {
          return sendJson(res, 401, { error: "Invalid email or password." }, { corsOrigin, sensitive });
        }
        const { token } = signAuthToken(user);
        return sendJson(res, 200, { token, user: sanitizePublicUser(user) }, { corsOrigin, sensitive });
      }

      if (path === "/api/auth/google" && req.method === "POST") {
        const body = await readJsonBody(req);
        if (!validateString(body.idToken, 20, 4096)) {
          return sendJson(res, 400, { error: "Valid Google ID token is required." }, { corsOrigin, sensitive });
        }
        let googleIdentity;
        try {
          googleIdentity = await verifyGoogleToken(body.idToken);
        } catch (err) {
          return sendJson(res, 401, { error: err.message || "Google verification failed." }, { corsOrigin, sensitive });
        }
        let user = await db.findUserByGoogleSub(googleIdentity.googleSub);
        if (!user) {
          const byEmail = await db.findUserByEmail(googleIdentity.email);
          if (byEmail) {
            user = await db.linkGoogleSub(byEmail.id, googleIdentity.googleSub, googleIdentity.photoUrl);
          } else {
            user = await db.createUser({
              name: googleIdentity.name,
              email: googleIdentity.email,
              googleSub: googleIdentity.googleSub,
              photoUrl: googleIdentity.photoUrl,
              emailVerified: true,
            });
          }
        }
        const { token } = signAuthToken(user);
        return sendJson(res, 200, { token, user: sanitizePublicUser(user) }, { corsOrigin, sensitive });
      }

      if (path === "/api/auth/forgot-password" && req.method === "POST") {
        const body = await readJsonBody(req);
        if (!validateEmail(body.email)) {
          return sendJson(res, 400, { error: "Valid email is required." }, { corsOrigin, sensitive });
        }
        const user = await db.findUserByEmail(body.email);
        let resetTokenPreview = null;
        if (user) {
          const rawToken = crypto.randomBytes(24).toString("hex");
          const tokenHash = crypto.createHash("sha256").update(rawToken).digest("hex");
          await db.createPasswordResetToken(user.id, tokenHash);
          if (process.env.NODE_ENV === "test") {
            resetTokenPreview = rawToken;
          }
        }
        return sendJson(
          res,
          200,
          {
            message: "If an account exists for that email, password reset instructions have been issued.",
            ...(resetTokenPreview ? { testResetToken: resetTokenPreview } : {}),
          },
          { corsOrigin, sensitive }
        );
      }

      if (path === "/api/auth/reset-password" && req.method === "POST") {
        const body = await readJsonBody(req);
        if (!validateString(body.token, 16, 256) || !validateString(body.newPassword, 8, 128)) {
          return sendJson(res, 400, { error: "Valid reset token and new password (8+ chars) required." }, { corsOrigin, sensitive });
        }
        const tokenHash = crypto.createHash("sha256").update(body.token).digest("hex");
        const newHash = await hashPassword(body.newPassword);
        const ok = await db.consumePasswordResetToken(tokenHash, newHash);
        if (!ok) {
          return sendJson(res, 400, { error: "Invalid or expired reset token." }, { corsOrigin, sensitive });
        }
        return sendJson(res, 200, { message: "Password updated successfully." }, { corsOrigin, sensitive });
      }

      // --- PUBLIC EXAM & PYQ CATALOG ROUTES ---
      if (path === "/api/exams" && req.method === "GET") {
        const exams = await db.getExams();
        return sendJson(res, 200, { exams }, { corsOrigin });
      }

      if (path.startsWith("/api/exams/") && path.endsWith("/syllabus") && req.method === "GET") {
        const examId = path.split("/")[3];
        const exam = await db.getExamById(examId);
        if (!exam) return sendJson(res, 404, { error: "Exam not found" }, { corsOrigin });
        return sendJson(res, 200, { examId: exam.id, subjects: exam.subjects, syllabus: exam.syllabus }, { corsOrigin });
      }

      if (path.startsWith("/api/exams/") && path !== "/api/exams/selected" && req.method === "GET") {
        const examId = path.split("/")[3];
        const exam = await db.getExamById(examId);
        if (!exam) return sendJson(res, 404, { error: "Exam not found" }, { corsOrigin });
        return sendJson(res, 200, { exam }, { corsOrigin });
      }

      if (path === "/api/pyq/trends" && req.method === "GET") {
        const examId = urlObj.searchParams.get("examId") || null;
        const summary = await db.getPyqTrends(examId);
        return sendJson(res, 200, summary, { corsOrigin });
      }

      if (path === "/api/pyq" && req.method === "GET") {
        const items = await db.queryPyqs({
          examId: urlObj.searchParams.get("examId") || undefined,
          year: urlObj.searchParams.get("year") || undefined,
          subject: urlObj.searchParams.get("subject") || undefined,
          topic: urlObj.searchParams.get("topic") || undefined,
          difficulty: urlObj.searchParams.get("difficulty") || undefined,
          badge: urlObj.searchParams.get("badge") || undefined,
          q: urlObj.searchParams.get("q") || undefined,
        });
        return sendJson(res, 200, { questions: items }, { corsOrigin });
      }

      // --- PROTECTED ROUTES (Authentication Required) ---
      const auth = await authenticate(req);
      if (!auth) {
        return sendJson(res, 401, { error: "Authentication required." }, { corsOrigin, sensitive });
      }
      const { user, claims } = auth;
      const studentId = user.id;

      if (path === "/api/auth/resend-verification" && req.method === "POST") {
        if (user.emailVerified) {
          return sendJson(res, 200, { message: "Email is already verified.", emailVerified: true }, { corsOrigin, sensitive });
        }
        const rawVerifyToken = crypto.randomBytes(24).toString("hex");
        const verifyHash = crypto.createHash("sha256").update(rawVerifyToken).digest("hex");
        await db.createEmailVerificationToken(user.id, verifyHash);
        return sendJson(
          res,
          200,
          {
            message: "Verification token issued.",
            emailVerified: false,
            ...(process.env.NODE_ENV === "test" ? { testVerificationToken: rawVerifyToken } : {}),
          },
          { corsOrigin, sensitive }
        );
      }

      if (path === "/api/auth/logout" && req.method === "POST") {
        await db.revokeToken(claims.jti, claims.exp);
        return sendJson(res, 200, { message: "Logged out." }, { corsOrigin, sensitive });
      }

      if (path === "/api/auth/me" && req.method === "GET") {
        return sendJson(res, 200, { user: sanitizePublicUser(user) }, { corsOrigin, sensitive });
      }

      if (path === "/api/auth/profile" && req.method === "PATCH") {
        const body = await readJsonBody(req);
        const patch = {};
        if (body.name !== undefined) {
          if (!validateString(body.name, 2, 100)) return sendJson(res, 400, { error: "Invalid name" }, { corsOrigin, sensitive });
          patch.name = body.name.trim();
        }
        if (body.preferredLanguage !== undefined) {
          if (!["ENGLISH", "TAMIL"].includes(body.preferredLanguage)) {
            return sendJson(res, 400, { error: "Invalid preferredLanguage" }, { corsOrigin, sensitive });
          }
          patch.preferredLanguage = body.preferredLanguage;
        }
        if (body.targetExamId !== undefined) {
          const exam = await db.getExamById(body.targetExamId);
          if (!exam) return sendJson(res, 400, { error: "Unknown targetExamId" }, { corsOrigin, sensitive });
          patch.targetExamId = body.targetExamId;
        }
        if (body.dailyQuestionGoal !== undefined) {
          if (!validateIntRange(body.dailyQuestionGoal, 5, 200)) {
            return sendJson(res, 400, { error: "dailyQuestionGoal must be 5..200" }, { corsOrigin, sensitive });
          }
          patch.dailyQuestionGoal = body.dailyQuestionGoal;
        }
        if (body.dailyMinutesGoal !== undefined) {
          if (!validateIntRange(body.dailyMinutesGoal, 10, 600)) {
            return sendJson(res, 400, { error: "dailyMinutesGoal must be 10..600" }, { corsOrigin, sensitive });
          }
          patch.dailyMinutesGoal = body.dailyMinutesGoal;
        }
        if (body.studyBio !== undefined) {
          if (typeof body.studyBio !== "string" || body.studyBio.length > 400) {
            return sendJson(res, 400, { error: "studyBio max 400 chars" }, { corsOrigin, sensitive });
          }
          patch.studyBio = body.studyBio.trim();
        }
        const updated = await db.updateProfile(studentId, patch);
        return sendJson(res, 200, { user: sanitizePublicUser(updated) }, { corsOrigin, sensitive });
      }

      // --- AI TEACHER ROUTES (Server-side Gemini + Persistent Chat History) ---
      if (path === "/api/ai/messages" && req.method === "GET") {
        const messages = await db.listAiMessages(studentId);
        return sendJson(res, 200, { messages }, { corsOrigin, sensitive: true });
      }

      if (path === "/api/ai/messages" && req.method === "DELETE") {
        await db.clearAiMessages(studentId);
        return sendJson(res, 200, { message: "AI Teacher session cleared." }, { corsOrigin, sensitive: true });
      }

      if (path === "/api/ai/teacher" && req.method === "POST") {
        const body = await readJsonBody(req);
        if (!validateString(body.prompt, 1, 2000)) {
          return sendJson(res, 400, { error: "Prompt (1-2000 chars) is required." }, { corsOrigin, sensitive: true });
        }
        const examId = validateString(body.examId, 1, 40) ? body.examId.trim() : user.targetExamId;
        const exam = await db.getExamById(examId);
        const examName = exam?.name || examId.toUpperCase();
        const language = body.language === "TAMIL" ? "TAMIL" : "ENGLISH";
        const history = await db.listAiMessages(studentId);

        let reply;
        try {
          reply = await generateAiTeacherReply({
            prompt: body.prompt.trim(),
            history,
            examName,
            language,
          });
        } catch (err) {
          const code = err?.code || "AI_UPSTREAM_ERROR";
          const status = code === "AI_NOT_CONFIGURED"
            ? 503
            : code === "AI_RATE_LIMITED" || code === "AI_QUOTA_RESTRICTED"
              ? 429
              : 502;
          if (status === 429 && err?.retryAfterSeconds) {
            res.setHeader("Retry-After", String(err.retryAfterSeconds));
          }
          return sendJson(res, status, { error: err.message, code }, { corsOrigin, sensitive: true });
        }

        const citations = Array.isArray(reply.citations) ? reply.citations : [];
        const searchQueries = Array.isArray(reply.searchQueries) ? reply.searchQueries : [];
        const webSearchUsed = Boolean(reply.webSearchUsed || citations.length > 0 || searchQueries.length > 0);
        const resolvedTag = reply.tag || `Gemini · ${examName}`;

        const userMsg = await db.saveAiMessage(studentId, {
          role: "USER",
          content: body.prompt.trim(),
          examId,
          language,
        });
        const assistantMsg = await db.saveAiMessage(studentId, {
          role: "ASSISTANT",
          content: reply.text,
          tag: resolvedTag,
          examId,
          language,
          citations,
          searchQueries,
          webSearchUsed,
        });
        return sendJson(
          res,
          200,
          {
            reply: reply.text,
            tag: resolvedTag,
            citations,
            searchQueries,
            webSearchUsed,
            searchEntryPointHtml: reply.searchEntryPointHtml || null,
            userMessage: userMsg,
            assistantMessage: assistantMsg,
          },
          { corsOrigin, sensitive: true }
        );
      }

      // --- PYQ IMPORT & VERIFICATION ---
      if (path === "/api/pyq/import" && req.method === "POST") {
        const body = await readJsonBody(req);
        const fileName = validateString(body.fileName, 1, 200) ? body.fileName.trim() : "uploaded_paper.txt";
        const examId = validateString(body.examId, 1, 40) && (await db.getExamById(body.examId)) ? body.examId : user.targetExamId;
        const rawMime = body.mimeType || body.fileType;
        const mimeType = validateString(rawMime, 1, 100) ? rawMime : "text/plain";

        let questions = Array.isArray(body.questions) ? body.questions : [];
        let extractionMethod = "STRUCTURED_PAYLOAD";

        if (questions.length === 0 && typeof body.rawText === "string" && body.rawText.trim().length > 0) {
          questions = parseStructuredQuestionsFromText(body.rawText, examId, fileName);
          extractionMethod = "TEXT_PARSER";
          if (questions.length === 0 && typeof extractPyqsFromDocument === "function") {
            questions = await extractPyqsFromDocument({ rawText: body.rawText, examId, fileName, mimeType });
            extractionMethod = "GEMINI_DOCUMENT_EXTRACTOR";
          }
        }

        if (questions.length === 0) {
          return sendJson(
            res,
            400,
            { error: "No valid MCQ questions detected. Provide structured questions or formatted Q1 / A) B) C) D) / Answer: text." },
            { corsOrigin }
          );
        }

        const result = await db.importPyqQuestions(studentId, {
          examId,
          fileName,
          mimeType,
          extractionMethod,
          questions: questions.slice(0, 100),
        });
        return sendJson(res, 201, { ...result, extractionMethod }, { corsOrigin });
      }

      if (path.startsWith("/api/pyq/") && path.endsWith("/verify") && req.method === "PATCH") {
        const questionId = path.split("/")[3];
        const body = await readJsonBody(req);
        const requestedBadge = body.badge || body.verificationStatus;
        const out = await db.verifyPyqQuestion(questionId, requestedBadge, studentId);
        if (out.status !== 200) {
          const msg = out.status === 403
            ? "Forbidden: you can only update badges on your own imported questions"
            : out.status === 404
              ? "Question not found"
              : "Invalid verification badge";
          return sendJson(res, out.status, { error: msg }, { corsOrigin });
        }
        return sendJson(res, 200, { question: out.question }, { corsOrigin });
      }

      if (path === "/api/exams/selected" && req.method === "PUT") {
        const body = await readJsonBody(req);
        const exam = await db.getExamById(body.examId);
        if (!exam) return sendJson(res, 400, { error: "Invalid examId" }, { corsOrigin });
        const updated = await db.updateProfile(studentId, { targetExamId: exam.id });
        return sendJson(res, 200, { user: sanitizePublicUser(updated) }, { corsOrigin });
      }

      // --- DASHBOARD (Strictly calculated from actual user data; 0 for new users) ---
      if (path === "/api/dashboard" && req.method === "GET") {
        const [progressRows, completedSessions, mistakes, revisions, achievements] = await Promise.all([
          db.getStudentProgress(studentId),
          db.listCompletedSessions(studentId),
          db.getMistakes(studentId),
          db.getDueRevisions(studentId),
          db.getAchievements(studentId),
        ]);
        const questionsPracticed = progressRows.reduce((sum, p) => sum + (p.questionsPracticed ?? p.questions_practiced ?? 0), 0);
        const correctTotal = progressRows.reduce((sum, p) => sum + (p.correctCount ?? p.correct_count ?? 0), 0);
        const studyTimeSeconds = progressRows.reduce((sum, p) => sum + (p.studyTimeSeconds ?? p.study_time_seconds ?? 0), 0);
        const testsCompleted = completedSessions.length;
        const averageAccuracy = questionsPracticed > 0 ? Math.round((correctTotal / questionsPracticed) * 100) : 0;
        const readinessScore = testsCompleted === 0 && questionsPracticed === 0
          ? 0
          : Math.min(100, Math.round(averageAccuracy * 0.7 + Math.min(30, testsCompleted * 5)));

        return sendJson(
          res,
          200,
          {
            user: sanitizePublicUser(user),
            metrics: {
              questionsPracticed,
              testsCompleted,
              xpPoints: user.xpPoints,
              streakDays: user.streakDays,
              averageAccuracy,
              readinessScore,
              studyTimeSeconds,
              activeMistakesCount: mistakes.filter((m) => (m.masteryStatus || m.mastery_status) === "ACTIVE").length,
              dueRevisionsCount: revisions.length,
              unlockedAchievementsCount: achievements.length,
            },
            subjectProgress: progressRows,
            recentSessions: completedSessions.slice(0, 5),
          },
          { corsOrigin }
        );
      }

      // --- PROGRESS ---
      if (path === "/api/progress" && req.method === "GET") {
        const rows = await db.getStudentProgress(studentId);
        return sendJson(res, 200, { progress: rows }, { corsOrigin });
      }

      if (path === "/api/progress/topic" && req.method === "PUT") {
        const body = await readJsonBody(req);
        if (!validateString(body.examId, 1, 40) || !validateString(body.subject, 1, 100)) {
          return sendJson(res, 400, { error: "examId and subject are required" }, { corsOrigin });
        }
        const updated = await db.upsertTopicProgress(studentId, {
          examId: body.examId,
          subject: body.subject,
          completedTopicsDelta: Number(body.completedTopicsDelta || 0),
          questionsDelta: Number(body.questionsDelta || 0),
          correctDelta: Number(body.correctDelta || 0),
          studyTimeDelta: Number(body.studyTimeDelta || 0),
        });
        return sendJson(res, 200, { progress: updated }, { corsOrigin });
      }

      // --- TEST SESSIONS ---
      if (path === "/api/tests" && req.method === "POST") {
        const body = await readJsonBody(req);
        const testType = body.testType || "DAILY_TRAINING";
        if (!["DAILY_TRAINING", "WEEKLY_TEST", "MONTHLY_MOCK"].includes(testType)) {
          return sendJson(res, 400, { error: "Invalid testType" }, { corsOrigin });
        }
        const count = Number(body.questionCount || 10);
        if (!validateIntRange(count, 1, 100)) {
          return sendJson(res, 400, { error: "questionCount must be 1..100" }, { corsOrigin });
        }
        const targetExamId = body.examId || user.targetExamId;
        let pool = await db.queryPyqs({ examId: targetExamId, subject: body.subjectFilter });
        let poolNote = null;
        if (pool.length === 0 && body.subjectFilter) {
          pool = await db.queryPyqs({ subject: body.subjectFilter });
        }
        if (pool.length === 0) {
          pool = await db.queryPyqs({ examId: targetExamId });
        }
        if (pool.length === 0) {
          pool = await db.queryPyqs({});
        }
        // Select unique matching questions up to `count` without fabricating extra duplicates.
        const selectedPool = pool.slice(0, count);
        if (selectedPool.length < count) {
          poolNote = `Loaded all ${selectedPool.length} stored questions matching this track (no duplicate padding).`;
        }
        const questionIds = selectedPool.map((q) => q.id);
        const durationSeconds = body.timed === false ? 0 : questionIds.length * 60;
        const session = await db.createTestSession(studentId, {
          examId: targetExamId,
          testType,
          title: body.title || `${testType.replace("_", " ")} · ${questionIds.length} Questions`,
          questionIds,
          durationSeconds,
        });
        return sendJson(res, 201, { session, poolNote }, { corsOrigin });
      }

      if (path === "/api/tests/resumable" && req.method === "GET") {
        const sessions = await db.listResumableSessions(studentId);
        return sendJson(res, 200, { sessions }, { corsOrigin });
      }

      if (path.startsWith("/api/tests/") && req.method === "GET") {
        const parts = path.split("/");
        const sessionId = parts[3];
        const owned = await db.getTestSessionOwned(sessionId, studentId);
        if (owned.status !== 200) {
          return sendJson(res, owned.status, { error: owned.status === 403 ? "Forbidden" : "Test session not found" }, { corsOrigin });
        }
        const answers = await db.getSessionAnswers(sessionId, studentId);
        if (parts[4] === "results") {
          if (owned.session.status !== "COMPLETED") {
            return sendJson(res, 400, { error: "Test session has not been submitted yet." }, { corsOrigin });
          }
          return sendJson(res, 200, { session: owned.session, answers }, { corsOrigin });
        }
        return sendJson(res, 200, { session: owned.session, answers }, { corsOrigin });
      }

      if (path.startsWith("/api/tests/") && path.endsWith("/answer") && req.method === "POST") {
        const sessionId = path.split("/")[3];
        const owned = await db.getTestSessionOwned(sessionId, studentId);
        if (owned.status !== 200) {
          return sendJson(res, owned.status, { error: owned.status === 403 ? "Forbidden" : "Not found" }, { corsOrigin });
        }
        if (owned.session.status === "COMPLETED") {
          return sendJson(res, 409, { error: "Cannot edit answers after submission" }, { corsOrigin });
        }
        const body = await readJsonBody(req);
        if (!validateString(body.questionId, 1, 64)) {
          return sendJson(res, 400, { error: "questionId is required" }, { corsOrigin });
        }
        const pyq = await db.getPyqById(body.questionId);
        const correctAnswer = pyq ? pyq.correctIndex : Number(body.correctAnswer ?? 0);
        await db.saveTestAnswer(studentId, sessionId, {
          questionId: body.questionId,
          selectedAnswer: body.selectedAnswer,
          correctAnswer,
          markedForReview: Boolean(body.markedForReview),
          timeSpentSeconds: Number(body.timeSpentSeconds || 0),
        });
        return sendJson(res, 200, { saved: true }, { corsOrigin });
      }

      if (path.startsWith("/api/tests/") && path.endsWith("/submit") && req.method === "POST") {
        const sessionId = path.split("/")[3];
        const body = await readJsonBody(req);
        const resSubmit = await db.submitTestSession(studentId, sessionId, Number(body.remainingSeconds || 0));
        if (resSubmit.status !== 200) {
          return sendJson(res, resSubmit.status, { error: resSubmit.error || "Forbidden or not found" }, { corsOrigin });
        }
        const answers = await db.getSessionAnswers(sessionId, studentId);
        let correctBySubj = new Map();
        for (const qId of resSubmit.session.questionIds) {
          const pyq = await db.getPyqById(qId);
          const subj = pyq?.subject || "General Studies";
          const ans = answers.find((a) => (a.questionId || a.question_id) === qId);
          const wasCorrect = Boolean(ans && (ans.isCorrect || ans.is_correct));
          const cur = correctBySubj.get(subj) || { q: 0, c: 0 };
          cur.q += 1;
          if (wasCorrect) cur.c += 1;
          correctBySubj.set(subj, cur);
          if (ans && !wasCorrect && (ans.selectedAnswer ?? ans.selected_answer) !== null) {
            await db.saveMistake(studentId, {
              questionId: qId,
              lastWrongIndex: ans.selectedAnswer ?? ans.selected_answer,
              mistakeReason: "Incorrect in test session",
            });
          }
        }
        for (const [subj, counts] of correctBySubj.entries()) {
          await db.upsertTopicProgress(studentId, {
            examId: resSubmit.session.examId,
            subject: subj,
            completedTopicsDelta: counts.c > 0 ? 1 : 0,
            questionsDelta: counts.q,
            correctDelta: counts.c,
            studyTimeDelta: Math.max(30, resSubmit.session.durationSeconds - resSubmit.session.remainingSeconds),
          });
        }
        await db.unlockAchievementIfEligible(
          studentId,
          "first_sprint",
          "First Sprint Completed",
          "Completed your first evaluated practice test",
          50
        );
        return sendJson(res, 200, { session: resSubmit.session, answers }, { corsOrigin });
      }

      // --- MISTAKE BOOK ---
      if (path === "/api/mistakes" && req.method === "GET") {
        const mistakes = await db.getMistakes(studentId);
        return sendJson(res, 200, { mistakes }, { corsOrigin });
      }

      if (path === "/api/mistakes" && req.method === "POST") {
        const body = await readJsonBody(req);
        if (!validateString(body.questionId, 1, 64) || !validateIntRange(body.lastWrongIndex, 0, 10)) {
          return sendJson(res, 400, { error: "Valid questionId and lastWrongIndex required" }, { corsOrigin });
        }
        const mistake = await db.saveMistake(studentId, {
          questionId: body.questionId,
          lastWrongIndex: body.lastWrongIndex,
          mistakeReason: typeof body.mistakeReason === "string" ? body.mistakeReason.slice(0, 400) : "",
        });
        return sendJson(res, 201, { mistake }, { corsOrigin });
      }

      if (path.startsWith("/api/mistakes/") && path.endsWith("/retry") && req.method === "POST") {
        const mistakeId = path.split("/")[3];
        const body = await readJsonBody(req);
        if (!validateIntRange(body.selectedAnswer, 0, 10)) {
          return sendJson(res, 400, { error: "Valid selectedAnswer required" }, { corsOrigin });
        }
        const out = await db.retryMistake(studentId, mistakeId, body.selectedAnswer);
        if (out.status !== 200) {
          return sendJson(res, out.status, { error: out.status === 403 ? "Forbidden" : "Not found" }, { corsOrigin });
        }
        return sendJson(res, 200, out, { corsOrigin });
      }

      // --- REVISION SCHEDULE ---
      if (path === "/api/revision/due" && req.method === "GET") {
        const cards = await db.getDueRevisions(studentId);
        return sendJson(res, 200, { revisions: cards }, { corsOrigin });
      }

      if (path === "/api/revision" && req.method === "POST") {
        const body = await readJsonBody(req);
        if (!validateString(body.topic, 1, 120) || !validateString(body.subject, 1, 100) || !validateString(body.prompt, 1, 1000) || !validateString(body.answer, 1, 1500)) {
          return sendJson(res, 400, { error: "topic, subject, prompt, and answer are required" }, { corsOrigin });
        }
        const card = await db.createRevisionCard(studentId, {
          topic: body.topic.trim(),
          subject: body.subject.trim(),
          examTag: validateString(body.examTag, 1, 60) ? body.examTag.trim() : user.targetExamId.toUpperCase(),
          prompt: body.prompt.trim(),
          answer: body.answer.trim(),
          memoryTip: typeof body.memoryTip === "string" ? body.memoryTip.slice(0, 1000) : "",
        });
        return sendJson(res, 201, { revision: card }, { corsOrigin });
      }

      if (path.startsWith("/api/revision/") && path.endsWith("/confidence") && req.method === "PATCH") {
        const revisionId = path.split("/")[3];
        const body = await readJsonBody(req);
        const out = await db.updateRevisionConfidence(studentId, revisionId, body.rating);
        if (out.status !== 200) {
          return sendJson(res, out.status, { error: out.status === 403 ? "Forbidden" : "Invalid rating or card not found" }, { corsOrigin });
        }
        return sendJson(res, 200, { revision: out.revision }, { corsOrigin });
      }

      // --- ANALYTICS & ACHIEVEMENTS ---
      if (path === "/api/analytics" && req.method === "GET") {
        const [progressRows, completedSessions] = await Promise.all([
          db.getStudentProgress(studentId),
          db.listCompletedSessions(studentId),
        ]);
        const totalQuestions = progressRows.reduce((s, p) => s + (p.questionsPracticed ?? p.questions_practiced ?? 0), 0);
        const totalCorrect = progressRows.reduce((s, p) => s + (p.correctCount ?? p.correct_count ?? 0), 0);
        const studyTimeSeconds = progressRows.reduce((s, p) => s + (p.studyTimeSeconds ?? p.study_time_seconds ?? 0), 0);
        const overallAccuracy = totalQuestions > 0 ? Math.round((totalCorrect / totalQuestions) * 100) : 0;
        const weakAreas = progressRows.filter((p) => (p.masteryPercentage ?? p.mastery_percentage ?? 0) < 70);

        return sendJson(
          res,
          200,
          {
            overallAccuracy,
            totalQuestions,
            testsCompleted: completedSessions.length,
            studyTimeSeconds,
            subjectPerformance: progressRows,
            scoreHistory: completedSessions.map((s) => ({ title: s.title, accuracy: s.accuracy, score: s.score })),
            weakAreas,
          },
          { corsOrigin }
        );
      }

      if (path === "/api/achievements" && req.method === "GET") {
        const unlocked = await db.getAchievements(studentId);
        return sendJson(res, 200, { xpPoints: user.xpPoints, streakDays: user.streakDays, achievements: unlocked }, { corsOrigin });
      }

      return sendJson(res, 404, { error: "Endpoint not found" }, { corsOrigin });
    } catch (err) {
      const status = err.message === "Invalid JSON payload" || err.message === "Payload too large" ? 400 : 500;
      return sendJson(res, status, { error: status === 400 ? err.message : "Internal server error" }, { corsOrigin, sensitive });
    }
  });
}

const isMain = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;
if (isMain) {
  const db = await ExamnexDatabase.createFromEnv();
  const port = Number(process.env.PORT || 8080);
  const server = createExamnexServer({ db });
  server.listen(port, () => {
    console.log(`EXAMNEX AI backend listening on port ${port}`);
  });
}
