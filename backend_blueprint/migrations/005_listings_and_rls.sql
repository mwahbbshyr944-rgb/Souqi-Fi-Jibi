-- =====================================================================
-- Migration 005: Listings Table, Case-Insensitive Reference Guard,
-- and Supabase-Ready Row Level Security (RLS)
--
-- Compatible with both Supabase PostgreSQL (roles: anon, authenticated)
-- and standalone PostgreSQL 16 (Docker/self-hosted).
-- =====================================================================

-- 1) Listings table (marketplace ads in SDG, owner-scoped to users)
CREATE TABLE IF NOT EXISTS listings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title           TEXT NOT NULL CHECK (char_length(trim(title)) >= 3),
    description     TEXT NOT NULL DEFAULT '',
    category        TEXT NOT NULL,
    city            TEXT NOT NULL DEFAULT '',
    price_sdg       BIGINT NOT NULL CHECK (price_sdg >= 0),
    condition       TEXT NOT NULL DEFAULT 'used',
    status          TEXT NOT NULL DEFAULT 'active' CHECK (
                        status IN ('draft', 'active', 'sold', 'paused', 'archived')
                    ),
    is_featured     BOOLEAN NOT NULL DEFAULT FALSE,
    featured_until  TIMESTAMPTZ,
    bumped_at       TIMESTAMPTZ,
    media_keys      TEXT[] NOT NULL DEFAULT '{}',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_listings_status_rank
    ON listings (status, is_featured DESC, bumped_at DESC NULLS LAST, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_listings_user
    ON listings (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_listings_category
    ON listings (category, status);

-- Attach FK from listing_boosts.listing_id -> listings.id when absent
DO $$ BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_listing_boosts_listing'
    ) THEN
        ALTER TABLE listing_boosts
            ADD CONSTRAINT fk_listing_boosts_listing
            FOREIGN KEY (listing_id) REFERENCES listings(id) ON DELETE CASCADE
            NOT VALID;
    END IF;
END $$;

DO $$ BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_payment_requests_listing'
    ) THEN
        ALTER TABLE payment_requests
            ADD CONSTRAINT fk_payment_requests_listing
            FOREIGN KEY (target_listing_id) REFERENCES listings(id) ON DELETE SET NULL
            NOT VALID;
    END IF;
END $$;

-- 2) Case-insensitive & trimmed unique index guarding reference_number reuse per channel
CREATE UNIQUE INDEX IF NOT EXISTS uq_channel_reference_ci
    ON payment_requests (payment_channel, lower(btrim(reference_number)));

-- 3) Enable Row Level Security (RLS) on all 11 application tables.
--    Because all mutations and sensitive reads run exclusively through the
--    authenticated backend API (backend_blueprint/src/server.ts), default-deny
--    RLS blocks direct public/PostgREST access to private & financial records.
ALTER TABLE users                   ENABLE ROW LEVEL SECURITY;
ALTER TABLE subscription_plans      ENABLE ROW LEVEL SECURITY;
ALTER TABLE subscriptions           ENABLE ROW LEVEL SECURITY;
ALTER TABLE listings                ENABLE ROW LEVEL SECURITY;
ALTER TABLE listing_boosts          ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_requests        ENABLE ROW LEVEL SECURITY;
ALTER TABLE chat_threads            ENABLE ROW LEVEL SECURITY;
ALTER TABLE chat_messages           ENABLE ROW LEVEL SECURITY;
ALTER TABLE notification_deliveries ENABLE ROW LEVEL SECURITY;
ALTER TABLE idempotency_keys        ENABLE ROW LEVEL SECURITY;
ALTER TABLE audit_logs              ENABLE ROW LEVEL SECURITY;

-- Public read-only catalog policies (safe non-PII data)
DROP POLICY IF EXISTS policy_plans_public_read ON subscription_plans;
CREATE POLICY policy_plans_public_read
    ON subscription_plans
    FOR SELECT
    USING (is_active = TRUE);

DROP POLICY IF EXISTS policy_listings_public_read ON listings;
CREATE POLICY policy_listings_public_read
    ON listings
    FOR SELECT
    USING (status = 'active');

-- Explicitly restrict Supabase public roles (anon / authenticated) when present
-- so sensitive tables are accessible strictly via the backend API / service connection.
DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        REVOKE ALL ON TABLE
            users,
            subscriptions,
            listing_boosts,
            payment_requests,
            chat_threads,
            chat_messages,
            notification_deliveries,
            idempotency_keys,
            audit_logs
        FROM anon;
        REVOKE INSERT, UPDATE, DELETE ON TABLE subscription_plans, listings FROM anon;
        GRANT SELECT ON TABLE subscription_plans, listings TO anon;
    END IF;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
        REVOKE ALL ON TABLE
            users,
            subscriptions,
            listing_boosts,
            payment_requests,
            chat_threads,
            chat_messages,
            notification_deliveries,
            idempotency_keys,
            audit_logs
        FROM authenticated;
        REVOKE INSERT, UPDATE, DELETE ON TABLE subscription_plans, listings FROM authenticated;
        GRANT SELECT ON TABLE subscription_plans, listings TO authenticated;
    END IF;
END $$;
