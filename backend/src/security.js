import crypto from "node:crypto";

const EPHEMERAL_FALLBACK_SECRET = crypto.randomBytes(32).toString("hex");

function getJwtSecret() {
  return process.env.JWT_SECRET && process.env.JWT_SECRET.trim().length >= 16
    ? process.env.JWT_SECRET.trim()
    : EPHEMERAL_FALLBACK_SECRET;
}

export async function hashPassword(password) {
  if (typeof password !== "string" || password.length < 8 || password.length > 128) {
    throw new Error("Password must be 8-128 characters.");
  }
  const salt = crypto.randomBytes(16).toString("hex");
  const derived = await new Promise((resolve, reject) => {
    crypto.scrypt(password, salt, 64, (err, key) => {
      if (err) reject(err);
      else resolve(key.toString("hex"));
    });
  });
  return `scrypt:${salt}:${derived}`;
}

export async function verifyPassword(password, storedHash) {
  if (typeof password !== "string" || typeof storedHash !== "string") return false;
  const parts = storedHash.split(":");
  if (parts.length !== 3 || parts[0] !== "scrypt") return false;
  const [, salt, expectedHex] = parts;
  const derivedHex = await new Promise((resolve, reject) => {
    crypto.scrypt(password, salt, 64, (err, key) => {
      if (err) reject(err);
      else resolve(key.toString("hex"));
    });
  });
  const a = Buffer.from(derivedHex, "hex");
  const b = Buffer.from(expectedHex, "hex");
  if (a.length !== b.length) return false;
  return crypto.timingSafeEqual(a, b);
}

function base64UrlEncode(input) {
  return Buffer.from(input).toString("base64url");
}

function base64UrlDecode(input) {
  return Buffer.from(input, "base64url").toString("utf8");
}

export function signAuthToken(user, ttlSeconds = 60 * 60 * 24 * 7) {
  const nowSec = Math.floor(Date.now() / 1000);
  const jti = crypto.randomUUID();
  const header = base64UrlEncode(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const payload = base64UrlEncode(
    JSON.stringify({
      sub: user.id,
      email: user.email,
      jti,
      iat: nowSec,
      exp: nowSec + ttlSeconds,
    })
  );
  const signingInput = `${header}.${payload}`;
  const sig = crypto
    .createHmac("sha256", getJwtSecret())
    .update(signingInput)
    .digest("base64url");
  return { token: `${signingInput}.${sig}`, jti, exp: nowSec + ttlSeconds };
}

export function verifyAuthToken(token) {
  if (typeof token !== "string") return null;
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  const [header, payload, signature] = parts;
  const signingInput = `${header}.${payload}`;
  const expectedSig = crypto
    .createHmac("sha256", getJwtSecret())
    .update(signingInput)
    .digest("base64url");
  const a = Buffer.from(signature);
  const b = Buffer.from(expectedSig);
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) return null;
  try {
    const claims = JSON.parse(base64UrlDecode(payload));
    const nowSec = Math.floor(Date.now() / 1000);
    if (!claims.sub || !claims.jti || typeof claims.exp !== "number" || claims.exp <= nowSec) {
      return null;
    }
    return claims;
  } catch {
    return null;
  }
}

export class SlidingWindowRateLimiter {
  constructor({ windowMs = 60_000, maxRequests = 60 } = {}) {
    this.windowMs = windowMs;
    this.maxRequests = maxRequests;
    this.hits = new Map();
  }

  check(key) {
    const now = Date.now();
    const cutoff = now - this.windowMs;
    const list = (this.hits.get(key) || []).filter((ts) => ts > cutoff);
    if (list.length >= this.maxRequests) {
      this.hits.set(key, list);
      return { allowed: false, remaining: 0 };
    }
    list.push(now);
    this.hits.set(key, list);
    return { allowed: true, remaining: this.maxRequests - list.length };
  }
}

export function validateEmail(email) {
  return (
    typeof email === "string" &&
    email.length >= 5 &&
    email.length <= 160 &&
    /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())
  );
}

export function validateString(val, min = 1, max = 200) {
  return typeof val === "string" && val.trim().length >= min && val.trim().length <= max;
}

export function validateIntRange(val, min, max) {
  return Number.isInteger(val) && val >= min && val <= max;
}

export function computePyqContentHash(examId, questionText) {
  const normalized = `${String(examId || "").trim().toLowerCase()}|${String(questionText || "")
    .trim()
    .toLowerCase()
    .replace(/\s+/g, " ")
    .slice(0, 240)}`;
  return crypto.createHash("sha256").update(normalized).digest("hex");
}

export function buildSecurityHeaders({ corsOrigin = null, sensitive = false } = {}) {
  const headers = {
    "Content-Type": "application/json; charset=utf-8",
    "X-Content-Type-Options": "nosniff",
    "X-Frame-Options": "DENY",
    "Referrer-Policy": "no-referrer",
    "Strict-Transport-Security": "max-age=31536000; includeSubDomains",
  };
  if (sensitive) {
    headers["Cache-Control"] = "no-store";
    headers["Pragma"] = "no-cache";
  }
  if (corsOrigin) {
    headers["Access-Control-Allow-Origin"] = corsOrigin;
    headers["Vary"] = "Origin";
    headers["Access-Control-Allow-Headers"] = "Authorization, Content-Type";
    headers["Access-Control-Allow-Methods"] = "GET, POST, PUT, PATCH, DELETE, OPTIONS";
  }
  return headers;
}

export function resolveCorsOrigin(requestOrigin) {
  if (!requestOrigin) return null;
  const allowed = (process.env.ALLOWED_ORIGINS || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);
  if (allowed.includes(requestOrigin)) {
    return requestOrigin;
  }
  return null;
}

export async function verifyGoogleIdTokenOnline(idToken) {
  if (typeof idToken !== "string" || idToken.trim().length < 20) {
    throw new Error("Invalid Google ID token format.");
  }
  const url = `https://oauth2.googleapis.com/tokeninfo?id_token=${encodeURIComponent(idToken)}`;
  const res = await fetch(url);
  if (!res.ok) {
    throw new Error("Google ID token verification failed.");
  }
  const payload = await res.json();
  const expectedAud = process.env.GOOGLE_CLIENT_ID;
  if (expectedAud && payload.aud && payload.aud !== expectedAud) {
    throw new Error("Google token audience mismatch.");
  }
  if (!payload.sub || !payload.email || payload.email_verified !== "true") {
    throw new Error("Verified Google email is required.");
  }
  return {
    googleSub: payload.sub,
    email: payload.email.toLowerCase(),
    name: payload.name || payload.email.split("@")[0],
    photoUrl: payload.picture || null,
  };
}
