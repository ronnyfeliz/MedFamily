package com.feliz.medfamilia.util

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RemoteLoginGateStatus(
    val syncedWithServer: Boolean,
    val locked: Boolean,
    val failedCount: Int,
    val remainingAttempts: Int,
    val remainingSeconds: Int
)

/**
 * Synchronizes failed login attempts and 3-minute lockouts with the Firebase Cloud Function
 * `loginSecurityGate`. Degrades gracefully on offline / timeout / undeployed errors so
 * connectivity issues are never treated as failed password attempts.
 */
object LoginRemoteGate {
    private const val TAG = "LoginRemoteGate"
    private const val ENDPOINT_URL = "https://us-central1-medfamilia-1d02f.cloudfunctions.net/loginSecurityGate"
    private const val TIMEOUT_MS = 3500

    suspend fun checkStatus(email: String): RemoteLoginGateStatus? =
        postGate(action = "CHECK", email = email, idToken = null)

    suspend fun reportCredentialFailure(email: String): RemoteLoginGateStatus? =
        postGate(action = "FAIL", email = email, idToken = null)

    suspend fun reportSuccess(email: String, idToken: String?): RemoteLoginGateStatus? {
        if (idToken.isNullOrBlank()) return null
        return postGate(action = "SUCCESS", email = email, idToken = idToken)
    }

    private suspend fun postGate(
        action: String,
        email: String,
        idToken: String?
    ): RemoteLoginGateStatus? = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank()) return@withContext null
        var conn: HttpURLConnection? = null
        try {
            val url = URL(ENDPOINT_URL)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                if (!idToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $idToken")
                }
            }
            val payload = JSONObject().apply {
                put("action", action)
                put("email", cleanEmail)
            }.toString()
            conn.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (body.isBlank()) return@withContext null
            val json = JSONObject(body)
            RemoteLoginGateStatus(
                syncedWithServer = true,
                locked = json.optBoolean("locked", false),
                failedCount = json.optInt("failedCount", 0),
                remainingAttempts = json.optInt("remainingAttempts", LoginAttemptGuard.MAX_FAILED_ATTEMPTS),
                remainingSeconds = json.optInt("remainingSeconds", 0)
            )
        } catch (e: Exception) {
            Log.d(TAG, "Remote login gate fallback ($action): ${e.message}")
            null
        } finally {
            conn?.disconnect()
        }
    }
}
