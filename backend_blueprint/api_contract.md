# Souqi Fi Jeebi (سوقي في جيبي) — API Contract v2 (Wallet-Free)

Base URL: `/api/v1` — Currency: `SDG` — Language: Arabic (`RTL`)

## Authentication & RBAC
- `POST /admin/setup` — First-run admin setup (requires `ADMIN_BOOTSTRAP_CODE` from env; disabled once an admin exists).
- `POST /admin/login` — Email/password login verified via `scrypt`; returns `Bearer` JWT and sets `HttpOnly` cookie. All attempts logged in `audit_logs`.
- `POST /admin/refresh` — Rotates current admin JWT (`jti` revocation) and logs `admin.session.refresh`.
- `POST /admin/logout` — Revokes token & clears cookie, logging `admin.logout`.

## Pricing Plans (Editable from Admin Settings)
- `GET /plans` — Returns active plans:
  - `plan_weekly`: اشتراك أسبوعي (7 أيام) — `3,500 SDG`
  - `plan_monthly`: اشتراك شهري (30 يوماً) — `10,000 SDG`
  - `plan_quarterly`: اشتراك 3 شهور (90 يوماً) — `25,000 SDG`
  - `plan_yearly`: اشتراك سنوي (365 يوماً) — `80,000 SDG`
  - `boost_featured_7d`: تمييز منشور (Featured - 7 أيام) — `1,000 SDG`
  - `boost_bump_once`: رفع منشور (Bump - لمرة واحدة) — `500 SDG`
- `PATCH /admin/plans/:id` — Updates plan price/name/status (`plans.manage`).

## Private Subscription & Notifications Chat
- `GET /my/chat-thread` — Returns strictly the authenticated user's private thread, messages, and payment requests.
- `POST /my/chat-thread/messages` — Sends a message in the user's private thread (`dedup_key`).
- `POST /payment-requests` — Submits a receipt inside the user's private thread.
  - Required header: `Idempotency-Key`
  - Allowed `paymentChannel`: `بنك الخرطوم` | `ماي كاشي` | `برافو`
  - Rejects duplicate `(payment_channel, reference_number)` with `409 DUPLICATE_REFERENCE`.

## Admin Review & Audit
- `GET /admin/chat-threads` — Lists all user threads ordered by pending review count (`threads.review`).
- `GET /admin/chat-threads/:id/messages` — Fetches messages inside a user's thread (`threads.review`).
- `POST /admin/chat-threads/:id/messages` — Admin reply with `Idempotency-Key` & `dedup_key`.
- `POST /admin/payment-requests/:id/approve` — Activates subscription or boost + deduped `مقبول` notification + `audit_logs` (`payments.review`, `Idempotency-Key`). Protected by `trg_prevent_final_receipt_mutation`.
- `POST /admin/payment-requests/:id/reject` — Requires reason (≥ 5 chars) + deduped `مرفوض` notification + `audit_logs` (`payments.review`, `Idempotency-Key`). Protected by `trg_prevent_final_receipt_mutation`.
- `GET /admin/audit-logs` & `GET /admin/audit-logs/export` — Append-only audit logs and CSV export (`audit.export`).
