/**
 * Souqi Fi Jeebi (سوقي في جيبي) — Ordered PostgreSQL Migration Runner
 *
 * Usage:
 *   DATABASE_URL=postgresql://... npm run migrate:dev
 *   DATABASE_URL=postgresql://... npm run migrate
 *   DATABASE_URL=postgresql://... npm run db:check
 */
import 'dotenv/config';
import fs from 'fs';
import path from 'path';
import { pool } from './db';

const REQUIRED_TABLES = [
  'users',
  'subscription_plans',
  'subscriptions',
  'listings',
  'listing_boosts',
  'payment_requests',
  'chat_threads',
  'chat_messages',
  'notification_deliveries',
  'idempotency_keys',
  'audit_logs',
];

async function verifySchema() {
  const tableRes = await pool.query<{ tablename: string; rowsecurity: boolean }>(
    `SELECT tablename, rowsecurity
     FROM pg_tables
     WHERE schemaname = 'public'`
  );
  const existing = new Map(tableRes.rows.map((r) => [r.tablename, r.rowsecurity]));
  const missing = REQUIRED_TABLES.filter((t) => !existing.has(t));
  if (missing.length > 0) {
    throw new Error(`Missing required tables: ${missing.join(', ')}`);
  }

  const rlsDisabled = REQUIRED_TABLES.filter((t) => existing.get(t) !== true);
  if (rlsDisabled.length > 0) {
    throw new Error(`RLS is not enabled on tables: ${rlsDisabled.join(', ')}`);
  }

  const indexRes = await pool.query<{ indexname: string }>(
    `SELECT indexname
     FROM pg_indexes
     WHERE schemaname = 'public'
       AND tablename IN ('payment_requests', 'chat_messages', 'notification_deliveries')`
  );
  const indexes = new Set(indexRes.rows.map((r) => r.indexname));
  if (!indexes.has('uq_channel_reference_ci')) {
    throw new Error('Missing unique case-insensitive reference index: uq_channel_reference_ci');
  }

  const constraintRes = await pool.query<{ conname: string; table_name: string }>(
    `SELECT c.conname, t.relname AS table_name
     FROM pg_constraint c
     JOIN pg_class t ON t.oid = c.conrelid
     JOIN pg_namespace n ON n.oid = t.relnamespace
     WHERE n.nspname = 'public' AND c.contype = 'u'`
  );
  const hasChannelRefUq = constraintRes.rows.some(
    (r) => r.table_name === 'payment_requests' && r.conname === 'uq_channel_reference'
  );
  if (!hasChannelRefUq) {
    throw new Error('Missing unique constraint: payment_requests.uq_channel_reference');
  }

  const hasNotifDedupUq = constraintRes.rows.some(
    (r) => r.table_name === 'notification_deliveries' && r.conname.includes('dedup_key')
  );
  const hasChatDedupUq = constraintRes.rows.some(
    (r) => r.table_name === 'chat_messages' && r.conname.includes('dedup_key')
  );
  if (!hasNotifDedupUq || !hasChatDedupUq) {
    throw new Error('Missing dedup_key unique constraint on notification_deliveries or chat_messages');
  }

  const triggerRes = await pool.query<{ trigger_name: string }>(
    `SELECT trigger_name
     FROM information_schema.triggers
     WHERE event_object_table = 'payment_requests'
       AND trigger_name = 'trg_prevent_final_receipt_mutation'`
  );
  if (triggerRes.rowCount === 0) {
    throw new Error('Missing required trigger: trg_prevent_final_receipt_mutation');
  }

  console.log(
    '[DB] Verification OK: all 11 tables, RLS policies, uq_channel_reference(+ci), dedup_key constraints, and trg_prevent_final_receipt_mutation exist.'
  );
}

async function runMigrations() {
  const checkOnly = process.argv.includes('--check');
  if (!process.env.DATABASE_URL?.trim()) {
    throw new Error('DATABASE_URL is not set. Copy .env.example to .env and configure DATABASE_URL.');
  }

  if (checkOnly) {
    await verifySchema();
    return;
  }

  const migrationsDir = path.resolve(__dirname, '../migrations');
  if (!fs.existsSync(migrationsDir)) {
    throw new Error(`Migrations directory not found: ${migrationsDir}`);
  }

  const files = fs
    .readdirSync(migrationsDir)
    .filter((f) => f.endsWith('.sql'))
    .sort();

  await pool.query(`
    CREATE TABLE IF NOT EXISTS schema_migrations (
      filename   TEXT PRIMARY KEY,
      applied_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );
  `);

  const appliedRes = await pool.query<{ filename: string }>('SELECT filename FROM schema_migrations');
  const applied = new Set(appliedRes.rows.map((r) => r.filename));

  for (const file of files) {
    if (applied.has(file)) {
      console.log(`[MIGRATE] Skip already applied: ${file}`);
      continue;
    }
    const sql = fs.readFileSync(path.join(migrationsDir, file), 'utf8');
    const client = await pool.connect();
    try {
      await client.query('BEGIN');
      await client.query(sql);
      await client.query('INSERT INTO schema_migrations (filename) VALUES ($1)', [file]);
      await client.query('COMMIT');
      console.log(`[MIGRATE] Applied: ${file}`);
    } catch (err) {
      await client.query('ROLLBACK');
      throw err;
    } finally {
      client.release();
    }
  }

  await verifySchema();
}

runMigrations()
  .catch((err: unknown) => {
    console.error('[MIGRATE] Failed:', err instanceof Error ? err.message : err);
    process.exitCode = 1;
  })
  .finally(async () => {
    await pool.end();
  });
