# Security Summary

**Reviewed Files**: 28 (Android repositories, ViewModels, UI screens, backup/manifest configs, `firestore.rules`, `firestore.test.js`, Node.js backend API/database layer, PostgreSQL schema, and test suites)
**Issues Resolved**: 4

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Missing Ownership Check on PYQ Verification | `backend/src/server.js`, `backend/src/db.js` | `server.js:749`, `db.js:849-870` | `PATCH /api/pyq/:id/verify` only checked that the caller was signed in, allowing any authenticated student to overwrite badges on curated catalog questions (`q1`–`q12`) or another student's imported questions. | High | Fixed | Passed the signed-in `studentId` into `verifyPyqQuestion()` and enforced `created_by_user_id === studentId` (returning HTTP `403 Forbidden` when missing or mismatched in both PostgreSQL and in-memory modes). |
| Cloud Backup Exposure of Persisted Auth Store | `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml` | `backup_rules.xml:9`, `data_extraction_rules.xml:8,11` | Android AutoBackup and device-transfer configs lacked a rule excluding DataStore preferences, allowing local session tokens (`examnex_session_prefs.preferences_pb`) to be included in external backups. | Medium | Fixed | Excluded `<exclude domain="file" path="datastore"/>` from `<full-backup-content>`, `<cloud-backup>`, and `<device-transfer>`. |
| Unbounded Grounding Fields in Firestore Rules | `firestore.rules` | `134-136` | `isValidAiMessage` accepted `citations`, `searchQueries`, and `webSearchUsed` without type or array size checks, and client writes needed strict matching against rule bounds. | Medium | Fixed | Added `list`/`size() <= 8` (`citations`), `list`/`size() <= 6` (`searchQueries`), and `bool` (`webSearchUsed`) validation to `isValidAiMessage`, and enforced `http://`/`https://` URL filtering plus strict length/hash clamping in `ExamnexRepository.kt`. |
| Unverified Cross-Mode Field Parity & Role Casing | `app/src/main/java/com/example/data/remote/FirestoreModels.kt`, `app/src/main/java/com/example/data/repository/ExamnexRepository.kt` | `FirestoreModels.kt` (`FirestoreAiMessage`), `ExamnexRepository.kt:482,579` | Default `role` in `FirestoreAiMessage` was lowercase `"assistant"` while `firestore.rules` requires `"ASSISTANT"`; empty `contentHash` or long strings could trigger client write rejections under strict rules. | Low | Fixed | Aligned default `role` to `"ASSISTANT"` and added deterministic SHA-256 fallback and field clamping prior to Firestore writes. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| API Keys & Credentials | `.env.example`, `backend/src/server.js:199-249`, `app/src` | Private secrets (`GEMINI_API_KEY`, `JWT_SECRET`, `DATABASE_URL`) stay on the server or in environment configuration; Android client code has zero hardcoded API keys or private certificates, uses Firebase AI Logic + App Check for Gemini calls, and passes all repository secret scans cleanly. |
| Authentication & Session Handling | `app/src/main/java/com/example/data/remote/FirebaseAuthClient.kt`, `backend/src/server.js` | Google Sign-In uses Jetpack `CredentialManager` (`GetSignInWithGoogleOption`) exclusively with zero `signInAnonymously()` usage; backend endpoints validate signed JWTs, check token revocation on logout, and enforce email/password hashing with per-user salts. |
| Database Queries | `backend/src/db.js`, `backend/db/schema.sql` | PostgreSQL queries use parameterized placeholders (`$1`, `$2`, ...) throughout `ExamnexDatabase`; no string-interpolated SQL statements exist. |
| Firestore User Isolation & Anti-Tampering | `firestore.rules:162-285` | Default-deny top-level match blocks all unauthenticated access; every user subcollection requires `request.auth.uid == userId`, new profiles must start with zero XP/tests/questions/streak, `createdAt` is immutable, and `COMPLETED` test sessions cannot be modified after submission. |
| URL & Citation Filtering | `app/src/main/java/com/example/data/repository/ExamnexRepository.kt`, `backend/src/server.js:173-195` | Google Search grounding citations are filtered strictly to `http://` and `https://` links with validated titles and domains, never fabricated or rendered as raw HTML. |

## PoC Verification

### Unauthorized PYQ Badge Tampering (`PATCH /api/pyq/:id/verify`)

#### Summary
| Field | Value |
|---|---|
| Issue Type | Missing Ownership Check on Protected Mutation |
| Impact | High |
| Affected File | `backend/src/server.js:745-759`, `backend/src/db.js:849-870` |
| Test Scenario | User Bob (`bobToken`) sends `PATCH /api/pyq/<aliceImportedId>/verify` and `PATCH /api/pyq/q1/verify` with `{ "badge": "VERIFIED_PYQ" }` |

#### How It Was Fixed
`server.js` now passes the authenticated `studentId` to `db.verifyPyqQuestion(questionId, requestedBadge, studentId)`, which verifies `created_by_user_id === studentId` (in PostgreSQL) and `q.createdByUserId === studentId` (in memory) before updating the badge. Because curated catalog questions (`q1`–`q12`) have `createdByUserId = null` and another user's uploads belong to a different `studentId`, both attempts are rejected with HTTP `403`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `PATCH /api/pyq/:id/verify` arrives with Bob's valid Bearer JWT at `backend/src/server.js:745-749` | `studentId` resolves to Bob's account ID and enters `db.verifyPyqQuestion(questionId, requestedBadge, studentId)` |
| 2 | `db.verifyPyqQuestion` fetches the target question and compares `created_by_user_id` / `q.createdByUserId` against `studentId` at `backend/src/db.js:856,866` | Ownership check fails for Alice's imported question (`aliceId !== bobId`) and for catalog question `q1` (`null !== bobId`), returning `{ status: 403 }` |
| 3 | `server.js:750-757` maps `out.status === 403` to JSON error response | **Handled Safely (`403 Forbidden`, verified in `backend/test/api.test.js` 8/8 passing)** |

#### Conclusion
**Fix Verified** - Only the original uploader of an imported PYQ can modify its verification badge, blocking cross-user and catalog tampering.

---

### Oversized or Unbounded Firestore AI Grounding & PYQ Payloads

#### Summary
| Field | Value |
|---|---|
| Issue Type | Unbounded Client Write / Schema Bypass |
| Impact | Medium |
| Affected File | `firestore.rules:134-159`, `app/src/main/java/com/example/data/repository/ExamnexRepository.kt:482-620` |
| Test Scenario | Authenticated user attempts to write an `ai_messages` document with 9 citations or 7 search queries, or an `imported_pyqs` document with a short `< 16` character `contentHash` |

#### How It Was Fixed
`isValidAiMessage` in `firestore.rules` now enforces bounded list sizes and boolean types on grounding metadata alongside `isValidImportedPyq` length/hash rules, and `ExamnexRepository` filters non-HTTP(S) links, clamps lengths, and computes deterministic SHA-256 hashes before sending writes.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Signed-in client attempts write to `/users/{uid}/ai_messages/{id}` or `/users/{uid}/imported_pyqs/{id}` | Request reaches Firestore security rules evaluation |
| 2 | `isValidAiMessage` (`firestore.rules:134-136`) and `isValidImportedPyq` (`firestore.rules:157`) evaluate array sizes, types, and `contentHash.size() >= 16` | Oversized citation/query arrays and invalid short hashes fail rule predicates |
| 3 | Firestore rejects the write with `PERMISSION_DENIED` | **Handled Safely (verified in `firestore.test.js` 5/5 passing against Firestore Emulator)** |

#### Conclusion
**Fix Verified** - Invalid or oversized AI chat grounding metadata and malformed PYQ imports are rejected both client-side before serialization and server-side by deployed Firestore rules.
