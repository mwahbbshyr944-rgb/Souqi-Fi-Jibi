import { Router, Response } from "express";
import { pool } from "../config/db";
import { AuthRequest } from "../middleware/requireAdmin";

export const chatRouter = Router();

// جلب غرفة دردشة المستخدم الحالي ورسائلها (أو غرفة مستخدم محدد للأدمن)
chatRouter.get("/thread", async (req: AuthRequest, res: Response) => {
  if (!req.user) {
    return res.status(401).json({ error: "UNAUTHORIZED" });
  }

  const targetUserIdParam = req.query.userId ? Number(req.query.userId) : req.user.id;
  if (!Number.isInteger(targetUserIdParam) || targetUserIdParam <= 0) {
    return res.status(400).json({ error: "INVALID_USER_ID" });
  }

  const isStaff = req.user.role === "admin" || req.user.role === "moderator";
  if (targetUserIdParam !== req.user.id && !isStaff) {
    return res.status(403).json({ error: "FORBIDDEN" });
  }

  try {
    const threadRes = await pool.query(
      `SELECT id, user_id, last_message_at, created_at
       FROM chat_threads
       WHERE user_id = $1`,
      [targetUserIdParam]
    );

    if (threadRes.rowCount === 0) {
      return res.status(200).json({ thread: null, messages: [] });
    }

    const thread = threadRes.rows[0];
    const messagesRes = await pool.query(
      `SELECT id, thread_id, sender_id, sender_role, body, attachment_url, payment_request_id, created_at
       FROM chat_messages
       WHERE thread_id = $1
       ORDER BY id ASC`,
      [thread.id]
    );

    return res.status(200).json({
      thread,
      messages: messagesRes.rows,
    });
  } catch {
    return res.status(500).json({ error: "CHAT_FETCH_FAILED" });
  }
});

// إرسال رسالة في غرفة الدردشة (من المستخدم إلى غرفته، أو من الأدمن إلى غرفة مستخدم)
chatRouter.post("/messages", async (req: AuthRequest, res: Response) => {
  if (!req.user) {
    return res.status(401).json({ error: "UNAUTHORIZED" });
  }

  const body = typeof req.body?.body === "string" ? req.body.body.trim() : "";
  const attachmentUrl =
    typeof req.body?.attachmentUrl === "string" && req.body.attachmentUrl.trim()
      ? req.body.attachmentUrl.trim()
      : null;

  if (!body && !attachmentUrl) {
    return res.status(400).json({ error: "MESSAGE_EMPTY" });
  }

  const isStaff = req.user.role === "admin" || req.user.role === "moderator";
  const targetUserId =
    isStaff && req.body?.userId ? Number(req.body.userId) : req.user.id;

  if (!Number.isInteger(targetUserId) || targetUserId <= 0) {
    return res.status(400).json({ error: "INVALID_USER_ID" });
  }

  const client = await pool.connect();
  try {
    await client.query("BEGIN");

    const threadRes = await client.query(
      `INSERT INTO chat_threads (user_id)
       VALUES ($1)
       ON CONFLICT (user_id) DO UPDATE SET last_message_at = NOW()
       RETURNING id`,
      [targetUserId]
    );
    const threadId = threadRes.rows[0].id;

    const senderRole = isStaff && targetUserId !== req.user.id ? "admin" : "user";

    const msgRes = await client.query(
      `INSERT INTO chat_messages (thread_id, sender_id, sender_role, body, attachment_url)
       VALUES ($1, $2, $3, $4, $5)
       RETURNING id, thread_id, sender_id, sender_role, body, attachment_url, created_at`,
      [threadId, req.user.id, senderRole, body || "[مرفق]", attachmentUrl]
    );

    await client.query("COMMIT");
    return res.status(201).json({ message: msgRes.rows[0] });
  } catch {
    await client.query("ROLLBACK");
    return res.status(500).json({ error: "CHAT_SEND_FAILED" });
  } finally {
    client.release();
  }
});
