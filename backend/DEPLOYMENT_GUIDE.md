# EXAMNEX AI Backend — PostgreSQL & Production Deployment Guide

## 1. Prerequisites
- Node.js 22+
- PostgreSQL 15+ (managed RDS / Cloud SQL / Neon / Supabase / self-hosted)
- Reverse proxy with TLS 1.3 (Nginx, Caddy, Cloud Run, or Load Balancer)
- Server-side Gemini API key from Google AI Studio (for `/api/ai/teacher` and `/api/pyq/import`)

## 2. Database Initialization
Provision a PostgreSQL database and run the schema + starter seed files in order:
```bash
psql "$DATABASE_URL" -f db/schema.sql
psql "$DATABASE_URL" -f db/seed.sql
```

## 3. Environment Variables (`.env`)
Copy `.env.example` to `.env` on the server host or set secret manager environment variables:
- `NODE_ENV=production`
- `PORT=8080`
- `DATABASE_URL=postgres://<user>:<password>@<host>:5432/examnex_ai`
- `JWT_SECRET=<at least 32 random bytes, e.g. openssl rand -hex 32>`
- `ALLOWED_ORIGINS=https://your-app-origin.example.com`
- `GOOGLE_CLIENT_ID=<your-web-oauth-client-id.apps.googleusercontent.com>`
- `GEMINI_API_KEY=<server-side Gemini API key — NEVER put inside Android APK>`
- `GEMINI_MODEL=gemini-3.8-flash`

## 4. Install & Run
```bash
npm install --omit=dev
npm start
```
Or build and run via Docker:
```bash
docker build -t examnex-backend .
docker run -d -p 8080:8080 --env-file .env examnex-backend
```

## 5. Connecting the Android App
Set the `EXAMNEX_API_BASE_URL` environment variable in your build/CI or Secrets panel before compiling the Android APK:
- Android `BuildConfig.EXAMNEX_API_BASE_URL` defaults to empty (`""`), which uses Firebase Auth + Cloud Firestore + Firebase AI Logic directly.
- When `EXAMNEX_API_BASE_URL` is configured (HTTPS required for production), Email Auth, Password Reset, Email Verification, AI Teacher proxy, PYQ import, and PostgreSQL persistence routes automatically target this backend.

## 6. Automated Backups & Retention
Schedule daily encrypted backups with `pg_dump`:
```bash
0 2 * * * pg_dump --format=custom --no-owner "$DATABASE_URL" | gzip > /var/backups/examnex/examnex_$(date +\%F).dump.gz
```
Retain daily backups for 14 days and weekly backups for 90 days; periodically test restore into a staging database.
