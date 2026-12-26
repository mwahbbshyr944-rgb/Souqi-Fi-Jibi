package com.example.data.model

object BlueprintDocs {
    val schemaSql = """
-- PostgreSQL 16+ Schema & Immutability Triggers (سوقي في جيبي | SOUQI FI JEEBI)
CREATE TYPE user_role AS ENUM ('guest','user','verified_store','moderator','admin');
CREATE TYPE payment_status AS ENUM ('pending_review','approved','rejected');
CREATE TYPE ledger_direction AS ENUM ('credit','debit');

CREATE TABLE payment_requests (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID NOT NULL REFERENCES users(id),
  bank_name TEXT NOT NULL,
  reference_code TEXT UNIQUE NOT NULL,
  amount_sdg BIGINT NOT NULL CHECK (amount_sdg >= 1000),
  approved_amount_sdg BIGINT,
  receipt_sha256 TEXT UNIQUE NOT NULL,
  status payment_status NOT NULL DEFAULT 'pending_review',
  rejection_reason TEXT,
  reviewed_by UUID REFERENCES users(id),
  idempotency_key TEXT UNIQUE NOT NULL,
  CHECK (status <> 'rejected' OR char_length(COALESCE(rejection_reason,'')) >= 5)
);

CREATE UNIQUE INDEX idx_single_credit_per_receipt
  ON wallet_ledger (reference_id)
  WHERE direction = 'credit' AND entry_type = 'bankak_topup';

-- Trigger: block ANY modification after approved / rejected
CREATE OR REPLACE FUNCTION prevent_payment_status_change()
RETURNS TRIGGER AS $$
BEGIN
  IF OLD.status IN ('approved','rejected') THEN
    RAISE EXCEPTION 'IMMUTABLE_PAYMENT_REQUEST: %', OLD.id
      USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_payment_requests_immutable
BEFORE UPDATE OR DELETE ON payment_requests
FOR EACH ROW EXECUTE FUNCTION prevent_payment_status_change();

-- Append-Only Trigger on audit_logs & wallet_ledger
CREATE TRIGGER trg_audit_logs_append_only
BEFORE UPDATE OR DELETE ON audit_logs
FOR EACH ROW EXECUTE FUNCTION forbid_append_only_mutation();
""".trimIndent()

    val atomicTxCode = """
// approveReceiptTx (BEGIN/COMMIT/ROLLBACK + FOR UPDATE)
await client.query('BEGIN');
const idem = await client.query(
  'SELECT response_body FROM idempotency_keys WHERE key=$1 FOR UPDATE', [key]);
const req = (await client.query(
  'SELECT * FROM payment_requests WHERE id=$1 FOR UPDATE', [requestId])).rows[0];
if (req.status !== 'pending_review') throw new HttpError(409, 'STATUS_IMMUTABLE');

const wallet = (await client.query(
  'SELECT balance_cached FROM wallets WHERE user_id=$1 FOR UPDATE', [req.user_id])).rows[0];
const newBalance = BigInt(wallet.balance_cached) + BigInt(finalAmount);

await client.query('INSERT INTO wallet_ledger (... direction=credit ...)');
await client.query('UPDATE wallets SET balance_cached=$1 WHERE user_id=$2', [newBalance, req.user_id]);
await client.query('UPDATE payment_requests SET status=approved WHERE id=$1', [req.id]);
await client.query('INSERT INTO audit_logs (action=receipt.approved ...)');
await client.query('COMMIT');

// rejectReceiptTx: verifies NO credit row + mandatory reason >= 5 chars
// purchasePackageTx: UPDATE wallets SET balance = balance - price WHERE balance >= price
""".trimIndent()

    val apiEndpoints = listOf(
        Triple("GET", "/api/v1/wallet", "200, 401, 500 • رصيد المحفظة بالـ SDG"),
        Triple("GET", "/api/v1/wallet/ledger", "200, 401, 500 • كشف الحركات Append-Only"),
        Triple("POST", "/api/v1/payments/receipts", "201, 409, 422, 429 • إنشاء طلب pending_review"),
        Triple("POST", "/api/v1/payments/receipts/:id/upload", "200, 404, 422 • رفع مضغوط لـ S3 + SHA-256"),
        Triple("GET", "/api/v1/packages", "200 • باقات التمييز والرفع والمتاجر"),
        Triple("POST", "/api/v1/packages/purchase", "201, 409, 422 • خصم ذري وتفعيل فوري"),
        Triple("GET", "/api/v1/admin/payments/receipts", "200, 403 • طابور المراجعة المالية"),
        Triple("POST", "/api/v1/admin/payments/receipts/:id/approve", "200, 403, 409 • approveReceiptTx"),
        Triple("POST", "/api/v1/admin/payments/receipts/:id/reject", "200, 403, 409, 422 • rejectReceiptTx"),
        Triple("GET", "/api/v1/admin/audit-logs/export", "200, 403 • تصدير CSV (audit.export)"),
    )
}
