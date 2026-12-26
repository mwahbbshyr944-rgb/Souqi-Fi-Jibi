<p align="center">
  <img src="assets/brand/logo-full-256.png" alt="سوقي في جيبي — SOUQI FI JEEBI" width="160" />
</p>

# سوقي في جيبي (سوقي | SOUQI FI JEEBI)

سوق مبوّب وتجارة سوداني متكامل يدعم العربية (`RTL`) والعملة الرسمية **الجنيه السوداني (`SDG`)** مع تصميم خفيف للشبكات الضعيفة، ضغط تلقائي للصور، وحفظ المسودات محلياً.

## تشغيل الخادم الخلفي وقاعدة البيانات (`backend_blueprint/`)
```bash
cd backend_blueprint
cp .env.example .env
docker compose up --build
```
يشغّل الأمر تلقائياً:
- **PostgreSQL 16** مع تطبيق `schema.sql` وTriggers الحماية و`seed.sql`.
- **Redis 7** لإدارة المعدل والبث اللحظي.
- **MinIO (S3-Compatible)** لتخزين صور الإعلانات وإيصالات بنكك.
- **API & WebSockets (`server.ts`)** على المنفذ `4000` شاملاً جميع مسارات `/api/v1/...` والمعاملات الذرية `approveReceiptTx`, `rejectReceiptTx`, `purchasePackageTx`.

## هيكل المشروع
- `app/`: تطبيق أندرويد (Kotlin + Jetpack Compose + Room + Coil + `Cairo` / `IBM Plex Sans Arabic`).
- `assets/brand/`: أصول الهوية الرسمية للويب والموبايل (`logo-full-*`, `icon-emblem-*`, `favicon.*`, `site.webmanifest`).
- `backend_blueprint/`: خادم REST + WebSockets + PostgreSQL + Docker Compose.
- `.github/workflows/android-ci.yml`: تكامل مستمر (CI) يختبر المعاملات الذرية ويبني الخادم تلقائياً.

## الصلاحيات والهوية (RBAC & Wallet-First)
- الأدوار: زائر، مستخدم عادي، متجر موثّق، مشرف محتوى، مدير/مراجع مالي.
- صلاحيات مالية مفصولة: `finance.review_receipts`, `finance.override_amount`, `audit.export`.
- حماية قاعدة البيانات: Trigger يمنع تعديل `payment_requests` بعد الاعتماد أو الرفض، وسجل تدقيق `audit_logs` و`wallet_ledger` بصيغة `Append-Only`.
