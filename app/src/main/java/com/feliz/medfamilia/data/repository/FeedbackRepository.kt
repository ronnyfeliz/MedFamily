package com.feliz.medfamilia.data.repository

import android.os.Build
import android.util.Log
import com.feliz.medfamilia.BuildConfig
import com.feliz.medfamilia.util.FeedbackDraft
import com.feliz.medfamilia.util.FeedbackPolicy
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * Envía reportes de error, sugerencias de mejora y opiniones al backend
 * de Google Apps Script (que los reenvía de forma segura a Telegram).
 */
class FeedbackRepository(
    private val mainRepo: FirebaseRepository = FirebaseRepository()
) {
    companion object {
        private const val TAG = "FeedbackRepository"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 20_000
        private const val MAX_REDIRECTS = 3
    }

    fun isConfigured(): Boolean =
        BuildConfig.FEEDBACK_ENDPOINT_URL.startsWith("https://") &&
            BuildConfig.FEEDBACK_APP_KEY.isNotBlank()

    suspend fun submitFeedback(draft: FeedbackDraft): Result<String> = withContext(Dispatchers.IO) {
        FeedbackPolicy.validate(draft)?.let {
            return@withContext Result.failure(IllegalArgumentException(it))
        }
        val endpoint = BuildConfig.FEEDBACK_ENDPOINT_URL.trim()
        val appKey = BuildConfig.FEEDBACK_APP_KEY.trim()
        if (!endpoint.startsWith("https://")) {
            return@withContext Result.failure(
                IllegalStateException("La URL del servicio de comentarios no está configurada correctamente.")
            )
        }
        if (appKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Falta configurar FEEDBACK_APP_KEY en local.properties antes de compilar.")
            )
        }

        val authUser = FirebaseAuth.getInstance().currentUser
        val uid = authUser?.uid.orEmpty()
        val remoteUser = if (uid.isNotBlank()) {
            runCatching { mainRepo.getUser(uid) }.getOrNull()
        } else null
        val fullName = remoteUser?.nombre?.trim().orEmpty()
            .ifBlank { authUser?.displayName?.trim().orEmpty() }
        val userHandle = FeedbackPolicy.formatUsernameHandle(remoteUser?.username)
        val userName = FeedbackPolicy.resolveFeedbackUserField(fullName = fullName, rawUsername = userHandle)
        val userEmail = authUser?.email.orEmpty().ifBlank { remoteUser?.email.orEmpty() }
        val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"

        val payloadJson = FeedbackPolicy.buildJsonPayload(
            draft = draft,
            appKey = appKey,
            uid = uid,
            userName = userName,
            userEmail = userEmail,
            appVersion = BuildConfig.VERSION_NAME,
            deviceInfo = deviceInfo,
            userFullName = fullName,
            userHandle = userHandle
        )

        try {
            val (code, body) = postFollowingAppsScriptRedirects(endpoint, payloadJson)
            FeedbackPolicy.parseBackendResponse(code, body)
        } catch (_: UnknownHostException) {
            Result.failure(IllegalStateException("Sin conexión a internet. Verifica tu red e intenta de nuevo."))
        } catch (_: SocketTimeoutException) {
            Result.failure(IllegalStateException("Tiempo de espera agotado. Intenta nuevamente en unos segundos."))
        } catch (e: Exception) {
            Log.e(TAG, "submitFeedback failed", e)
            Result.failure(IllegalStateException(e.message ?: "No se pudo enviar tu mensaje."))
        }
    }

    /**
     * Google Apps Script responde con 302 hacia script.googleusercontent.com tras ejecutar doPost;
     * seguimos la redirección explícitamente con GET para leer siempre el JSON final.
     */
    private fun postFollowingAppsScriptRedirects(urlStr: String, jsonBody: String): Pair<Int, String> {
        var currentUrl = urlStr
        var usePost = true
        repeat(MAX_REDIRECTS + 1) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                if (usePost) {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                } else {
                    requestMethod = "GET"
                }
            }
            try {
                if (usePost) {
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(jsonBody)
                        writer.flush()
                    }
                }
                val code = conn.responseCode
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location").orEmpty().trim()
                    if (location.startsWith("https://")) {
                        currentUrl = location
                        if (code in setOf(301, 302, 303)) usePost = false
                        return@repeat
                    }
                }
                val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
                val body = stream?.let {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                }.orEmpty()
                return code to body
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Demasiadas redirecciones al comunicarse con el servidor.")
    }
}
