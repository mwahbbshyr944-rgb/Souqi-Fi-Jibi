package com.example.data.model

enum class UserRole(
    val code: String,
    val labelAr: String,
    val descriptionAr: String,
) {
    GUEST("guest", "زائر", "تصفح وبحث ومشاهدة الإعلانات فقط"),
    USER("user", "مستخدم عادي", "نشر إعلانات ومراسلة ودردشة اشتراك خاصة"),
    VERIFIED_STORE("verified_store", "متجر موثّق", "واجهة متجر وحدود أعلى واشتراك متجدد"),
    MODERATOR("moderator", "مشرف محتوى", "مراجعة الإعلانات والبلاغات فقط دون صلاحية اعتماد الدفع"),
    ADMIN("admin", "مدير النظام", "صلاحية كاملة مع تسجيل دخول منفصل ومراجعة الإيصالات والغرف"),
}

object Permissions {
    const val PAYMENTS_REVIEW = "payments.review"
    const val THREADS_REVIEW = "threads.review"
    const val PLANS_MANAGE = "plans.manage"
    const val AUDIT_EXPORT = "audit.export"
    const val LISTINGS_MODERATE = "listings.moderate"
    const val SETTINGS_MANAGE = "settings.manage"
}

enum class PaymentChannel(val labelAr: String) {
    BANK_OF_KHARTOUM("بنك الخرطوم"),
    MY_CASHY("ماي كاشي"),
    BRAVO("برافو"),
}

enum class PlanKind(val code: String, val labelAr: String) {
    SUBSCRIPTION("subscription", "اشتراك"),
    FEATURED("featured", "تمييز منشور"),
    BUMP("bump", "رفع منشور"),
}

enum class ListingStatus(val code: String, val labelAr: String) {
    ACTIVE("active", "نشط"),
    PENDING("pending", "قيد المراجعة"),
    SOLD("sold", "مباع"),
    EXPIRED("expired", "منتهي"),
    DRAFT("draft", "مسودة"),
    REJECTED("rejected", "مرفوض"),
}

enum class PaymentStatus(val code: String, val labelAr: String) {
    PENDING_REVIEW("pending_review", "قيد المراجعة"),
    APPROVED("approved", "مقبول"),
    REJECTED("rejected", "مرفوض"),
}

data class AdminSession(
    val userId: String,
    val fullName: String,
    val email: String,
    val role: String,
    val permissions: Set<String>,
    val tokenPreview: String,
    val issuedAtMs: Long,
    val expiresAtMs: Long,
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs >= expiresAtMs
    fun hasPermission(perm: String): Boolean = permissions.contains(perm)
}

sealed interface TxResult<out T> {
    data class Success<T>(val statusCode: Int = 200, val data: T, val messageAr: String = "") : TxResult<T>
    data class Error(val statusCode: Int, val code: String, val messageAr: String) : TxResult<Nothing>
}

fun formatSdg(amount: Long): String {
    val formatted = "%,d".format(java.util.Locale.ENGLISH, amount)
    return "$formatted SDG"
}

fun formatRelativeArabic(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val diffSec = ((nowMs - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "الآن"
        diffSec < 3600 -> "قبل ${diffSec / 60} د"
        diffSec < 86400 -> "قبل ${diffSec / 3600} س"
        diffSec < 86400 * 7 -> "قبل ${diffSec / 86400} ي"
        else -> "قبل ${diffSec / (86400 * 7)} أ"
    }
}

fun formatDateTimeArabic(timestampMs: Long): String {
    val sdf = java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.ENGLISH)
    return sdf.format(java.util.Date(timestampMs))
}
