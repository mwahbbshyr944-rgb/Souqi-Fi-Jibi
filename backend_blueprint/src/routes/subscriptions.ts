/**
 * Souqi Fi Jeebi (سوقي في جيبي) — Subscriptions & Pricing Plans Routes
 *   GET /api/subscriptions/plans   (public SDG catalog)
 *   GET /api/subscriptions/me      (authenticated user's subscriptions & boosts)
 */
import { Router, type NextFunction, type Response } from 'express';
import { query } from '../db';
import { requireAuth, type AuthenticatedRequest } from '../middleware/auth';

export const subscriptionsRouter = Router();

subscriptionsRouter.get(
  '/plans',
  async (_req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const result = await query(
        `SELECT id, code, kind, name_ar, description_ar, price_sdg,
                duration_days, is_one_time, is_active, sort_order
         FROM subscription_plans
         WHERE is_active = TRUE
         ORDER BY sort_order ASC`
      );
      res.json({ currency: 'SDG', plans: result.rows });
    } catch (err) {
      next(err);
    }
  }
);

subscriptionsRouter.get(
  '/me',
  requireAuth,
  async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const userId = req.actor!.id;

      const [subsRes, boostsRes] = await Promise.all([
        query(
          `SELECT s.id, s.plan_id, sp.code AS plan_code, sp.name_ar AS plan_name_ar,
                  sp.price_sdg, s.payment_request_id, s.status, s.starts_at, s.expires_at
           FROM subscriptions s
           JOIN subscription_plans sp ON sp.id = s.plan_id
           WHERE s.user_id = $1
           ORDER BY s.expires_at DESC`,
          [userId]
        ),
        query(
          `SELECT b.id, b.listing_id, b.plan_id, sp.code AS plan_code, sp.name_ar AS plan_name_ar,
                  b.kind, b.payment_request_id, b.starts_at, b.expires_at
           FROM listing_boosts b
           JOIN subscription_plans sp ON sp.id = b.plan_id
           WHERE b.user_id = $1
           ORDER BY b.created_at DESC`,
          [userId]
        ),
      ]);

      const now = Date.now();
      const activeSubscription =
        subsRes.rows.find(
          (row) =>
            row.status === 'active' &&
            row.expires_at &&
            new Date(String(row.expires_at)).getTime() > now
        ) || null;

      res.json({
        userId,
        currency: 'SDG',
        activeSubscription,
        subscriptions: subsRes.rows,
        listingBoosts: boostsRes.rows,
      });
    } catch (err) {
      next(err);
    }
  }
);
