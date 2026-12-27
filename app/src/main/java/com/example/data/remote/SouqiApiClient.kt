package com.example.data.remote

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class BackendHealthResult(
    val configured: Boolean,
    val reachable: Boolean,
    val databaseConnected: Boolean,
    val messageAr: String,
)

/**
 * Lightweight HTTP client preparing the Android app to connect directly to
 * the PostgreSQL-backed REST API (backend_blueprint/src/server.ts).
 *
 * Reads API_BASE_URL from BuildConfig (configured in .env / AI Studio Secrets).
 * Never hardcodes credentials, database URLs, or signing secrets.
 */
object SouqiApiClient {
    val baseUrl: String
        get() = runCatching { BuildConfig.API_BASE_URL.trim().trimEnd('/') }
            .getOrDefault("")

    val isConfigured: Boolean
        get() = baseUrl.startsWith("https://") || baseUrl.startsWith("http://")

    suspend fun checkHealth(): BackendHealthResult = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext BackendHealthResult(
                configured = false,
                reachable = false,
                databaseConnected = false,
                messageAr = "لم يتم ضبط API_BASE_URL بعد. أضف رابط الخادم في ملف .env أو لوحة الأسرار ثم أعد المحاولة.",
            )
        }
        var conn: HttpURLConnection? = null
        try {
            val url = URL("$baseUrl/health")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7_000
                readTimeout = 7_000
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bodyText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(bodyText) }.getOrNull()
            val dbStatus = json?.optString("database").orEmpty()
            val dbConnected = code in 200..299 && dbStatus == "connected"
            BackendHealthResult(
                configured = true,
                reachable = true,
                databaseConnected = dbConnected,
                messageAr = if (dbConnected) {
                    "متصل بنجاح بالخادم وقاعدة بيانات PostgreSQL."
                } else {
                    "تم الوصول للخادم ($code) لكن قاعدة البيانات غير متصلة حالياً."
                },
            )
        } catch (e: Exception) {
            BackendHealthResult(
                configured = true,
                reachable = false,
                databaseConnected = false,
                messageAr = "تعذر الوصول إلى الخادم: ${e.message ?: "خطأ اتصال"}",
            )
        } finally {
            conn?.disconnect()
        }
    }
}
