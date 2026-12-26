package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    val fullName: String,
    val phone: String,
    val role: String,
    val permissionsCsv: String,
    val storeName: String? = null,
    val storeBio: String? = null,
    val storeVerified: Boolean = false,
    val storeRating: Double = 0.0,
    val storeReviewsCount: Int = 0,
    val stateName: String = "الخرطوم",
    val cityName: String = "الخرطوم",
    val joinedAt: Long,
) {
    fun hasPermission(perm: String): Boolean =
        permissionsCsv.split(",").map { it.trim() }.contains(perm)
}

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val parentId: String? = null,
    val nameAr: String,
    val iconKey: String,
    val sortOrder: Int,
)

@Entity(tableName = "locations")
data class LocationEntity(
    @PrimaryKey val id: String,
    val stateAr: String,
    val cityAr: String,
    val neighborhoodAr: String,
)

@Entity(
    tableName = "listings",
    indices = [
        Index(value = ["sellerId"]),
        Index(value = ["categoryId"]),
        Index(value = ["status"]),
        Index(value = ["duplicateHash"]),
    ],
)
data class ListingEntity(
    @PrimaryKey val id: String,
    val sellerId: String,
    val sellerName: String,
    val sellerVerified: Boolean,
    val sellerPhone: String,
    val categoryId: String,
    val subCategoryName: String,
    val title: String,
    val description: String,
    val priceSdg: Long,
    val negotiable: Boolean,
    val conditionAr: String,
    val stateAr: String,
    val cityAr: String,
    val neighborhoodAr: String,
    val status: String,
    val isFeatured: Boolean = false,
    val isPinned: Boolean = false,
    val bumpedAt: Long,
    val createdAt: Long,
    val expiresAt: Long,
    val viewCount: Int = 0,
    val duplicateHash: String,
    val coverKey: String,
    val specBadge: String = "",
)

@Entity(
    tableName = "listing_images",
    indices = [Index(value = ["listingId"])],
)
data class ListingImageEntity(
    @PrimaryKey val id: String,
    val listingId: String,
    val uriOrKey: String,
    val sortOrder: Int,
    val isCover: Boolean,
    val originalSizeKb: Int,
    val compressedSizeKb: Int,
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val listingId: String,
    val listingTitle: String,
    val listingPriceSdg: Long,
    val listingCoverKey: String,
    val buyerId: String,
    val sellerId: String,
    val peerName: String,
    val peerVerified: Boolean,
    val lastMessageText: String,
    val lastMessageAt: Long,
    val unreadCount: Int = 0,
)

@Entity(
    tableName = "messages",
    indices = [Index(value = ["conversationId"])],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val senderId: String,
    val body: String,
    val offerPriceSdg: Long? = null,
    val createdAt: Long,
)

@Entity(tableName = "packages")
data class PackageEntity(
    @PrimaryKey val id: String,
    val code: String,
    val type: String,
    val nameAr: String,
    val descriptionAr: String,
    val priceSdg: Long,
    val durationDays: Int,
    val maxActiveListings: Int,
    val maxImagesPerListing: Int,
    val autoRenew: Boolean,
    val isPopular: Boolean = false,
)

@Entity(tableName = "wallets")
data class WalletEntity(
    @PrimaryKey val userId: String,
    val balanceCached: Long,
    val currency: String = "SDG",
    val updatedAt: Long,
)

@Entity(
    tableName = "wallet_ledger",
    indices = [
        Index(value = ["userId"]),
        Index(value = ["referenceId"]),
        Index(value = ["idempotencyKey"], unique = true),
    ],
)
data class WalletLedgerEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val direction: String, // "credit" | "debit"
    val amountSdg: Long,
    val balanceAfter: Long,
    val entryType: String, // "bankak_topup" | "package_purchase" | "promotion_featured" | "bump"
    val referenceId: String,
    val descriptionAr: String,
    val idempotencyKey: String,
    val createdAt: Long,
)

@Entity(
    tableName = "payment_requests",
    indices = [
        Index(value = ["referenceCode"], unique = true),
        Index(value = ["receiptHash"], unique = true),
        Index(value = ["userId"]),
        Index(value = ["status"]),
    ],
)
data class PaymentRequestEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val userName: String,
    val bankName: String,
    val accountHint: String,
    val referenceCode: String,
    val amountSdg: Long,
    val approvedAmountSdg: Long? = null,
    val receiptUriOrKey: String,
    val receiptHash: String,
    val status: String, // pending_review | approved | rejected
    val rejectionReason: String? = null,
    val reviewNote: String? = null,
    val reviewedBy: String? = null,
    val reviewedAt: Long? = null,
    val createdAt: Long,
    val idempotencyKey: String,
)

@Entity(tableName = "user_subscriptions")
data class UserSubscriptionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val packageId: String,
    val packageNameAr: String,
    val maxActiveListings: Int,
    val maxImagesPerListing: Int,
    val autoRenew: Boolean,
    val status: String, // active | expired
    val startsAt: Long,
    val endsAt: Long,
)

@Entity(tableName = "listing_promotions")
data class ListingPromotionEntity(
    @PrimaryKey val id: String,
    val listingId: String,
    val userId: String,
    val packageType: String, // featured | bump | banner
    val startsAt: Long,
    val endsAt: Long,
    val active: Boolean = true,
)

@Entity(tableName = "reports")
data class ReportEntity(
    @PrimaryKey val id: String,
    val listingId: String,
    val listingTitle: String,
    val reporterName: String,
    val reasonAr: String,
    val status: String, // open | resolved | dismissed
    val createdAt: Long,
)

@Entity(
    tableName = "audit_logs",
    indices = [Index(value = ["action"]), Index(value = ["targetId"])],
)
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val actorId: String,
    val actorName: String,
    val actorRole: String,
    val action: String,
    val targetType: String,
    val targetId: String,
    val detailsAr: String,
    val previousState: String? = null,
    val newState: String? = null,
    val createdAt: Long,
)

@Entity(tableName = "idempotency_keys")
data class IdempotencyKeyEntity(
    @PrimaryKey val key: String,
    val operation: String,
    val resultSummary: String,
    val statusCode: Int,
    val createdAt: Long,
)

@Entity(tableName = "app_settings")
data class AppSettingEntity(
    @PrimaryKey val key: String,
    val valueInt: Int,
    val labelAr: String,
    val groupAr: String,
)
