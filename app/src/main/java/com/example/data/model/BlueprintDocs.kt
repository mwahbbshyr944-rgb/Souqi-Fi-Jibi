package com.example.data.model

object BlueprintDocs {
    val schemaSql = """
-- PostgreSQL 16+ Migrations (backend_blueprint/migrations/001..004)
-- الجداول: users, subscription_plans, subscriptions, listing_boosts,
--   payment_requests, chat_threads, chat_messages,
--   notification_deliveries, idempotency_keys, audit_logs

CREATE TABLE payment_requests (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID NOT NULL REFERENCES users(id),
  plan_id TEXT NOT NULL REFERENCES subscription_plans(id),
  payment_channel TEXT NOT NULL CHECK (
    payment_channel IN ('بنك الخرطوم','ماي كاشي','برافو')
  ),
  reference_number TEXT NOT NULL,
  amount_sdg BIGINT NOT NULL CHECK (amount_sdg > 0),
  receipt_image_key TEXT NOT NULL,
  idempotency_key TEXT UNIQUE NOT NULL,
  status payment_status NOT NULL DEFAULT 'pending_review',
  rejection_reason TEXT,
  CONSTRAINT uq_channel_reference UNIQUE (payment_channel, reference_number)
);

-- Trigger: منع تعديل أو حذف الإيصالات النهائية (مقبول / مرفوض)
CREATE TRIGGER trg_prevent_final_receipt_mutation
  BEFORE UPDATE OR DELETE ON payment_requests
  FOR EACH ROW EXECUTE FUNCTION prevent_final_receipt_mutation();

-- جدول منع تكرار إشعارات الدردشة
CREATE TABLE notification_deliveries (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  dedup_key TEXT UNIQUE NOT NULL,
  user_id UUID NOT NULL REFERENCES users(id),
  thread_id UUID NOT NULL REFERENCES chat_threads(id),
  event_type notification_event_type NOT NULL,
  delivered_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
""".trimIndent()

    val atomicTxCode = """
// src/db.ts — Centralized PostgreSQL pool reading process.env.DATABASE_URL
// src/transactions.ts — Wallet-Free Atomic Transactions

// 1) submitPaymentRequestTx:
//    - Checks idempotency_keys (Idempotency-Key header)
//    - Checks UNIQUE (payment_channel, reference_number) -> 409
//    - Auto-creates private chat_threads row per user_id
//    - Sends deduped status message (dedup_key = payment:{id}:submitted)

// 2) approvePaymentRequestTx:
//    - Locks payment_requests FOR UPDATE
//    - Updates status='approved' (guarded by trg_prevent_final_receipt_mutation)
//    - Inserts active subscriptions OR listing_boosts row
//    - Sends deduped notification (dedup_key = payment:{id}:approved)
//    - Appends immutable audit_logs record

// 3) rejectPaymentRequestTx:
//    - Requires rejection_reason >= 5 chars (422)
//    - Sends deduped notification (dedup_key = payment:{id}:rejected)
//    - Appends immutable audit_logs record
""".trimIndent()

    val apiEndpoints = listOf(
        Triple("GET", "/api/v1/plans", "200 • الباقات والخدمات المعتمدة (SDG)"),
        Triple("POST", "/api/v1/admin/setup", "201, 403, 409 • إعداد أول مدير عبر env code"),
        Triple("POST", "/api/v1/admin/login", "200, 401 • JWT + HttpOnly Cookie + audit_logs"),
        Triple("POST", "/api/v1/admin/refresh", "200, 401 • تدوير وتجديد الجلسة"),
        Triple("POST", "/api/v1/admin/logout", "200 • إبطال الجلسة ومسح الكوكي"),
        Triple("GET", "/api/v1/my/chat-thread", "200, 401 • غرفة المستخدم الخاصة المعزولة"),
        Triple("POST", "/api/v1/payment-requests", "201, 409, 422 • Idempotency-Key + منع تكرار المرجع"),
        Triple("GET", "/api/v1/admin/chat-threads", "200, 403 • قائمة الغرف للمراجعة (RBAC)"),
        Triple("POST", "/api/v1/admin/payment-requests/:id/approve", "200, 403, 409 • تفعيل الاشتراك/التمييز"),
        Triple("POST", "/api/v1/admin/payment-requests/:id/reject", "200, 403, 409, 422 • رفض مع سبب إلزامي"),
        Triple("PATCH", "/api/v1/admin/plans/:id", "200, 403 • تعديل التسعير من الإعدادات"),
        Triple("GET", "/api/v1/admin/audit-logs/export", "200, 403 • تصدير CSV لسجل التدقيق"),
    )
}
