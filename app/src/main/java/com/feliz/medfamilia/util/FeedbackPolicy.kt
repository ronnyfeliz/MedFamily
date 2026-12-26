package com.feliz.medfamilia.util

enum class FeedbackCategory(
    val wireValue: String,
    val label: String,
    val shortLabel: String,
    val subtitle: String,
    val messageLabel: String,
    val messagePlaceholder: String
) {
    ERROR(
        wireValue = "ERROR",
        label = "Reportar error",
        shortLabel = "Error",
        subtitle = "Cuéntanos qué falló para corregirlo cuanto antes.",
        messageLabel = "Descripción del problema *",
        messagePlaceholder = "¿Qué ocurrió y qué esperabas que pasara?"
    ),
    SUGGESTION(
        wireValue = "SUGGESTION",
        label = "Sugerencia de mejora",
        shortLabel = "Sugerencia",
        subtitle = "Comparte ideas para hacer MedFamily aún más útil.",
        messageLabel = "Tu sugerencia *",
        messagePlaceholder = "Describe qué te gustaría mejorar o agregar..."
    ),
    OPINION(
        wireValue = "OPINION",
        label = "Opinión de la app",
        shortLabel = "Opinión",
        subtitle = "Valora tu experiencia usando MedFamily.",
        messageLabel = "Cuéntanos tu experiencia *",
        messagePlaceholder = "¿Qué te gusta más o qué podríamos hacer mejor?"
    )
}

data class FeedbackDraft(
    val category: FeedbackCategory = FeedbackCategory.ERROR,
    val subject: String = "",
    val module: String = "",
    val steps: String = "",
    val message: String = "",
    val rating: Int = 0,
    val allowContact: Boolean = true,
    val includeDeviceInfo: Boolean = true
)

object FeedbackPolicy {

    const val MIN_MESSAGE_LENGTH = 5
    const val MAX_MESSAGE_LENGTH = 3000
    const val MAX_SUBJECT_LENGTH = 150
    const val MAX_STEPS_LENGTH = 1000

    val APP_MODULES: List<String> = listOf(
        "Inicio",
        "Tratamientos",
        "Medicamentos",
        "Inventario e insumos",
        "Terapias",
        "Chat familiar",
        "Pacientes",
        "Citas médicas",
        "Directorio médico",
        "Lista de compra",
        "Notas",
        "Reportes",
        "Notificaciones",
        "Familia y permisos",
        "Ajustes / Cuenta",
        "Otro"
    )

    fun parseCategory(raw: String?): FeedbackCategory {
        val clean = raw?.trim().orEmpty()
        return FeedbackCategory.entries.firstOrNull {
            it.wireValue.equals(clean, ignoreCase = true) ||
                it.name.equals(clean, ignoreCase = true)
        } ?: FeedbackCategory.ERROR
    }

    fun validate(draft: FeedbackDraft): String? {
        if (draft.category == FeedbackCategory.OPINION && draft.rating !in 1..5) {
            return "Selecciona una valoración de 1 a 5 estrellas."
        }
        val cleanSubject = draft.subject.trim()
        if (cleanSubject.length > MAX_SUBJECT_LENGTH) {
            return "El asunto no puede superar $MAX_SUBJECT_LENGTH caracteres."
        }
        if (draft.category == FeedbackCategory.ERROR && draft.steps.trim().length > MAX_STEPS_LENGTH) {
            return "Los pasos para reproducir no pueden superar $MAX_STEPS_LENGTH caracteres."
        }
        val cleanMsg = draft.message.trim()
        if (cleanMsg.length < MIN_MESSAGE_LENGTH) {
            return "Escribe al menos $MIN_MESSAGE_LENGTH caracteres en el mensaje."
        }
        if (cleanMsg.length > MAX_MESSAGE_LENGTH) {
            return "El mensaje no puede superar $MAX_MESSAGE_LENGTH caracteres."
        }
        return null
    }

    fun jsonEscape(value: String): String {
        val sb = StringBuilder(value.length + 16)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format("\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        return sb.toString()
    }

    fun formatUsernameHandle(raw: String?): String {
        val cleaned = raw?.trim().orEmpty().trimStart('@').trim()
        return if (cleaned.isNotBlank()) "@$cleaned" else ""
    }

    fun resolveFeedbackUserField(fullName: String, rawUsername: String?): String {
        val handle = formatUsernameHandle(rawUsername)
        return when {
            handle.isNotBlank() -> handle
            fullName.isNotBlank() -> fullName.trim()
            else -> "Usuario"
        }
    }

    fun buildJsonPayload(
        draft: FeedbackDraft,
        appKey: String,
        uid: String,
        userName: String,
        userEmail: String,
        appVersion: String,
        deviceInfo: String,
        userFullName: String = "",
        userHandle: String = ""
    ): String {
        val fields = linkedMapOf<String, String>()
        fields["appKey"] = "\"${jsonEscape(appKey.trim())}\""
        fields["category"] = "\"${draft.category.wireValue}\""
        fields["subject"] = "\"${jsonEscape(draft.subject.trim().take(MAX_SUBJECT_LENGTH))}\""
        fields["module"] = "\"${jsonEscape(draft.module.trim().take(80))}\""
        if (draft.category == FeedbackCategory.ERROR && draft.steps.isNotBlank()) {
            fields["steps"] = "\"${jsonEscape(draft.steps.trim().take(MAX_STEPS_LENGTH))}\""
        }
        if (draft.category == FeedbackCategory.OPINION && draft.rating in 1..5) {
            fields["rating"] = draft.rating.toString()
        }
        fields["message"] = "\"${jsonEscape(draft.message.trim().take(MAX_MESSAGE_LENGTH))}\""
        fields["uid"] = "\"${jsonEscape(uid.trim().take(128))}\""
        fields["userName"] = "\"${jsonEscape(userName.trim().take(120))}\""
        val cleanFullName = userFullName.trim().take(120)
        if (cleanFullName.isNotBlank()) {
            fields["userFullName"] = "\"${jsonEscape(cleanFullName)}\""
        }
        val cleanHandle = formatUsernameHandle(userHandle).take(80)
        if (cleanHandle.isNotBlank()) {
            fields["userHandle"] = "\"${jsonEscape(cleanHandle)}\""
        }
        fields["userEmail"] = "\"${jsonEscape(userEmail.trim().take(160))}\""
        fields["allowContact"] = draft.allowContact.toString()
        if (draft.includeDeviceInfo) {
            fields["appVersion"] = "\"${jsonEscape(appVersion.trim().take(40))}\""
            fields["deviceInfo"] = "\"${jsonEscape(deviceInfo.trim().take(160))}\""
        }
        return fields.entries.joinToString(prefix = "{", postfix = "}", separator = ",") { (k, v) ->
            "\"$k\":$v"
        }
    }

    fun parseBackendResponse(httpCode: Int, rawBody: String): Result<String> {
        val body = rawBody.trim()
        val okTrue = Regex(""""ok"\s*:\s*true""").containsMatchIn(body)
        if (httpCode in 200..299 && okTrue) {
            return Result.success("¡Gracias! Tu mensaje fue enviado correctamente.")
        }
        val errMatch = Regex(""""error"\s*:\s*"((?:\\.|[^"\\])*)"""").find(body)
        val serverMsg = errMatch?.groupValues?.getOrNull(1)
            ?.replace("\\\"", "\"")
            ?.replace("\\n", "\n")
            ?.replace("\\\\", "\\")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        val fallback = when {
            httpCode == 401 || httpCode == 403 -> "No autorizado para enviar el reporte. Revisa FEEDBACK_APP_KEY."
            httpCode >= 500 -> "El servidor no está disponible temporalmente (HTTP $httpCode)."
            httpCode in 400..499 -> "No se pudo procesar el envío (HTTP $httpCode)."
            else -> "Respuesta inesperada del servidor. Intenta de nuevo."
        }
        return Result.failure(IllegalStateException(serverMsg ?: fallback))
    }
}
