package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    val fullName: String,
    val phone: String,
    val email: String? = null,
    val passwordHash: String? = null,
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

@Entity(tableName = "subscription_plans")
data class SubscriptionPlanEntity(
    @PrimaryKey val id: String,
    val code: String,
    val kind: String, // subscription | featured | bump
    val nameAr: String,
    val descriptionAr: String,
    val priceSdg: Long,
    val durationDays: Int,
    val isOneTime: Boolean = false,
    val isActive: Boolean = true,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "subscriptions",
    indices = [
        Index(value = ["userId"]),
        Index(value = ["paymentRequestId"], unique = true),
    ],
)
data class SubscriptionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val planId: String,
    val planNameAr: String,
    val paymentRequestId: String,
    val status: String, // active | expired | cancelled
    val startsAt: Long,
    val expiresAt: Long,
)

@Entity(
    tableName = "listing_boosts",
    indices = [
        Index(value = ["listingId"]),
        Index(value = ["paymentRequestId"], unique = true),
    ],
)
data class ListingBoostEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val listingId: String,
    val planId: String,
    val paymentRequestId: String,
    val kind: String, // featured | bump
    val startsAt: Long,
    val expiresAt: Long?,
)

@Entity(
    tableName = "payment_requests",
    indices = [
        Index(value = ["paymentChannel", "referenceNumber"], unique = true),
        Index(value = ["idempotencyKey"], unique = true),
        Index(value = ["userId"]),
        Index(value = ["status"]),
    ],
)
data class PaymentRequestEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val userName: String,
    val planId: String,
    val planNameAr: String,
    val targetListingId: String? = null,
    val threadId: String,
    val paymentChannel: String, // بنك الخرطوم | ماي كاشي | برافو
    val referenceNumber: String,
    val amountSdg: Long,
    val receiptUriOrKey: String,
    val receiptSha256: String,
    val status: String, // pending_review | approved | rejected
    val rejectionReason: String? = null,
    val reviewedBy: String? = null,
    val reviewedAt: Long? = null,
    val createdAt: Long,
    val idempotencyKey: String,
)

@Entity(
    tableName = "chat_threads",
    indices = [Index(value = ["userId"], unique = true)],
)
data class ChatThreadEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val userName: String,
    val subjectAr: String = "دردشة الاشتراك والإشعارات",
    val lastMessageText: String,
    val lastMessageAt: Long,
    val unreadByUser: Int = 0,
    val unreadByAdmin: Int = 0,
)

@Entity(
    tableName = "chat_messages",
    indices = [
        Index(value = ["threadId"]),
        Index(value = ["dedupKey"], unique = true),
    ],
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val threadId: String,
    val senderId: String?,
    val senderRole: String, // user | admin | system
    val paymentRequestId: String? = null,
    val statusBadge: String? = null, // pending_review | approved | rejected
    val body: String,
    val attachmentKey: String? = null,
    val dedupKey: String,
    val createdAt: Long,
)

@Entity(
    tableName = "notification_deliveries",
    indices = [
        Index(value = ["dedupKey"], unique = true),
        Index(value = ["userId"]),
    ],
)
data class NotificationDeliveryEntity(
    @PrimaryKey val id: String,
    val dedupKey: String,
    val idempotencyKey: String? = null,
    val userId: String,
    val threadId: String,
    val paymentRequestId: String? = null,
    val eventType: String, // payment_submitted | payment_approved | payment_rejected | admin_reply
    val chatMessageId: String,
    val deliveredAt: Long,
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
    val actorId: String?,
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
