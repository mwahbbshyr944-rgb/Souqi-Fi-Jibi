-- =====================================================================
-- Migration 003: Private Subscription Chat Threads & Deduped Notifications
-- One strictly isolated thread per user_id replacing WhatsApp.
-- =====================================================================

DO $$ BEGIN
    CREATE TYPE chat_sender_role AS ENUM ('user', 'admin', 'system');
EXCEPTION
    WHEN duplicate_object THEN NULL;
END $$;

DO $$ BEGIN
    CREATE TYPE notification_event_type AS ENUM (
        'payment_submitted',
        'payment_approved',
        'payment_rejected',
        'admin_reply'
    );
EXCEPTION
    WHEN duplicate_object THEN NULL;
END $$;

-- 1) Private Chat Threads (one thread per user)
CREATE TABLE IF NOT EXISTS chat_threads (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID UNIQUE NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    subject_ar      TEXT NOT NULL DEFAULT 'دردشة الاشتراك والإشعارات',
    is_closed       BOOLEAN NOT NULL DEFAULT FALSE,
    last_message_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_chat_threads_last_msg
    ON chat_threads (last_message_at DESC);

-- 2) Chat Messages inside a Private Thread
CREATE TABLE IF NOT EXISTS chat_messages (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    thread_id           UUID NOT NULL REFERENCES chat_threads(id) ON DELETE CASCADE,
    sender_id           UUID REFERENCES users(id) ON DELETE SET NULL,
    sender_role         chat_sender_role NOT NULL,
    payment_request_id  UUID REFERENCES payment_requests(id) ON DELETE SET NULL,
    status_badge        TEXT CHECK (
                            status_badge IS NULL OR status_badge IN ('pending_review', 'approved', 'rejected')
                        ),
    body                TEXT NOT NULL,
    attachment_key      TEXT,
    dedup_key           TEXT UNIQUE,
    is_read_by_user     BOOLEAN NOT NULL DEFAULT FALSE,
    is_read_by_admin    BOOLEAN NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_chat_messages_thread
    ON chat_messages (thread_id, created_at ASC);

-- 3) Notification Deliveries (strict dedup_key prevents duplicate event sends)
CREATE TABLE IF NOT EXISTS notification_deliveries (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    dedup_key           TEXT UNIQUE NOT NULL,
    idempotency_key     TEXT,
    user_id             UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    thread_id           UUID NOT NULL REFERENCES chat_threads(id) ON DELETE CASCADE,
    payment_request_id  UUID REFERENCES payment_requests(id) ON DELETE SET NULL,
    event_type          notification_event_type NOT NULL,
    chat_message_id     UUID REFERENCES chat_messages(id) ON DELETE SET NULL,
    payload_json        JSONB NOT NULL DEFAULT '{}'::jsonb,
    delivered_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_notif_deliveries_user
    ON notification_deliveries (user_id, delivered_at DESC);
