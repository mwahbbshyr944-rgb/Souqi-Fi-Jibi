/**
 * Souqi Fi Jeebi (سوقي في جيبي | سوقي) — REST API + WebSocket Server
 * Preserves all /api/v1/... endpoints, RBAC checks, Idempotency-Key enforcement,
 * and atomic transactions (approveReceiptTx, rejectReceiptTx, purchasePackageTx).
 */
import 'dotenv/config';
import http from 'http';
import crypto from 'crypto';
import express, { NextFunction, Request, Response } from 'express';
import cors from 'cors';
import rateLimit from 'express-rate-limit';
import { WebSocketServer, WebSocket } from 'ws';
import {
  Actor,
  HttpError,
  approveReceiptTx,
  pool,
  purchasePackageTx,
  rejectReceiptTx,
} from './transactions';

interface AuthedRequest extends Request {
  actor?: Actor;
}

const app = express();
app.use(cors({ origin: process.env.CORS_ORIGIN || '*' }));
app.use(express.json({ limit: '5mb' }));

const limiter = rateLimit({
  windowMs: 60_000,
  max: 120,
  standardHeaders: true,
  legacyHeaders: false,
  message: { code: 'RATE_LIMITED', message: 'Too many requests (429)' },
});
app.use('/api/v1', limiter);

// WebSocket setup for realtime chat & receipt status notifications
const server = http.createServer(app);
const wss = new WebSocketServer({ server, path: '/ws' });

function broadcastEvent(event: string, payload: Record<string, unknown>) {
  const frame = JSON.stringify({ event, payload, ts: new Date().toISOString() });
  wss.clients.forEach((client) => {
    if (client.readyState === WebSocket.OPEN) {
      client.send(frame);
    }
  });
}

// Placeholder JWT/header auth adapter (replace with verified JWT strategy in production)
function resolveActor(req: AuthedRequest, _res: Response, next: NextFunction) {
  const userId = req.header('x-user-id');
  const role = (req.header('x-user-role') || 'guest') as Actor['role'];
  const permsHeader = req.header('x-user-permissions') || '';
  if (!userId || role === 'guest') {
    req.actor = undefined;
    return next();
  }
  req.actor = {
    id: userId,
    role,
    permissions: permsHeader
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean),
  };
  next();
}

function requireAuth(req: AuthedRequest): Actor {
  if (!req.actor) throw new HttpError(401, 'UNAUTHORIZED', 'Authentication required');
  return req.actor;
}

function requirePermission(actor: Actor, perm: string) {
  if (!actor.permissions.includes(perm)) {
    throw new HttpError(403, 'FORBIDDEN', `Missing required permission: ${perm}`);
  }
}

function requireIdempotencyKey(req: Request): string {
  const key = req.header('idempotency-key')?.trim();
  if (!key || key.length < 6) {
    throw new HttpError(400, 'MISSING_IDEMPOTENCY_KEY', 'Idempotency-Key header is required');
  }
  return key;
}

app.use('/api/v1', resolveActor);

const asyncHandler =
  (fn: (req: AuthedRequest, res: Response) => Promise<void>) =>
  (req: AuthedRequest, res: Response, next: NextFunction) => {
    Promise.resolve(fn(req, res)).catch(next);
  };

app.get('/health', (_req, res) => {
  res.json({ status: 'ok', service: 'souqi-fi-jeebi-api', currency: 'SDG' });
});

// 1) Wallet & Ledger
app.get(
  '/api/v1/wallet',
  asyncHandler(async (req, res) => {
    const actor = requireAuth(req);
    const result = await pool.query(
      'SELECT user_id, balance_cached, currency, updated_at FROM wallets WHERE user_id = $1',
      [actor.id]
    );
    res.json(
      result.rows[0] ?? {
        user_id: actor.id,
        balance_cached: '0',
        currency: 'SDG',
      }
    );
  })
);

app.get(
  '/api/v1/wallet/ledger',
  asyncHandler(async (req, res) => {
    const actor = requireAuth(req);
    const limit = Math.min(Number(req.query.limit || 50), 200);
    const result = await pool.query(
      'SELECT * FROM wallet_ledger WHERE user_id = $1 ORDER BY created_at DESC LIMIT $2',
      [actor.id, limit]
    );
    res.json({ items: result.rows });
  })
);

// 2) Payment Receipts (Bankak / Fawry / Aman)
app.post(
  '/api/v1/payments/receipts',
  asyncHandler(async (req, res) => {
    const actor = requireAuth(req);
    const idemKey = requireIdempotencyKey(req);
    const { bankName, accountHint, referenceCode, amountSdg, receiptSha256, receiptS3Key } = req.body;
    const cleanRef = String(referenceCode || '').trim().toUpperCase();
    const amount = Number(amountSdg || 0);
    if (cleanRef.length < 5 || amount < 1000) {
      throw new HttpError(422, 'VALIDATION_ERROR', 'Valid referenceCode and amountSdg >= 1000 required');
    }
    const sha256 =
      receiptSha256 ||
      crypto.createHash('sha256').update(`${cleanRef}|${amount}|${bankName}`).digest('hex').slice(0, 32);

    const inserted = await pool.query(
      `INSERT INTO payment_requests
       (user_id, bank_name, account_hint, reference_code, amount_sdg, receipt_s3_key, receipt_sha256, status, idempotency_key)
       VALUES ($1, $2, $3, $4, $5, $6, $7, 'pending_review', $8)
       RETURNING *`,
      [
        actor.id,
        String(bankName || 'بنكك (بنك الخرطوم)'),
        String(accountHint || ''),
        cleanRef,
        amount,
        String(receiptS3Key || 'pending_upload'),
        sha256,
        idemKey,
      ]
    );
    broadcastEvent('receipt.submitted', { id: inserted.rows[0].id, referenceCode: cleanRef });
    res.status(201).json({ receipt: inserted.rows[0] });
  })
);

app.post(
  '/api/v1/payments/receipts/:id/upload',
  asyncHandler(async (req, res) => {
    const actor = requireAuth(req);
    const receiptId = String(req.params.id);
    const { receiptS3Key, receiptSha256 } = req.body;
    if (!receiptS3Key || !receiptSha256) {
      throw new HttpError(422, 'VALIDATION_ERROR', 'receiptS3Key and receiptSha256 required');
    }
    const result = await pool.query(
      `UPDATE payment_requests
       SET receipt_s3_key = $1, receipt_sha256 = $2
       WHERE id = $3 AND user_id = $4 AND status = 'pending_review'
       RETURNING *`,
      [receiptS3Key, receiptSha256, receiptId, actor.id]
    );
    if (result.rowCount === 0) throw new HttpError(404, 'NOT_FOUND', 'Pending receipt not found');
    res.json({ receipt: result.rows[0] });
  })
);

// 3) Packages & Purchase
app.get(
  '/api/v1/packages',
  asyncHandler(async (_req, res) => {
    const result = await pool.query('SELECT * FROM packages WHERE is_active = TRUE ORDER BY price_sdg ASC');
    res.json({ items: result.rows });
  })
);

app.post(
  '/api/v1/packages/purchase',
  asyncHandler(async (req, res) => {
    const actor = requireAuth(req);
    const idempotencyKey = requireIdempotencyKey(req);
    const { packageId, listingId } = req.body;
    const payload = await purchasePackageTx({ actor, packageId, listingId, idempotencyKey });
    res.status(201).json(payload);
  })
);

// 4) Admin Financial Review & Audit Logs
app.get(
  '/api/v1/admin/payments/receipts',
  asyncHandler(async (req, res) => {
    const actor = requireAuth(req);
    requirePermission(actor, 'finance.review_receipts');
    const status = req.query.status ? String(req.query.status) : null;
    const result = status
      ? await pool.query('SELECT * FROM payment_requests WHERE status = $1 ORDER BY created_at DESC', [status])
      : await pool.query('SELECT * FROM payment_requests ORDER BY created_at DESC');
    res.json({ items: result.rows });
  })
);

app.post(
  '/api/v1/admin/payments/receipts/:id/approve',
  asyncHandler(async (req, res) => {
    const actor = requireAuth(req);
    const idempotencyKey = requireIdempotencyKey(req);
    const requestId = String(req.params.id);
    const payload = await approveReceiptTx({
      requestId,
      actor,
      idempotencyKey,
      overrideAmountSdg: req.body.overrideAmountSdg,
      reviewNote: req.body.reviewNote,
    });
    broadcastEvent('receipt.approved', { id: requestId, balanceCached: payload.balanceCached });
    res.json(payload);
  })
);

app.post(
  '/api/v1/admin/payments/receipts/:id/reject',
  asyncHandler(async (req, res) => {
    const actor = requireAuth(req);
    const idempotencyKey = requireIdempotencyKey(req);
    const requestId = String(req.params.id);
    const payload = await rejectReceiptTx({
      requestId,
      actor,
      reason: String(req.body.reason || ''),
      idempotencyKey,
    });
    broadcastEvent('receipt.rejected', { id: requestId });
    res.json(payload);
  })
);

app.get(
  '/api/v1/admin/audit-logs',
  asyncHandler(async (req, res) => {
    const actor = requireAuth(req);
    if (actor.role !== 'admin') throw new HttpError(403, 'FORBIDDEN', 'Admin access required');
    const result = await pool.query('SELECT * FROM audit_logs ORDER BY created_at DESC LIMIT 500');
    res.json({ items: result.rows });
  })
);

app.get(
  '/api/v1/admin/audit-logs/export',
  asyncHandler(async (req, res) => {
    const actor = requireAuth(req);
    requirePermission(actor, 'audit.export');
    const result = await pool.query('SELECT * FROM audit_logs ORDER BY created_at DESC');
    const header = 'id,created_at,actor_id,actor_role,action,target_type,target_id';
    const lines = result.rows.map((r) =>
      [r.id, r.created_at?.toISOString?.() ?? r.created_at, r.actor_id, r.actor_role, r.action, r.target_type, r.target_id]
        .map((v) => `"${String(v ?? '').replace(/"/g, '""')}"`)
        .join(',')
    );
    res.setHeader('Content-Type', 'text/csv; charset=utf-8');
    res.setHeader('Content-Disposition', 'attachment; filename="souqi_audit_logs.csv"');
    res.send([header, ...lines].join('\n'));
  })
);

// Centralized Error Handler (maps Pg unique/check codes cleanly)
app.use((err: any, _req: Request, res: Response, _next: NextFunction) => {
  if (err instanceof HttpError) {
    res.status(err.status).json({ code: err.code, message: err.message });
    return;
  }
  if (err?.code === '23505') {
    res.status(409).json({ code: 'CONFLICT', message: 'Duplicate key violation' });
    return;
  }
  if (err?.code === '23514') {
    res.status(409).json({ code: 'CONSTRAINT_OR_TRIGGER', message: err.message });
    return;
  }
  console.error(err);
  res.status(500).json({ code: 'INTERNAL_ERROR', message: 'Transaction rolled back' });
});

const PORT = Number(process.env.PORT || 4000);
server.listen(PORT, () => {
  console.log(`Souqi Fi Jeebi (سوقي في جيبي) API & WS listening on :${PORT}`);
});
