-- EXAMNEX AI — PostgreSQL Schema (Phase 2 + Phase 4 Production Upgrade)

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TABLE IF NOT EXISTS exam_tracks (
    id VARCHAR(40) PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    full_name VARCHAR(200) NOT NULL,
    category_group VARCHAR(60) NOT NULL,
    difficulty VARCHAR(30) NOT NULL,
    duration_label VARCHAR(80) NOT NULL,
    total_marks VARCHAR(80) NOT NULL,
    negative_marking VARCHAR(160) NOT NULL,
    marks_per_correct NUMERIC(6,2) NOT NULL DEFAULT 1.00,
    negative_mark_per_wrong NUMERIC(6,2) NOT NULL DEFAULT 0.00,
    is_pattern_verified BOOLEAN NOT NULL DEFAULT TRUE,
    pattern_summary TEXT NOT NULL,
    subjects JSONB NOT NULL DEFAULT '[]'::jsonb,
    syllabus JSONB NOT NULL DEFAULT '{}'::jsonb,
    pyq_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL,
    email VARCHAR(160) NOT NULL UNIQUE,
    password_hash TEXT,
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    google_sub VARCHAR(128) UNIQUE,
    profile_image TEXT,
    preferred_language VARCHAR(16) NOT NULL DEFAULT 'ENGLISH' CHECK (preferred_language IN ('ENGLISH', 'TAMIL')),
    target_exam_id VARCHAR(40) NOT NULL REFERENCES exam_tracks(id) DEFAULT 'tnpsc',
    daily_study_goal_questions INTEGER NOT NULL DEFAULT 30 CHECK (daily_study_goal_questions BETWEEN 5 AND 200),
    daily_study_goal_minutes INTEGER NOT NULL DEFAULT 90 CHECK (daily_study_goal_minutes BETWEEN 10 AND 600),
    study_bio VARCHAR(400) NOT NULL DEFAULT '',
    streak_days INTEGER NOT NULL DEFAULT 0 CHECK (streak_days >= 0),
    xp_points INTEGER NOT NULL DEFAULT 0 CHECK (xp_points >= 0),
    last_activity_date DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS pyq_papers (
    id VARCHAR(64) PRIMARY KEY,
    exam_id VARCHAR(40) NOT NULL REFERENCES exam_tracks(id),
    year INTEGER NOT NULL,
    subject VARCHAR(100) NOT NULL,
    topic VARCHAR(120) NOT NULL,
    subtopic VARCHAR(120) NOT NULL DEFAULT '',
    difficulty VARCHAR(24) NOT NULL,
    verification_status VARCHAR(32) NOT NULL CHECK (verification_status IN ('VERIFIED_PYQ', 'AI_PRACTICE', 'UNVERIFIED')),
    question_en TEXT NOT NULL,
    question_ta TEXT NOT NULL,
    options JSONB NOT NULL,
    correct_index INTEGER NOT NULL CHECK (correct_index >= 0),
    explanation TEXT NOT NULL,
    frequency_count INTEGER NOT NULL DEFAULT 1,
    source VARCHAR(160) NOT NULL,
    content_hash VARCHAR(64) UNIQUE,
    created_by_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS pyq_imports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    exam_id VARCHAR(40) NOT NULL REFERENCES exam_tracks(id),
    file_name VARCHAR(200) NOT NULL,
    mime_type VARCHAR(100) NOT NULL DEFAULT 'text/plain',
    extraction_method VARCHAR(64) NOT NULL,
    imported_count INTEGER NOT NULL DEFAULT 0 CHECK (imported_count >= 0),
    duplicate_count INTEGER NOT NULL DEFAULT 0 CHECK (duplicate_count >= 0),
    skipped_count INTEGER NOT NULL DEFAULT 0 CHECK (skipped_count >= 0),
    notes TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS student_progress (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    exam_id VARCHAR(40) NOT NULL REFERENCES exam_tracks(id),
    subject VARCHAR(100) NOT NULL,
    completed_topics INTEGER NOT NULL DEFAULT 0 CHECK (completed_topics >= 0),
    mastery_percentage INTEGER NOT NULL DEFAULT 0 CHECK (mastery_percentage BETWEEN 0 AND 100),
    questions_practiced INTEGER NOT NULL DEFAULT 0 CHECK (questions_practiced >= 0),
    correct_count INTEGER NOT NULL DEFAULT 0 CHECK (correct_count >= 0),
    study_time_seconds INTEGER NOT NULL DEFAULT 0 CHECK (study_time_seconds >= 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (student_id, exam_id, subject)
);

CREATE TABLE IF NOT EXISTS test_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    exam_id VARCHAR(40) NOT NULL REFERENCES exam_tracks(id),
    test_type VARCHAR(32) NOT NULL CHECK (test_type IN ('DAILY_TRAINING', 'WEEKLY_TEST', 'MONTHLY_MOCK')),
    title VARCHAR(160) NOT NULL,
    question_ids JSONB NOT NULL,
    duration_seconds INTEGER NOT NULL DEFAULT 0,
    remaining_seconds INTEGER NOT NULL DEFAULT 0,
    start_time TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completion_time TIMESTAMPTZ,
    score INTEGER NOT NULL DEFAULT 0,
    net_score_x100 INTEGER NOT NULL DEFAULT 0,
    penalty_deducted_x100 INTEGER NOT NULL DEFAULT 0,
    pattern_verified BOOLEAN NOT NULL DEFAULT FALSE,
    accuracy INTEGER NOT NULL DEFAULT 0 CHECK (accuracy BETWEEN 0 AND 100),
    status VARCHAR(24) NOT NULL DEFAULT 'IN_PROGRESS' CHECK (status IN ('IN_PROGRESS', 'COMPLETED'))
);

CREATE TABLE IF NOT EXISTS test_answers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES test_sessions(id) ON DELETE CASCADE,
    student_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    question_id VARCHAR(64) NOT NULL,
    selected_answer INTEGER,
    correct_answer INTEGER NOT NULL,
    is_correct BOOLEAN NOT NULL DEFAULT FALSE,
    marked_for_review BOOLEAN NOT NULL DEFAULT FALSE,
    time_spent_seconds INTEGER NOT NULL DEFAULT 0,
    answered_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (session_id, question_id)
);

CREATE TABLE IF NOT EXISTS mistake_book (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    question_id VARCHAR(64) NOT NULL REFERENCES pyq_papers(id),
    last_wrong_index INTEGER NOT NULL,
    mistake_count INTEGER NOT NULL DEFAULT 1 CHECK (mistake_count >= 1),
    mistake_reason VARCHAR(400) NOT NULL DEFAULT '',
    last_incorrect_attempt TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    mastery_status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE' CHECK (mastery_status IN ('ACTIVE', 'RESOLVED')),
    UNIQUE (student_id, question_id)
);

CREATE TABLE IF NOT EXISTS revision_schedule (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    topic VARCHAR(120) NOT NULL,
    subject VARCHAR(100) NOT NULL,
    exam_tag VARCHAR(60) NOT NULL,
    prompt TEXT NOT NULL,
    answer TEXT NOT NULL,
    memory_tip TEXT NOT NULL DEFAULT '',
    review_date TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    review_interval_days INTEGER NOT NULL DEFAULT 1,
    confidence_score INTEGER NOT NULL DEFAULT 0 CHECK (confidence_score BETWEEN 0 AND 100),
    last_rating VARCHAR(16) CHECK (last_rating IN ('AGAIN', 'HARD', 'GOOD', 'EASY'))
);

CREATE TABLE IF NOT EXISTS achievements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    achievement_key VARCHAR(64) NOT NULL,
    title VARCHAR(100) NOT NULL,
    subtitle VARCHAR(240) NOT NULL,
    unlock_date TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    xp_earned INTEGER NOT NULL DEFAULT 0,
    UNIQUE (student_id, achievement_key)
);

CREATE TABLE IF NOT EXISTS ai_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role VARCHAR(16) NOT NULL CHECK (role IN ('USER', 'ASSISTANT')),
    content TEXT NOT NULL,
    tag VARCHAR(120),
    exam_id VARCHAR(40) NOT NULL DEFAULT 'tnpsc',
    language VARCHAR(16) NOT NULL DEFAULT 'ENGLISH' CHECK (language IN ('ENGLISH', 'TAMIL')),
    is_error BOOLEAN NOT NULL DEFAULT FALSE,
    citations JSONB NOT NULL DEFAULT '[]'::jsonb,
    search_queries JSONB NOT NULL DEFAULT '[]'::jsonb,
    web_search_used BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS email_verification_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash TEXT NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    verified_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash TEXT NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS revoked_tokens (
    jti VARCHAR(128) PRIMARY KEY,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_student_progress_student ON student_progress(student_id);
CREATE INDEX IF NOT EXISTS idx_test_sessions_student ON test_sessions(student_id, status);
CREATE INDEX IF NOT EXISTS idx_test_answers_session ON test_answers(session_id);
CREATE INDEX IF NOT EXISTS idx_mistake_book_student ON mistake_book(student_id, mastery_status);
CREATE INDEX IF NOT EXISTS idx_revision_schedule_student ON revision_schedule(student_id, review_date);
CREATE INDEX IF NOT EXISTS idx_pyq_exam_year ON pyq_papers(exam_id, year);
CREATE INDEX IF NOT EXISTS idx_pyq_content_hash ON pyq_papers(content_hash);
CREATE INDEX IF NOT EXISTS idx_ai_messages_student ON ai_messages(student_id, created_at);
