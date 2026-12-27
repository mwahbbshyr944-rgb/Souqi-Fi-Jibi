-- =====================================================================
-- Migration 001: Core Users, RBAC, Subscription Plans & Audit Logs
-- Souqi Fi Jeebi (سوقي في جيبي) — Wallet-Free Sudanese Marketplace
-- Currency: SDG (BIGINT, minor-free)
-- =====================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

DO $$ BEGIN
    CREATE TYPE user_role AS ENUM ('guest', 'user', 'verified_store', 'moderator', 'admin');
EXCEPTION
    WHEN duplicate_object THEN NULL;
END $$;

DO $$ BEGIN
    CREATE TYPE plan_kind AS ENUM ('subscription', 'featured', 'bump');
EXCEPTION
    WHEN duplicate_object THEN NULL;
END $$;

-- 1) Users & RBAC
CREATE TABLE IF NOT EXISTS users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    full_name       TEXT NOT NULL,
    phone           TEXT UNIQUE,
    email           TEXT UNIQUE,
    password_hash   TEXT,
    role            user_role NOT NULL DEFAULT 'user',
    permissions     TEXT[] NOT NULL DEFAULT '{}',
    -- Example permissions:
    --   payments.review, plans.manage, threads.review, audit.export, users.manage
    store_name      TEXT,
    store_bio       TEXT,
    store_verified  BOOLEAN NOT NULL DEFAULT FALSE,
    is_suspended    BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_users_role ON users (role);

-- 2) Subscription & Boost Plans (Admin-editable pricing in SDG)
CREATE TABLE IF NOT EXISTS subscription_plans (
    id              TEXT PRIMARY KEY,
    code            TEXT UNIQUE NOT NULL,
    kind            plan_kind NOT NULL,
    name_ar         TEXT NOT NULL,
    description_ar  TEXT NOT NULL DEFAULT '',
    price_sdg       BIGINT NOT NULL CHECK (price_sdg > 0),
    duration_days   INT NOT NULL DEFAULT 0 CHECK (duration_days >= 0),
    is_one_time     BOOLEAN NOT NULL DEFAULT FALSE,
    is_active       BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order      INT NOT NULL DEFAULT 0,
    updated_by      UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 3) Append-Only Audit Logs (auth events, receipt reviews, plan price changes)
CREATE TABLE IF NOT EXISTS audit_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id        UUID REFERENCES users(id) ON DELETE SET NULL,
    actor_label     TEXT NOT NULL DEFAULT 'system',
    action          TEXT NOT NULL,
    entity_type     TEXT NOT NULL,
    entity_id       TEXT NOT NULL,
    ip_address      TEXT,
    metadata_json   JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_audit_logs_created ON audit_logs (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_logs_entity ON audit_logs (entity_type, entity_id);
CREATE INDEX IF NOT EXISTS idx_audit_logs_actor ON audit_logs (actor_id, created_at DESC);
