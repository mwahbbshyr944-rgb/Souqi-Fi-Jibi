-- =====================================================================
-- Souqi Fi Jeebi (سوقي في جيبي | سوقي) — Sudanese Classifieds & Wallet-First Marketplace
-- PostgreSQL 16+ Production Schema + Immutable Guards + Append-Only Logs
-- Currency: SDG (Sudanese Pound) stored in minor-free BIGINT units
-- =====================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1) Users & RBAC
CREATE TYPE user_role AS ENUM ('guest', 'user', 'verified_store', 'moderator', 'admin');

CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    full_name       TEXT NOT NULL,
    phone           TEXT UNIQUE NOT NULL,
    password_hash   TEXT NOT NULL,
    role            user_role NOT NULL DEFAULT 'user',
    permissions     TEXT[] NOT NULL DEFAULT '{}', -- e.g. finance.review_receipts, finance.override_amount, audit.export
    store_name      TEXT,
    store_bio       TEXT,
    store_verified  BOOLEAN NOT NULL DEFAULT FALSE,
    is_suspended    BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 2) Hierarchical Categories
CREATE TABLE categories (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    parent_id   UUID REFERENCES categories(id) ON DELETE SET NULL,
    slug        TEXT UNIQUE NOT NULL,
    name_ar     TEXT NOT NULL,
    sort_order  INT NOT NULL DEFAULT 0,
    is_active   BOOLEAN NOT NULL DEFAULT TRUE
);

-- 3) Sudanese Locations (State / City / Neighborhood)
CREATE TABLE locations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    state_ar        TEXT NOT NULL,
    city_ar         TEXT NOT NULL,
    neighborhood_ar TEXT NOT NULL,
    UNIQUE (state_ar, city_ar, neighborhood_ar)
);

-- 4) Listings
CREATE TYPE listing_status AS ENUM ('draft', 'pending', 'active', 'sold', 'expired', 'rejected');

CREATE TABLE listings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    seller_id       UUID NOT NULL REFERENCES users(id),
    category_id     UUID NOT NULL REFERENCES categories(id),
    location_id     UUID NOT NULL REFERENCES locations(id),
    title           TEXT NOT NULL CHECK (char_length(title) >= 5),
    description     TEXT NOT NULL DEFAULT '',
    price_sdg       BIGINT NOT NULL CHECK (price_sdg >= 0),
    negotiable      BOOLEAN NOT NULL DEFAULT TRUE,
    condition_ar    TEXT NOT NULL DEFAULT 'مستعمل',
    status          listing_status NOT NULL DEFAULT 'active',
    is_featured     BOOLEAN NOT NULL DEFAULT FALSE,
    is_pinned       BOOLEAN NOT NULL DEFAULT FALSE,
    duplicate_hash  TEXT NOT NULL,
    view_count      INT NOT NULL DEFAULT 0,
    bumped_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at      TIMESTAMPTZ NOT NULL DEFAULT (NOW() + INTERVAL '30 days'),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_listings_feed ON listings (status, is_pinned DESC, is_featured DESC, bumped_at DESC);
CREATE INDEX idx_listings_seller ON listings (seller_id, status);
CREATE INDEX idx_listings_dup_hash ON listings (seller_id, duplicate_hash);

-- 5) Listing Images (S3-Compatible Object Storage Metadata)
CREATE TABLE listing_images (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id          UUID NOT NULL REFERENCES listings(id) ON DELETE CASCADE,
    s3_key              TEXT NOT NULL,
    sort_order          INT NOT NULL DEFAULT 0,
    is_cover            BOOLEAN NOT NULL DEFAULT FALSE,
    original_size_kb    INT NOT NULL,
    compressed_size_kb  INT NOT NULL,
    sha256_hash         TEXT NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE UNIQUE INDEX idx_listing_single_cover ON listing_images (listing_id) WHERE is_cover = TRUE;

-- 6) Conversations & 7) Messages (WebSockets + REST)
CREATE TABLE conversations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id      UUID NOT NULL REFERENCES listings(id),
    buyer_id        UUID NOT NULL REFERENCES users(id),
    seller_id       UUID NOT NULL REFERENCES users(id),
    last_message_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (listing_id, buyer_id)
);

CREATE TABLE messages (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    sender_id       UUID NOT NULL REFERENCES users(id),
    body            TEXT NOT NULL,
    offer_price_sdg BIGINT CHECK (offer_price_sdg IS NULL OR offer_price_sdg > 0),
    read_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_messages_conv ON messages (conversation_id, created_at ASC);

-- 8) Monetization Packages
CREATE TYPE package_type AS ENUM ('featured', 'bump', 'store', 'banner');

CREATE TABLE packages (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    TEXT UNIQUE NOT NULL,
    type                    package_type NOT NULL,
    name_ar                 TEXT NOT NULL,
    price_sdg               BIGINT NOT NULL CHECK (price_sdg > 0),
    duration_days           INT NOT NULL CHECK (duration_days > 0),
    max_active_listings     INT NOT NULL DEFAULT 0,
    max_images_per_listing  INT NOT NULL DEFAULT 6,
    auto_renew              BOOLEAN NOT NULL DEFAULT FALSE,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE
);

-- 9) Wallets (Cached Balance updated ONLY inside atomic ledger transactions)
CREATE TABLE wallets (
    user_id         UUID PRIMARY KEY REFERENCES users(id),
    balance_cached  BIGINT NOT NULL DEFAULT 0 CHECK (balance_cached >= 0),
    currency        TEXT NOT NULL DEFAULT 'SDG' CHECK (currency = 'SDG'),
    version         BIGINT NOT NULL DEFAULT 0,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 10) Idempotency Keys
CREATE TABLE idempotency_keys (
    key             TEXT PRIMARY KEY,
    actor_id        UUID NOT NULL REFERENCES users(id),
    operation       TEXT NOT NULL,
    response_code   INT NOT NULL,
    response_body   JSONB NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 11) Payment Requests (Bankak / Fawry / Aman local receipts)
CREATE TYPE payment_status AS ENUM ('pending_review', 'approved', 'rejected');

CREATE TABLE payment_requests (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             UUID NOT NULL REFERENCES users(id),
    bank_name           TEXT NOT NULL,
    account_hint        TEXT NOT NULL,
    reference_code      TEXT UNIQUE NOT NULL,
    amount_sdg          BIGINT NOT NULL CHECK (amount_sdg >= 1000),
    approved_amount_sdg BIGINT CHECK (approved_amount_sdg IS NULL OR approved_amount_sdg > 0),
    receipt_s3_key      TEXT NOT NULL,
    receipt_sha256      TEXT UNIQUE NOT NULL,
    status              payment_status NOT NULL DEFAULT 'pending_review',
    rejection_reason    TEXT,
    review_note         TEXT,
    reviewed_by         UUID REFERENCES users(id),
    reviewed_at         TIMESTAMPTZ,
    idempotency_key     TEXT UNIQUE NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (status <> 'rejected' OR char_length(COALESCE(rejection_reason, '')) >= 5)
);
CREATE INDEX idx_payment_requests_queue ON payment_requests (status, created_at ASC);

-- 12) Append-Only Wallet Ledger
CREATE TYPE ledger_direction AS ENUM ('credit', 'debit');

CREATE TABLE wallet_ledger (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id),
    direction       ledger_direction NOT NULL,
    amount_sdg      BIGINT NOT NULL CHECK (amount_sdg > 0),
    balance_after   BIGINT NOT NULL CHECK (balance_after >= 0),
    entry_type      TEXT NOT NULL,
    reference_id    UUID NOT NULL,
    description_ar  TEXT NOT NULL,
    idempotency_key TEXT UNIQUE NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE UNIQUE INDEX idx_single_credit_per_receipt
    ON wallet_ledger (reference_id)
    WHERE direction = 'credit' AND entry_type = 'bankak_topup';

-- 13) User Subscriptions & 14) Listing Promotions
CREATE TABLE user_subscriptions (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                 UUID NOT NULL REFERENCES users(id),
    package_id              UUID NOT NULL REFERENCES packages(id),
    max_active_listings     INT NOT NULL,
    max_images_per_listing  INT NOT NULL,
    auto_renew              BOOLEAN NOT NULL DEFAULT FALSE,
    status                  TEXT NOT NULL DEFAULT 'active',
    starts_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ends_at                 TIMESTAMPTZ NOT NULL
);

CREATE TABLE listing_promotions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id  UUID NOT NULL REFERENCES listings(id),
    user_id     UUID NOT NULL REFERENCES users(id),
    promo_type  package_type NOT NULL,
    starts_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ends_at     TIMESTAMPTZ NOT NULL,
    is_active   BOOLEAN NOT NULL DEFAULT TRUE
);

-- 15) Reports
CREATE TABLE reports (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id      UUID NOT NULL REFERENCES listings(id),
    reporter_id     UUID REFERENCES users(id),
    reason_ar       TEXT NOT NULL,
    status          TEXT NOT NULL DEFAULT 'open',
    resolved_by     UUID REFERENCES users(id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 16) Append-Only Audit Logs
CREATE TABLE audit_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id        UUID NOT NULL REFERENCES users(id),
    actor_role      user_role NOT NULL,
    action          TEXT NOT NULL,
    target_type     TEXT NOT NULL,
    target_id       TEXT NOT NULL,
    previous_state  JSONB,
    new_state       JSONB,
    ip_address      INET,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_audit_logs_created ON audit_logs (created_at DESC);

-- =====================================================================
-- IMMUTABILITY TRIGGERS (CRITICAL FINANCIAL SAFETY)
-- =====================================================================

-- Prevent ANY status or amount change once a payment_request leaves pending_review
CREATE OR REPLACE FUNCTION prevent_payment_status_change()
RETURNS TRIGGER AS $$
BEGIN
    IF OLD.status IN ('approved', 'rejected') THEN
        RAISE EXCEPTION 'IMMUTABLE_PAYMENT_REQUEST: cannot modify receipt % after terminal status %', OLD.id, OLD.status
            USING ERRCODE = '23514';
    END IF;
    IF NEW.status = 'rejected' AND char_length(COALESCE(trim(NEW.rejection_reason), '')) < 5 THEN
        RAISE EXCEPTION 'REJECTION_REASON_REQUIRED: mandatory rejection reason missing'
            USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_payment_requests_immutable
BEFORE UPDATE OR DELETE ON payment_requests
FOR EACH ROW EXECUTE FUNCTION prevent_payment_status_change();

-- Enforce strictly Append-Only on audit_logs and wallet_ledger
CREATE OR REPLACE FUNCTION forbid_append_only_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'APPEND_ONLY_VIOLATION: table % forbids % operations', TG_TABLE_NAME, TG_OP
        USING ERRCODE = '23514';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_logs_append_only
BEFORE UPDATE OR DELETE ON audit_logs
FOR EACH ROW EXECUTE FUNCTION forbid_append_only_mutation();

CREATE TRIGGER trg_wallet_ledger_append_only
BEFORE UPDATE OR DELETE ON wallet_ledger
FOR EACH ROW EXECUTE FUNCTION forbid_append_only_mutation();
