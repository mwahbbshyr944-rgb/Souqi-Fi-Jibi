/**
 * Souqi Fi Jeebi (سوقي في جيبي) — Authentication, Scrypt Passwords & RBAC Helpers
 * Supports Authorization: Bearer JWT and HttpOnly session cookie.
 * Zero hardcoded passwords or signing secrets.
 */
import crypto from 'crypto';
import type { Request, Response } from 'express';

export type UserRole = 'guest' | 'user' | 'verified_store' | 'moderator' | 'admin';

export interface AuthActor {
  id: string;
  email: string | null;
  fullName: string;
  role: UserRole;
  permissions: string[];
  jti: string;
  exp: number;
}

const TOKEN_COOKIE_NAME = 'souqi_session';
const ACCESS_TTL_SEC = Number(process.env.JWT_TTL_SECONDS || 3600); // 1 hour

const envSecret = process.env.JWT_SECRET?.trim();
if (!envSecret) {
  console.warn(
    '[AUTH] JWT_SECRET is not set in environment; generating ephemeral secret for this process.'
  );
}
const SIGNING_SECRET = envSecret || crypto.randomBytes(32).toString('hex');

// In-memory revoked token IDs for immediate logout invalidation (use Redis in multi-node prod)
const revokedJtis = new Map<string, number>();

function pruneRevokedJtis() {
  const now = Math.floor(Date.now() / 1000);
  for (const [jti, exp] of revokedJtis.entries()) {
    if (exp <= now) revokedJtis.delete(jti);
  }
}

export function revokeToken(jti: string, exp: number) {
  pruneRevokedJtis();
  revokedJtis.set(jti, exp);
}

export function isTokenRevoked(jti: string): boolean {
  pruneRevokedJtis();
  return revokedJtis.has(jti);
}

export function hashPassword(plain: string): string {
  const salt = crypto.randomBytes(16).toString('hex');
  const derived = crypto.scryptSync(plain, salt, 64).toString('hex');
  return `scrypt:${salt}:${derived}`;
}

export function verifyPassword(plain: string, storedHash: string): boolean {
  const parts = storedHash.split(':');
  if (parts.length !== 3 || parts[0] !== 'scrypt') return false;
  const [, salt, expectedHex] = parts;
  const derived = crypto.scryptSync(plain, salt, 64);
  const expected = Buffer.from(expectedHex, 'hex');
  if (derived.length !== expected.length) return false;
  return crypto.timingSafeEqual(derived, expected);
}

export function safeCompareSecret(input: string, expected: string): boolean {
  const a = Buffer.from(input, 'utf8');
  const b = Buffer.from(expected, 'utf8');
  if (a.length !== b.length) return false;
  return crypto.timingSafeEqual(a, b);
}

function base64UrlEncode(value: Buffer | string): string {
  return Buffer.from(value)
    .toString('base64')
    .replace(/=/g, '')
    .replace(/\+/g, '-')
    .replace(/\//g, '_');
}

function base64UrlDecode(value: string): string {
  const pad = value.length % 4 === 0 ? '' : '='.repeat(4 - (value.length % 4));
  const b64 = value.replace(/-/g, '+').replace(/_/g, '/') + pad;
  return Buffer.from(b64, 'base64').toString('utf8');
}

export interface SignedTokenResult {
  token: string;
  jti: string;
  expiresAt: string;
  expiresInSeconds: number;
}

export function signSessionToken(actor: Omit<AuthActor, 'jti' | 'exp'>): SignedTokenResult {
  const now = Math.floor(Date.now() / 1000);
  const exp = now + ACCESS_TTL_SEC;
  const jti = crypto.randomUUID();
  const header = base64UrlEncode(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
  const payload = base64UrlEncode(
    JSON.stringify({
      sub: actor.id,
      email: actor.email,
      name: actor.fullName,
      role: actor.role,
      perms: actor.permissions,
      jti,
      iat: now,
      exp,
    })
  );
  const sig = base64UrlEncode(
    crypto.createHmac('sha256', SIGNING_SECRET).update(`${header}.${payload}`).digest()
  );
  return {
    token: `${header}.${payload}.${sig}`,
    jti,
    expiresAt: new Date(exp * 1000).toISOString(),
    expiresInSeconds: ACCESS_TTL_SEC,
  };
}

export function verifySessionToken(token: string): AuthActor | null {
  try {
    const parts = token.split('.');
    if (parts.length !== 3) return null;
    const [header, payload, sig] = parts;
    const expectedSig = base64UrlEncode(
      crypto.createHmac('sha256', SIGNING_SECRET).update(`${header}.${payload}`).digest()
    );
    const sigBuf = Buffer.from(sig, 'utf8');
    const expBuf = Buffer.from(expectedSig, 'utf8');
    if (sigBuf.length !== expBuf.length || !crypto.timingSafeEqual(sigBuf, expBuf)) {
      return null;
    }
    const decoded = JSON.parse(base64UrlDecode(payload)) as {
      sub?: string;
      email?: string | null;
      name?: string;
      role?: UserRole;
      perms?: string[];
      jti?: string;
      exp?: number;
    };
    const now = Math.floor(Date.now() / 1000);
    if (!decoded.sub || !decoded.jti || !decoded.exp || decoded.exp <= now) {
      return null;
    }
    if (isTokenRevoked(decoded.jti)) {
      return null;
    }
    return {
      id: decoded.sub,
      email: decoded.email ?? null,
      fullName: decoded.name || 'User',
      role: decoded.role || 'user',
      permissions: Array.isArray(decoded.perms) ? decoded.perms : [],
      jti: decoded.jti,
      exp: decoded.exp,
    };
  } catch {
    return null;
  }
}

export function parseCookieHeader(cookieHeader: string | undefined): Record<string, string> {
  const out: Record<string, string> = {};
  if (!cookieHeader) return out;
  for (const pair of cookieHeader.split(';')) {
    const idx = pair.indexOf('=');
    if (idx <= 0) continue;
    const key = pair.slice(0, idx).trim();
    const val = pair.slice(idx + 1).trim();
    out[key] = decodeURIComponent(val);
  }
  return out;
}

export function extractTokenFromRequest(req: Request): {
  token: string | null;
  source: 'bearer' | 'cookie' | null;
} {
  const authHeader = req.header('authorization');
  if (authHeader?.toLowerCase().startsWith('bearer ')) {
    const token = authHeader.slice(7).trim();
    if (token) return { token, source: 'bearer' };
  }
  const cookies = parseCookieHeader(req.header('cookie'));
  if (cookies[TOKEN_COOKIE_NAME]) {
    return { token: cookies[TOKEN_COOKIE_NAME], source: 'cookie' };
  }
  return { token: null, source: null };
}

export function setSessionCookie(res: Response, token: string, maxAgeSeconds: number) {
  const secure = process.env.NODE_ENV === 'production' || process.env.COOKIE_SECURE === 'true';
  const attrs = [
    `${TOKEN_COOKIE_NAME}=${encodeURIComponent(token)}`,
    'HttpOnly',
    `Max-Age=${maxAgeSeconds}`,
    'Path=/',
    secure ? 'Secure; SameSite=None; Partitioned' : 'SameSite=Lax',
  ];
  res.setHeader('Set-Cookie', attrs.join('; '));
}

export function clearSessionCookie(res: Response) {
  const secure = process.env.NODE_ENV === 'production' || process.env.COOKIE_SECURE === 'true';
  const attrs = [
    `${TOKEN_COOKIE_NAME}=`,
    'HttpOnly',
    'Max-Age=0',
    'Path=/',
    secure ? 'Secure; SameSite=None; Partitioned' : 'SameSite=Lax',
  ];
  res.setHeader('Set-Cookie', attrs.join('; '));
}
