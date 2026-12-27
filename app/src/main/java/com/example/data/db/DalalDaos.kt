package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users ORDER BY joinedAt ASC")
    fun observeAll(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): UserEntity?

    @Query("SELECT * FROM users WHERE lower(email) = lower(:email) LIMIT 1")
    suspend fun findByEmail(email: String): UserEntity?

    @Query("SELECT COUNT(*) FROM users WHERE role = 'admin' AND passwordHash IS NOT NULL")
    suspend fun countAdminsWithPassword(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<UserEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(user: UserEntity)
}

@Dao
interface CatalogDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM locations ORDER BY stateAr ASC, cityAr ASC")
    fun observeLocations(): Flow<List<LocationEntity>>

    @Query("SELECT * FROM subscription_plans ORDER BY sortOrder ASC")
    fun observePlans(): Flow<List<SubscriptionPlanEntity>>

    @Query("SELECT * FROM subscription_plans WHERE id = :id LIMIT 1")
    suspend fun getPlanById(id: String): SubscriptionPlanEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(items: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocations(items: List<LocationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlans(items: List<SubscriptionPlanEntity>)

    @Update
    suspend fun updatePlan(plan: SubscriptionPlanEntity)
}

@Dao
interface ListingDao {
    @Query("SELECT * FROM listings ORDER BY isPinned DESC, isFeatured DESC, bumpedAt DESC")
    fun observeAll(): Flow<List<ListingEntity>>

    @Query("SELECT * FROM listings WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ListingEntity?

    @Query("SELECT COUNT(*) FROM listings WHERE sellerId = :sellerId AND status = 'active'")
    suspend fun countActiveBySeller(sellerId: String): Int

    @Query("SELECT * FROM listings WHERE sellerId = :sellerId AND duplicateHash = :hash AND status != 'rejected' LIMIT 1")
    suspend fun findDuplicate(sellerId: String, hash: String): ListingEntity?

    @Query("SELECT * FROM listing_images WHERE listingId = :listingId ORDER BY isCover DESC, sortOrder ASC")
    fun observeImagesForListing(listingId: String): Flow<List<ListingImageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(listing: ListingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(listings: List<ListingEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImages(images: List<ListingImageEntity>)

    @Query("UPDATE listings SET viewCount = viewCount + 1 WHERE id = :id")
    suspend fun incrementViews(id: String)

    @Query("UPDATE listings SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("UPDATE listings SET bumpedAt = :bumpedAt WHERE id = :id")
    suspend fun updateBumpedAt(id: String, bumpedAt: Long)

    @Query("UPDATE listings SET isFeatured = 1, isPinned = :pinned, bumpedAt = :bumpedAt WHERE id = :id")
    suspend fun markPromoted(id: String, pinned: Boolean, bumpedAt: Long)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM conversations ORDER BY lastMessageAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversations(items: List<ConversationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(items: List<MessageEntity>)

    @Query("UPDATE conversations SET lastMessageText = :text, lastMessageAt = :at, unreadCount = 0 WHERE id = :id")
    suspend fun updateLastMessage(id: String, text: String, at: Long)

    @Query("UPDATE conversations SET unreadCount = 0 WHERE id = :id")
    suspend fun clearUnread(id: String)
}

@Dao
interface SubscriptionChatDao {
    @Query("SELECT * FROM chat_threads ORDER BY lastMessageAt DESC")
    fun observeAllThreads(): Flow<List<ChatThreadEntity>>

    @Query("SELECT * FROM chat_threads WHERE userId = :userId LIMIT 1")
    fun observeThreadForUser(userId: String): Flow<ChatThreadEntity?>

    @Query("SELECT * FROM chat_threads WHERE userId = :userId LIMIT 1")
    suspend fun getThreadForUser(userId: String): ChatThreadEntity?

    @Query("SELECT * FROM chat_threads WHERE id = :threadId LIMIT 1")
    suspend fun getThreadById(threadId: String): ChatThreadEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertThread(thread: ChatThreadEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertThreadsSeed(threads: List<ChatThreadEntity>)

    @Query("UPDATE chat_threads SET lastMessageText = :text, lastMessageAt = :at, unreadByAdmin = unreadByAdmin + :adminInc, unreadByUser = unreadByUser + :userInc WHERE id = :threadId")
    suspend fun updateThreadPreview(threadId: String, text: String, at: Long, adminInc: Int, userInc: Int)

    @Query("UPDATE chat_threads SET unreadByUser = 0 WHERE id = :threadId")
    suspend fun markReadByUser(threadId: String)

    @Query("UPDATE chat_threads SET unreadByAdmin = 0 WHERE id = :threadId")
    suspend fun markReadByAdmin(threadId: String)

    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY createdAt ASC")
    fun observeThreadMessages(threadId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE dedupKey = :dedupKey LIMIT 1")
    suspend fun findMessageByDedupKey(dedupKey: String): ChatMessageEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertThreadMessage(msg: ChatMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertThreadMessagesSeed(items: List<ChatMessageEntity>)

    @Query("SELECT * FROM notification_deliveries WHERE dedupKey = :dedupKey LIMIT 1")
    suspend fun getDeliveryByDedupKey(dedupKey: String): NotificationDeliveryEntity?

    @Query("SELECT * FROM notification_deliveries ORDER BY deliveredAt DESC")
    fun observeDeliveries(): Flow<List<NotificationDeliveryEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDelivery(delivery: NotificationDeliveryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeliveriesSeed(items: List<NotificationDeliveryEntity>)

    @Query("SELECT * FROM payment_requests ORDER BY createdAt DESC")
    fun observeAllPaymentRequests(): Flow<List<PaymentRequestEntity>>

    @Query("SELECT * FROM payment_requests WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeUserPaymentRequests(userId: String): Flow<List<PaymentRequestEntity>>

    @Query("SELECT * FROM payment_requests WHERE id = :id LIMIT 1")
    suspend fun getPaymentRequest(id: String): PaymentRequestEntity?

    @Query("SELECT * FROM payment_requests WHERE paymentChannel = :channel AND referenceNumber = :reference LIMIT 1")
    suspend fun findByChannelAndReference(channel: String, reference: String): PaymentRequestEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPaymentRequest(req: PaymentRequestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPaymentRequestsSeed(items: List<PaymentRequestEntity>)

    @Update
    suspend fun updatePaymentRequest(req: PaymentRequestEntity)

    @Query("SELECT * FROM subscriptions WHERE userId = :userId ORDER BY expiresAt DESC")
    fun observeUserSubscriptions(userId: String): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY expiresAt DESC")
    fun observeAllSubscriptions(): Flow<List<SubscriptionEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSubscription(sub: SubscriptionEntity)

    @Query("SELECT * FROM listing_boosts ORDER BY startsAt DESC")
    fun observeAllBoosts(): Flow<List<ListingBoostEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBoost(boost: ListingBoostEntity)

    @Query("SELECT * FROM idempotency_keys WHERE key = :key LIMIT 1")
    suspend fun getIdempotencyKey(key: String): IdempotencyKeyEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertIdempotencyKey(entry: IdempotencyKeyEntity)
}

@Dao
interface AdminDao {
    @Query("SELECT * FROM reports ORDER BY createdAt DESC")
    fun observeReports(): Flow<List<ReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReports(items: List<ReportEntity>)

    @Query("UPDATE reports SET status = :status WHERE id = :id")
    suspend fun updateReportStatus(id: String, status: String)

    // Append-Only Audit Log: strictly INSERT and SELECT only
    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun appendAuditLog(log: AuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLogsSeed(items: List<AuditLogEntity>)

    @Query("SELECT * FROM app_settings ORDER BY groupAr ASC, key ASC")
    fun observeSettings(): Flow<List<AppSettingEntity>>

    @Query("SELECT valueInt FROM app_settings WHERE key = :key LIMIT 1")
    suspend fun getSettingInt(key: String): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSetting(setting: AppSettingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSettingsSeed(items: List<AppSettingEntity>)
}
