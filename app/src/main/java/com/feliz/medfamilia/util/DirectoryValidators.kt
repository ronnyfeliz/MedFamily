package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ContactPhone
import com.feliz.medfamilia.data.model.DoctorContact
import com.feliz.medfamilia.data.model.HealthFacilityContact
import com.feliz.medfamilia.data.model.PharmacyContact

object DirectoryValidators {
    private val CONTROL_CHARS = Regex("[\\p{Cntrl}&&[^\n\t]]")
    private val UNSAFE_PATTERN = Regex("[<>]|javascript:|data:", RegexOption.IGNORE_CASE)
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val URL_REGEX = Regex("^(https?://)?[A-Za-z0-9.-]+\\.[A-Za-z]{2,}(/[^\\s]*)?$", RegexOption.IGNORE_CASE)
    private val USERNAME_REGEX = Regex("^[A-Za-z0-9._]{2,60}$")
    private val PHONE_ALLOWED = Regex("^[+()\\-\\s0-9]+$")

    fun sanitize(raw: String): String = CONTROL_CHARS.replace(raw, "").trim()
    fun hasUnsafe(text: String): Boolean = UNSAFE_PATTERN.containsMatchIn(text)

    fun validateRequiredText(raw: String, field: String, min: Int = 2, max: Int = 120): String? {
        val v = sanitize(raw)
        if (v.isEmpty()) return "$field es obligatorio"
        if (hasUnsafe(v)) return "$field contiene caracteres no permitidos"
        if (v.length < min) return "$field debe tener al menos $min caracteres"
        if (v.length > max) return "$field no puede superar $max caracteres"
        if (!v.any { it.isLetterOrDigit() }) return "$field debe contener caracteres válidos"
        return null
    }

    fun validateOptionalText(raw: String, field: String, max: Int): String? {
        val v = sanitize(raw)
        if (v.isEmpty()) return null
        if (hasUnsafe(v)) return "$field contiene caracteres no permitidos"
        if (v.length > max) return "$field no puede superar $max caracteres"
        return null
    }

    fun validateEmail(raw: String): String? {
        val v = sanitize(raw)
        if (v.isEmpty()) return null
        if (v.length > 150) return "El correo no puede superar 150 caracteres"
        if (!EMAIL_REGEX.matches(v)) return "Ingresa un correo electrónico válido"
        return null
    }

    // Normalización práctica estilo E.164: conserva '+', acepta prefijo 00, deja solo dígitos.
    // No infiere país (sin libphonenumber); para internacional exige '+'/'00' y 8..15 dígitos.
    fun normalizePhone(raw: String): String {
        val v = sanitize(raw)
        if (v.isEmpty()) return ""
        val trimmed = v.trim()
        val hasPlus = trimmed.startsWith("+")
        val has00 = trimmed.startsWith("00")
        var digits = trimmed.filter { it.isDigit() }
        if (has00) digits = digits.drop(2)
        return when {
            hasPlus || has00 -> if (digits.isEmpty()) "" else "+$digits"
            else -> digits
        }
    }

    fun isValidPhone(raw: String): Boolean {
        val v = sanitize(raw)
        if (v.isEmpty()) return false
        if (!PHONE_ALLOWED.matches(v)) return false
        val normalized = normalizePhone(v)
        val digits = normalized.filter { it.isDigit() }
        return if (normalized.startsWith("+")) {
            digits.length in 8..15 && digits.firstOrNull() != '0'
        } else {
            digits.length in 7..15
        }
    }

    fun validatePhone(raw: String, required: Boolean, field: String = "Teléfono"): String? {
        val v = sanitize(raw)
        if (v.isEmpty()) return if (required) "$field es obligatorio" else null
        if (!isValidPhone(v)) {
            return "$field no es válido. Usa local (7-15 dígitos) o internacional E.164 (+código país, ej. +18095551234)"
        }
        return null
    }

    fun validatePhones(primary: String, additional: List<ContactPhone>, maxAdditional: Int = 5): String? {
        val pErr = validatePhone(primary, required = true, field = "Teléfono principal")
        if (pErr != null) return pErr
        if (additional.size > maxAdditional) return "Máximo $maxAdditional teléfonos adicionales"
        val normalized = mutableSetOf(normalizePhone(primary))
        for ((idx, p) in additional.withIndex()) {
            val err = validatePhone(p.number, required = false, field = "Teléfono adicional ${idx + 1}")
            if (err != null) return err
            val n = normalizePhone(p.number)
            if (n.isNotEmpty()) {
                if (!normalized.add(n)) return "Hay teléfonos duplicados"
            }
        }
        return null
    }

    fun cleanAdditionalPhones(raw: List<ContactPhone>): List<ContactPhone> {
        val seen = mutableSetOf<String>()
        return raw.mapNotNull { p ->
            val clean = sanitize(p.number)
            if (clean.isEmpty()) return@mapNotNull null
            val norm = normalizePhone(clean)
            if (norm.isEmpty() || !seen.add(norm)) return@mapNotNull null
            p.copy(number = clean, label = sanitize(p.label).ifBlank { "Móvil" }, normalized = norm)
        }
    }

    fun validateUrl(raw: String, field: String = "URL"): String? {
        val v = sanitize(raw)
        if (v.isEmpty()) return null
        if (hasUnsafe(v)) return "$field contiene caracteres no permitidos"
        val candidate = if (v.startsWith("http://") || v.startsWith("https://")) v else "https://$v"
        if (!URL_REGEX.matches(candidate)) return "$field no es válida"
        if (candidate.startsWith("http://")) return "$field debe usar https://"
        return null
    }


    fun isAllowedGoogleMapsUrl(raw: String): Boolean {
        val v = sanitize(raw)
        if (v.isEmpty()) return false
        val candidate = if (v.startsWith("http://") || v.startsWith("https://")) v else "https://$v"
        val uri = runCatching { java.net.URI(candidate) }.getOrNull() ?: return false
        val scheme = (uri.scheme ?: "").lowercase()
        if (scheme != "https") return false
        val host = (uri.host ?: "").lowercase()
        val path = (uri.path ?: "").lowercase()
        val isGoogleHost = host == "www.google.com" || host == "google.com" || host == "maps.google.com"
        val isMapsPath = path == "/maps" || path.startsWith("/maps/") || path.startsWith("/maps?")
        val isShortMap = host == "goo.gl" && (path == "/maps" || path.startsWith("/maps/"))
        val isAppLink = host == "maps.app.goo.gl" && path.isNotBlank()
                val hasCoords = Regex("""(@-?\d+(?:\.\d+)?,-?\d+(?:\.\d+)?)""").containsMatchIn(candidate)
        val hasPlace = candidate.lowercase().contains("place/") || candidate.lowercase().contains("search/") || candidate.lowercase().contains("q=") || candidate.lowercase().contains("query=")
        return (isGoogleHost && (isMapsPath || hasCoords || hasPlace)) || isShortMap || isAppLink
    }

    fun validateGoogleMapsUrl(raw: String): String? {
        val v = sanitize(raw)
        if (v.isEmpty()) return null
        if (hasUnsafe(v)) return "El enlace de Google Maps contiene caracteres no permitidos"
        val candidate = if (v.startsWith("http://") || v.startsWith("https://")) v else "https://$v"
        if (!URL_REGEX.matches(candidate)) return "El enlace de Google Maps no es válido"
        if (!isAllowedGoogleMapsUrl(candidate)) return "Ingresa un enlace válido de Google Maps (maps.google.com, google.com/maps, maps.app.goo.gl o goo.gl/maps)"
        return null
    }

    fun normalizeGoogleMapsUrl(raw: String): String {
        val v = sanitize(raw)
        if (v.isEmpty()) return ""
        val candidate = if (v.startsWith("http://") || v.startsWith("https://")) v else "https://$v"
        return if (isAllowedGoogleMapsUrl(candidate)) candidate else v
    }
    fun normalizeUrl(raw: String): String {
        val v = sanitize(raw)
        if (v.isEmpty()) return ""
        return if (v.startsWith("http://") || v.startsWith("https://")) v else "https://$v"
    }

    fun validateWhatsapp(raw: String): String? {
        val v = sanitize(raw)
        if (v.isEmpty()) return null
        if (v.contains("wa.me") || v.contains("whatsapp.com")) return validateUrl(v, "WhatsApp")
        return validatePhone(v, required = false, field = "WhatsApp")
    }

    fun normalizeWhatsapp(raw: String): String {
        val v = sanitize(raw)
        if (v.isEmpty()) return ""
        return if (v.contains("wa.me") || v.contains("whatsapp.com")) normalizeUrl(v) else normalizePhone(v)
    }

    fun validateTelegram(raw: String): String? {
        val v = sanitize(raw)
        if (v.isEmpty()) return null
        if (hasUnsafe(v)) return "Telegram contiene caracteres no permitidos"
        if (v.contains("t.me") || v.contains("telegram.me")) return validateUrl(v, "Telegram")
        val handle = v.removePrefix("@")
        if (!USERNAME_REGEX.matches(handle)) return "Usuario de Telegram no válido"
        return null
    }

    fun normalizeTelegram(raw: String): String {
        val v = sanitize(raw)
        if (v.isEmpty()) return ""
        if (v.contains("t.me") || v.contains("telegram.me")) return normalizeUrl(v)
        return v.removePrefix("@")
    }

    fun validateInstagram(raw: String): String? {
        val v = sanitize(raw)
        if (v.isEmpty()) return null
        if (hasUnsafe(v)) return "Instagram contiene caracteres no permitidos"
        if (v.contains("instagram.com")) return validateUrl(v, "Instagram")
        val handle = v.removePrefix("@")
        if (!USERNAME_REGEX.matches(handle)) return "Usuario de Instagram no válido"
        return null
    }

    fun normalizeInstagram(raw: String): String {
        val v = sanitize(raw)
        if (v.isEmpty()) return ""
        if (v.contains("instagram.com")) return normalizeUrl(v)
        return v.removePrefix("@")
    }

    fun validateDoctor(d: DoctorContact): String? {
        return validateRequiredText(d.fullName, "Nombre completo", 2, 120)
            ?: validatePhones(d.primaryPhone, d.additionalPhones)
            ?: validateEmail(d.email)
            ?: validateRequiredText(d.specialty, "Especialidad", 2, 120)
            ?: validateOptionalText(d.subspecialty, "Subespecialidad", 100)
            ?: validateOptionalText(d.residenceAddress, "Dirección de residencia", 200)
            ?: validateOptionalText(d.professionalAddress, "Dirección profesional", 250)
            ?: validateWhatsapp(d.whatsapp)
            ?: validateTelegram(d.telegram)
            ?: validateInstagram(d.instagram)
            ?: validateOptionalText(d.notes, "Notas", 300)
    }

        fun validatePharmacy(p: PharmacyContact): String? {
        return validateRequiredText(p.commercialName, "Nombre comercial", 2, 120)
            ?: validateOptionalText(p.legalName, "Razón social", 150)
            ?: validatePhones(p.primaryPhone, p.additionalPhones)
            ?: validateRequiredText(p.address, "Dirección", 3, 250)
            ?: validateOptionalText(p.locality, "Localidad", 120)
            ?: (if (!isValidLatLng(p.latitude, p.longitude)) "Coordenadas inválidas (latitud y longitud deben indicarse juntas y en rango válido)" else null)
            ?: validateGoogleMapsUrl(p.mapsUrl)
            ?: validateEmail(p.email)
            ?: validateWhatsapp(p.whatsapp)
            ?: validateTelegram(p.telegram)
            ?: validateInstagram(p.instagram)
            ?: validateUrl(p.website, "Página web")
            ?: validateOptionalText(p.schedule, "Horario de atención", 200)
            ?: validateOptionalText(p.description, "Descripción", 300)
    }

        fun validateFacility(f: HealthFacilityContact): String? {
        return validateRequiredText(f.name, "Nombre del establecimiento", 2, 150)
            ?: validateRequiredText(f.type, "Tipo de establecimiento", 2, 120)
            ?: validateRequiredText(f.nature, "Naturaleza", 2, 60)
            ?: validateRequiredText(f.address, "Dirección", 3, 250)
            ?: validateOptionalText(f.locality, "Localidad", 120)
            ?: (if (!isValidLatLng(f.latitude, f.longitude)) "Coordenadas inválidas (latitud y longitud deben indicarse juntas y en rango válido)" else null)
            ?: validateGoogleMapsUrl(f.mapsUrl)
            ?: validatePhones(f.primaryPhone, f.additionalPhones)
            ?: validateEmail(f.email)
            ?: validateUrl(f.website, "Página web")
            ?: validateWhatsapp(f.whatsapp)
            ?: validateTelegram(f.telegram)
            ?: validateInstagram(f.instagram)
            ?: validateOptionalText(f.schedule, "Horario de atención", 200)
            ?: validateOptionalText(f.description, "Descripción", 300)
    }

    fun sanitizeDoctor(d: DoctorContact): DoctorContact = d.copy(
        fullName = sanitize(d.fullName),
        primaryPhone = sanitize(d.primaryPhone),
        primaryPhoneNormalized = normalizePhone(d.primaryPhone),
        additionalPhones = cleanAdditionalPhones(d.additionalPhones),
        email = sanitize(d.email).lowercase(),
        specialty = sanitize(d.specialty),
        subspecialty = sanitize(d.subspecialty),
        workplaces = d.workplaces.map { it.copy(facilityId = sanitize(it.facilityId), facilityName = sanitize(it.facilityName)) }.filter { it.facilityName.isNotBlank() || it.facilityId.isNotBlank() },
        residenceAddress = sanitize(d.residenceAddress),
        professionalAddress = sanitize(d.professionalAddress),
        whatsapp = normalizeWhatsapp(d.whatsapp),
        telegram = normalizeTelegram(d.telegram),
        instagram = normalizeInstagram(d.instagram),
        notes = sanitize(d.notes)
    )

    fun isValidLatLng(lat: Double?, lng: Double?): Boolean {
        if ((lat == null) != (lng == null)) return false
        if (lat == null || lng == null) return true
        return lat in -90.0..90.0 && lng in -180.0..180.0
    }

    fun sanitizePharmacy(p: PharmacyContact): PharmacyContact = p.copy(
        commercialName = sanitize(p.commercialName),
        legalName = sanitize(p.legalName),
        primaryPhone = sanitize(p.primaryPhone),
        primaryPhoneNormalized = normalizePhone(p.primaryPhone),
        additionalPhones = cleanAdditionalPhones(p.additionalPhones),
        address = sanitize(p.address),
        locality = sanitize(p.locality),
        mapsUrl = normalizeGoogleMapsUrl(p.mapsUrl),
        email = sanitize(p.email).lowercase(),
        whatsapp = normalizeWhatsapp(p.whatsapp),
        telegram = normalizeTelegram(p.telegram),
        instagram = normalizeInstagram(p.instagram),
        website = normalizeUrl(p.website),
        schedule = sanitize(p.schedule),
        description = sanitize(p.description),
        branchGroupId = sanitize(p.branchGroupId)
    )

    fun sanitizeFacility(f: HealthFacilityContact): HealthFacilityContact = f.copy(
        name = sanitize(f.name),
        type = sanitize(f.type),
        nature = sanitize(f.nature),
        address = sanitize(f.address),
        locality = sanitize(f.locality),
        mapsUrl = normalizeGoogleMapsUrl(f.mapsUrl),
        primaryPhone = sanitize(f.primaryPhone),
        primaryPhoneNormalized = normalizePhone(f.primaryPhone),
        additionalPhones = cleanAdditionalPhones(f.additionalPhones),
        email = sanitize(f.email).lowercase(),
        website = normalizeUrl(f.website),
        whatsapp = normalizeWhatsapp(f.whatsapp),
        telegram = normalizeTelegram(f.telegram),
        instagram = normalizeInstagram(f.instagram),
        schedule = sanitize(f.schedule),
        description = sanitize(f.description)
    )
}
