/**
 * Souqi Fi Jeebi (سوقي في جيبي) — API Server Entry Point
 * Node.js + TypeScript + Express + Supabase PostgreSQL + Docker + Render
 */
import 'dotenv/config';
import express, { type NextFunction, type Request, type Response } from 'express';
import cors from 'cors';
import rateLimit from 'express-rate-limit';
import { checkDbHealth, mapPgError, pool } from './db';
import { resolveRequestActor } from './middleware/auth';
import { paymentsRouter } from './routes/payments';
import { adminRouter } from './routes/admin';
import { chatRouter } from './routes/chat';
import { subscriptionsRouter } from './routes/subscriptions';
import { HttpError } from './transactions';

const app = express();
app.set('trust proxy', 1);

// Strict CORS allowlist (never wildcard with credentials)
const allowedOrigins = (process.env.CORS_ORIGIN || '')
  .split(',')
  .map((o) => o.trim())
  .filter(Boolean);

app.use(
  cors({
    origin(origin, cb) {
      if (!origin) return cb(null, true);
      if (allowedOrigins.length === 0) return cb(null, false);
      return cb(null, allowedOrigins.includes(origin));
    },
    credentials: true,
    allowedHeaders: [
      'Content-Type',
      'Authorization',
      'Idempotency-Key',
      'x-user-id',
      'x-user-role',
    ],
  })
);

app.use(express.json({ limit: '5mb' }));

// Global rate limiter for API routes
app.use(
  '/api',
  rateLimit({
    windowMs: 60_000,
    max: 120,
    standardHeaders: true,
    legacyHeaders: false,
    message: { code: 'RATE_LIMITED', message: 'طلبات كثيرة جداً. يرجى المحاولة لاحقاً.' },
  })
);

// Health check for Render & Docker
app.get('/health', async (_req: Request, res: Response): Promise<void> => {
  const db = await checkDbHealth();
  if (db.ok) {
    res.status(200).json({ status: 'ok', database: 'connected' });
    return;
  }
  res.status(503).json({ status: 'degraded', database: 'unavailable' });
});

// Resolve actor (JWT/Cookie in production; opt-in dev headers only when ALLOW_DEV_HEADERS=true)
app.use('/api', resolveRequestActor);

// Domain Routes
app.use('/api/payments', paymentsRouter);
app.use('/api/admin', adminRouter);
app.use('/api/chat', chatRouter);
app.use('/api/subscriptions', subscriptionsRouter);

// 404 Handler
app.use((_req: Request, res: Response): void => {
  res.status(404).json({ code: 'NOT_FOUND', message: 'المسار غير موجود.' });
});

// Centralized Error Handler
app.use((err: unknown, _req: Request, res: Response, _next: NextFunction): void => {
  if (err instanceof HttpError) {
    res.status(err.status).json({
      code: err.code,
      message: err.message,
      ...(err.details ? { details: err.details } : {}),
    });
    return;
  }

  const mapped = mapPgError(err);
  if (mapped) {
    res.status(mapped.status).json({
      code: mapped.code,
      message: mapped.message,
    });
    return;
  }

  console.error('[API ERROR]', err instanceof Error ? err.message : err);
  res.status(500).json({ code: 'INTERNAL_ERROR', message: 'حدث خطأ داخلي في الخادم.' });
});

const port = Number(process.env.PORT || 4000);
const server = app.listen(port, () => {
  console.log(`[API] Souqi Fi Jeebi API listening on port ${port}`);
});

async function shutdown(signal: string): Promise<void> {
  console.log(`[API] Received ${signal}, shutting down gracefully...`);
  server.close(async () => {
    await pool.end();
    process.exit(0);
  });
}

process.on('SIGINT', () => void shutdown('SIGINT'));
process.on('SIGTERM', () => void shutdown('SIGTERM'));
