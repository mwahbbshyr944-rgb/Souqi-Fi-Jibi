<p align="center">
  <img src="assets/brand/logo-full-256.png" alt="سوقي في جيبي — SOUQI FI JEEBI" width="160" />
</p>

# سوقي في جيبي (سوقي | SOUQI FI JEEBI)

سوق مبوّب وتجارة سوداني متكامل يدعم العربية (`RTL`) والعملة الرسمية **الجنيه السوداني (`SDG`)** بدون نظام محفظة وبدون روابط واتساب خارجية وبدون حسابات بنكية مضافة مسبقاً.

## أبرز المميزات
- **دردشة اشتراك وإشعارات خاصة لكل مستخدم** مرتبطة بـ `user_id` لرفع الإيصال عبر **بنك الخرطوم / ماي كاشي / برافو** واستقبال إشعارات الحالة (`قيد المراجعة` / `مقبول` / `مرفوض`) داخل نفس الغرفة بعزل تام بين المستخدمين.
- **منع التكرار:** تفعيل `Idempotency-Key` على الطلبات، و`dedup_key` على إشعارات الدردشة، وقيد `UNIQUE (payment_channel, reference_number)` لمنع إعادة استخدام نفس رقم المرجع داخل نفس القناة.
- **تسجيل دخول منفصل للأدمن (`/admin/login`)** مع صلاحيات RBAC وتجديد الجلسة وتسجيل الخروج وسجل تدقيق `audit_logs` غير قابل للتعديل.
- **الباقات والتسعير المعتمد (قابلة للتعديل من إعدادات الإدارة):**
  - اشتراك أسبوعي (7 أيام): **3,500 SDG**
  - اشتراك شهري (30 يوماً): **10,000 SDG**
  - اشتراك 3 شهور (90 يوماً): **25,000 SDG**
  - اشتراك سنوي (365 يوماً): **80,000 SDG**
  - تمييز منشور (Featured - 7 أيام): **1,000 SDG**
  - رفع منشور (Bump - لمرة واحدة): **500 SDG**

## تشغيل الخادم الخلفي وربط قاعدة البيانات (`backend_blueprint/`)
```bash
cd backend_blueprint
cp .env.example .env
# عدّل DATABASE_URL و JWT_SECRET و ADMIN_BOOTSTRAP_CODE داخل .env

# تشغيل كامل عبر Docker (PostgreSQL 16 + Redis + MinIO + API):
docker compose up --build

# أو للتشغيل المباشر على قاعدة PostgreSQL خارجية:
npm install
npm run build
npm run migrate     # يطبق migrations/001..005_*.sql ويتحقق من الجداول الـ11 وRLS والتريغر
npm run db:check    # يتحقق من الجداول الـ11 وRLS وuq_channel_reference(+ci) وdedup_key وtrg_prevent_final_receipt_mutation
npm start
```
### ربط تطبيق أندرويد بالخادم
- أضف قيمة `API_BASE_URL=https://your-api-domain` في ملف `.env` الرئيسي (أو في **Secrets panel** في AI Studio دون حفظ أي أسرار في الكود).
- يبدأ التطبيق بدون الحساب التجريبي «أحمد» (`u_user`)؛ تم تحديث قاعدة Room إلى الإصدار `v3` لمسح أي بيانات تجريبية قديمة تلقائياً.
- يمكنك فحص حالة الربط بقاعدة البيانات مباشرة من شاشة **الحساب ← حالة ربط قاعدة البيانات (PostgreSQL API)** عبر `GET /health`.

## هيكل المشروع
- `app/`: تطبيق أندرويد (Kotlin + Jetpack Compose + Room v3 + Coil + `Cairo` / `IBM Plex Sans Arabic`).
- `backend_blueprint/migrations/`: ملفات الترحيل المرتبة (`001..005`) للجداول الـ11 الأساسية وسياسات RLS وتريغر `trg_prevent_final_receipt_mutation`.
- `backend_blueprint/src/`: `db.ts`, `migrate.ts`, `auth.ts`, `transactions.ts`, `server.ts`.
- `assets/brand/`: أصول الهوية الرسمية للويب والموبايل.
- `.github/workflows/android-ci.yml`: CI لبناء APK، تشغيل اختبارات Robolectric، وفحص بناء TypeScript.
