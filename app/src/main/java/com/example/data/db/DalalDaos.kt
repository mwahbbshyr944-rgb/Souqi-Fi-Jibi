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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<UserEntity>)
}

@Dao
interface CatalogDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM locations ORDER BY stateAr ASC, cityAr ASC")
    fun observeLocations(): Flow<List<LocationEntity>>

    @Query("SELECT * FROM packages ORDER BY priceSdg ASC")
    fun observePackages(): Flow<List<PackageEntity>>

    @Query("SELECT * FROM packages WHERE id = :id LIMIT 1")
    suspend fun getPackageById(id: String): PackageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(items: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocations(items: List<LocationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPackages(items: List<PackageEntity>)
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

    @Query("DELETE FROM listing_images WHERE listingId = :listingId")
    suspend fun deleteImagesForListing(listingId: String)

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
interface FinanceDao {
    @Query("SELECT * FROM wallets WHERE userId = :userId LIMIT 1")
    fun observeWallet(userId: String): Flow<WalletEntity?>

    @Query("SELECT * FROM wallets WHERE userId = :userId LIMIT 1")
    suspend fun getWallet(userId: String): WalletEntity?

    @Query("SELECT * FROM wallets")
    fun observeAllWallets(): Flow<List<WalletEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWallet(wallet: WalletEntity)

    @Query("UPDATE wallets SET balanceCached = balanceCached + :delta, updatedAt = :at WHERE userId = :userId")
    suspend fun creditWallet(userId: String, delta: Long, at: Long): Int

    @Query("UPDATE wallets SET balanceCached = balanceCached - :amount, updatedAt = :at WHERE userId = :userId AND balanceCached >= :amount")
    suspend fun atomicDebitWallet(userId: String, amount: Long, at: Long): Int

    @Query("SELECT * FROM wallet_ledger WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeLedger(userId: String): Flow<List<WalletLedgerEntity>>

    @Query("SELECT * FROM wallet_ledger ORDER BY createdAt DESC")
    fun observeAllLedger(): Flow<List<WalletLedgerEntity>>

    @Query("SELECT COUNT(*) FROM wallet_ledger WHERE referenceId = :referenceId AND direction = 'credit'")
    suspend fun countCreditsForReference(referenceId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLedger(entry: WalletLedgerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLedgerSeed(entries: List<WalletLedgerEntity>)

    @Query("SELECT * FROM payment_requests ORDER BY createdAt DESC")
    fun observeAllPaymentRequests(): Flow<List<PaymentRequestEntity>>

    @Query("SELECT * FROM payment_requests WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeUserPaymentRequests(userId: String): Flow<List<PaymentRequestEntity>>

    @Query("SELECT * FROM payment_requests WHERE id = :id LIMIT 1")
    suspend fun getPaymentRequest(id: String): PaymentRequestEntity?

    @Query("SELECT * FROM payment_requests WHERE referenceCode = :ref LIMIT 1")
    suspend fun findByReferenceCode(ref: String): PaymentRequestEntity?

    @Query("SELECT * FROM payment_requests WHERE receiptHash = :hash LIMIT 1")
    suspend fun findByReceiptHash(hash: String): PaymentRequestEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPaymentRequest(req: PaymentRequestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPaymentRequestsSeed(items: List<PaymentRequestEntity>)

    @Update
    suspend fun updatePaymentRequest(req: PaymentRequestEntity)

    @Query("SELECT * FROM user_subscriptions WHERE userId = :userId ORDER BY endsAt DESC")
    fun observeUserSubscriptions(userId: String): Flow<List<UserSubscriptionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubscription(sub: UserSubscriptionEntity)

    @Query("SELECT * FROM listing_promotions ORDER BY startsAt DESC")
    fun observePromotions(): Flow<List<ListingPromotionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPromotion(promo: ListingPromotionEntity)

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

    // Append-Only Audit Log: strictly INSERT and SELECT only (no UPDATE/DELETE methods)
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
