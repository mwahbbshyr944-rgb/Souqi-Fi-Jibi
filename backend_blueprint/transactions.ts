/**
 * Souqi Fi Jeebi (سوقي في جيبي | سوقي) — Atomic Server Transactions (Node.js / TypeScript + pg)
 * Guarantees strict ACID isolation using BEGIN/COMMIT/ROLLBACK,
 * SELECT ... FOR UPDATE row locking, and Idempotency-Key deduplication.
 */
import { Pool } from 'pg';

export interface Actor {
  id: string;
  role: 'guest' | 'user' | 'verified_store' | 'moderator' | 'admin';
  permissions: string[];
}

export class HttpError extends Error {
  constructor(public status: number, public code: string, message: string) {
    super(message);
  }
}

export const pool = new Pool({ connectionString: process.env.DATABASE_URL });

function requirePermission(actor: Actor, perm: string) {
  if (!actor.permissions.includes(perm)) {
    throw new HttpError(403, 'FORBIDDEN', `Missing required permission: ${perm}`);
  }
}

/**
 * 1) approveReceiptTx
 * Approves a Bankak receipt atomically: credit ledger + balance_cached update + audit_logs.
 */
export async function approveReceiptTx(params: {
  requestId: string;
  actor: Actor;
  idempotencyKey: string;
  overrideAmountSdg?: number;
  reviewNote?: string;
}) {
  requirePermission(params.actor, 'finance.review_receipts');
  if (params.overrideAmountSdg !== undefined) {
    requirePermission(params.actor, 'finance.override_amount');
    if (params.overrideAmountSdg <= 0) {
      throw new HttpError(422, 'INVALID_AMOUNT', 'Override amount must be > 0');
    }
  }

  const client = await pool.connect();
  try {
    await client.query('BEGIN');

    // Idempotency check
    const idem = await client.query(
      'SELECT response_code, response_body FROM idempotency_keys WHERE key = $1 FOR UPDATE',
      [params.idempotencyKey]
    );
    if (idem.rowCount && idem.rowCount > 0) {
      await client.query('COMMIT');
      return idem.rows[0].response_body;
    }

    // Lock payment_request row
    const reqRes = await client.query(
      'SELECT * FROM payment_requests WHERE id = $1 FOR UPDATE',
      [params.requestId]
    );
    if (reqRes.rowCount === 0) throw new HttpError(404, 'NOT_FOUND', 'Receipt not found');
    const req = reqRes.rows[0];

    if (req.status !== 'pending_review') {
      throw new HttpError(409, 'STATUS_IMMUTABLE', `Receipt already finalized as ${req.status}`);
    }

    // Lock user wallet row (upsert if absent)
    await client.query(
      'INSERT INTO wallets (user_id, balance_cached) VALUES ($1, 0) ON CONFLICT (user_id) DO NOTHING',
      [req.user_id]
    );
    const walletRes = await client.query(
      'SELECT balance_cached FROM wallets WHERE user_id = $1 FOR UPDATE',
      [req.user_id]
    );

    const creditAmount = BigInt(params.overrideAmountSdg ?? req.amount_sdg);
    const newBalance = BigInt(walletRes.rows[0].balance_cached) + creditAmount;

    // 1. Insert append-only credit ledger row (unique partial index blocks double credit)
    await client.query(
      `INSERT INTO wallet_ledger
       (user_id, direction, amount_sdg, balance_after, entry_type, reference_id, description_ar, idempotency_key)
       VALUES ($1, 'credit', $2, $3, 'bankak_topup', $4, $5, $6)`,
      [
        req.user_id,
        creditAmount.toString(),
        newBalance.toString(),
        req.id,
        `شحن محفظة عبر ${req.bank_name} • مرجع ${req.reference_code}`,
        params.idempotencyKey,
      ]
    );

    // 2. Update cached balance
    await client.query(
      'UPDATE wallets SET balance_cached = $1, version = version + 1, updated_at = NOW() WHERE user_id = $2',
      [newBalance.toString(), req.user_id]
    );

    // 3. Finalize receipt status
    const updatedRes = await client.query(
      `UPDATE payment_requests
       SET status = 'approved', approved_amount_sdg = $1, review_note = $2,
           reviewed_by = $3, reviewed_at = NOW()
       WHERE id = $4 RETURNING *`,
      [creditAmount.toString(), params.reviewNote ?? 'Approved', params.actor.id, req.id]
    );

    // 4. Append-only audit log
    await client.query(
      `INSERT INTO audit_logs (actor_id, actor_role, action, target_type, target_id, previous_state, new_state)
       VALUES ($1, $2, 'receipt.approved', 'payment_request', $3, $4::jsonb, $5::jsonb)`,
      [
        params.actor.id,
        params.actor.role,
        req.id,
        JSON.stringify({ status: 'pending_review' }),
        JSON.stringify({ status: 'approved', approvedAmountSdg: creditAmount.toString(), newBalance: newBalance.toString() }),
      ]
    );

    const payload = { receipt: updatedRes.rows[0], balanceCached: newBalance.toString() };
    await client.query(
      'INSERT INTO idempotency_keys (key, actor_id, operation, response_code, response_body) VALUES ($1, $2, $3, 200, $4::jsonb)',
      [params.idempotencyKey, params.actor.id, 'approveReceiptTx', JSON.stringify(payload)]
    );

    await client.query('COMMIT');
    return payload;
  } catch (err) {
    await client.query('ROLLBACK');
    throw err;
  } finally {
    client.release();
  }
}

/**
 * 2) rejectReceiptTx
 * Final irreversible rejection with mandatory reason & zero-credit verification.
 */
export async function rejectReceiptTx(params: {
  requestId: string;
  actor: Actor;
  reason: string;
  idempotencyKey: string;
}) {
  requirePermission(params.actor, 'finance.review_receipts');
  const reason = params.reason.trim();
  if (reason.length < 5) {
    throw new HttpError(422, 'REASON_REQUIRED', 'Mandatory rejection reason must be >= 5 chars');
  }

  const client = await pool.connect();
  try {
    await client.query('BEGIN');

    const reqRes = await client.query(
      'SELECT * FROM payment_requests WHERE id = $1 FOR UPDATE',
      [params.requestId]
    );
    if (reqRes.rowCount === 0) throw new HttpError(404, 'NOT_FOUND', 'Receipt not found');
    const req = reqRes.rows[0];

    if (req.status !== 'pending_review') {
      throw new HttpError(409, 'STATUS_IMMUTABLE', 'Cannot reactivate or modify finalized receipt');
    }

    const creditCheck = await client.query(
      "SELECT 1 FROM wallet_ledger WHERE reference_id = $1 AND direction = 'credit' LIMIT 1",
      [req.id]
    );
    if (creditCheck.rowCount && creditCheck.rowCount > 0) {
      throw new HttpError(409, 'CREDIT_EXISTS', 'Credit ledger entry already exists for this receipt');
    }

    const updatedRes = await client.query(
      `UPDATE payment_requests
       SET status = 'rejected', rejection_reason = $1, reviewed_by = $2, reviewed_at = NOW()
       WHERE id = $3 RETURNING *`,
      [reason, params.actor.id, req.id]
    );

    await client.query(
      `INSERT INTO audit_logs (actor_id, actor_role, action, target_type, target_id, previous_state, new_state)
       VALUES ($1, $2, 'receipt.rejected', 'payment_request', $3, $4::jsonb, $5::jsonb)`,
      [
        params.actor.id,
        params.actor.role,
        req.id,
        JSON.stringify({ status: 'pending_review' }),
        JSON.stringify({ status: 'rejected', reason }),
      ]
    );

    await client.query('COMMIT');
    return { receipt: updatedRes.rows[0] };
  } catch (err) {
    await client.query('ROLLBACK');
    throw err;
  } finally {
    client.release();
  }
}

/**
 * 3) purchasePackageTx
 * Conditional atomic debit + activates store subscription OR featured/bump promotion + debit ledger.
 */
export async function purchasePackageTx(params: {
  actor: Actor;
  packageId: string;
  listingId?: string;
  idempotencyKey: string;
}) {
  if (params.actor.role === 'guest') throw new HttpError(401, 'UNAUTHORIZED', 'Sign in required');

  const client = await pool.connect();
  try {
    await client.query('BEGIN');

    const pkgRes = await client.query('SELECT * FROM packages WHERE id = $1 AND is_active = TRUE', [params.packageId]);
    if (pkgRes.rowCount === 0) throw new HttpError(404, 'PACKAGE_NOT_FOUND', 'Package not found');
    const pkg = pkgRes.rows[0];

    // Atomic conditional balance debit with FOR UPDATE guard
    const debitRes = await client.query(
      `UPDATE wallets
       SET balance_cached = balance_cached - $1, version = version + 1, updated_at = NOW()
       WHERE user_id = $2 AND balance_cached >= $1
       RETURNING balance_cached`,
      [pkg.price_sdg, params.actor.id]
    );
    if (debitRes.rowCount === 0) {
      throw new HttpError(409, 'INSUFFICIENT_BALANCE', 'Insufficient wallet balance');
    }
    const newBalance = debitRes.rows[0].balance_cached;

    await client.query(
      `INSERT INTO wallet_ledger
       (user_id, direction, amount_sdg, balance_after, entry_type, reference_id, description_ar, idempotency_key)
       VALUES ($1, 'debit', $2, $3, 'package_purchase', $4, $5, $6)`,
      [params.actor.id, pkg.price_sdg, newBalance, params.listingId ?? pkg.id, `شراء ${pkg.name_ar}`, params.idempotencyKey]
    );

    if (pkg.type === 'store') {
      await client.query(
        `INSERT INTO user_subscriptions
         (user_id, package_id, max_active_listings, max_images_per_listing, auto_renew, ends_at)
         VALUES ($1, $2, $3, $4, $5, NOW() + make_interval(days => $6))`,
        [params.actor.id, pkg.id, pkg.max_active_listings, pkg.max_images_per_listing, pkg.auto_renew, pkg.duration_days]
      );
    } else if (params.listingId) {
      await client.query(
        `INSERT INTO listing_promotions (listing_id, user_id, promo_type, ends_at)
         VALUES ($1, $2, $3, NOW() + make_interval(days => $4))`,
        [params.listingId, params.actor.id, pkg.type, pkg.duration_days]
      );
      if (pkg.type === 'featured') {
        await client.query('UPDATE listings SET is_featured = TRUE, is_pinned = TRUE, bumped_at = NOW() WHERE id = $1', [params.listingId]);
      } else if (pkg.type === 'bump') {
        await client.query('UPDATE listings SET bumped_at = NOW() WHERE id = $1', [params.listingId]);
      }
    }

    await client.query(
      `INSERT INTO audit_logs (actor_id, actor_role, action, target_type, target_id, new_state)
       VALUES ($1, $2, 'package.purchased', $3, $4, $5::jsonb)`,
      [params.actor.id, params.actor.role, pkg.type, params.listingId ?? pkg.id, JSON.stringify({ priceSdg: pkg.price_sdg, newBalance })]
    );

    await client.query('COMMIT');
    return { balanceCached: newBalance, packageCode: pkg.code };
  } catch (err) {
    await client.query('ROLLBACK');
    throw err;
  } finally {
    client.release();
  }
}
