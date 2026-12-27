/**
 * Souqi Fi Jeebi (سوقي في جيبي) — Payment Request Routes
 * POST /api/payments/requests
 *
 * Supports:
 *   - purpose: "subscription"   (planCode: "weekly" | "monthly" | "quarterly" | "yearly")
 *   - purpose: "listing_boost"  (listingId, boostType: "featured" | "bump")
 * Channels:
 *   - "bank_of_khartoum" -> "بنك الخرطوم"
 *   - "mycash"           -> "ماي كاشي"
 *   - "bravo"            -> "برافو"
 */
import { Router, type NextFunction, type Response } from 'express';
import type { AuthActor } from '../auth';
import { query } from '../db';
import {
  requireAuth,
  type AuthenticatedRequest,
  type RequestActor,
} from '../middleware/auth';
import { HttpError, submitPaymentRequestTx } from '../transactions';

export const paymentsRouter = Router();

const CHANNEL_ALIASES: Record<string, string> = {
  bank_of_khartoum: 'بنك الخرطوم',
  bok: 'بنك الخرطوم',
  'بنك الخرطوم': 'بنك الخرطوم',
  mycash: 'ماي كاشي',
  my_cash: 'ماي كاشي',
  'ماي كاشي': 'ماي كاشي',
  bravo: 'برافو',
  'برافو': 'برافو',
};

const PLAN_CODE_ALIASES: Record<string, string> = {
  weekly: 'plan_weekly',
  weekly_7d: 'plan_weekly',
  monthly: 'plan_monthly',
  monthly_30d: 'plan_monthly',
  quarterly: 'plan_quarterly',
  quarterly_90d: 'plan_quarterly',
  yearly: 'plan_yearly',
  yearly_365d: 'plan_yearly',
  featured: 'boost_featured_7d',
  featured_7d: 'boost_featured_7d',
  bump: 'boost_bump_once',
  bump_once: 'boost_bump_once',
};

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

function normalizeChannel(raw: string): string {
  const key = raw.trim().toLowerCase();
  return CHANNEL_ALIASES[key] || CHANNEL_ALIASES[raw.trim()] || '';
}

async function resolvePlanId(body: Record<string, unknown>): Promise<string> {
  const directPlanId = typeof body.planId === 'string' ? body.planId.trim() : '';
  if (directPlanId) return directPlanId;

  const purpose = String(body.purpose || '').trim().toLowerCase();
  if (purpose === 'subscription') {
    const rawCode = String(body.planCode || '').trim().toLowerCase();
    const mappedId = PLAN_CODE_ALIASES[rawCode];
    if (mappedId) return mappedId;

    if (rawCode) {
      const dbPlan = await query<{ id: string }>(
        'SELECT id FROM subscription_plans WHERE lower(code) = $1 OR lower(id) = $1 LIMIT 1',
        [rawCode]
      );
      if (dbPlan.rows[0]?.id) return dbPlan.rows[0].id;
    }
    throw new HttpError(
      422,
      'INVALID_PLAN_CODE',
      'كود الباقة غير صالح. القيم المدعومة: weekly, monthly, quarterly, yearly.'
    );
  }

  if (purpose === 'listing_boost') {
    const boostType = String(body.boostType || '').trim().toLowerCase();
    if (boostType === 'featured') return 'boost_featured_7d';
    if (boostType === 'bump') return 'boost_bump_once';
    throw new HttpError(
      422,
      'INVALID_BOOST_TYPE',
      'نوع الترقية غير صالح. القيم المدعومة: featured, bump.'
    );
  }

  throw new HttpError(
    422,
    'INVALID_PURPOSE',
    'حقل purpose مطلوب ويجب أن يكون "subscription" أو "listing_boost".'
  );
}

paymentsRouter.post(
  '/requests',
  requireAuth,
  async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const idempotencyKey = req.header('idempotency-key')?.trim();
      if (!idempotencyKey || idempotencyKey.length < 8) {
        throw new HttpError(
          400,
          'MISSING_IDEMPOTENCY_KEY',
          'الترويسة Idempotency-Key مطلوبة (8 أحرف على الأقل) لمنع تكرار الطلب.'
        );
      }

      const body = (req.body || {}) as Record<string, unknown>;
      const purpose = String(body.purpose || '').trim().toLowerCase();
      const planId = await resolvePlanId(body);

      const rawChannel = String(body.paymentChannel || body.payment_channel || '');
      const paymentChannel = normalizeChannel(rawChannel);
      if (!paymentChannel) {
        throw new HttpError(
          422,
          'INVALID_CHANNEL',
          'قناة الدفع غير معتمدة. القيم المسموحة: bank_of_khartoum, mycash, bravo.'
        );
      }

      const targetListingId =
        typeof body.listingId === 'string' && body.listingId.trim()
          ? body.listingId.trim()
          : typeof body.targetListingId === 'string' && body.targetListingId.trim()
            ? body.targetListingId.trim()
            : null;

      if (purpose === 'listing_boost' && !targetListingId) {
        throw new HttpError(
          422,
          'LISTING_ID_REQUIRED',
          'حقل listingId مطلوب لطلبات تمييز أو رفع الإعلان.'
        );
      }

      const referenceNumber = String(body.referenceNumber || body.reference_number || '').trim();
      const receiptImageKey = String(
        body.receiptImageKey || body.receipt_image_key || body.receiptUrl || ''
      ).trim();
      const receiptSha256 =
        typeof body.receiptSha256 === 'string' && body.receiptSha256.trim()
          ? body.receiptSha256.trim()
          : null;

      const rawAmount = Number(body.amountSdg ?? body.amount_sdg);
      let amountSdg = Number.isFinite(rawAmount) ? Math.trunc(rawAmount) : 0;
      if (amountSdg <= 0) {
        const planRow = await query<{ price_sdg: string }>(
          'SELECT price_sdg FROM subscription_plans WHERE id = $1 LIMIT 1',
          [planId]
        );
        amountSdg = Number(planRow.rows[0]?.price_sdg || 0);
      }

      const ipAddress = (
        req.header('x-forwarded-for')?.split(',')[0] ||
        req.socket.remoteAddress ||
        ''
      ).trim();

      const outcome = await submitPaymentRequestTx({
        actor: toTxActor(req.actor!),
        idempotencyKey,
        planId,
        targetListingId,
        paymentChannel,
        referenceNumber,
        amountSdg,
        receiptImageKey,
        receiptSha256,
        ipAddress,
      });

      res.status(outcome.status).json({
        ...outcome.body,
        replayed: outcome.replayed,
      });
    } catch (err) {
      next(err);
    }
  }
);
