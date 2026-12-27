package com.example.data.repo

import androidx.room.withTransaction
import com.example.data.db.AppSettingEntity
import com.example.data.db.AuditLogEntity
import com.example.data.db.CategoryEntity
import com.example.data.db.ChatMessageEntity
import com.example.data.db.ChatThreadEntity
import com.example.data.db.ConversationEntity
import com.example.data.db.DalalDatabase
import com.example.data.db.IdempotencyKeyEntity
import com.example.data.db.ListingBoostEntity
import com.example.data.db.ListingEntity
import com.example.data.db.ListingImageEntity
import com.example.data.db.LocationEntity
import com.example.data.db.MessageEntity
import com.example.data.db.NotificationDeliveryEntity
import com.example.data.db.PaymentRequestEntity
import com.example.data.db.ReportEntity
import com.example.data.db.SeedData
import com.example.data.db.SubscriptionEntity
import com.example.data.db.SubscriptionPlanEntity
import com.example.data.db.UserEntity
import com.example.data.model.AdminSession
import com.example.data.model.ListingStatus
import com.example.data.model.PaymentChannel
import com.example.data.model.PaymentStatus
import com.example.data.model.Permissions
import com.example.data.model.PlanKind
import com.example.data.model.TxResult
import com.example.data.model.UserRole
import com.example.data.model.formatSdg
import com.example.data.util.ImageCompressor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

data class DraftImageItem(
    val uriOrKey: String,
    val originalSizeKb: Int,
    val compressedSizeKb: Int,
    val isCover: Boolean = false,
)

class MarketplaceRepository(private val db: DalalDatabase) {
    val users: Flow<List<UserEntity>> = db.userDao().observeAll()
    val categories: Flow<List<CategoryEntity>> = db.catalogDao().observeCategories()
    val locations: Flow<List<LocationEntity>> = db.catalogDao().observeLocations()
    val plans: Flow<List<SubscriptionPlanEntity>> = db.catalogDao().observePlans()
    val listings: Flow<List<ListingEntity>> = db.listingDao().observeAll()
    val conversations: Flow<List<ConversationEntity>> = db.chatDao().observeConversations()
    val allChatThreads: Flow<List<ChatThreadEntity>> = db.subscriptionChatDao().observeAllThreads()
    val paymentRequests: Flow<List<PaymentRequestEntity>> = db.subscriptionChatDao().observeAllPaymentRequests()
    val subscriptions: Flow<List<SubscriptionEntity>> = db.subscriptionChatDao().observeAllSubscriptions()
    val boosts: Flow<List<ListingBoostEntity>> = db.subscriptionChatDao().observeAllBoosts()
    val notificationDeliveries: Flow<List<NotificationDeliveryEntity>> = db.subscriptionChatDao().observeDeliveries()
    val reports: Flow<List<ReportEntity>> = db.adminDao().observeReports()
    val auditLogs: Flow<List<AuditLogEntity>> = db.adminDao().observeAuditLogs()
    val settings: Flow<List<AppSettingEntity>> = db.adminDao().observeSettings()

    fun observeThreadForUser(userId: String): Flow<ChatThreadEntity?> =
        db.subscriptionChatDao().observeThreadForUser(userId)

    fun observeThreadMessages(threadId: String): Flow<List<ChatMessageEntity>> =
        db.subscriptionChatDao().observeThreadMessages(threadId)

    fun observeUserPayments(userId: String): Flow<List<PaymentRequestEntity>> =
        db.subscriptionChatDao().observeUserPaymentRequests(userId)

    fun observeUserSubscriptions(userId: String): Flow<List<SubscriptionEntity>> =
        db.subscriptionChatDao().observeUserSubscriptions(userId)

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        db.chatDao().observeMessages(conversationId)

    fun observeListingImages(listingId: String): Flow<List<ListingImageEntity>> =
        db.listingDao().observeImagesForListing(listingId)

    suspend fun ensureSeeded() {
        val existingUsers = db.userDao().observeAll().first()
        if (existingUsers.isNotEmpty()) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.userDao().insertAll(SeedData.users(now))
            db.catalogDao().insertCategories(SeedData.categories())
            db.catalogDao().insertLocations(SeedData.locations())
            db.catalogDao().insertPlans(SeedData.plans())
            db.listingDao().insertAll(SeedData.listings(now))
            db.listingDao().insertImages(SeedData.listingImages())
            db.chatDao().insertConversations(SeedData.conversations(now))
            db.chatDao().insertMessages(SeedData.messages(now))
            db.subscriptionChatDao().insertThreadsSeed(SeedData.chatThreads(now))
            db.subscriptionChatDao().insertPaymentRequestsSeed(SeedData.paymentRequests(now))
            db.subscriptionChatDao().insertThreadMessagesSeed(SeedData.chatMessages(now))
            db.subscriptionChatDao().insertDeliveriesSeed(SeedData.notificationDeliveries(now))
            db.adminDao().insertReports(SeedData.reports(now))
            db.adminDao().insertAuditLogsSeed(SeedData.auditLogs(now))
            db.adminDao().insertSettingsSeed(SeedData.settings())
        }
    }

    // =========================================================================
    // Admin Setup / Login / Refresh / Logout (Zero hardcoded passwords)
    // =========================================================================
    suspend fun needsAdminSetup(): Boolean = db.userDao().countAdminsWithPassword() == 0

    suspend fun setupAdminAccount(
        email: String,
        fullName: String,
        password: String,
    ): TxResult<AdminSession> {
        val cleanEmail = email.trim().lowercase()
        if (!cleanEmail.contains("@") || password.length < 8) {
            return TxResult.Error(422, "INVALID_INPUT", "أدخل بريداً إلكترونياً صالحاً وكلمة مرور لا تقل عن 8 أحرف.")
        }
        return db.withTransaction {
            if (db.userDao().countAdminsWithPassword() > 0) {
                return@withTransaction TxResult.Error(409, "ADMIN_EXISTS", "تم إعداد حساب المدير مسبقاً.")
            }
            val now = System.currentTimeMillis()
            val perms = listOf(
                Permissions.PAYMENTS_REVIEW,
                Permissions.THREADS_REVIEW,
                Permissions.PLANS_MANAGE,
                Permissions.AUDIT_EXPORT,
                Permissions.LISTINGS_MODERATE,
                Permissions.SETTINGS_MANAGE,
            )
            val existingAdmin = db.userDao().getById("u_admin")
            val admin = (existingAdmin ?: UserEntity(
                id = "u_admin",
                fullName = fullName.ifBlank { "مدير النظام" },
                phone = "",
                email = cleanEmail,
                passwordHash = null,
                role = UserRole.ADMIN.code,
                permissionsCsv = perms.joinToString(","),
                joinedAt = now,
            )).copy(
                fullName = fullName.ifBlank { existingAdmin?.fullName ?: "مدير النظام" },
                email = cleanEmail,
                passwordHash = hashPassword(password),
                role = UserRole.ADMIN.code,
                permissionsCsv = perms.joinToString(","),
            )
            db.userDao().upsert(admin)
            db.adminDao().appendAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(8)}",
                    actorId = admin.id,
                    actorName = admin.fullName,
                    actorRole = admin.role,
                    action = "admin.setup",
                    targetType = "auth",
                    targetId = admin.id,
                    detailsAr = "إعداد حساب المدير الأول ($cleanEmail)",
                    createdAt = now,
                ),
            )
            TxResult.Success(201, createAdminSession(admin, now), "تم إعداد حساب المدير وتسجيل الدخول بنجاح.")
        }
    }

    suspend fun loginAdmin(email: String, password: String): TxResult<AdminSession> {
        val cleanEmail = email.trim().lowercase()
        val now = System.currentTimeMillis()
        if (cleanEmail.isEmpty() || password.isEmpty()) {
            return TxResult.Error(422, "MISSING_CREDENTIALS", "البريد الإلكتروني وكلمة المرور مطلوبان.")
        }
        val user = db.userDao().findByEmail(cleanEmail)
        val isAdminRole = user != null && (user.role == UserRole.ADMIN.code || user.role == UserRole.MODERATOR.code)
        val verified = user != null && isAdminRole && user.passwordHash != null && verifyPassword(password, user.passwordHash)

        db.adminDao().appendAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID().toString().take(8)}",
                actorId = user?.id,
                actorName = if (verified) user!!.fullName else cleanEmail,
                actorRole = user?.role ?: "unknown",
                action = if (verified) "admin.login.success" else "admin.login.failed",
                targetType = "auth",
                targetId = user?.id ?: cleanEmail,
                detailsAr = if (verified) {
                    "تسجيل دخول ناجح إلى لوحة الإدارة ($cleanEmail)"
                } else {
                    "محاولة دخول فاشلة إلى لوحة الإدارة ($cleanEmail)"
                },
                createdAt = now,
            ),
        )

        if (!verified || user == null) {
            return TxResult.Error(401, "INVALID_CREDENTIALS", "بيانات الدخول غير صحيحة أو الحساب لا يملك صلاحية الإدارة.")
        }
        return TxResult.Success(200, createAdminSession(user, now), "تم تسجيل الدخول بنجاح.")
    }

    suspend fun refreshAdminSession(current: AdminSession): TxResult<AdminSession> {
        val user = db.userDao().getById(current.userId)
            ?: return TxResult.Error(401, "SESSION_INVALID", "الجلسة غير صالحة.")
        val now = System.currentTimeMillis()
        db.adminDao().appendAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID().toString().take(8)}",
                actorId = user.id,
                actorName = user.fullName,
                actorRole = user.role,
                action = "admin.session.refresh",
                targetType = "auth",
                targetId = user.id,
                detailsAr = "تجديد وتدوير جلسة الإدارة بنجاح.",
                createdAt = now,
            ),
        )
        return TxResult.Success(200, createAdminSession(user, now), "تم تجديد الجلسة بنجاح.")
    }

    suspend fun logoutAdmin(session: AdminSession?) {
        if (session == null) return
        val now = System.currentTimeMillis()
        db.adminDao().appendAuditLog(
            AuditLogEntity(
                id = "aud_${UUID.randomUUID().toString().take(8)}",
                actorId = session.userId,
                actorName = session.fullName,
                actorRole = session.role,
                action = "admin.logout",
                targetType = "auth",
                targetId = session.userId,
                detailsAr = "تسجيل خروج آمن من لوحة الإدارة.",
                createdAt = now,
            ),
        )
    }

    private fun createAdminSession(user: UserEntity, nowMs: Long): AdminSession {
        val perms = user.permissionsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val tokenId = UUID.randomUUID().toString().replace("-", "").take(12)
        return AdminSession(
            userId = user.id,
            fullName = user.fullName,
            email = user.email.orEmpty(),
            role = user.role,
            permissions = perms,
            tokenPreview = "jwt_${tokenId}…",
            issuedAtMs = nowMs,
            expiresAtMs = nowMs + 3_600_000L,
        )
    }

    private fun hashPassword(plain: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val digest = sha256Hex("$salt:$plain")
        return "sha256s:$salt:$digest"
    }

    private fun verifyPassword(plain: String, stored: String): Boolean {
        val parts = stored.split(":")
        if (parts.size != 3 || parts[0] != "sha256s") return false
        val actual = sha256Hex("${parts[1]}:$plain").toByteArray()
        val expected = parts[2].toByteArray()
        return MessageDigest.isEqual(actual, expected)
    }

    private fun sha256Hex(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    // =========================================================================
    // Private Subscription Thread + Deduped Notifications
    // =========================================================================
    suspend fun ensurePrivateThread(user: UserEntity): ChatThreadEntity {
        val existing = db.subscriptionChatDao().getThreadForUser(user.id)
        if (existing != null) return existing
        val thread = ChatThreadEntity(
            id = "thr_${user.id}",
            userId = user.id,
            userName = user.fullName,
            lastMessageText = "مرحباً! هذه غرفتك الخاصة للاشتراك والإشعارات.",
            lastMessageAt = System.currentTimeMillis(),
        )
        db.subscriptionChatDao().insertThread(thread)
        return thread
    }

    suspend fun markThreadReadByUser(threadId: String) {
        db.subscriptionChatDao().markReadByUser(threadId)
    }

    suspend fun markThreadReadByAdmin(threadId: String) {
        db.subscriptionChatDao().markReadByAdmin(threadId)
    }

    suspend fun sendDedupThreadMessageTx(
        threadId: String,
        targetUserId: String,
        senderId: String?,
        senderRole: String,
        eventType: String,
        dedupKey: String,
        body: String,
        statusBadge: String? = null,
        paymentRequestId: String? = null,
        attachmentKey: String? = null,
        idempotencyKey: String? = null,
    ): Boolean {
        val clean = body.trim()
        if (clean.isEmpty()) return false
        return db.withTransaction {
            val existingDelivery = db.subscriptionChatDao().getDeliveryByDedupKey(dedupKey)
            if (existingDelivery != null) return@withTransaction false

            val msgId = "cm_${UUID.randomUUID().toString().take(8)}"
            val now = System.currentTimeMillis()
            val insertedRow = db.subscriptionChatDao().insertThreadMessage(
                ChatMessageEntity(
                    id = msgId,
                    threadId = threadId,
                    senderId = senderId,
                    senderRole = senderRole,
                    paymentRequestId = paymentRequestId,
                    statusBadge = statusBadge,
                    body = clean,
                    attachmentKey = attachmentKey,
                    dedupKey = dedupKey,
                    createdAt = now,
                ),
            )
            if (insertedRow == -1L) return@withTransaction false

            db.subscriptionChatDao().insertDelivery(
                NotificationDeliveryEntity(
                    id = "nd_${UUID.randomUUID().toString().take(8)}",
                    dedupKey = dedupKey,
                    idempotencyKey = idempotencyKey,
                    userId = targetUserId,
                    threadId = threadId,
                    paymentRequestId = paymentRequestId,
                    eventType = eventType,
                    chatMessageId = msgId,
                    deliveredAt = now,
                ),
            )
            db.subscriptionChatDao().updateThreadPreview(
                threadId = threadId,
                text = clean.lineSequence().firstOrNull() ?: clean,
                at = now,
                adminInc = if (senderRole == "user") 1 else 0,
                userInc = if (senderRole != "user") 1 else 0,
            )
            true
        }
    }

    /**
     * Atomic Submission inside the user's private chat thread.
     * Enforces Idempotency-Key, UNIQUE (paymentChannel, referenceNumber), and dedup_key.
     */
    suspend fun submitPaymentRequestTx(
        actor: UserEntity,
        planId: String,
        channel: PaymentChannel,
        referenceNumber: String,
        amountSdg: Long,
        receiptUriOrKey: String,
        receiptSha256: String,
        targetListingId: String? = null,
        idempotencyKey: String = "idem_submit_${actor.id}_${channel.name}_${referenceNumber.trim()}",
    ): TxResult<PaymentRequestEntity> {
        if (actor.role == UserRole.GUEST.code) {
            return TxResult.Error(401, "UNAUTHORIZED", "يرجى التبديل إلى حساب مستخدم لإرسال طلب الاشتراك.")
        }
        val cleanRef = referenceNumber.trim().uppercase()
        if (cleanRef.length < 4) {
            return TxResult.Error(422, "INVALID_REFERENCE", "رقم المرجع يجب أن يكون 4 خانات على الأقل.")
        }
        if (amountSdg <= 0L) {
            return TxResult.Error(422, "INVALID_AMOUNT", "يرجى إدخال مبلغ صحيح بعملة SDG.")
        }
        if (receiptUriOrKey.isBlank()) {
            return TxResult.Error(422, "MISSING_RECEIPT", "صورة الإيصال مطلوبة لإرسال الطلب.")
        }

        return try {
            db.withTransaction {
                val idem = db.subscriptionChatDao().getIdempotencyKey(idempotencyKey)
                if (idem != null) {
                    val existing = db.subscriptionChatDao().findByChannelAndReference(channel.labelAr, cleanRef)
                    if (existing != null) {
                        return@withTransaction TxResult.Success(200, existing, "تم استلام هذا الطلب مسبقاً (Idempotent).")
                    }
                }

                val plan = db.catalogDao().getPlanById(planId)
                    ?: return@withTransaction TxResult.Error(404, "PLAN_NOT_FOUND", "الباقة المطلوبة غير متاحة.")

                if ((plan.kind == PlanKind.FEATURED.code || plan.kind == PlanKind.BUMP.code) && targetListingId.isNullOrBlank()) {
                    return@withTransaction TxResult.Error(422, "LISTING_REQUIRED", "اختر الإعلان المستهدف لخدمة التمييز أو الرفع.")
                }

                val dupRef = db.subscriptionChatDao().findByChannelAndReference(channel.labelAr, cleanRef)
                if (dupRef != null) {
                    return@withTransaction TxResult.Error(
                        409,
                        "DUPLICATE_REFERENCE",
                        "رقم المرجع ($cleanRef) مستخدم مسبقاً داخل قناة (${channel.labelAr}). لا يمكن إعادة استخدام الإيصال.",
                    )
                }

                val thread = ensurePrivateThread(actor)
                val now = System.currentTimeMillis()
                val reqId = "pr_${UUID.randomUUID().toString().take(8)}"
                val request = PaymentRequestEntity(
                    id = reqId,
                    userId = actor.id,
                    userName = actor.fullName,
                    planId = plan.id,
                    planNameAr = plan.nameAr,
                    targetListingId = targetListingId,
                    threadId = thread.id,
                    paymentChannel = channel.labelAr,
                    referenceNumber = cleanRef,
                    amountSdg = amountSdg,
                    receiptUriOrKey = receiptUriOrKey,
                    receiptSha256 = receiptSha256,
                    status = PaymentStatus.PENDING_REVIEW.code,
                    createdAt = now,
                    idempotencyKey = idempotencyKey,
                )
                db.subscriptionChatDao().insertPaymentRequest(request)

                val body = buildString {
                    appendLine("تم إرسال طلب ${plan.nameAr}")
                    appendLine("القناة: ${channel.labelAr}")
                    appendLine("رقم المرجع: $cleanRef")
                    appendLine("المبلغ: ${formatSdg(amountSdg)}")
                    append("الحالة: قيد المراجعة")
                }

                val dedupKey = "payment:$reqId:submitted"
                val msgId = "cm_${UUID.randomUUID().toString().take(8)}"
                db.subscriptionChatDao().insertThreadMessage(
                    ChatMessageEntity(
                        id = msgId,
                        threadId = thread.id,
                        senderId = actor.id,
                        senderRole = "user",
                        paymentRequestId = reqId,
                        statusBadge = PaymentStatus.PENDING_REVIEW.code,
                        body = body,
                        attachmentKey = receiptUriOrKey,
                        dedupKey = dedupKey,
                        createdAt = now,
                    ),
                )
                db.subscriptionChatDao().insertDelivery(
                    NotificationDeliveryEntity(
                        id = "nd_${UUID.randomUUID().toString().take(8)}",
                        dedupKey = dedupKey,
                        idempotencyKey = idempotencyKey,
                        userId = actor.id,
                        threadId = thread.id,
                        paymentRequestId = reqId,
                        eventType = "payment_submitted",
                        chatMessageId = msgId,
                        deliveredAt = now,
                    ),
                )
                db.subscriptionChatDao().updateThreadPreview(
                    threadId = thread.id,
                    text = "طلب ${plan.nameAr} — قيد المراجعة",
                    at = now,
                    adminInc = 1,
                    userInc = 0,
                )
                db.subscriptionChatDao().insertIdempotencyKey(
                    IdempotencyKeyEntity(idempotencyKey, "submitPaymentRequestTx", "pending:$reqId", 201, now),
                )
                db.adminDao().appendAuditLog(
                    AuditLogEntity(
                        id = "aud_${UUID.randomUUID().toString().take(8)}",
                        actorId = actor.id,
                        actorName = actor.fullName,
                        actorRole = actor.role,
                        action = "payment_request.submit",
                        targetType = "payment_request",
                        targetId = reqId,
                        detailsAr = "رفع إيصال (${channel.labelAr} / $cleanRef) لطلب ${plan.nameAr} بمبلغ ${formatSdg(amountSdg)}",
                        newState = PaymentStatus.PENDING_REVIEW.code,
                        createdAt = now,
                    ),
                )
                TxResult.Success(201, request, "تم إرسال الطلب إلى غرفتك الخاصة بحالة: قيد المراجعة.")
            }
        } catch (e: Exception) {
            TxResult.Error(409, "CONFLICT", "تعذر إرسال الطلب: رقم المرجع مستخدم مسبقاً في نفس القناة.")
        }
    }

    /**
     * Admin Atomic Approval: activates subscription or listing boost + deduped chat notification + audit log.
     * Mirrors PostgreSQL trg_prevent_final_receipt_mutation.
     */
    suspend fun approvePaymentRequestTx(
        requestId: String,
        actor: UserEntity,
        idempotencyKey: String = "idem_approve_$requestId",
    ): TxResult<PaymentRequestEntity> {
        if (!actor.hasPermission(Permissions.PAYMENTS_REVIEW)) {
            return TxResult.Error(403, "FORBIDDEN", "ليس لديك صلاحية payments.review لاعتماد الإيصالات.")
        }
        return db.withTransaction {
            val request = db.subscriptionChatDao().getPaymentRequest(requestId)
                ?: return@withTransaction TxResult.Error(404, "NOT_FOUND", "طلب الدفع غير موجود.")

            val idem = db.subscriptionChatDao().getIdempotencyKey(idempotencyKey)
            if (idem != null && request.status == PaymentStatus.APPROVED.code) {
                return@withTransaction TxResult.Success(200, request, "تم اعتماد الطلب مسبقاً (Idempotent).")
            }

            if (request.status != PaymentStatus.PENDING_REVIEW.code) {
                return@withTransaction TxResult.Error(
                    409,
                    "FINAL_RECEIPT_IMMUTABLE",
                    "لا يمكن تعديل إيصال نهائي (الحالة الحالية: ${request.status}) — محمي بتريغر trg_prevent_final_receipt_mutation.",
                )
            }

            val plan = db.catalogDao().getPlanById(request.planId)
                ?: return@withTransaction TxResult.Error(404, "PLAN_NOT_FOUND", "الباقة غير موجودة.")

            val now = System.currentTimeMillis()
            val updated = request.copy(
                status = PaymentStatus.APPROVED.code,
                reviewedBy = actor.fullName,
                reviewedAt = now,
            )
            db.subscriptionChatDao().updatePaymentRequest(updated)

            val summary = when (plan.kind) {
                PlanKind.SUBSCRIPTION.code -> {
                    val expiresAt = now + plan.durationDays.coerceAtLeast(1) * 86_400_000L
                    db.subscriptionChatDao().insertSubscription(
                        SubscriptionEntity(
                            id = "sub_${UUID.randomUUID().toString().take(8)}",
                            userId = request.userId,
                            planId = plan.id,
                            planNameAr = plan.nameAr,
                            paymentRequestId = request.id,
                            status = "active",
                            startsAt = now,
                            expiresAt = expiresAt,
                        ),
                    )
                    "تم تفعيل ${plan.nameAr} لمدة ${plan.durationDays} يوماً."
                }
                PlanKind.FEATURED.code -> {
                    val listingId = request.targetListingId ?: "unknown"
                    val expiresAt = now + plan.durationDays.coerceAtLeast(1) * 86_400_000L
                    db.listingDao().markPromoted(listingId, pinned = true, bumpedAt = now)
                    db.subscriptionChatDao().insertBoost(
                        ListingBoostEntity(
                            id = "bst_${UUID.randomUUID().toString().take(8)}",
                            userId = request.userId,
                            listingId = listingId,
                            planId = plan.id,
                            paymentRequestId = request.id,
                            kind = PlanKind.FEATURED.code,
                            startsAt = now,
                            expiresAt = expiresAt,
                        ),
                    )
                    "تم تمييز المنشور لمدة ${plan.durationDays} أيام."
                }
                else -> {
                    val listingId = request.targetListingId ?: "unknown"
                    db.listingDao().updateBumpedAt(listingId, now)
                    db.subscriptionChatDao().insertBoost(
                        ListingBoostEntity(
                            id = "bst_${UUID.randomUUID().toString().take(8)}",
                            userId = request.userId,
                            listingId = listingId,
                            planId = plan.id,
                            paymentRequestId = request.id,
                            kind = PlanKind.BUMP.code,
                            startsAt = now,
                            expiresAt = null,
                        ),
                    )
                    "تم رفع المنشور (Bump) إلى مقدمة القائمة."
                }
            }

            val dedupKey = "payment:${request.id}:approved"
            val msgId = "cm_${UUID.randomUUID().toString().take(8)}"
            val inserted = db.subscriptionChatDao().insertThreadMessage(
                ChatMessageEntity(
                    id = msgId,
                    threadId = request.threadId,
                    senderId = actor.id,
                    senderRole = "system",
                    paymentRequestId = request.id,
                    statusBadge = PaymentStatus.APPROVED.code,
                    body = "مقبول ✅ — تمت مراجعة إيصال (${request.paymentChannel} / مرجع ${request.referenceNumber}).\n$summary",
                    dedupKey = dedupKey,
                    createdAt = now,
                ),
            )
            if (inserted != -1L) {
                db.subscriptionChatDao().insertDelivery(
                    NotificationDeliveryEntity(
                        id = "nd_${UUID.randomUUID().toString().take(8)}",
                        dedupKey = dedupKey,
                        idempotencyKey = idempotencyKey,
                        userId = request.userId,
                        threadId = request.threadId,
                        paymentRequestId = request.id,
                        eventType = "payment_approved",
                        chatMessageId = msgId,
                        deliveredAt = now,
                    ),
                )
                db.subscriptionChatDao().updateThreadPreview(
                    threadId = request.threadId,
                    text = "مقبول ✅ — $summary",
                    at = now,
                    adminInc = 0,
                    userInc = 1,
                )
            }

            db.subscriptionChatDao().insertIdempotencyKey(
                IdempotencyKeyEntity(idempotencyKey, "approvePaymentRequestTx", "approved:${request.id}", 200, now),
            )
            db.adminDao().appendAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(8)}",
                    actorId = actor.id,
                    actorName = actor.fullName,
                    actorRole = actor.role,
                    action = "payment_request.approve",
                    targetType = "payment_request",
                    targetId = request.id,
                    detailsAr = "اعتماد إيصال (${request.paymentChannel} / ${request.referenceNumber}) • $summary",
                    previousState = PaymentStatus.PENDING_REVIEW.code,
                    newState = PaymentStatus.APPROVED.code,
                    createdAt = now,
                ),
            )

            TxResult.Success(200, updated, "تم قبول الإيصال وإرسال إشعار داخل غرفة المستخدم.")
        }
    }

    /**
     * Admin Atomic Rejection: requires reason >= 5 chars + deduped chat notification + audit log.
     */
    suspend fun rejectPaymentRequestTx(
        requestId: String,
        actor: UserEntity,
        reason: String,
        idempotencyKey: String = "idem_reject_$requestId",
    ): TxResult<PaymentRequestEntity> {
        if (!actor.hasPermission(Permissions.PAYMENTS_REVIEW)) {
            return TxResult.Error(403, "FORBIDDEN", "ليس لديك صلاحية payments.review لرفض الإيصالات.")
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 5) {
            return TxResult.Error(422, "REASON_REQUIRED", "سبب الرفض إلزامي ويجب ألا يقل عن 5 أحرف.")
        }

        return db.withTransaction {
            val request = db.subscriptionChatDao().getPaymentRequest(requestId)
                ?: return@withTransaction TxResult.Error(404, "NOT_FOUND", "طلب الدفع غير موجود.")

            if (request.status != PaymentStatus.PENDING_REVIEW.code) {
                return@withTransaction TxResult.Error(
                    409,
                    "FINAL_RECEIPT_IMMUTABLE",
                    "لا يمكن رفض أو تعديل إيصال نهائي — محمي بتريغر trg_prevent_final_receipt_mutation.",
                )
            }

            val now = System.currentTimeMillis()
            val updated = request.copy(
                status = PaymentStatus.REJECTED.code,
                rejectionReason = cleanReason,
                reviewedBy = actor.fullName,
                reviewedAt = now,
            )
            db.subscriptionChatDao().updatePaymentRequest(updated)

            val dedupKey = "payment:${request.id}:rejected"
            val msgId = "cm_${UUID.randomUUID().toString().take(8)}"
            val inserted = db.subscriptionChatDao().insertThreadMessage(
                ChatMessageEntity(
                    id = msgId,
                    threadId = request.threadId,
                    senderId = actor.id,
                    senderRole = "system",
                    paymentRequestId = request.id,
                    statusBadge = PaymentStatus.REJECTED.code,
                    body = "مرفوض ❌ — تعذّر اعتماد إيصال (${request.paymentChannel} / مرجع ${request.referenceNumber}).\nالسبب: $cleanReason",
                    dedupKey = dedupKey,
                    createdAt = now,
                ),
            )
            if (inserted != -1L) {
                db.subscriptionChatDao().insertDelivery(
                    NotificationDeliveryEntity(
                        id = "nd_${UUID.randomUUID().toString().take(8)}",
                        dedupKey = dedupKey,
                        idempotencyKey = idempotencyKey,
                        userId = request.userId,
                        threadId = request.threadId,
                        paymentRequestId = request.id,
                        eventType = "payment_rejected",
                        chatMessageId = msgId,
                        deliveredAt = now,
                    ),
                )
                db.subscriptionChatDao().updateThreadPreview(
                    threadId = request.threadId,
                    text = "مرفوض ❌ — $cleanReason",
                    at = now,
                    adminInc = 0,
                    userInc = 1,
                )
            }

            db.subscriptionChatDao().insertIdempotencyKey(
                IdempotencyKeyEntity(idempotencyKey, "rejectPaymentRequestTx", "rejected:${request.id}", 200, now),
            )
            db.adminDao().appendAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(8)}",
                    actorId = actor.id,
                    actorName = actor.fullName,
                    actorRole = actor.role,
                    action = "payment_request.reject",
                    targetType = "payment_request",
                    targetId = request.id,
                    detailsAr = "رفض نهائي لإيصال (${request.paymentChannel} / ${request.referenceNumber}) • السبب: $cleanReason",
                    previousState = PaymentStatus.PENDING_REVIEW.code,
                    newState = PaymentStatus.REJECTED.code,
                    createdAt = now,
                ),
            )
            TxResult.Success(200, updated, "تم رفض الطلب نهائياً وإرسال السبب في غرفة المستخدم.")
        }
    }

    suspend fun updatePlanPrice(
        actor: UserEntity,
        plan: SubscriptionPlanEntity,
        newPriceSdg: Long,
    ): TxResult<SubscriptionPlanEntity> {
        if (!actor.hasPermission(Permissions.PLANS_MANAGE)) {
            return TxResult.Error(403, "FORBIDDEN", "تعديل الأسعار يتطلب صلاحية plans.manage.")
        }
        if (newPriceSdg <= 0L) {
            return TxResult.Error(422, "INVALID_PRICE", "السعر يجب أن يكون أكبر من صفر (SDG).")
        }
        val now = System.currentTimeMillis()
        val updated = plan.copy(priceSdg = newPriceSdg)
        db.withTransaction {
            db.catalogDao().updatePlan(updated)
            db.adminDao().appendAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(8)}",
                    actorId = actor.id,
                    actorName = actor.fullName,
                    actorRole = actor.role,
                    action = "plan.price_updated",
                    targetType = "subscription_plan",
                    targetId = plan.id,
                    detailsAr = "تعديل سعر ${plan.nameAr} من ${formatSdg(plan.priceSdg)} إلى ${formatSdg(newPriceSdg)}",
                    previousState = plan.priceSdg.toString(),
                    newState = newPriceSdg.toString(),
                    createdAt = now,
                ),
            )
        }
        return TxResult.Success(200, updated, "تم تحديث السعر إلى ${formatSdg(newPriceSdg)}")
    }

    // =========================================================================
    // Marketplace Listings, Buyer-Seller Chat & Moderation
    // =========================================================================
    suspend fun createListingOrDraft(
        actor: UserEntity,
        categoryId: String,
        subCategoryName: String,
        title: String,
        description: String,
        priceSdg: Long,
        negotiable: Boolean,
        conditionAr: String,
        stateAr: String,
        cityAr: String,
        neighborhoodAr: String,
        images: List<DraftImageItem>,
        saveAsDraft: Boolean,
        isFeaturedRequest: Boolean = false,
    ): TxResult<ListingEntity> {
        if (actor.role == UserRole.GUEST.code) {
            return TxResult.Error(401, "UNAUTHORIZED", "يجب الدخول بحساب مستخدم أو متجر لنشر إعلان.")
        }
        val cleanTitle = title.trim()
        if (!saveAsDraft && cleanTitle.length < 5) {
            return TxResult.Error(422, "VALIDATION_ERROR", "عنوان الإعلان يجب أن لا يقل عن 5 أحرف.")
        }
        if (!saveAsDraft && priceSdg <= 0L) {
            return TxResult.Error(422, "VALIDATION_ERROR", "يرجى إدخال سعر صحيح بعملة SDG.")
        }

        val maxImagesKey = when {
            actor.role == UserRole.VERIFIED_STORE.code -> "img_limit_store"
            isFeaturedRequest -> "img_limit_featured"
            else -> "img_limit_user"
        }
        val maxImages = db.adminDao().getSettingInt(maxImagesKey) ?: 6
        if (images.size > maxImages) {
            return TxResult.Error(422, "IMAGE_LIMIT", "تجاوزت حد الصور المسموح لدورك ($maxImages صور).")
        }

        val maxActiveKey = if (actor.role == UserRole.VERIFIED_STORE.code) "ad_limit_store_basic" else "ad_limit_user_active"
        val maxActive = db.adminDao().getSettingInt(maxActiveKey) ?: 5
        val expiryDays = db.adminDao().getSettingInt("ad_expiry_days") ?: 30
        val dupHash = ImageCompressor.sha256Short("${actor.id}|${cleanTitle.lowercase()}|$categoryId|$priceSdg")

        return db.withTransaction {
            if (!saveAsDraft) {
                val activeCount = db.listingDao().countActiveBySeller(actor.id)
                if (activeCount >= maxActive) {
                    return@withTransaction TxResult.Error(
                        409,
                        "ACTIVE_LIMIT_REACHED",
                        "وصلت للحد الأقصى للإعلانات النشطة ($maxActive). اشترك في إحدى الباقات من دردشة الاشتراك.",
                    )
                }
                val dup = db.listingDao().findDuplicate(actor.id, dupHash)
                if (dup != null) {
                    return@withTransaction TxResult.Error(
                        409,
                        "DUPLICATE_LISTING",
                        "تم منع التكرار: لديك إعلان مشابه بالفعل. استخدم خيار «رفع منشور (Bump)».",
                    )
                }
            }

            val now = System.currentTimeMillis()
            val cover = images.firstOrNull { it.isCover }?.uriOrKey
                ?: images.firstOrNull()?.uriOrKey
                ?: defaultCoverForCategory(categoryId)
            val id = "lst_${UUID.randomUUID().toString().take(8)}"
            val entity = ListingEntity(
                id = id,
                sellerId = actor.id,
                sellerName = actor.storeName ?: actor.fullName,
                sellerVerified = actor.storeVerified,
                sellerPhone = actor.phone.ifBlank { "0912345678" },
                categoryId = categoryId,
                subCategoryName = subCategoryName,
                title = cleanTitle.ifBlank { "مسودة إعلان بدون عنوان" },
                description = description.trim(),
                priceSdg = priceSdg,
                negotiable = negotiable,
                conditionAr = conditionAr,
                stateAr = stateAr,
                cityAr = cityAr,
                neighborhoodAr = neighborhoodAr,
                status = if (saveAsDraft) ListingStatus.DRAFT.code else ListingStatus.ACTIVE.code,
                isFeatured = false,
                isPinned = false,
                bumpedAt = now,
                createdAt = now,
                expiresAt = now + expiryDays * 86_400_000L,
                viewCount = 0,
                duplicateHash = dupHash,
                coverKey = cover,
                specBadge = if (saveAsDraft) "مسودة محلية" else conditionAr,
            )
            db.listingDao().upsert(entity)

            if (images.isNotEmpty()) {
                db.listingDao().insertImages(
                    images.mapIndexed { idx, img ->
                        ListingImageEntity(
                            id = "img_${id}_$idx",
                            listingId = id,
                            uriOrKey = img.uriOrKey,
                            sortOrder = idx,
                            isCover = img.isCover || idx == 0,
                            originalSizeKb = img.originalSizeKb,
                            compressedSizeKb = img.compressedSizeKb,
                        )
                    },
                )
            }

            TxResult.Success(
                201,
                entity,
                if (saveAsDraft) "تم حفظ المسودة محلياً للعمل بدون إنترنت." else "تم نشر الإعلان بنجاح!",
            )
        }
    }

    suspend fun bumpListing(actor: UserEntity, listingId: String): TxResult<Unit> {
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.listingDao().updateBumpedAt(listingId, now)
            db.adminDao().appendAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(8)}",
                    actorId = actor.id,
                    actorName = actor.fullName,
                    actorRole = actor.role,
                    action = "listing.bumped",
                    targetType = "listing",
                    targetId = listingId,
                    detailsAr = "رفع وتجديد ترتيب الإعلان إلى أعلى النتائج.",
                    createdAt = now,
                ),
            )
        }
        return TxResult.Success(200, Unit, "تم رفع الإعلان (Bump) إلى أعلى نتائج البحث!")
    }

    suspend fun markListingStatus(actor: UserEntity, listingId: String, status: ListingStatus): TxResult<Unit> {
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.listingDao().updateStatus(listingId, status.code)
            db.adminDao().appendAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(8)}",
                    actorId = actor.id,
                    actorName = actor.fullName,
                    actorRole = actor.role,
                    action = "listing.status_${status.code}",
                    targetType = "listing",
                    targetId = listingId,
                    detailsAr = "تغيير حالة الإعلان إلى: ${status.labelAr}",
                    newState = status.code,
                    createdAt = now,
                ),
            )
        }
        return TxResult.Success(200, Unit, "تم تحديث حالة الإعلان إلى «${status.labelAr}».")
    }

    suspend fun incrementListingViews(listingId: String) {
        db.listingDao().incrementViews(listingId)
    }

    suspend fun sendMessage(
        conversationId: String,
        sender: UserEntity,
        body: String,
        offerPriceSdg: Long? = null,
    ) {
        val clean = body.trim()
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.chatDao().insertMessage(
                MessageEntity(
                    id = "m_${UUID.randomUUID().toString().take(8)}",
                    conversationId = conversationId,
                    senderId = sender.id,
                    body = clean,
                    offerPriceSdg = offerPriceSdg,
                    createdAt = now,
                ),
            )
            db.chatDao().updateLastMessage(conversationId, clean, now)
        }
    }

    suspend fun openOrCreateConversation(actor: UserEntity, listing: ListingEntity): String {
        val existing = db.chatDao().observeConversations().first().firstOrNull {
            it.listingId == listing.id && (it.buyerId == actor.id || it.sellerId == actor.id)
        }
        if (existing != null) {
            db.chatDao().clearUnread(existing.id)
            return existing.id
        }
        val id = "conv_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        db.chatDao().upsertConversation(
            ConversationEntity(
                id = id,
                listingId = listing.id,
                listingTitle = listing.title,
                listingPriceSdg = listing.priceSdg,
                listingCoverKey = listing.coverKey,
                buyerId = actor.id,
                sellerId = listing.sellerId,
                peerName = listing.sellerName,
                peerVerified = listing.sellerVerified,
                lastMessageText = "بدأت محادثة حول هذا الإعلان",
                lastMessageAt = now,
                unreadCount = 0,
            ),
        )
        return id
    }

    suspend fun resolveReport(actor: UserEntity, reportId: String, status: String) {
        if (!actor.hasPermission(Permissions.LISTINGS_MODERATE)) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.adminDao().updateReportStatus(reportId, status)
            db.adminDao().appendAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(8)}",
                    actorId = actor.id,
                    actorName = actor.fullName,
                    actorRole = actor.role,
                    action = "report.$status",
                    targetType = "report",
                    targetId = reportId,
                    detailsAr = "معالجة بلاغ محتوى بالحالة: $status",
                    newState = status,
                    createdAt = now,
                ),
            )
        }
    }

    suspend fun updateSetting(actor: UserEntity, setting: AppSettingEntity, newValue: Int): TxResult<Unit> {
        if (!actor.hasPermission(Permissions.SETTINGS_MANAGE)) {
            return TxResult.Error(403, "FORBIDDEN", "تعديل حدود التشغيل متاح للمدير فقط.")
        }
        val clamped = newValue.coerceIn(1, 500)
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.adminDao().upsertSetting(setting.copy(valueInt = clamped))
            db.adminDao().appendAuditLog(
                AuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(8)}",
                    actorId = actor.id,
                    actorName = actor.fullName,
                    actorRole = actor.role,
                    action = "settings.updated",
                    targetType = "app_setting",
                    targetId = setting.key,
                    detailsAr = "تعديل ${setting.labelAr} من ${setting.valueInt} إلى $clamped",
                    previousState = setting.valueInt.toString(),
                    newState = clamped.toString(),
                    createdAt = now,
                ),
            )
        }
        return TxResult.Success(200, Unit, "تم حفظ الإعداد الجديد: $clamped")
    }

    fun defaultCoverForCategory(categoryId: String): String = when {
        categoryId.startsWith("cat_cars") -> "img_car_toyota"
        categoryId.startsWith("cat_solar") -> "img_solar_kit"
        categoryId.startsWith("cat_real") -> "img_property_villa"
        categoryId.startsWith("cat_phones") -> "icon_phone"
        categoryId.startsWith("cat_elec") -> "icon_laptop"
        categoryId.startsWith("cat_home") -> "icon_sofa"
        else -> "icon_store"
    }
}
