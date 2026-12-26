package com.example.data.repo

import androidx.room.withTransaction
import com.example.data.db.AppSettingEntity
import com.example.data.db.AuditLogEntity
import com.example.data.db.CategoryEntity
import com.example.data.db.ConversationEntity
import com.example.data.db.DalalDatabase
import com.example.data.db.IdempotencyKeyEntity
import com.example.data.db.ListingEntity
import com.example.data.db.ListingImageEntity
import com.example.data.db.ListingPromotionEntity
import com.example.data.db.LocationEntity
import com.example.data.db.MessageEntity
import com.example.data.db.PackageEntity
import com.example.data.db.PaymentRequestEntity
import com.example.data.db.ReportEntity
import com.example.data.db.SeedData
import com.example.data.db.UserEntity
import com.example.data.db.UserSubscriptionEntity
import com.example.data.db.WalletEntity
import com.example.data.db.WalletLedgerEntity
import com.example.data.model.ListingStatus
import com.example.data.model.PackageType
import com.example.data.model.PaymentStatus
import com.example.data.model.Permissions
import com.example.data.model.TxResult
import com.example.data.model.UserRole
import com.example.data.model.formatSdg
import com.example.data.util.ImageCompressor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
    val packages: Flow<List<PackageEntity>> = db.catalogDao().observePackages()
    val listings: Flow<List<ListingEntity>> = db.listingDao().observeAll()
    val conversations: Flow<List<ConversationEntity>> = db.chatDao().observeConversations()
    val paymentRequests: Flow<List<PaymentRequestEntity>> = db.financeDao().observeAllPaymentRequests()
    val allLedger: Flow<List<WalletLedgerEntity>> = db.financeDao().observeAllLedger()
    val allWallets: Flow<List<WalletEntity>> = db.financeDao().observeAllWallets()
    val promotions: Flow<List<ListingPromotionEntity>> = db.financeDao().observePromotions()
    val reports: Flow<List<ReportEntity>> = db.adminDao().observeReports()
    val auditLogs: Flow<List<AuditLogEntity>> = db.adminDao().observeAuditLogs()
    val settings: Flow<List<AppSettingEntity>> = db.adminDao().observeSettings()

    fun observeWallet(userId: String): Flow<WalletEntity?> = db.financeDao().observeWallet(userId)
    fun observeLedger(userId: String): Flow<List<WalletLedgerEntity>> = db.financeDao().observeLedger(userId)
    fun observeUserPayments(userId: String): Flow<List<PaymentRequestEntity>> = db.financeDao().observeUserPaymentRequests(userId)
    fun observeUserSubscriptions(userId: String): Flow<List<UserSubscriptionEntity>> = db.financeDao().observeUserSubscriptions(userId)
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> = db.chatDao().observeMessages(conversationId)
    fun observeListingImages(listingId: String): Flow<List<ListingImageEntity>> = db.listingDao().observeImagesForListing(listingId)

    suspend fun ensureSeeded() {
        val existingUsers = db.userDao().observeAll().first()
        if (existingUsers.isNotEmpty()) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.userDao().insertAll(SeedData.users(now))
            db.catalogDao().insertCategories(SeedData.categories())
            db.catalogDao().insertLocations(SeedData.locations())
            db.catalogDao().insertPackages(SeedData.packages())
            db.listingDao().insertAll(SeedData.listings(now))
            db.listingDao().insertImages(SeedData.listingImages())
            db.chatDao().insertConversations(SeedData.conversations(now))
            db.chatDao().insertMessages(SeedData.messages(now))
            SeedData.wallets(now).forEach { db.financeDao().upsertWallet(it) }
            db.financeDao().insertLedgerSeed(SeedData.ledger(now))
            db.financeDao().insertPaymentRequestsSeed(SeedData.paymentRequests(now))
            db.adminDao().insertReports(SeedData.reports(now))
            db.adminDao().insertAuditLogsSeed(SeedData.auditLogs(now))
            db.adminDao().insertSettingsSeed(SeedData.settings())
        }
    }

    /**
     * Atomic Transaction 1: approveReceiptTx
     * Mirrors PostgreSQL BEGIN/COMMIT/ROLLBACK + SELECT ... FOR UPDATE + Idempotency-Key + Immutable Guard Trigger.
     */
    suspend fun approveReceiptTx(
        requestId: String,
        actor: UserEntity,
        overrideAmountSdg: Long? = null,
        reviewNote: String = "مطابق لكشف التحويل البنكي",
        idempotencyKey: String = "approve_${requestId}_${System.currentTimeMillis() / 5000}",
    ): TxResult<PaymentRequestEntity> {
        if (!actor.hasPermission(Permissions.FINANCE_REVIEW_RECEIPTS)) {
            return TxResult.Error(403, "FORBIDDEN", "ليس لديك صلاحية finance.review_receipts لاعتماد الإيصالات.")
        }
        if (overrideAmountSdg != null && !actor.hasPermission(Permissions.FINANCE_OVERRIDE_AMOUNT)) {
            return TxResult.Error(403, "FORBIDDEN", "تعديل مبلغ الإيصال يتطلب صلاحية finance.override_amount.")
        }
        if (overrideAmountSdg != null && overrideAmountSdg <= 0L) {
            return TxResult.Error(422, "VALIDATION_ERROR", "مبلغ الاعتماد يجب أن يكون أكبر من صفر.")
        }

        return try {
            db.withTransaction {
                val existingIdem = db.financeDao().getIdempotencyKey(idempotencyKey)
                if (existingIdem != null) {
                    val req = db.financeDao().getPaymentRequest(requestId)
                        ?: return@withTransaction TxResult.Error(404, "NOT_FOUND", "طلب الشحن غير موجود.")
                    return@withTransaction TxResult.Success(200, req, "تم تنفيذ هذا الطلب مسبقاً (Idempotent).")
                }

                val request = db.financeDao().getPaymentRequest(requestId)
                    ?: return@withTransaction TxResult.Error(404, "NOT_FOUND", "طلب الشحن غير موجود.")

                // Immutable status guard (mirrors PostgreSQL BEFORE UPDATE trigger)
                if (request.status != PaymentStatus.PENDING_REVIEW.code) {
                    return@withTransaction TxResult.Error(
                        409,
                        "STATUS_IMMUTABLE",
                        "لا يمكن تعديل حالة الإيصال بعد ${if (request.status == PaymentStatus.APPROVED.code) "الاعتماد" else "الرفض النهائي"} (حماية Trigger).",
                    )
                }

                // Prevent double-crediting
                val existingCredits = db.financeDao().countCreditsForReference(request.id)
                if (existingCredits > 0) {
                    return@withTransaction TxResult.Error(409, "DUPLICATE_CREDIT", "يوجد قيد credit مسجل مسبقاً لهذا الإيصال.")
                }

                val finalAmount = overrideAmountSdg ?: request.amountSdg
                val now = System.currentTimeMillis()
                val wallet = db.financeDao().getWallet(request.userId)
                    ?: WalletEntity(request.userId, 0L, "SDG", now).also { db.financeDao().upsertWallet(it) }

                val newBalance = wallet.balanceCached + finalAmount
                db.financeDao().creditWallet(request.userId, finalAmount, now)

                val ledgerEntry = WalletLedgerEntity(
                    id = "led_${UUID.randomUUID().toString().take(8)}",
                    userId = request.userId,
                    direction = "credit",
                    amountSdg = finalAmount,
                    balanceAfter = newBalance,
                    entryType = "bankak_topup",
                    referenceId = request.id,
                    descriptionAr = "شحن محفظة • ${request.bankName} • مرجع ${request.referenceCode}" +
                        if (overrideAmountSdg != null && overrideAmountSdg != request.amountSdg) " (معدّل مالياً)" else "",
                    idempotencyKey = idempotencyKey,
                    createdAt = now,
                )
                db.financeDao().insertLedger(ledgerEntry)

                val updated = request.copy(
                    status = PaymentStatus.APPROVED.code,
                    approvedAmountSdg = finalAmount,
                    reviewNote = reviewNote.ifBlank { "تم الاعتماد بعد المطابقة" },
                    reviewedBy = actor.fullName,
                    reviewedAt = now,
                )
                db.financeDao().updatePaymentRequest(updated)

                db.adminDao().appendAuditLog(
                    AuditLogEntity(
                        id = "aud_${UUID.randomUUID().toString().take(8)}",
                        actorId = actor.id,
                        actorName = actor.fullName,
                        actorRole = actor.role,
                        action = if (overrideAmountSdg != null && overrideAmountSdg != request.amountSdg) {
                            "receipt.approved_with_override"
                        } else {
                            "receipt.approved"
                        },
                        targetType = "payment_request",
                        targetId = request.id,
                        detailsAr = "اعتماد إيصال ${request.referenceCode} وقيد credit بمبلغ ${formatSdg(finalAmount)} • الرصيد الجديد: ${formatSdg(newBalance)}",
                        previousState = PaymentStatus.PENDING_REVIEW.code,
                        newState = PaymentStatus.APPROVED.code,
                        createdAt = now,
                    ),
                )

                db.financeDao().insertIdempotencyKey(
                    IdempotencyKeyEntity(
                        key = idempotencyKey,
                        operation = "approveReceiptTx",
                        resultSummary = "approved:${request.id}:$finalAmount",
                        statusCode = 200,
                        createdAt = now,
                    ),
                )

                TxResult.Success(200, updated, "تم اعتماد الإيصال وشحن ${formatSdg(finalAmount)} ذرياً.")
            }
        } catch (e: Exception) {
            TxResult.Error(500, "TX_ROLLBACK", "تم التراجع عن المعاملة (ROLLBACK): ${e.message ?: "خطأ داخلي"}")
        }
    }

    /**
     * Atomic Transaction 2: rejectReceiptTx
     * Final rejection with mandatory reason, verifying no credit ledger row exists, plus append-only audit log.
     */
    suspend fun rejectReceiptTx(
        requestId: String,
        actor: UserEntity,
        reason: String,
        idempotencyKey: String = "reject_${requestId}_${System.currentTimeMillis() / 5000}",
    ): TxResult<PaymentRequestEntity> {
        if (!actor.hasPermission(Permissions.FINANCE_REVIEW_RECEIPTS)) {
            return TxResult.Error(403, "FORBIDDEN", "ليس لديك صلاحية finance.review_receipts لرفض الإيصالات.")
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 5) {
            return TxResult.Error(422, "REASON_REQUIRED", "سبب الرفض إلزامي ويجب ألا يقل عن 5 أحرف.")
        }

        return try {
            db.withTransaction {
                val request = db.financeDao().getPaymentRequest(requestId)
                    ?: return@withTransaction TxResult.Error(404, "NOT_FOUND", "طلب الشحن غير موجود.")

                if (request.status != PaymentStatus.PENDING_REVIEW.code) {
                    return@withTransaction TxResult.Error(
                        409,
                        "STATUS_IMMUTABLE",
                        "الإيصال مُغلق نهائياً ولا يمكن إعادة تفعيله أو تغيير حالته (حماية Trigger).",
                    )
                }

                val existingCredits = db.financeDao().countCreditsForReference(request.id)
                if (existingCredits > 0) {
                    return@withTransaction TxResult.Error(
                        409,
                        "CREDIT_EXISTS",
                        "تم اكتشاف قيد credit لهذا الإيصال؛ لا يمكن الرفض بعد الشحن.",
                    )
                }

                val now = System.currentTimeMillis()
                val updated = request.copy(
                    status = PaymentStatus.REJECTED.code,
                    rejectionReason = cleanReason,
                    reviewedBy = actor.fullName,
                    reviewedAt = now,
                )
                db.financeDao().updatePaymentRequest(updated)

                db.adminDao().appendAuditLog(
                    AuditLogEntity(
                        id = "aud_${UUID.randomUUID().toString().take(8)}",
                        actorId = actor.id,
                        actorName = actor.fullName,
                        actorRole = actor.role,
                        action = "receipt.rejected",
                        targetType = "payment_request",
                        targetId = request.id,
                        detailsAr = "رفض نهائي لإيصال ${request.referenceCode} • السبب: $cleanReason (تم التحقق من عدم وجود credit)",
                        previousState = PaymentStatus.PENDING_REVIEW.code,
                        newState = PaymentStatus.REJECTED.code,
                        createdAt = now,
                    ),
                )

                db.financeDao().insertIdempotencyKey(
                    IdempotencyKeyEntity(
                        key = idempotencyKey,
                        operation = "rejectReceiptTx",
                        resultSummary = "rejected:${request.id}",
                        statusCode = 200,
                        createdAt = now,
                    ),
                )

                TxResult.Success(200, updated, "تم رفض الإيصال نهائياً وتوثيق السبب في سجل التدقيق.")
            }
        } catch (e: Exception) {
            TxResult.Error(500, "TX_ROLLBACK", "تم التراجع عن المعاملة (ROLLBACK): ${e.message ?: "خطأ داخلي"}")
        }
    }

    /**
     * Atomic Transaction 3: purchasePackageTx
     * Conditional atomic debit + activate subscription OR featured/bump promotion + debit ledger + audit log.
     */
    suspend fun purchasePackageTx(
        actor: UserEntity,
        packageId: String,
        targetListingId: String? = null,
        idempotencyKey: String = "buy_${actor.id}_${packageId}_${System.currentTimeMillis() / 3000}",
    ): TxResult<WalletLedgerEntity> {
        if (actor.role == UserRole.GUEST.code) {
            return TxResult.Error(401, "UNAUTHORIZED", "يرجى التبديل إلى حساب مستخدم أو متجر لإتمام الشراء.")
        }

        return try {
            db.withTransaction {
                val existingIdem = db.financeDao().getIdempotencyKey(idempotencyKey)
                if (existingIdem != null) {
                    return@withTransaction TxResult.Error(409, "IDEMPOTENT_REPLAY", "تم تنفيذ عملية الشراء مسبقاً.")
                }

                val pkg = db.catalogDao().getPackageById(packageId)
                    ?: return@withTransaction TxResult.Error(404, "PACKAGE_NOT_FOUND", "الباقة المطلوبة غير موجودة.")

                if ((pkg.type == PackageType.FEATURED.code || pkg.type == PackageType.BUMP.code) && targetListingId == null) {
                    return@withTransaction TxResult.Error(422, "LISTING_REQUIRED", "يرجى اختيار الإعلان المراد ترقيته أو رفعه.")
                }

                val now = System.currentTimeMillis()
                val rowsUpdated = db.financeDao().atomicDebitWallet(actor.id, pkg.priceSdg, now)
                if (rowsUpdated == 0) {
                    val currentBalance = db.financeDao().getWallet(actor.id)?.balanceCached ?: 0L
                    return@withTransaction TxResult.Error(
                        409,
                        "INSUFFICIENT_BALANCE",
                        "رصيد المحفظة غير كافٍ (${formatSdg(currentBalance)}). المطلوب ${formatSdg(pkg.priceSdg)} — اشحن عبر بنكك.",
                    )
                }

                val newBalance = db.financeDao().getWallet(actor.id)?.balanceCached ?: 0L
                val ledger = WalletLedgerEntity(
                    id = "led_${UUID.randomUUID().toString().take(8)}",
                    userId = actor.id,
                    direction = "debit",
                    amountSdg = pkg.priceSdg,
                    balanceAfter = newBalance,
                    entryType = if (pkg.type == PackageType.STORE.code) "package_purchase" else "promotion_${pkg.type}",
                    referenceId = targetListingId ?: pkg.id,
                    descriptionAr = "شراء: ${pkg.nameAr}" + if (targetListingId != null) " • إعلان #$targetListingId" else "",
                    idempotencyKey = idempotencyKey,
                    createdAt = now,
                )
                db.financeDao().insertLedger(ledger)

                val durationMs = pkg.durationDays * 86_400_000L
                when (pkg.type) {
                    PackageType.STORE.code -> {
                        db.financeDao().insertSubscription(
                            UserSubscriptionEntity(
                                id = "sub_${UUID.randomUUID().toString().take(8)}",
                                userId = actor.id,
                                packageId = pkg.id,
                                packageNameAr = pkg.nameAr,
                                maxActiveListings = pkg.maxActiveListings,
                                maxImagesPerListing = pkg.maxImagesPerListing,
                                autoRenew = pkg.autoRenew,
                                status = "active",
                                startsAt = now,
                                endsAt = now + durationMs,
                            ),
                        )
                    }
                    PackageType.FEATURED.code -> {
                        if (targetListingId != null) {
                            db.listingDao().markPromoted(targetListingId, pinned = true, bumpedAt = now)
                            db.financeDao().insertPromotion(
                                ListingPromotionEntity(
                                    id = "pro_${UUID.randomUUID().toString().take(8)}",
                                    listingId = targetListingId,
                                    userId = actor.id,
                                    packageType = pkg.type,
                                    startsAt = now,
                                    endsAt = now + durationMs,
                                ),
                            )
                        }
                    }
                    PackageType.BUMP.code -> {
                        if (targetListingId != null) {
                            db.listingDao().updateBumpedAt(targetListingId, now)
                            db.financeDao().insertPromotion(
                                ListingPromotionEntity(
                                    id = "pro_${UUID.randomUUID().toString().take(8)}",
                                    listingId = targetListingId,
                                    userId = actor.id,
                                    packageType = pkg.type,
                                    startsAt = now,
                                    endsAt = now + durationMs,
                                ),
                            )
                        }
                    }
                    else -> {
                        db.financeDao().insertPromotion(
                            ListingPromotionEntity(
                                id = "pro_${UUID.randomUUID().toString().take(8)}",
                                listingId = targetListingId ?: "homepage_banner",
                                userId = actor.id,
                                packageType = pkg.type,
                                startsAt = now,
                                endsAt = now + durationMs,
                            ),
                        )
                    }
                }

                db.adminDao().appendAuditLog(
                    AuditLogEntity(
                        id = "aud_${UUID.randomUUID().toString().take(8)}",
                        actorId = actor.id,
                        actorName = actor.fullName,
                        actorRole = actor.role,
                        action = "package.purchased",
                        targetType = pkg.type,
                        targetId = targetListingId ?: pkg.id,
                        detailsAr = "خصم ذري ${formatSdg(pkg.priceSdg)} لـ ${pkg.nameAr} • الرصيد المتبقي: ${formatSdg(newBalance)}",
                        previousState = "balance:${newBalance + pkg.priceSdg}",
                        newState = "balance:$newBalance",
                        createdAt = now,
                    ),
                )

                db.financeDao().insertIdempotencyKey(
                    IdempotencyKeyEntity(
                        key = idempotencyKey,
                        operation = "purchasePackageTx",
                        resultSummary = "debit:${pkg.code}:${pkg.priceSdg}",
                        statusCode = 201,
                        createdAt = now,
                    ),
                )

                TxResult.Success(201, ledger, "تمت العملية بنجاح وخصم ${formatSdg(pkg.priceSdg)} من محفظتك.")
            }
        } catch (e: Exception) {
            TxResult.Error(500, "TX_ROLLBACK", "تم التراجع عن المعاملة (ROLLBACK): ${e.message ?: "خطأ غير متوقع"}")
        }
    }

    suspend fun submitBankakReceipt(
        actor: UserEntity,
        bankName: String,
        accountHint: String,
        referenceCode: String,
        amountSdg: Long,
        receiptUriOrKey: String,
        receiptHash: String,
    ): TxResult<PaymentRequestEntity> {
        if (actor.role == UserRole.GUEST.code) {
            return TxResult.Error(401, "UNAUTHORIZED", "يجب تسجيل الدخول لرفع إيصال شحن.")
        }
        val cleanRef = referenceCode.trim().uppercase()
        if (cleanRef.length < 5) {
            return TxResult.Error(422, "VALIDATION_ERROR", "يرجى إدخال رقم مرجع تحويل صحيح (5 أحرف على الأقل).")
        }
        if (amountSdg < 1_000L) {
            return TxResult.Error(422, "VALIDATION_ERROR", "الحد الأدنى للشحن هو 1,000 ج.س.")
        }

        return try {
            db.withTransaction {
                if (db.financeDao().findByReferenceCode(cleanRef) != null) {
                    return@withTransaction TxResult.Error(409, "DUPLICATE_REFERENCE", "رقم المرجع $cleanRef مُرسل مسبقاً (منع التكرار 409).")
                }
                if (db.financeDao().findByReceiptHash(receiptHash) != null) {
                    return@withTransaction TxResult.Error(409, "DUPLICATE_RECEIPT", "صورة الإيصال مطابقة لإيصال مرفوع مسبقاً.")
                }

                val now = System.currentTimeMillis()
                val req = PaymentRequestEntity(
                    id = "pr_${UUID.randomUUID().toString().take(8)}",
                    userId = actor.id,
                    userName = actor.fullName,
                    bankName = bankName,
                    accountHint = accountHint.ifBlank { "تحويل محلي" },
                    referenceCode = cleanRef,
                    amountSdg = amountSdg,
                    approvedAmountSdg = null,
                    receiptUriOrKey = receiptUriOrKey,
                    receiptHash = receiptHash,
                    status = PaymentStatus.PENDING_REVIEW.code,
                    createdAt = now,
                    idempotencyKey = "idem_submit_$cleanRef",
                )
                db.financeDao().insertPaymentRequest(req)

                db.adminDao().appendAuditLog(
                    AuditLogEntity(
                        id = "aud_${UUID.randomUUID().toString().take(8)}",
                        actorId = actor.id,
                        actorName = actor.fullName,
                        actorRole = actor.role,
                        action = "receipt.submitted",
                        targetType = "payment_request",
                        targetId = req.id,
                        detailsAr = "رفع إيصال $bankName بمبلغ ${formatSdg(amountSdg)} • مرجع $cleanRef (الحالة: pending_review)",
                        previousState = null,
                        newState = PaymentStatus.PENDING_REVIEW.code,
                        createdAt = now,
                    ),
                )
                TxResult.Success(201, req, "تم استلام الإيصال بنجاح وحالته الآن: قيد المراجعة المالية.")
            }
        } catch (e: Exception) {
            TxResult.Error(409, "CONFLICT", "تعذر إرسال الإيصال: قد يكون رقم المرجع مسجلاً مسبقاً.")
        }
    }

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
            return TxResult.Error(422, "VALIDATION_ERROR", "يرجى إدخال سعر صحيح بالجنيه السوداني.")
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
                        "وصلت للحد الأقصى للإعلانات النشطة ($maxActive). قم بترقية باقة متجرك أو علّم إعلاناً كمباع.",
                    )
                }
                val dup = db.listingDao().findDuplicate(actor.id, dupHash)
                if (dup != null) {
                    return@withTransaction TxResult.Error(
                        409,
                        "DUPLICATE_LISTING",
                        "تم منع التكرار: لديك إعلان مشابه بالفعل. استخدم خيار «رفع / تجديد (Bump)» بدل إعادة النشر.",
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
                isFeatured = isFeaturedRequest && !saveAsDraft,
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
                    detailsAr = "رفع وتجديد ترتيب الإعلان إلى أعلى النتائج دون حذف أو تكرار.",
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
