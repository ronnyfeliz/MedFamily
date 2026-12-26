package com.feliz.medfamilia.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

sealed class FamilyAvatarApiResult<out T> {
    data class Success<T>(val data: T) : FamilyAvatarApiResult<T>()
    data class Error(val isNetworkError: Boolean, val message: String, val httpCode: Int? = null) : FamilyAvatarApiResult<Nothing>()
}

/**
 * Cliente ligero para la API pública de DiceBear v9 (`https://api.dicebear.com/9.x`).
 * - Verifica disponibilidad real de cada estilo mediante su `schema.json` en caché.
 * - Devuelve URLs PNG rasterizadas (compatibles nativamente con Coil sin SVG extra).
 * - Informa errores de red / HTTP para que la UI muestre estados claros y botón Reintentar.
 */
object FamilyAvatarService {

    private const val CONNECT_TIMEOUT_MS = 7_000
    private const val READ_TIMEOUT_MS = 7_000
    private val verifiedStyles = ConcurrentHashMap<String, Boolean>()

    suspend fun fetchAvatars(
        styleId: String,
        baseSeed: String,
        batchIndex: Int = 0,
        count: Int = 12
    ): FamilyAvatarApiResult<List<FamilyAvatarCandidate>> = withContext(Dispatchers.IO) {
        val safeStyle = FamilyAvatarPolicy.AVAILABLE_STYLES
            .firstOrNull { it.id == styleId }?.id ?: "shapes"

        if (verifiedStyles[safeStyle] != true) {
            val probe = checkStyleAvailability(safeStyle)
            if (probe is FamilyAvatarApiResult.Error) {
                return@withContext probe
            }
            verifiedStyles[safeStyle] = true
        }

        val candidates = FamilyAvatarPolicy.buildCandidates(
            styleId = safeStyle,
            baseSeed = baseSeed,
            batchIndex = batchIndex,
            count = count
        )
        FamilyAvatarApiResult.Success(candidates)
    }

    private fun checkStyleAvailability(styleId: String): FamilyAvatarApiResult<Unit> {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("${FamilyAvatarPolicy.DICEBEAR_BASE_URL}/$styleId/schema.json")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "MedFamilyApp/1.0")
            }
            val code = conn.responseCode
            if (code in 200..299) {
                FamilyAvatarApiResult.Success(Unit)
            } else {
                FamilyAvatarApiResult.Error(
                    isNetworkError = false,
                    message = "HTTP $code",
                    httpCode = code
                )
            }
        } catch (_: UnknownHostException) {
            FamilyAvatarApiResult.Error(isNetworkError = true, message = "Sin conexión al servicio de avatares.")
        } catch (_: SocketTimeoutException) {
            FamilyAvatarApiResult.Error(isNetworkError = true, message = "Tiempo de espera agotado al consultar avatares.")
        } catch (e: IOException) {
            FamilyAvatarApiResult.Error(isNetworkError = true, message = e.message ?: "Error de red.")
        } catch (e: Exception) {
            FamilyAvatarApiResult.Error(isNetworkError = false, message = e.message ?: "Error inesperado.")
        } finally {
            conn?.disconnect()
        }
    }

    fun clearCache() {
        verifiedStyles.clear()
    }
}
