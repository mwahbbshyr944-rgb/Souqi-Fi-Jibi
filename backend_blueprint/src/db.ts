/**
 * Souqi Fi Jeebi (سوقي في جيبي) — Centralized Supabase PostgreSQL Connection Layer
 * Reads DATABASE_URL strictly from environment variables and enables SSL in production.
 */
import 'dotenv/config';
import { Pool, PoolClient, QueryResult, QueryResultRow } from 'pg';

const databaseUrl = process.env.DATABASE_URL?.trim();

if (!databaseUrl) {
  console.warn(
    '[DB] DATABASE_URL is not set. Configure it in .env or Render Environment Variables.'
  );
}

const requiresSsl =
  process.env.DB_SSL === 'true' ||
  (process.env.DB_SSL !== 'false' &&
    (process.env.NODE_ENV === 'production' ||
      Boolean(databaseUrl && /supabase\.(co|com)|sslmode=require/i.test(databaseUrl))));

export const pool = new Pool({
  connectionString: databaseUrl,
  max: Number(process.env.DB_POOL_MAX || 10),
  idleTimeoutMillis: 30_000,
  connectionTimeoutMillis: 10_000,
  ssl: requiresSsl
    ? { rejectUnauthorized: process.env.DB_SSL_REJECT_UNAUTHORIZED !== 'false' }
    : undefined,
});

pool.on('error', (err: Error) => {
  console.error('[DB] Unexpected PostgreSQL pool error:', err.message);
});

export async function query<T extends QueryResultRow = QueryResultRow>(
  text: string,
  params: unknown[] = []
): Promise<QueryResult<T>> {
  if (!databaseUrl) {
    throw new Error('DATABASE_URL_MISSING');
  }
  return pool.query<T>(text, params);
}

export async function withTransaction<T>(fn: (client: PoolClient) => Promise<T>): Promise<T> {
  if (!databaseUrl) {
    throw new Error('DATABASE_URL_MISSING');
  }
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    const result = await fn(client);
    await client.query('COMMIT');
    return result;
  } catch (err) {
    try {
      await client.query('ROLLBACK');
    } catch {
      // ignore rollback errors
    }
    throw err;
  } finally {
    client.release();
  }
}

export async function checkDbHealth(): Promise<{ ok: boolean; error?: string }> {
  if (!databaseUrl) {
    return { ok: false, error: 'DATABASE_URL is not configured' };
  }
  try {
    const res = await pool.query<{ ok: number }>('SELECT 1 AS ok');
    return { ok: res.rowCount === 1 };
  } catch (err: unknown) {
    return { ok: false, error: err instanceof Error ? err.message : 'Connection failed' };
  }
}

export interface DbErrorResponse {
  status: number;
  code: string;
  message: string;
}

export function mapPgError(err: unknown): DbErrorResponse | null {
  const e = err as { code?: string; message?: string };
  if (e?.message === 'DATABASE_URL_MISSING') {
    return {
      status: 503,
      code: 'DATABASE_NOT_CONFIGURED',
      message: 'متغير DATABASE_URL غير مضبوط في بيئة الخادم.',
    };
  }
  switch (e?.code) {
    case '23505':
      return {
        status: 409,
        code: 'DUPLICATE_RECORD',
        message: 'البيانات مكررة (مثل رقم المرجع أو مفتاح منع التكرار).',
      };
    case '22P02':
      return {
        status: 422,
        code: 'INVALID_UUID_OR_SYNTAX',
        message: 'صيغة المعرّف (UUID) أو البيانات المرسلة غير صالحة.',
      };
    case '23503':
      return {
        status: 422,
        code: 'FOREIGN_KEY_VIOLATION',
        message: 'المرجع المرتبط غير موجود (مستخدم، باقة، أو إعلان).',
      };
    case '55000':
      return {
        status: 409,
        code: 'FINAL_RECEIPT_IMMUTABLE',
        message: 'لا يمكن تعديل أو حذف إيصال نهائي (مقبول أو مرفوض).',
      };
    case 'ECONNREFUSED':
    case 'ENOTFOUND':
    case 'ETIMEDOUT':
      return {
        status: 503,
        code: 'DATABASE_UNAVAILABLE',
        message: 'تعذّر الاتصال بقاعدة بيانات PostgreSQL حالياً.',
      };
    default:
      return null;
  }
}
