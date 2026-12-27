import { Router, Response } from "express";
import { pool } from "../config/db";
import { AuthRequest } from "../middleware/requireAdmin";

export const paymentsRouter = Router();

type PaymentChannel = "bank_of_khartoum" | "mycashi" | "bravo";
type PaymentPurpose = "subscription" | "listing_boost";
type BoostType = "bump" | "featured";

const VALID_CHANNELS: PaymentChannel[] = [
  "bank_of_khartoum",
  "mycashi",
  "bravo",
];

paymentsRouter.post(
  "/requests",
  async (req: AuthRequest, res: Response) => {
    if (!req.user) {
      return res.status(401).json({ error: "UNAUTHORIZED" });
    }

    const userId = req.user.id;
    const purpose = req.body?.purpose as PaymentPurpose | undefined;
    const paymentChannel = req.body?.paymentChannel as PaymentChannel | undefined;
    const referenceNumber =
      typeof req.body?.referenceNumber === "string"
        ? req.body.referenceNumber.trim()
        : "";
    const receiptUrl =
      typeof req.body?.receiptUrl === "string"
        ? req.body.receiptUrl.trim()
        : "";

    if (!purpose || !["subscription", "listing_boost"].includes(purpose)) {
      return res.status(400).json({ error: "INVALID_PURPOSE" });
    }
    if (!paymentChannel || !VALID_CHANNELS.includes(paymentChannel)) {
      return res.status(400).json({ error: "INVALID_PAYMENT_CHANNEL" });
    }
    if (!referenceNumber || !receiptUrl) {
      return res.status(400).json({ error: "REFERENCE_AND_RECEIPT_REQUIRED" });
    }

    const client = await pool.connect();

    try {
      await client.query("BEGIN");

      let targetId: number;
      let amountSdg: number;
      let summaryAr: string;
      let subscriptionId: number | null = null;
      let listingBoostId: number | null = null;

      if (purpose === "subscription") {
        const planCode =
          typeof req.body?.planCode === "string"
            ? req.body.planCode.trim()
            : "";

        const planRes = await client.query(
          `SELECT id, name_ar, duration_days, price_sdg
           FROM subscription_plans
           WHERE code = $1 AND is_active = TRUE`,
          [planCode]
        );
        if (planRes.rowCount === 0) {
          await client.query("ROLLBACK");
          return res.status(400).json({ error: "INVALID_SUBSCRIPTION_PLAN" });
        }

        const plan = planRes.rows[0];
        amountSdg = Number(plan.price_sdg);

        const subRes = await client.query(
          `INSERT INTO subscriptions (user_id, plan_id, status)
           VALUES ($1, $2, 'pending_payment')
           RETURNING id`,
          [userId, plan.id]
        );
        subscriptionId = subRes.rows[0].id;
        targetId = subscriptionId!;
        summaryAr = `تم استلام طلب اشتراك (${plan.name_ar} - ${amountSdg} SDG) برقم مرجع ${referenceNumber} وهو قيد المراجعة.`;
      } else {
        const listingId = Number(req.body?.listingId);
        const boostType = req.body?.boostType as BoostType | undefined;

        if (!Number.isInteger(listingId) || listingId <= 0) {
          await client.query("ROLLBACK");
          return res.status(400).json({ error: "INVALID_LISTING_ID" });
        }
        if (boostType !== "bump" && boostType !== "featured") {
          await client.query("ROLLBACK");
          return res.status(400).json({ error: "INVALID_BOOST_TYPE" });
        }

        const listingRes = await client.query(
          `SELECT id, title FROM listings WHERE id = $1 AND user_id = $2`,
          [listingId, userId]
        );
        if (listingRes.rowCount === 0) {
          await client.query("ROLLBACK");
          return res.status(404).json({ error: "LISTING_NOT_FOUND" });
        }

        const durationHours = boostType === "featured" ? 24 * 7 : 24;
        amountSdg = boostType === "featured" ? 1000 : 500;

        const boostRes = await client.query(
          `INSERT INTO listing_boosts (
             listing_id, user_id, boost_type, duration_hours, price_sdg, status
           )
           VALUES ($1, $2, $3, $4, $5, 'pending_payment')
           RETURNING id`,
          [listingId, userId, boostType, durationHours, amountSdg]
        );
        listingBoostId = boostRes.rows[0].id;
        targetId = listingBoostId!;

        const boostLabelAr = boostType === "featured" ? "تمييز" : "رفع";
        summaryAr = `تم استلام طلب ${boostLabelAr} للإعلان #${listingId} (${amountSdg} SDG) برقم مرجع ${referenceNumber} وهو قيد المراجعة.`;
      }

      const reqRes = await client.query(
        `INSERT INTO payment_requests (
           user_id, purpose, subscription_id, listing_boost_id,
           payment_channel, reference_number, receipt_url, amount_sdg, status
         )
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8, 'pending_review')
         RETURNING id, status, created_at`,
        [
          userId,
          purpose,
          subscriptionId,
          listingBoostId,
          paymentChannel,
          referenceNumber,
          receiptUrl,
          amountSdg,
        ]
      );

      const paymentRequestId = reqRes.rows[0].id;

      // إنشاء/تحديث غرفة دردشة المستخدم وإضافة رسالة تأكيد استلام الإيصال
      const threadRes = await client.query(
        `INSERT INTO chat_threads (user_id)
         VALUES ($1)
         ON CONFLICT (user_id) DO UPDATE SET last_message_at = NOW()
         RETURNING id`,
        [userId]
      );
      const threadId = threadRes.rows[0].id;

      await client.query(
        `INSERT INTO chat_messages (thread_id, sender_id, sender_role, body, attachment_url, payment_request_id)
         VALUES ($1, $2, 'system', $3, $4, $5)`,
        [threadId, userId, summaryAr, receiptUrl, paymentRequestId]
      );

      await client.query("COMMIT");

      return res.status(201).json({
        paymentRequestId,
        purpose,
        targetId,
        amountSdg,
        status: reqRes.rows[0].status,
        threadId,
        createdAt: reqRes.rows[0].created_at,
      });
    } catch (err: unknown) {
      await client.query("ROLLBACK");

      const pgErr = err as { code?: string };
      if (pgErr?.code === "23505") {
        return res.status(409).json({ error: "DUPLICATE_REFERENCE_NUMBER" });
      }

      return res.status(500).json({ error: "PAYMENT_REQUEST_FAILED" });
    } finally {
      client.release();
    }
  }
);
