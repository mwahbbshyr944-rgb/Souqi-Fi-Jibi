-- =====================================================================
-- Migration 002: Subscriptions, Listing Boosts, Payment Requests & Idempotency
-- Zero wallet tables. Zero hardcoded bank accounts or WhatsApp links.
-- Unique (payment_channel, reference_number) prevents receipt reuse.
-- =====================================================================

DO $$ BEGIN
    CREATE TYPE payment_status AS ENUM ('pending_review', 'approved', 'rejected');
EXCEPTION
    WHEN duplicate_object THEN NULL;
END $$;

DO $$ BEGIN
    CREATE TYPE subscription_status AS ENUM ('active', 'expired', 'cancelled');
EXCEPTION
    WHEN duplicate_object THEN NULL;
END $$;

DO $$ BEGIN
    CREATE TYPE boost_kind AS ENUM ('featured', 'bump');
EXCEPTION
    WHEN duplicate_object THEN NULL;
END $$;

-- 1) Idempotency Keys (protects payment submissions & notification dispatches)
CREATE TABLE IF NOT EXISTS idempotency_keys (
    idempotency_key TEXT PRIMARY KEY,
    scope           TEXT NOT NULL,
    actor_id        UUID REFERENCES users(id) ON DELETE SET NULL,
    response_status INT NOT NULL,
    response_body   JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_idempotency_scope_created
    ON idempotency_keys (scope, created_at DESC);

-- 2) Payment Requests (receipts submitted inside the user's private thread)
-- Approved payment channels only: بنك الخرطوم / ماي كاشي / برافو
CREATE TABLE IF NOT EXISTS payment_requests (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             UUID NOT NULL REFERENCES users(id),
    plan_id             TEXT NOT NULL REFERENCES subscription_plans(id),
    target_listing_id   UUID,
    payment_channel     TEXT NOT NULL CHECK (
                            payment_channel IN ('بنك الخرطوم', 'ماي كاشي', 'برافو')
                        ),
    reference_number    TEXT NOT NULL CHECK (char_length(trim(reference_number)) >= 4),
    amount_sdg          BIGINT NOT NULL CHECK (amount_sdg > 0),
    receipt_image_key   TEXT NOT NULL,
    receipt_sha256      TEXT,
    idempotency_key     TEXT UNIQUE NOT NULL,
    status              payment_status NOT NULL DEFAULT 'pending_review',
    rejection_reason    TEXT,
    reviewer_id         UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at         TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_channel_reference UNIQUE (payment_channel, reference_number),
    CONSTRAINT chk_rejection_reason CHECK (
        status <> 'rejected' OR char_length(trim(COALESCE(rejection_reason, ''))) >= 5
    )
);

CREATE INDEX IF NOT EXISTS idx_payment_requests_user
    ON payment_requests (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_payment_requests_status
    ON payment_requests (status, created_at ASC);

-- 3) User Subscriptions (activated ONLY upon admin approval)
CREATE TABLE IF NOT EXISTS subscriptions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             UUID NOT NULL REFERENCES users(id),
    plan_id             TEXT NOT NULL REFERENCES subscription_plans(id),
    payment_request_id  UUID UNIQUE NOT NULL REFERENCES payment_requests(id),
    status              subscription_status NOT NULL DEFAULT 'active',
    starts_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at          TIMESTAMPTZ NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_subscriptions_user_active
    ON subscriptions (user_id, status, expires_at DESC);

-- 4) Listing Boosts (Featured 7 days or Bump once)
CREATE TABLE IF NOT EXISTS listing_boosts (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             UUID NOT NULL REFERENCES users(id),
    listing_id          UUID NOT NULL,
    plan_id             TEXT NOT NULL REFERENCES subscription_plans(id),
    payment_request_id  UUID UNIQUE NOT NULL REFERENCES payment_requests(id),
    kind                boost_kind NOT NULL,
    starts_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at          TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_listing_boosts_listing
    ON listing_boosts (listing_id, kind, expires_at DESC);
