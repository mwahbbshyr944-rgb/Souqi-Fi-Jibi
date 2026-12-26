# Souqi Fi Jeebi (سوقي في جيبي | سوقي) — REST API Contract & Architecture Blueprint

## System Stack
- **Mobile**: Android (Kotlin + Jetpack Compose) / Flutter ready — RTL Arabic, offline drafts, client-side JPEG compression.
- **API**: Node.js (NestJS / Fastify) with `Idempotency-Key` middleware & Redis rate limiting.
- **Database**: PostgreSQL 16+ (`schema.sql`) with immutable triggers & `SELECT ... FOR UPDATE`.
- **Storage**: S3-Compatible (MinIO / Cloudflare R2) with pre-signed uploads & SHA-256 deduplication.
- **Realtime**: WebSockets (`Socket.IO` / `ws`) backed by Redis Pub/Sub for instant chat & receipt status push.

## Wallet & Finance Endpoints (`/api/v1`)
| Method | Endpoint | Auth / Permission | Status Codes |
|--------|----------|-------------------|--------------|
| `GET` | `/api/v1/wallet` | `user`, `verified_store`, `admin` | `200, 401, 500` |
| `GET` | `/api/v1/wallet/ledger` | `user`, `verified_store`, `admin` | `200, 400, 401, 500` |
| `POST` | `/api/v1/payments/receipts` | `user`, `verified_store` + `Idempotency-Key` | `201, 400, 401, 409, 422, 429, 500` |
| `POST` | `/api/v1/payments/receipts/:id/upload` | `user`, `verified_store` (multipart/S3 presigned) | `200, 400, 401, 404, 422, 429` |
| `GET` | `/api/v1/packages` | Public | `200, 500` |
| `POST` | `/api/v1/packages/purchase` | `user`, `verified_store` + `Idempotency-Key` | `201, 400, 401, 404, 409, 422, 429, 500` |
| `GET` | `/api/v1/admin/payments/receipts` | `finance.review_receipts` | `200, 401, 403, 500` |
| `POST` | `/api/v1/admin/payments/receipts/:id/approve` | `finance.review_receipts` (+ `finance.override_amount`) | `200, 400, 401, 403, 404, 409, 422, 500` |
| `POST` | `/api/v1/admin/payments/receipts/:id/reject` | `finance.review_receipts` | `200, 400, 401, 403, 404, 409, 422, 500` |
| `GET` | `/api/v1/admin/audit-logs` | `admin` | `200, 401, 403, 500` |
| `GET` | `/api/v1/admin/audit-logs/export` | `audit.export` (CSV/JSON stream) | `200, 401, 403, 429, 500` |

## HTTP Status Semantics
- `200 OK`: Query or idempotent approval/rejection succeeded.
- `201 Created`: Receipt submitted, package purchased, or listing published.
- `400 Bad Request`: Malformed JSON or missing `Idempotency-Key`.
- `401 Unauthorized`: Missing or expired JWT.
- `403 Forbidden`: RBAC permission denied (e.g. Moderator attempting `approve`).
- `404 Not Found`: Receipt, listing, or package ID not found.
- `409 Conflict`: Duplicate `reference_code`, duplicate receipt hash, insufficient balance, or immutable terminal status.
- `422 Unprocessable Entity`: Validation failed (amount < 1000 SDG, missing rejection reason, image limit exceeded).
- `429 Too Many Requests`: Redis sliding-window rate limit exceeded.
- `500 Internal Server Error`: Atomic transaction rolled back cleanly (`ROLLBACK`).
