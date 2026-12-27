/**
 * Souqi Fi Jeebi (سوقي في جيبي) — Private User Chat Thread Routes
 *   GET  /api/chat/thread
 *   POST /api/chat/thread/messages
 *
 * Strictly isolated per authenticated user_id (never exposes other users' threads).
 */
import crypto from 'crypto';
import { Router, type NextFunction, type Response } from 'express';
import { query, withTransaction } from '../db';
import { requireAuth, type AuthenticatedRequest } from '../middleware/auth';
import {
  HttpError,
  ensurePrivateThreadTx,
  sendDedupNotificationTx,
} from '../transactions';

export const chatRouter = Router();

chatRouter.use(requireAuth);

chatRouter.get(
  '/thread',
  async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const userId = req.actor!.id;
      const threadId = await withTransaction((client) => ensurePrivateThreadTx(client, userId));

      const [messagesRes, requestsRes] = await Promise.all([
        query(
          `SELECT id, sender_role, payment_request_id, status_badge, body,
                  attachment_key, dedup_key, is_read_by_user, created_at
           FROM chat_messages
           WHERE thread_id = $1
           ORDER BY created_at ASC`,
          [threadId]
        ),
        query(
          `SELECT pr.id, pr.plan_id, sp.code AS plan_code, sp.name_ar AS plan_name_ar,
                  pr.target_listing_id, pr.payment_channel, pr.reference_number,
                  pr.amount_sdg, pr.status, pr.rejection_reason, pr.created_at, pr.reviewed_at
           FROM payment_requests pr
           JOIN subscription_plans sp ON sp.id = pr.plan_id
           WHERE pr.user_id = $1
           ORDER BY pr.created_at DESC`,
          [userId]
        ),
      ]);

      await query(
        'UPDATE chat_messages SET is_read_by_user = TRUE WHERE thread_id = $1 AND is_read_by_user = FALSE',
        [threadId]
      );

      res.json({
        threadId,
        userId,
        messages: messagesRes.rows,
        paymentRequests: requestsRes.rows,
      });
    } catch (err) {
      next(err);
    }
  }
);

chatRouter.post(
  '/thread/messages',
  async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const userId = req.actor!.id;
      const bodyText = String(req.body?.body || '').trim();
      if (!bodyText) {
        throw new HttpError(422, 'EMPTY_MESSAGE', 'نص الرسالة مطلوب.');
      }

      const rawKey = String(
        req.body?.dedupKey || req.header('idempotency-key') || crypto.randomUUID()
      ).trim();

      const result = await withTransaction(async (client) => {
        const threadId = await ensurePrivateThreadTx(client, userId);
        const sent = await sendDedupNotificationTx(client, {
          dedupKey: `user_msg:${userId}:${rawKey}`,
          idempotencyKey: rawKey,
          userId,
          threadId,
          eventType: 'admin_reply',
          senderId: userId,
          senderRole: 'user',
          body: bodyText,
        });
        return { threadId, ...sent };
      });

      res.status(result.delivered ? 201 : 200).json(result);
    } catch (err) {
      next(err);
    }
  }
);
