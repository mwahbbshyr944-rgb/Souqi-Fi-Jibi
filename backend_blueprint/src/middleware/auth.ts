/**
 * Souqi Fi Jeebi (سوقي في جيبي) — Authentication & RBAC Middleware
 *
 * Production mode: verifies signed Authorization: Bearer JWT or HttpOnly session cookie.
 * Development testing mode ONLY (ALLOW_DEV_HEADERS=true AND NODE_ENV !== 'production'):
 * accepts x-user-id and x-user-role ('user' | 'admin') headers for rapid local testing.
 */
import type { NextFunction, Request, Response } from 'express';
import { extractTokenFromRequest, verifySessionToken, type UserRole } from '../auth';

export interface RequestActor {
  id: string;
  email: string | null;
  fullName: string;
  role: UserRole;
  permissions: string[];
  source: 'bearer' | 'cookie' | 'dev_header';
}

export interface AuthenticatedRequest extends Request {
  actor?: RequestActor;
}

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const ALLOWED_DEV_ROLES: ReadonlySet<UserRole> = new Set(['user', 'admin', 'moderator', 'verified_store']);

const ALLOW_DEV_HEADERS =
  process.env.ALLOW_DEV_HEADERS === 'true' && process.env.NODE_ENV !== 'production';

export function resolveRequestActor(
  req: AuthenticatedRequest,
  _res: Response,
  next: NextFunction
): void {
  const { token, source } = extractTokenFromRequest(req);
  if (token && source) {
    const verified = verifySessionToken(token);
    if (verified) {
      req.actor = {
        id: verified.id,
        email: verified.email,
        fullName: verified.fullName,
        role: verified.role,
        permissions: verified.permissions,
        source,
      };
      next();
      return;
    }
  }

  // Dev-only fallback for x-user-id / x-user-role headers (strictly disabled in production)
  if (ALLOW_DEV_HEADERS) {
    const headerUserId = req.header('x-user-id')?.trim();
    const headerRole = req.header('x-user-role')?.trim().toLowerCase() as UserRole | undefined;
    if (headerUserId && headerRole && ALLOWED_DEV_ROLES.has(headerRole)) {
      if (!UUID_REGEX.test(headerUserId)) {
        next();
        return;
      }
      req.actor = {
        id: headerUserId,
        email: null,
        fullName: headerRole === 'admin' ? 'Admin (Dev)' : 'User (Dev)',
        role: headerRole,
        permissions:
          headerRole === 'admin'
            ? ['payments.review', 'threads.review', 'plans.manage', 'audit.export', 'users.manage']
            : [],
        source: 'dev_header',
      };
    }
  }

  next();
}

export function requireAuth(req: AuthenticatedRequest, res: Response, next: NextFunction): void {
  if (!req.actor) {
    res.status(401).json({
      code: 'UNAUTHORIZED',
      message: ALLOW_DEV_HEADERS
        ? 'يجب إرسال JWT صالح أو الترويستين x-user-id (UUID) و x-user-role في وضع التطوير.'
        : 'يجب تسجيل الدخول برمز جلسة صالح أولاً.',
    });
    return;
  }
  next();
}

export function requireRole(...allowedRoles: UserRole[]) {
  return (req: AuthenticatedRequest, res: Response, next: NextFunction): void => {
    if (!req.actor) {
      res.status(401).json({
        code: 'UNAUTHORIZED',
        message: 'يجب تسجيل الدخول أولاً.',
      });
      return;
    }
    if (!allowedRoles.includes(req.actor.role)) {
      res.status(403).json({
        code: 'FORBIDDEN',
        message: 'لا تملك الصلاحية المطلوبة للوصول إلى هذا المورد.',
      });
      return;
    }
    next();
  };
}

export function requirePermission(permission: string) {
  return (req: AuthenticatedRequest, res: Response, next: NextFunction): void => {
    if (!req.actor) {
      res.status(401).json({ code: 'UNAUTHORIZED', message: 'يجب تسجيل الدخول أولاً.' });
      return;
    }
    if (req.actor.role !== 'admin' && req.actor.role !== 'moderator') {
      res.status(403).json({ code: 'FORBIDDEN', message: 'صلاحية الإدارة مطلوبة.' });
      return;
    }
    if (!req.actor.permissions.includes(permission)) {
      res.status(403).json({
        code: 'MISSING_PERMISSION',
        message: `الصلاحية المطلوبة غير متوفرة: ${permission}`,
      });
      return;
    }
    next();
  };
}
