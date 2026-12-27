/**
 * Souqi Fi Jeebi (سوقي في جيبي) — Atomic Wallet-Free PostgreSQL Transactions
 * Enforces:
 *   - Idempotency-Key on payment submissions and notification dispatches
 *   - dedup_key uniqueness on private chat notifications
 *   - UNIQUE (payment_channel, reference_number) preventing receipt reuse
 *   - trg_prevent_final_receipt_mutation (PostgreSQL 55000 -> HTTP 409)
 *   - Append-only audit_logs for every auth, payment, and pricing event
 */
import crypto from 'crypto';
import type { PoolClient } from 'pg';
import { withTransaction } from './db';
import type { AuthActor } from './auth';

export const APPROVED_CHANNELS = ['بنك الخرطوم', 'ماي كاشي', 'برافو'] as const;
export type PaymentChannel = (typeof APPROVED_CHANNELS)[number];

export class HttpError extends Error {
  constructor(
    public readonly status: number,
    public readonly code: string,
    message: string,
    public readonly details?: Record<string, unknown>
  ) {
    super(message);
    this.name = 'HttpError';
  }
}

export function isPaymentChannel(value: string): value is PaymentChannel {
  return (APPROVED_CHANNELS as readonly string[]).includes(value);
}

export async function logAuditTx(
  client: PoolClient,
  input: {
    actorId: string | null;
    actorLabel: string;
    action: string;
    entityType: string;
    entityId: string;
    ipAddress?: string | null;
    metadata?: Record<string, unknown>;
  }
) {
  await client.query(
    `INSERT INTO audit_logs (actor_id, actor_label, action, entity_type, entity_id, ip_address, metadata_json)
     VALUES ($1, $2, $3, $4, $5, $6, $7::jsonb)`,
    [
      input.actorId,
      input.actorLabel,
      input.action,
      input.entityType,
      input.entityId,
      input.ipAddress ?? null,
      JSON.stringify(input.metadata ?? {}),
    ]
  );
}

export async function ensurePrivateThreadTx(client: PoolClient, userId: string): Promise<string> {
  const existing = await client.query<{ id: string }>(
    'SELECT id FROM chat_threads WHERE user_id = $1 FOR UPDATE',
    [userId]
  );
  if (existing.rows[0]) {
    return existing.rows[0].id;
  }
  const created = await client.query<{ id: string }>(
    `INSERT INTO chat_threads (user_id, subject_ar)
     VALUES ($1, 'دردشة الاشتراك والإشعارات')
     ON CONFLICT (user_id) DO UPDATE SET updated_at = NOW()
     RETURNING id`,
    [userId]
  );
  return created.rows[0].id;
}

export interface DedupNotificationInput {
  dedupKey: string;
  idempotencyKey?: string | null;
  userId: string;
  threadId: string;
  paymentRequestId?: string | null;
  eventType: 'payment_submitted' | 'payment_approved' | 'payment_rejected' | 'admin_reply';
  senderId?: string | null;
  senderRole: 'user' | 'admin' | 'system';
  statusBadge?: 'pending_review' | 'approved' | 'rejected' | null;
  body: string;
  attachmentKey?: string | null;
  payload?: Record<string, unknown>;
}

export async function sendDedupNotificationTx(
  client: PoolClient,
  input: DedupNotificationInput
): Promise<{ delivered: boolean; messageId: string | null }> {
  const existing = await client.query<{ chat_message_id: string | null }>(
    'SELECT chat_message_id FROM notification_deliveries WHERE dedup_key = $1',
    [input.dedupKey]
  );
  if (existing.rows[0]) {
    return { delivered: false, messageId: existing.rows[0].chat_message_id };
  }

  const msgRes = await client.query<{ id: string }>(
    `INSERT INTO chat_messages (
        thread_id, sender_id, sender_role, payment_request_id, status_badge,
        body, attachment_key, dedup_key, is_read_by_user, is_read_by_admin
     )
     VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10)
     ON CONFLICT (dedup_key) DO NOTHING
     RETURNING id`,
    [
      input.threadId,
      input.senderId ?? null,
      input.senderRole,
      input.paymentRequestId ?? null,
      input.statusBadge ?? null,
      input.body,
      input.attachmentKey ?? null,
      input.dedupKey,
      input.senderRole === 'user',
      input.senderRole === 'admin' || input.senderRole === 'system',
    ]
  );

  const messageId = msgRes.rows[0]?.id ?? null;
  if (!messageId) {
    return { delivered: false, messageId: null };
  }

  await client.query(
    `INSERT INTO notification_deliveries (
        dedup_key, idempotency_key, user_id, thread_id, payment_request_id,
        event_type, chat_message_id, payload_json
     )
     VALUES ($1, $2, $3, $4, $5, $6, $7, $8::jsonb)
     ON CONFLICT (dedup_key) DO NOTHING`,
    [
      input.dedupKey,
      input.idempotencyKey ?? null,
      input.userId,
      input.threadId,
      input.paymentRequestId ?? null,
      input.eventType,
      messageId,
      JSON.stringify(input.payload ?? {}),
    ]
  );

  await client.query(
    'UPDATE chat_threads SET last_message_at = NOW(), updated_at = NOW() WHERE id = $1',
    [input.threadId]
  );

  return { delivered: true, messageId };
}

export interface SubmitPaymentRequestInput {
  actor: AuthActor;
  idempotencyKey: string;
  planId: string;
  targetListingId?: string | null;
  paymentChannel: string;
  referenceNumber: string;
  amountSdg: number;
  receiptImageKey: string;
  receiptSha256?: string | null;
  ipAddress?: string | null;
}

export async function submitPaymentRequestTx(input: SubmitPaymentRequestInput) {
  const channel = input.paymentChannel.trim();
  const ref = input.referenceNumber.trim();
  if (!isPaymentChannel(channel)) {
    throw new HttpError(
      422,
      'INVALID_CHANNEL',
      'القناة غير معتمدة. القنوات المتاحة: بنك الخرطوم، ماي كاشي، برافو.'
    );
  }
  if (ref.length < 4) {
    throw new HttpError(422, 'INVALID_REFERENCE', 'رقم المرجع يجب أن يكون 4 خانات على الأقل.');
  }
  if (!Number.isInteger(input.amountSdg) || input.amountSdg <= 0) {
    throw new HttpError(422, 'INVALID_AMOUNT', 'المبلغ يجب أن يكون عدداً صحيحاً أكبر من صفر (SDG).');
  }
  if (!input.receiptImageKey.trim()) {
    throw new HttpError(422, 'MISSING_RECEIPT', 'صورة الإيصال مطلوبة.');
  }

  return withTransaction(async (client) => {
    const cached = await client.query<{ response_status: number; response_body: Record<string, unknown> }>(
      'SELECT response_status, response_body FROM idempotency_keys WHERE idempotency_key = $1',
      [input.idempotencyKey]
    );
    if (cached.rows[0]) {
      return {
        replayed: true,
        status: cached.rows[0].response_status,
        body: cached.rows[0].response_body,
      };
    }

    const planRes = await client.query<{
      id: string;
      name_ar: string;
      kind: 'subscription' | 'featured' | 'bump';
      price_sdg: string;
      duration_days: number;
      is_active: boolean;
    }>('SELECT id, name_ar, kind, price_sdg, duration_days, is_active FROM subscription_plans WHERE id = $1', [
      input.planId,
    ]);
    const plan = planRes.rows[0];
    if (!plan || !plan.is_active) {
      throw new HttpError(404, 'PLAN_NOT_FOUND', 'الباقة أو الخدمة المطلوبة غير متاحة.');
    }

    const duplicateRef = await client.query<{ id: string }>(
      'SELECT id FROM payment_requests WHERE payment_channel = $1 AND lower(btrim(reference_number)) = lower(btrim($2))',
      [channel, ref]
    );
    if (duplicateRef.rows[0]) {
      throw new HttpError(
        409,
        'DUPLICATE_REFERENCE',
        `رقم المرجع (${ref}) مستخدم مسبقاً في قناة (${channel}). لا يمكن إعادة استخدام الإيصال.`
      );
    }

    if ((plan.kind === 'featured' || plan.kind === 'bump') && !input.targetListingId) {
      throw new HttpError(422, 'LISTING_REQUIRED', 'يجب تحديد الإعلان المستهدف لخدمة التمييز أو الرفع.');
    }

    const threadId = await ensurePrivateThreadTx(client, input.actor.id);

    let paymentId: string;
    try {
      const insertRes = await client.query<{ id: string; created_at: string }>(
        `INSERT INTO payment_requests (
            user_id, plan_id, target_listing_id, payment_channel, reference_number,
            amount_sdg, receipt_image_key, receipt_sha256, idempotency_key, status
         )
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, 'pending_review')
         RETURNING id, created_at`,
        [
          input.actor.id,
          plan.id,
          input.targetListingId ?? null,
          channel,
          ref,
          input.amountSdg,
          input.receiptImageKey.trim(),
          input.receiptSha256 ?? null,
          input.idempotencyKey,
        ]
      );
      paymentId = insertRes.rows[0].id;
    } catch (err: unknown) {
      const pgCode = (err as { code?: string })?.code;
      if (pgCode === '23505') {
        throw new HttpError(
          409,
          'DUPLICATE_REFERENCE',
          'رقم المرجع مستخدم مسبقاً في نفس قناة الدفع.'
        );
      }
      throw err;
    }

    const submittedMessage = [
      `تم إرسال طلب ${plan.name_ar}`,
      `القناة: ${channel}`,
      `رقم المرجع: ${ref}`,
      `المبلغ: ${input.amountSdg.toLocaleString('en-US')} SDG`,
      'الحالة: قيد المراجعة',
    ].join('\n');

    await sendDedupNotificationTx(client, {
      dedupKey: `payment:${paymentId}:submitted`,
      idempotencyKey: input.idempotencyKey,
      userId: input.actor.id,
      threadId,
      paymentRequestId: paymentId,
      eventType: 'payment_submitted',
      senderId: input.actor.id,
      senderRole: 'user',
      statusBadge: 'pending_review',
      body: submittedMessage,
      attachmentKey: input.receiptImageKey.trim(),
      payload: { paymentId, channel, referenceNumber: ref, amountSdg: input.amountSdg },
    });

    await logAuditTx(client, {
      actorId: input.actor.id,
      actorLabel: input.actor.fullName,
      action: 'payment_request.submit',
      entityType: 'payment_request',
      entityId: paymentId,
      ipAddress: input.ipAddress,
      metadata: { planId: plan.id, channel, referenceNumber: ref, amountSdg: input.amountSdg },
    });

    const responseBody = {
      id: paymentId,
      threadId,
      status: 'pending_review',
      planId: plan.id,
      planNameAr: plan.name_ar,
      paymentChannel: channel,
      referenceNumber: ref,
      amountSdg: input.amountSdg,
      dedupKey: `payment:${paymentId}:submitted`,
    };

    await client.query(
      `INSERT INTO idempotency_keys (idempotency_key, scope, actor_id, response_status, response_body)
       VALUES ($1, 'payment_submit', $2, 201, $3::jsonb)`,
      [input.idempotencyKey, input.actor.id, JSON.stringify(responseBody)]
    );

    return { replayed: false, status: 201, body: responseBody };
  });
}

export async function approvePaymentRequestTx(input: {
  actor: AuthActor;
  paymentRequestId: string;
  idempotencyKey: string;
  ipAddress?: string | null;
}) {
  return withTransaction(async (client) => {
    const cached = await client.query<{ response_status: number; response_body: Record<string, unknown> }>(
      'SELECT response_status, response_body FROM idempotency_keys WHERE idempotency_key = $1',
      [input.idempotencyKey]
    );
    if (cached.rows[0]) {
      return {
        replayed: true,
        status: cached.rows[0].response_status,
        body: cached.rows[0].response_body,
      };
    }

    const reqRes = await client.query<{
      id: string;
      user_id: string;
      plan_id: string;
      target_listing_id: string | null;
      payment_channel: string;
      reference_number: string;
      amount_sdg: string;
      status: 'pending_review' | 'approved' | 'rejected';
      plan_name_ar: string;
      plan_kind: 'subscription' | 'featured' | 'bump';
      duration_days: number;
    }>(
      `SELECT pr.id, pr.user_id, pr.plan_id, pr.target_listing_id, pr.payment_channel,
              pr.reference_number, pr.amount_sdg, pr.status,
              sp.name_ar AS plan_name_ar, sp.kind AS plan_kind, sp.duration_days
       FROM payment_requests pr
       JOIN subscription_plans sp ON sp.id = pr.plan_id
       WHERE pr.id = $1
       FOR UPDATE OF pr`,
      [input.paymentRequestId]
    );

    const payment = reqRes.rows[0];
    if (!payment) {
      throw new HttpError(404, 'PAYMENT_NOT_FOUND', 'طلب الدفع غير موجود.');
    }
    if (payment.status !== 'pending_review') {
      throw new HttpError(
        409,
        'FINAL_RECEIPT_IMMUTABLE',
        `لا يمكن تعديل طلب نهائي (الحالة الحالية: ${payment.status}).`
      );
    }

    try {
      await client.query(
        `UPDATE payment_requests
         SET status = 'approved', reviewer_id = $2, reviewed_at = NOW()
         WHERE id = $1`,
        [payment.id, input.actor.id]
      );
    } catch (err: unknown) {
      const pgCode = (err as { code?: string })?.code;
      if (pgCode === '55000') {
        throw new HttpError(409, 'FINAL_RECEIPT_IMMUTABLE', 'الإيصال النهائي محمي بتريغر قاعدة البيانات.');
      }
      throw err;
    }

    let activationSummary = '';
    if (payment.plan_kind === 'subscription') {
      const expiresAt = new Date(Date.now() + Math.max(1, payment.duration_days) * 86_400_000);
      await client.query(
        `INSERT INTO subscriptions (user_id, plan_id, payment_request_id, status, starts_at, expires_at)
         VALUES ($1, $2, $3, 'active', NOW(), $4)`,
        [payment.user_id, payment.plan_id, payment.id, expiresAt.toISOString()]
      );
      activationSummary = `تم تفعيل ${payment.plan_name_ar} حتى ${expiresAt.toISOString().slice(0, 10)}`;
    } else {
      const expiresAt =
        payment.plan_kind === 'featured'
          ? new Date(Date.now() + Math.max(1, payment.duration_days) * 86_400_000).toISOString()
          : null;
      await client.query(
        `INSERT INTO listing_boosts (user_id, listing_id, plan_id, payment_request_id, kind, starts_at, expires_at)
         VALUES ($1, $2, $3, $4, $5, NOW(), $6)`,
        [
          payment.user_id,
          payment.target_listing_id ?? crypto.randomUUID(),
          payment.plan_id,
          payment.id,
          payment.plan_kind,
          expiresAt,
        ]
      );
      activationSummary =
        payment.plan_kind === 'featured'
          ? `تم تفعيل تمييز المنشور لمدة ${payment.duration_days} أيام.`
          : 'تم رفع المنشور (Bump) إلى مقدمة القائمة بنجاح.';
    }

    const threadId = await ensurePrivateThreadTx(client, payment.user_id);
    const notif = await sendDedupNotificationTx(client, {
      dedupKey: `payment:${payment.id}:approved`,
      idempotencyKey: input.idempotencyKey,
      userId: payment.user_id,
      threadId,
      paymentRequestId: payment.id,
      eventType: 'payment_approved',
      senderId: input.actor.id,
      senderRole: 'system',
      statusBadge: 'approved',
      body: `مقبول ✅ — تمت مراجعة إيصال (${payment.payment_channel} / مرجع ${payment.reference_number}).\n${activationSummary}`,
      payload: { paymentId: payment.id, status: 'approved', planId: payment.plan_id },
    });

    await logAuditTx(client, {
      actorId: input.actor.id,
      actorLabel: input.actor.fullName,
      action: 'payment_request.approve',
      entityType: 'payment_request',
      entityId: payment.id,
      ipAddress: input.ipAddress,
      metadata: {
        userId: payment.user_id,
        channel: payment.payment_channel,
        referenceNumber: payment.reference_number,
        amountSdg: Number(payment.amount_sdg),
        planId: payment.plan_id,
        notificationDelivered: notif.delivered,
      },
    });

    const body = {
      id: payment.id,
      userId: payment.user_id,
      threadId,
      status: 'approved',
      activationSummary,
      notificationDelivered: notif.delivered,
      dedupKey: `payment:${payment.id}:approved`,
    };

    await client.query(
      `INSERT INTO idempotency_keys (idempotency_key, scope, actor_id, response_status, response_body)
       VALUES ($1, 'payment_approve', $2, 200, $3::jsonb)`,
      [input.idempotencyKey, input.actor.id, JSON.stringify(body)]
    );

    return { replayed: false, status: 200, body };
  });
}

export async function rejectPaymentRequestTx(input: {
  actor: AuthActor;
  paymentRequestId: string;
  idempotencyKey: string;
  reason: string;
  ipAddress?: string | null;
}) {
  const cleanReason = input.reason.trim();
  if (cleanReason.length < 5) {
    throw new HttpError(
      422,
      'REASON_REQUIRED',
      'سبب الرفض إلزامي ويجب أن يحتوي على 5 أحرف على الأقل.'
    );
  }

  return withTransaction(async (client) => {
    const cached = await client.query<{ response_status: number; response_body: Record<string, unknown> }>(
      'SELECT response_status, response_body FROM idempotency_keys WHERE idempotency_key = $1',
      [input.idempotencyKey]
    );
    if (cached.rows[0]) {
      return {
        replayed: true,
        status: cached.rows[0].response_status,
        body: cached.rows[0].response_body,
      };
    }

    const reqRes = await client.query<{
      id: string;
      user_id: string;
      payment_channel: string;
      reference_number: string;
      status: 'pending_review' | 'approved' | 'rejected';
    }>(
      'SELECT id, user_id, payment_channel, reference_number, status FROM payment_requests WHERE id = $1 FOR UPDATE',
      [input.paymentRequestId]
    );

    const payment = reqRes.rows[0];
    if (!payment) {
      throw new HttpError(404, 'PAYMENT_NOT_FOUND', 'طلب الدفع غير موجود.');
    }
    if (payment.status !== 'pending_review') {
      throw new HttpError(
        409,
        'FINAL_RECEIPT_IMMUTABLE',
        `لا يمكن رفض أو تعديل طلب نهائي (الحالة الحالية: ${payment.status}).`
      );
    }

    try {
      await client.query(
        `UPDATE payment_requests
         SET status = 'rejected', rejection_reason = $2, reviewer_id = $3, reviewed_at = NOW()
         WHERE id = $1`,
        [payment.id, cleanReason, input.actor.id]
      );
    } catch (err: unknown) {
      const pgCode = (err as { code?: string })?.code;
      if (pgCode === '55000') {
        throw new HttpError(409, 'FINAL_RECEIPT_IMMUTABLE', 'الإيصال النهائي محمي بتريغر قاعدة البيانات.');
      }
      throw err;
    }

    const threadId = await ensurePrivateThreadTx(client, payment.user_id);
    const notif = await sendDedupNotificationTx(client, {
      dedupKey: `payment:${payment.id}:rejected`,
      idempotencyKey: input.idempotencyKey,
      userId: payment.user_id,
      threadId,
      paymentRequestId: payment.id,
      eventType: 'payment_rejected',
      senderId: input.actor.id,
      senderRole: 'system',
      statusBadge: 'rejected',
      body: `مرفوض ❌ — تعذّر اعتماد إيصال (${payment.payment_channel} / مرجع ${payment.reference_number}).\nالسبب: ${cleanReason}`,
      payload: { paymentId: payment.id, status: 'rejected', reason: cleanReason },
    });

    await logAuditTx(client, {
      actorId: input.actor.id,
      actorLabel: input.actor.fullName,
      action: 'payment_request.reject',
      entityType: 'payment_request',
      entityId: payment.id,
      ipAddress: input.ipAddress,
      metadata: {
        userId: payment.user_id,
        channel: payment.payment_channel,
        referenceNumber: payment.reference_number,
        reason: cleanReason,
        notificationDelivered: notif.delivered,
      },
    });

    const body = {
      id: payment.id,
      userId: payment.user_id,
      threadId,
      status: 'rejected',
      reason: cleanReason,
      notificationDelivered: notif.delivered,
      dedupKey: `payment:${payment.id}:rejected`,
    };

    await client.query(
      `INSERT INTO idempotency_keys (idempotency_key, scope, actor_id, response_status, response_body)
       VALUES ($1, 'payment_reject', $2, 200, $3::jsonb)`,
      [input.idempotencyKey, input.actor.id, JSON.stringify(body)]
    );

    return { replayed: false, status: 200, body };
  });
}

export async function updatePlanPriceTx(input: {
  actor: AuthActor;
  planId: string;
  priceSdg: number;
  nameAr?: string;
  isActive?: boolean;
  ipAddress?: string | null;
}) {
  if (!Number.isInteger(input.priceSdg) || input.priceSdg <= 0) {
    throw new HttpError(422, 'INVALID_PRICE', 'السعر يجب أن يكون عدداً صحيحاً أكبر من صفر (SDG).');
  }

  return withTransaction(async (client) => {
    const existing = await client.query<{ id: string; price_sdg: string; name_ar: string }>(
      'SELECT id, price_sdg, name_ar FROM subscription_plans WHERE id = $1 FOR UPDATE',
      [input.planId]
    );
    if (!existing.rows[0]) {
      throw new HttpError(404, 'PLAN_NOT_FOUND', 'الباقة غير موجودة.');
    }

    const updated = await client.query(
      `UPDATE subscription_plans
       SET price_sdg = $2,
           name_ar = COALESCE($3, name_ar),
           is_active = COALESCE($4, is_active),
           updated_by = $5,
           updated_at = NOW()
       WHERE id = $1
       RETURNING id, code, kind, name_ar, description_ar, price_sdg, duration_days, is_one_time, is_active, updated_at`,
      [
        input.planId,
        input.priceSdg,
        input.nameAr?.trim() || null,
        typeof input.isActive === 'boolean' ? input.isActive : null,
        input.actor.id,
      ]
    );

    await logAuditTx(client, {
      actorId: input.actor.id,
      actorLabel: input.actor.fullName,
      action: 'plan.update',
      entityType: 'subscription_plan',
      entityId: input.planId,
      ipAddress: input.ipAddress,
      metadata: {
        oldPriceSdg: Number(existing.rows[0].price_sdg),
        newPriceSdg: input.priceSdg,
        nameAr: updated.rows[0].name_ar,
      },
    });

    return updated.rows[0];
  });
}
