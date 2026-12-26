package com.feliz.medfamilia.util

import android.content.Context
import android.os.SystemClock
import com.google.firebase.FirebaseApiNotAvailableException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest

/**
 * Pure state machine and classifier for protecting login against consecutive
 * wrong-credential brute-force attempts without ever counting network or
 * backend connectivity errors as invalid password attempts.
 */
object LoginAttemptGuard {

    const val MAX_FAILED_ATTEMPTS: Int = 5
    const val LOCKOUT_DURATION_MS: Long = 3L * 60L * 1000L // 3 minutes

    private val CREDENTIAL_ERROR_CODES = setOf(
        "ERROR_INVALID_CREDENTIAL",
        "ERROR_WRONG_PASSWORD",
        "ERROR_USER_NOT_FOUND",
        "ERROR_INVALID_EMAIL",
        "INVALID_LOGIN_CREDENTIALS"
    )

    private val NON_CREDENTIAL_ERROR_CODES = setOf(
        "ERROR_NETWORK_REQUEST_FAILED",
        "ERROR_TOO_MANY_REQUESTS",
        "ERROR_INTERNAL_ERROR",
        "ERROR_API_NOT_AVAILABLE"
    )

    data class AttemptState(
        val failedCount: Int = 0,
        val lockedUntilEpochMs: Long = 0L,
        val lockedUntilElapsedMs: Long = 0L,
        val lastAttemptAtEpochMs: Long = 0L
    ) {
        fun isLocked(nowEpochMs: Long, nowElapsedMs: Long? = null): Boolean {
            if (lockedUntilEpochMs <= 0L) return false
            if (nowEpochMs < lockedUntilEpochMs) return true
            if (nowElapsedMs != null && lockedUntilElapsedMs > 0L && nowElapsedMs < lockedUntilElapsedMs) {
                return true
            }
            return false
        }

        fun remainingMillis(nowEpochMs: Long, nowElapsedMs: Long? = null): Long {
            val epochRemaining = (lockedUntilEpochMs - nowEpochMs).coerceAtLeast(0L)
            val elapsedRemaining = if (nowElapsedMs != null && lockedUntilElapsedMs > 0L) {
                (lockedUntilElapsedMs - nowElapsedMs).coerceAtLeast(0L)
            } else {
                0L
            }
            return maxOf(epochRemaining, elapsedRemaining)
        }

        fun remainingSeconds(nowEpochMs: Long, nowElapsedMs: Long? = null): Int {
            val ms = remainingMillis(nowEpochMs, nowElapsedMs)
            return if (ms <= 0L) 0 else ((ms + 999L) / 1000L).toInt()
        }

        val remainingAttempts: Int
            get() = (MAX_FAILED_ATTEMPTS - failedCount.coerceIn(0, MAX_FAILED_ATTEMPTS)).coerceAtLeast(0)
    }

    fun normalizeEmailKey(rawEmail: String): String {
        val clean = rawEmail.trim().lowercase()
        val source = if (clean.isBlank()) "__default__" else clean
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(source.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    fun refreshIfExpired(
        state: AttemptState,
        nowEpochMs: Long,
        nowElapsedMs: Long? = null
    ): AttemptState {
        return if (state.lockedUntilEpochMs > 0L && !state.isLocked(nowEpochMs, nowElapsedMs)) {
            AttemptState()
        } else {
            state
        }
    }

    fun recordCredentialFailure(
        previous: AttemptState,
        nowEpochMs: Long,
        nowElapsedMs: Long = 0L
    ): AttemptState {
        val current = refreshIfExpired(previous, nowEpochMs, if (nowElapsedMs > 0L) nowElapsedMs else null)
        if (current.isLocked(nowEpochMs, if (nowElapsedMs > 0L) nowElapsedMs else null)) {
            return current
        }
        val nextCount = (current.failedCount + 1).coerceAtMost(MAX_FAILED_ATTEMPTS)
        val shouldLock = nextCount >= MAX_FAILED_ATTEMPTS
        return AttemptState(
            failedCount = nextCount,
            lockedUntilEpochMs = if (shouldLock) nowEpochMs + LOCKOUT_DURATION_MS else 0L,
            lockedUntilElapsedMs = if (shouldLock && nowElapsedMs > 0L) nowElapsedMs + LOCKOUT_DURATION_MS else 0L,
            lastAttemptAtEpochMs = nowEpochMs
        )
    }

    fun reset(): AttemptState = AttemptState()

    fun mergeRemoteState(
        local: AttemptState,
        remoteFailedCount: Int,
        remoteLocked: Boolean,
        remoteRemainingSeconds: Int,
        nowEpochMs: Long,
        nowElapsedMs: Long = 0L
    ): AttemptState {
        val refreshed = refreshIfExpired(local, nowEpochMs, if (nowElapsedMs > 0L) nowElapsedMs else null)
        val mergedCount = maxOf(refreshed.failedCount, remoteFailedCount.coerceIn(0, MAX_FAILED_ATTEMPTS))
        val remoteLockUntilEpoch = if (remoteLocked && remoteRemainingSeconds > 0) {
            nowEpochMs + remoteRemainingSeconds * 1000L
        } else {
            0L
        }
        val remoteLockUntilElapsed = if (remoteLocked && remoteRemainingSeconds > 0 && nowElapsedMs > 0L) {
            nowElapsedMs + remoteRemainingSeconds * 1000L
        } else {
            0L
        }
        return AttemptState(
            failedCount = mergedCount,
            lockedUntilEpochMs = maxOf(refreshed.lockedUntilEpochMs, remoteLockUntilEpoch),
            lockedUntilElapsedMs = maxOf(refreshed.lockedUntilElapsedMs, remoteLockUntilElapsed),
            lastAttemptAtEpochMs = maxOf(refreshed.lastAttemptAtEpochMs, nowEpochMs)
        )
    }

    /**
     * Pure classification helper usable in JVM tests without Android runtime.
     */
    fun isCredentialErrorCode(
        errorCode: String?,
        message: String?,
        isInvalidCredentialsType: Boolean,
        isInvalidUserType: Boolean,
        isNetworkErrorType: Boolean
    ): Boolean {
        if (isNetworkErrorType) return false
        val code = errorCode?.trim()?.uppercase().orEmpty()
        if (code in NON_CREDENTIAL_ERROR_CODES) return false
        if (code in CREDENTIAL_ERROR_CODES) return true
        val msg = message?.lowercase().orEmpty()
        if (msg.contains("network error") ||
            msg.contains("timeout") ||
            msg.contains("unable to resolve host") ||
            msg.contains("failed to connect") ||
            msg.contains("recaptcha") ||
            msg.contains("app check") ||
            msg.contains("too many requests") ||
            msg.contains("service unavailable")
        ) {
            return false
        }
        if (isInvalidCredentialsType) return true
        if (isInvalidUserType && code != "ERROR_USER_DISABLED") return true
        return msg.contains("password is invalid") ||
            msg.contains("supplied auth credential") ||
            msg.contains("incorrect") ||
            msg.contains("malformed") ||
            msg.contains("no user record")
    }

    /**
     * Returns true ONLY when [throwable] indicates wrong credentials (bad password,
     * nonexistent user or invalid credential). Network errors, Firebase outages,
     * timeouts, and technical failures return false and MUST NOT advance the lockout counter.
     */
    fun isCredentialFailure(throwable: Throwable?): Boolean {
        if (throwable == null) return false
        if (throwable is FirebaseNetworkException ||
            throwable is FirebaseApiNotAvailableException ||
            throwable is FirebaseTooManyRequestsException ||
            throwable is IOException
        ) {
            return false
        }
        val authEx = throwable as? FirebaseAuthException
        return isCredentialErrorCode(
            errorCode = authEx?.errorCode,
            message = throwable.message,
            isInvalidCredentialsType = throwable is FirebaseAuthInvalidCredentialsException,
            isInvalidUserType = throwable is FirebaseAuthInvalidUserException,
            isNetworkErrorType = throwable.cause is IOException || throwable.cause is FirebaseNetworkException
        )
    }

    fun buildUserErrorMessage(
        throwable: Throwable?,
        state: AttemptState,
        nowEpochMs: Long,
        nowElapsedMs: Long? = null
    ): String {
        if (state.isLocked(nowEpochMs, nowElapsedMs)) {
            return "Has alcanzado el límite de $MAX_FAILED_ATTEMPTS intentos fallidos. Espera ${formatCountdown(state.remainingSeconds(nowEpochMs, nowElapsedMs))} antes de volver a intentarlo."
        }
        if (throwable is FirebaseNetworkException || throwable?.cause is IOException) {
            return "Sin conexión a internet. Verifica tu red e inténtalo de nuevo (no se descontó ningún intento)."
        }
        if (throwable is FirebaseTooManyRequestsException) {
            return "Firebase reportó demasiadas solicitudes temporales desde este dispositivo. Espera unos minutos (no se modificó tu contador de contraseña)."
        }
        if (!isCredentialFailure(throwable)) {
            return "No se pudo completar el inicio de sesión por un fallo temporal de conexión o servicio. Inténtalo de nuevo."
        }
        val rem = state.remainingAttempts
        return "Correo o contraseña incorrectos. Te quedan $rem ${if (rem == 1) "intento" else "intentos"} antes del bloqueo temporal."
    }

    fun formatCountdown(totalSeconds: Int): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val mins = clamped / 60
        val secs = clamped % 60
        return "%02d:%02d".format(mins, secs)
    }
}

/**
 * Persistent device-level storage for [LoginAttemptGuard] backed by SharedPreferences.commit()
 * so state survives process kill, reboot (via epochMs) and same-boot clock changes (via elapsedRealtime).
 */
class LoginAttemptStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(email: String, nowEpochMs: Long = System.currentTimeMillis(), nowElapsedMs: Long = SystemClock.elapsedRealtime()): LoginAttemptGuard.AttemptState {
        val key = keyFor(email)
        val raw = prefs.getString(key, null) ?: return LoginAttemptGuard.AttemptState()
        val parsed = deserialize(raw, nowEpochMs, nowElapsedMs)
        val refreshed = LoginAttemptGuard.refreshIfExpired(parsed, nowEpochMs, nowElapsedMs)
        if (refreshed != parsed) {
            save(email, refreshed)
        }
        return refreshed
    }

    fun loadMostRecentActiveLock(
        nowEpochMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Pair<String, LoginAttemptGuard.AttemptState>? {
        val lastEmail = prefs.getString(KEY_LAST_LOCKED_EMAIL, null).orEmpty()
        if (lastEmail.isBlank()) return null
        val state = load(lastEmail, nowEpochMs, nowElapsedMs)
        return if (state.isLocked(nowEpochMs, nowElapsedMs)) {
            lastEmail to state
        } else {
            prefs.edit().remove(KEY_LAST_LOCKED_EMAIL).commit()
            null
        }
    }

    fun save(email: String, state: LoginAttemptGuard.AttemptState) {
        val normalized = email.trim().lowercase()
        val key = keyFor(normalized)
        if (state.failedCount <= 0 && state.lockedUntilEpochMs <= 0L) {
            val editor = prefs.edit().remove(key)
            if (prefs.getString(KEY_LAST_LOCKED_EMAIL, null) == normalized) {
                editor.remove(KEY_LAST_LOCKED_EMAIL)
            }
            editor.commit()
            return
        }
        val json = JSONObject().apply {
            put("failedCount", state.failedCount)
            put("lockedUntilEpochMs", state.lockedUntilEpochMs)
            // Store monotonic elapsed deadline only valid while current boot lasts
            put("bootElapsedAnchorMs", SystemClock.elapsedRealtime())
            put("lockedUntilElapsedMs", state.lockedUntilElapsedMs)
            put("lastAttemptAtEpochMs", state.lastAttemptAtEpochMs)
        }.toString()
        val editor = prefs.edit().putString(key, json)
        if (state.lockedUntilEpochMs > 0L && normalized.isNotBlank()) {
            editor.putString(KEY_LAST_LOCKED_EMAIL, normalized)
        }
        editor.commit()
    }

    fun clear(email: String) {
        val normalized = email.trim().lowercase()
        val editor = prefs.edit().remove(keyFor(normalized))
        if (prefs.getString(KEY_LAST_LOCKED_EMAIL, null) == normalized) {
            editor.remove(KEY_LAST_LOCKED_EMAIL)
        }
        editor.commit()
    }

    private fun keyFor(email: String): String =
        "attempt_${LoginAttemptGuard.normalizeEmailKey(email)}"

    private fun deserialize(
        raw: String,
        nowEpochMs: Long,
        nowElapsedMs: Long
    ): LoginAttemptGuard.AttemptState {
        return try {
            val obj = JSONObject(raw)
            val failedCount = obj.optInt("failedCount", 0)
            val lockedUntilEpochMs = obj.optLong("lockedUntilEpochMs", 0L)
            val savedBootAnchor = obj.optLong("bootElapsedAnchorMs", 0L)
            val savedElapsedLock = obj.optLong("lockedUntilElapsedMs", 0L)
            val lastAttempt = obj.optLong("lastAttemptAtEpochMs", 0L)
            // Guard against stale elapsedRealtime after device reboot (elapsedRealtime resets on boot)
            val validElapsedLock = if (savedElapsedLock > 0L && nowElapsedMs >= savedBootAnchor) {
                savedElapsedLock
            } else {
                0L
            }
            LoginAttemptGuard.AttemptState(
                failedCount = failedCount,
                lockedUntilEpochMs = lockedUntilEpochMs,
                lockedUntilElapsedMs = validElapsedLock,
                lastAttemptAtEpochMs = lastAttempt
            )
        } catch (_: Exception) {
            LoginAttemptGuard.AttemptState()
        }
    }

    companion object {
        private const val PREFS_NAME = "medfamily_login_security_prefs"
        private const val KEY_LAST_LOCKED_EMAIL = "__last_locked_email__"
    }
}
