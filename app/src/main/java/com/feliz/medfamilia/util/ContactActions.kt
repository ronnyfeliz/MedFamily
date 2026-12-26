package com.feliz.medfamilia.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

object ContactActions {
    fun dial(context: Context, phone: String) {
        val clean = phone.trim()
        if (clean.isBlank()) return
        runCatching {
            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(clean)}")))
        }.onFailure { Toast.makeText(context, "No se pudo abrir el marcador", Toast.LENGTH_SHORT).show() }
    }

    fun whatsapp(context: Context, value: String) {
        val v = value.trim()
        if (v.isBlank()) return
        val url = when {
            v.contains("wa.me") || v.contains("whatsapp.com") -> DirectoryValidators.normalizeUrl(v)
            else -> {
                val digits = DirectoryValidators.normalizePhone(v).removePrefix("+")
                "https://wa.me/$digits"
            }
        }
        openUrl(context, url, "No se pudo abrir WhatsApp")
    }

    fun telegram(context: Context, value: String) {
        val v = value.trim()
        if (v.isBlank()) return
        val url = when {
            v.contains("t.me") || v.contains("telegram.me") -> DirectoryValidators.normalizeUrl(v)
            else -> "https://t.me/${v.removePrefix("@")}"
        }
        openUrl(context, url, "No se pudo abrir Telegram")
    }

    fun instagram(context: Context, value: String) {
        val v = value.trim()
        if (v.isBlank()) return
        val url = when {
            v.contains("instagram.com") -> DirectoryValidators.normalizeUrl(v)
            else -> "https://instagram.com/${v.removePrefix("@")}"
        }
        openUrl(context, url, "No se pudo abrir Instagram")
    }

    fun email(context: Context, email: String) {
        val v = email.trim()
        if (v.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(v)}"))
            context.startActivity(intent)
        }.onFailure { Toast.makeText(context, "No se pudo abrir el correo", Toast.LENGTH_SHORT).show() }
    }

    fun maps(context: Context, address: String, lat: Double? = null, lng: Double? = null, mapsUrl: String = "") {
        val link = mapsUrl.trim()
        if (link.isNotBlank()) {
            val safe = DirectoryValidators.normalizeGoogleMapsUrl(link)
            if (DirectoryValidators.isAllowedGoogleMapsUrl(safe)) {
                openUrl(context, safe, "No se pudo abrir Google Maps")
                return
            }
        }
        val v = address.trim()
        if (v.isBlank() && (lat == null || lng == null)) {
            Toast.makeText(context, "No hay una ubicación disponible para este registro", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = if (lat != null && lng != null) {
            val label = if (v.isNotBlank()) "(${Uri.encode(v)})" else ""
            Uri.parse("geo:$lat,$lng?q=$lat,$lng$label")
        } else {
            Uri.parse("geo:0,0?q=${Uri.encode(v)}")
        }
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        }.onFailure { Toast.makeText(context, "No se pudo abrir el mapa", Toast.LENGTH_SHORT).show() }
    }

    fun website(context: Context, url: String) {
        val v = DirectoryValidators.normalizeUrl(url.trim())
        if (v.isBlank()) return
        openUrl(context, v, "No se pudo abrir la página web")
    }

    private fun openUrl(context: Context, url: String, error: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure { Toast.makeText(context, error, Toast.LENGTH_SHORT).show() }
    }
}
