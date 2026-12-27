/**
 * Souqi Fi Jeebi (سوقي في جيبي) — Admin Review & RBAC Routes
 *   POST /api/admin/payments/:id/review   (approve / reject with Idempotency-Key)
 *   GET  /api/admin/chat-threads
 *   GET  /api/admin/audit-logs
 */
import { Router, type NextFunction, type Response } from 'express';
import type { AuthActor } from '../auth';
import { query } from '../db';
import {
  requirePermission,
  requireRole,
  type AuthenticatedRequest,
  type RequestActor,
} from '../middleware/auth';
import {
  HttpError,
  approvePaymentRequestTx,
  rejectPaymentRequestTx,
} from '../transactions';

export const adminRouter = Router();

adminRouter.use(requireRole('admin', 'moderator'));

function toTxActor(actor: RequestActor): AuthActor {
  return {
    id: actor.id,
    email: actor.email,
    fullName: actor.fullName,
    role: actor.role,
    permissions: actor.permissions,
    jti: 'req',
    exp: Math.floor(Date.now() / 1000) + 60,
  };
}

adminRouter.post(
  '/payments/:id/review',
  requirePermission('payments.review'),
  async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const paymentRequestId = String(req.params.id || '').trim();
      const idempotencyKey = req.header('idempotency-key')?.trim();
      if (!idempotencyKey || idempotencyKey.length < 8) {
        throw new HttpError(
          400,
          'MISSING_IDEMPOTENCY_KEY',
          'الترويسة Idempotency-Key مطلوبة (8 أحرف على الأقل) لمنع تكرار المراجعة.'
        );
      }

      const body = (req.body || {}) as Record<string, unknown>;
      const rawDecision = String(body.action || body.decision || '').trim().toLowerCase();
      const reason = String(body.reason || body.rejectionReason || '').trim();
      const ipAddress = (
        req.header('x-forwarded-for')?.split(',')[0] ||
        req.socket.remoteAddress ||
        ''
      ).trim();
      const actor = toTxActor(req.actor!);

      if (rawDecision === 'approve' || rawDecision === 'approved') {
        const outcome = await approvePaymentRequestTx({
          actor,
          paymentRequestId,
          idempotencyKey,
          ipAddress,
        });

        // Reflect approved boost on the listings table when present
        if (!outcome.replayed) {
          const boostRes = await query<{
            listing_id: string;
            kind: 'featured' | 'bump';
            expires_at: string | null;
          }>(
            'SELECT listing_id, kind, expires_at FROM listing_boosts WHERE payment_request_id = $1 LIMIT 1',
            [paymentRequestId]
          );
          const boost = boostRes.rows[0];
          if (boost) {
            if (boost.kind === 'featured') {
              await query(
                `UPDATE listings
                 SET is_featured = TRUE, featured_until = $2, updated_at = NOW()
                 WHERE id = $1`,
                [boost.listing_id, boost.expires_at]
              );
            } else {
              await query(
                `UPDATE listings
                 SET bumped_at = NOW(), updated_at = NOW()
                 WHERE id = $1`,
                [boost.listing_id]
              );
            }
          }
        }

        res.status(outcome.status).json({
          ...outcome.body,
          replayed: outcome.replayed,
        });
        return;
      }

      if (rawDecision === 'reject' || rawDecision === 'rejected') {
        const outcome = await rejectPaymentRequestTx({
          actor,
          paymentRequestId,
          idempotencyKey,
          reason,
          ipAddress,
        });
        res.status(outcome.status).json({
          ...outcome.body,
          replayed: outcome.replayed,
        });
        return;
      }

      throw new HttpError(
        422,
        'INVALID_REVIEW_ACTION',
        'قيمة action/decision غير صالحة. القيم المسموحة: approve أو reject.'
      );
    } catch (err) {
      next(err);
    }
  }
);

adminRouter.get(
  '/chat-threads',
  requirePermission('threads.review'),
  async (_req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const rows = await query(
        `SELECT t.id AS thread_id, t.user_id, u.full_name, u.phone, t.last_message_at,
                (SELECT COUNT(*)::int FROM chat_messages m WHERE m.thread_id = t.id AND m.is_read_by_admin = FALSE) AS unread_count,
                (SELECT COUNT(*)::int FROM payment_requests pr WHERE pr.user_id = t.user_id AND pr.status = 'pending_review') AS pending_requests
         FROM chat_threads t
         JOIN users u ON u.id = t.user_id
         ORDER BY pending_requests DESC, t.last_message_at DESC`
      );
      res.json({ threads: rows.rows });
    } catch (err) {
      next(err);
    }
  }
);

adminRouter.get(
  '/audit-logs',
  requirePermission('audit.export'),
  async (_req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const rows = await query(
        `SELECT id, actor_id, actor_label, action, entity_type, entity_id, ip_address, metadata_json, created_at
         FROM audit_logs
         ORDER BY created_at DESC
         LIMIT 200`
      );
      res.json({ logs: rows.rows });
    } catch (err) {
      next(err);
    }
  }
);
