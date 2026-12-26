package com.example.data.model

enum class UserRole(
    val code: String,
    val labelAr: String,
    val descriptionAr: String,
) {
    GUEST("guest", "زائر", "تصفح وبحث ومشاهدة الإعلانات فقط"),
    USER("user", "مستخدم عادي", "نشر إعلانات، مراسلة، ومحفظة إلكترونية"),
    VERIFIED_STORE("verified_store", "متجر موثّق", "واجهة متجر، حدود أعلى، وباقات تجديد تلقائي"),
    MODERATOR("moderator", "مشرف محتوى", "مراجعة الإعلانات والبلاغات فقط دون صلاحية مالية"),
    ADMIN("admin", "مدير / مراجع مالي", "صلاحية كاملة مع اعتماد الإيصالات وسجل التدقيق"),
}

object Permissions {
    const val FINANCE_REVIEW_RECEIPTS = "finance.review_receipts"
    const val FINANCE_OVERRIDE_AMOUNT = "finance.override_amount"
    const val AUDIT_EXPORT = "audit.export"
    const val LISTINGS_MODERATE = "listings.moderate"
    const val SETTINGS_MANAGE = "settings.manage"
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
    PENDING_REVIEW("pending_review", "قيد المراجعة المالية"),
    APPROVED("approved", "تم الاعتماد والشحن"),
    REJECTED("rejected", "مرفوض نهائياً"),
}

enum class PackageType(val code: String, val labelAr: String) {
    FEATURED("featured", "تمييز / تثبيت إعلان"),
    BUMP("bump", "رفع / تجديد"),
    STORE("store", "باقة متجر"),
    BANNER("banner", "بنر / رعاية"),
}

sealed interface TxResult<out T> {
    data class Success<T>(val statusCode: Int = 200, val data: T, val messageAr: String = "") : TxResult<T>
    data class Error(val statusCode: Int, val code: String, val messageAr: String) : TxResult<Nothing>
}

fun formatSdg(amount: Long): String {
    val formatted = "%,d".format(amount)
    return "$formatted ج.س"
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
