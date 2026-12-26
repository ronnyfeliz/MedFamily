package com.feliz.medfamilia.util

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ShoppingHistoryExportResult(
    val fileName: String,
    val mimeType: String,
    val downloadLocation: String,
    val shareFile: File,
    val exportedCount: Int,
    val totalAmount: Double,
    val formatLabel: String
)

object ShoppingHistoryExportEngine {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 34f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_X * 2f
    private const val MARGIN_TOP = 34f
    private const val MARGIN_BOTTOM = 40f

    private val TS_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    private val DATE_ONLY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val FILE_TS_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    fun formatTimestamp(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        if (millis <= 0L) return "Sin fecha"
        return runCatching {
            Instant.ofEpochMilli(millis).atZone(zoneId).format(TS_FMT)
        }.getOrDefault("Sin fecha")
    }

    fun formatDateOnly(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        if (millis <= 0L) return "-"
        return runCatching {
            Instant.ofEpochMilli(millis).atZone(zoneId).format(DATE_ONLY_FMT)
        }.getOrDefault("-")
    }

    fun sanitizeFileName(raw: String, maxLen: Int = 40): String {
        val normalized = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val cleaned = normalized
            .replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1F]"), "_")
            .replace(Regex("\\.{2,}"), ".")
            .replace(Regex("[\\s_]+"), "_")
            .trim('_', '.', ' ')
            .take(maxLen)
        return if (cleaned.isBlank()) "Historial_Compras" else cleaned
    }

    internal fun escapeJson(value: String): String {
        val out = StringBuilder(value.length + 16)
        value.forEach { ch ->
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch.code < 0x20) {
                    out.append(String.format(Locale.US, "\\u%04x", ch.code))
                } else {
                    out.append(ch)
                }
            }
        }
        return out.toString()
    }

    fun formatAsTxt(
        records: List<ShoppingHistoryRecord>,
        summary: ShoppingHistorySummary,
        scopeLabel: String,
        filterSummary: String,
        exportedAtMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String = buildString {
        appendLine("============================================================")
        appendLine("MEDFAMILY - HISTORIAL DE COMPRAS")
        appendLine("============================================================")
        appendLine("Fecha de exportación: ${formatTimestamp(exportedAtMillis, zoneId)}")
        appendLine("Alcance: $scopeLabel")
        appendLine("Filtros / Orden: $filterSummary")
        appendLine("------------------------------------------------------------")
        appendLine("RESUMEN GENERAL")
        appendLine("  Registros incluidos: ${summary.totalCount}")
        appendLine("  Total estimado: ${ShoppingHistoryPolicy.formatMoney(summary.totalAmount)}")
        appendLine("  Ticket promedio (con precio): ${ShoppingHistoryPolicy.formatMoney(summary.averageTicket)}")
        appendLine("  Registros con precio: ${summary.pricedCount} | Sin precio: ${summary.unpricedCount}")
        appendLine("  Recibidas en stock: ${summary.receivedCount}")
        appendLine("  Compradas sin recibir: ${summary.purchasedPendingCount}")
        if (summary.pendingCount > 0) appendLine("  Pendientes: ${summary.pendingCount}")
        if (summary.cancelledCount > 0) appendLine("  Canceladas: ${summary.cancelledCount}")
        if (summary.refundedCount > 0) appendLine("  Reembolsadas: ${summary.refundedCount}")
        appendLine("  Medicamentos: ${summary.medicationCount} (${ShoppingHistoryPolicy.formatMoney(summary.medicationAmount)})")
        appendLine("  Productos habituales: ${summary.generalCount} (${ShoppingHistoryPolicy.formatMoney(summary.generalAmount)})")
        appendLine("============================================================")
        appendLine()

        if (records.isEmpty()) {
            appendLine("No hay compras para mostrar en este alcance.")
        } else {
            records.forEachIndexed { idx, rec ->
                val item = rec.item
                val categoryText = if (item.isMedicationItem) "Medicamento" else "Producto habitual"
                val unitLabel = item.purchaseUnit.ifBlank { "unidad" }
                appendLine("${idx + 1}. ${item.nombre.ifBlank { "Producto" }}")
                appendLine("   Fecha: ${formatTimestamp(rec.effectiveTimestamp, zoneId)}")
                appendLine("   Estado: ${rec.status.label}")
                appendLine("   Categoría: $categoryText")
                if (item.marcaComercial.isNotBlank()) appendLine("   Marca: ${item.marcaComercial}")
                if (item.presentacion.isNotBlank()) appendLine("   Presentación: ${item.presentacion}")
                appendLine("   Cantidad: ${ShoppingHistoryPolicy.formatQty(item.cantidad)} $unitLabel")
                if (item.quantityToReceiveInventoryUnits > 0.0 && item.inventoryUnit.isNotBlank()) {
                    appendLine("   Recibido en stock: ${ShoppingHistoryPolicy.formatQty(item.quantityToReceiveInventoryUnits)} ${item.inventoryUnit}")
                }
                if (item.precioUnitario != null) {
                    appendLine("   Precio unitario: ${ShoppingHistoryPolicy.formatMoney(item.precioUnitario)}")
                }
                appendLine("   Importe: ${rec.subtotal?.let(ShoppingHistoryPolicy::formatMoney) ?: "No registrado"}")
                if (rec.paymentMethod.isNotBlank()) appendLine("   Método de pago: ${rec.paymentMethod}")
                if (rec.provider.isNotBlank()) appendLine("   Proveedor / comercio: ${rec.provider}")
                if (item.descripcion.isNotBlank()) appendLine("   Notas: ${item.descripcion}")
                appendLine("------------------------------------------------------------")
            }
        }
    }

    fun formatAsJson(
        records: List<ShoppingHistoryRecord>,
        summary: ShoppingHistorySummary,
        scopeLabel: String,
        filterSummary: String,
        exportedAtMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val sb = StringBuilder(256 + records.size * 380)
        sb.appendLine("{")
        sb.appendLine("  \"schema\": \"medfamily.shopping_history.v1\",")
        sb.appendLine("  \"currency\": \"DOP\",")
        sb.appendLine("  \"exportedAtMillis\": $exportedAtMillis,")
        sb.appendLine("  \"exportedAtFormatted\": \"${escapeJson(formatTimestamp(exportedAtMillis, zoneId))}\",")
        sb.appendLine("  \"scope\": \"${escapeJson(scopeLabel)}\",")
        sb.appendLine("  \"filters\": \"${escapeJson(filterSummary)}\",")
        sb.appendLine("  \"summary\": {")
        sb.appendLine("    \"totalCount\": ${summary.totalCount},")
        sb.appendLine("    \"totalAmount\": ${String.format(Locale.US, "%.2f", summary.totalAmount)},")
        sb.appendLine("    \"averageTicket\": ${String.format(Locale.US, "%.2f", summary.averageTicket)},")
        sb.appendLine("    \"pricedCount\": ${summary.pricedCount},")
        sb.appendLine("    \"unpricedCount\": ${summary.unpricedCount},")
        sb.appendLine("    \"receivedCount\": ${summary.receivedCount},")
        sb.appendLine("    \"purchasedPendingCount\": ${summary.purchasedPendingCount},")
        sb.appendLine("    \"pendingCount\": ${summary.pendingCount},")
        sb.appendLine("    \"cancelledCount\": ${summary.cancelledCount},")
        sb.appendLine("    \"refundedCount\": ${summary.refundedCount},")
        sb.appendLine("    \"medicationCount\": ${summary.medicationCount},")
        sb.appendLine("    \"generalCount\": ${summary.generalCount},")
        sb.appendLine("    \"medicationAmount\": ${String.format(Locale.US, "%.2f", summary.medicationAmount)},")
        sb.appendLine("    \"generalAmount\": ${String.format(Locale.US, "%.2f", summary.generalAmount)}")
        sb.appendLine("  },")
        sb.append("  \"items\": [")
        if (records.isNotEmpty()) sb.appendLine()
        records.forEachIndexed { idx, rec ->
            val item = rec.item
            val unitPriceJson = item.precioUnitario?.let { String.format(Locale.US, "%.2f", it) } ?: "null"
            val subtotalJson = rec.subtotal?.let { String.format(Locale.US, "%.2f", it) } ?: "null"
            val payJson = if (rec.paymentMethod.isBlank()) "null" else "\"${escapeJson(rec.paymentMethod)}\""
            val provJson = if (rec.provider.isBlank()) "null" else "\"${escapeJson(rec.provider)}\""
            val dateIso = rec.localDate?.toString()?.let { "\"$it\"" } ?: "null"
            sb.appendLine("    {")
            sb.appendLine("      \"itemId\": \"${escapeJson(item.itemId)}\",")
            sb.appendLine("      \"scope\": \"${if (item.familyId.isBlank()) "PERSONAL" else "FAMILY"}\",")
            sb.appendLine("      \"familyId\": \"${escapeJson(item.familyId)}\",")
            sb.appendLine("      \"userId\": \"${escapeJson(item.userId)}\",")
            sb.appendLine("      \"nombre\": \"${escapeJson(item.nombre)}\",")
            sb.appendLine("      \"categoria\": \"${escapeJson(item.categoryEnum.name)}\",")
            sb.appendLine("      \"categoriaLabel\": \"${escapeJson(item.categoryEnum.label)}\",")
            sb.appendLine("      \"marcaComercial\": \"${escapeJson(item.marcaComercial)}\",")
            sb.appendLine("      \"presentacion\": \"${escapeJson(item.presentacion)}\",")
            sb.appendLine("      \"medicationTipo\": \"${escapeJson(item.medicationTipo)}\",")
            sb.appendLine("      \"cantidad\": ${item.cantidad},")
            sb.appendLine("      \"purchaseUnit\": \"${escapeJson(item.purchaseUnit)}\",")
            sb.appendLine("      \"inventoryUnit\": \"${escapeJson(item.inventoryUnit)}\",")
            sb.appendLine("      \"unitsPerPurchase\": ${item.unitsPerPurchase},")
            sb.appendLine("      \"quantityToReceiveInventoryUnits\": ${item.quantityToReceiveInventoryUnits},")
            sb.appendLine("      \"precioUnitario\": $unitPriceJson,")
            sb.appendLine("      \"subtotal\": $subtotalJson,")
            sb.appendLine("      \"estadoCode\": \"${rec.status.code}\",")
            sb.appendLine("      \"estadoLabel\": \"${escapeJson(rec.status.label)}\",")
            sb.appendLine("      \"comprado\": ${item.comprado},")
            sb.appendLine("      \"stockConfirmado\": ${item.stockConfirmado},")
            sb.appendLine("      \"metodoPago\": $payJson,")
            sb.appendLine("      \"proveedor\": $provJson,")
            sb.appendLine("      \"descripcion\": \"${escapeJson(item.descripcion)}\",")
            sb.appendLine("      \"relations\": {")
            sb.appendLine("        \"linkedMedicationId\": \"${escapeJson(item.linkedMedicationId)}\",")
            sb.appendLine("        \"linkedSourceType\": \"${escapeJson(item.linkedSourceType)}\",")
            sb.appendLine("        \"linkedTreatmentId\": \"${escapeJson(item.linkedTreatmentId)}\"")
            sb.appendLine("      },")
            sb.appendLine("      \"effectiveDateIso\": $dateIso,")
            sb.appendLine("      \"effectiveTimestampMillis\": ${rec.effectiveTimestamp},")
            sb.appendLine("      \"createdAtMillis\": ${item.createdAt},")
            sb.appendLine("      \"updatedAtMillis\": ${item.updatedAt}")
            sb.append("    }")
            if (idx < records.lastIndex) sb.appendLine(",") else sb.appendLine()
        }
        sb.appendLine("  ]")
        sb.appendLine("}")
        return sb.toString()
    }

    fun renderPdfBytes(
        records: List<ShoppingHistoryRecord>,
        summary: ShoppingHistorySummary,
        scopeLabel: String,
        filterSummary: String,
        exportedAtMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ByteArray {
        val doc = PdfDocument()

        val brandFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(21, 94, 117) }
        val kpiBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(241, 245, 249) }
        val kpiBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(203, 213, 225)
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val tableHeaderBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(15, 76, 92) }
        val zebraBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(248, 250, 252) }
        val totalBarBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(230, 244, 241) }
        val linePaint = Paint().apply {
            color = AndroidColor.rgb(226, 232, 240)
            strokeWidth = 0.7f
        }

        val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(224, 242, 254)
            textSize = 8.5f
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(71, 85, 105)
            textSize = 8f
        }
        val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(100, 116, 139)
            textSize = 7.2f
        }
        val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(15, 23, 42)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tableHeaderText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = 7.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(30, 41, 59)
            textSize = 7.7f
        }
        val cellBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(15, 23, 42)
            textSize = 7.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(100, 116, 139)
            textSize = 6.9f
        }

        // Column X offsets & widths summing to CONTENT_WIDTH (527f)
        val colDateX = MARGIN_X + 4f
        val colProductX = MARGIN_X + 60f
        val colCatX = MARGIN_X + 258f
        val colQtyX = MARGIN_X + 318f
        val colStatusX = MARGIN_X + 378f
        val colAmountRightX = PAGE_WIDTH - MARGIN_X - 5f

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas
        var y = MARGIN_TOP

        fun drawFooter() {
            canvas.drawLine(MARGIN_X, PAGE_HEIGHT - 28f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 28f, linePaint)
            canvas.drawText(
                "MedFamily · Historial de compras · Exportado ${formatTimestamp(exportedAtMillis, zoneId)}",
                MARGIN_X,
                PAGE_HEIGHT - 16f,
                metaPaint
            )
            val pageLabel = "Página $pageNum"
            canvas.drawText(
                pageLabel,
                PAGE_WIDTH - MARGIN_X - metaPaint.measureText(pageLabel),
                PAGE_HEIGHT - 16f,
                metaPaint
            )
        }

        fun drawTableHeader() {
            canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 20f, tableHeaderBg)
            val ty = y + 13f
            canvas.drawText("Fecha", colDateX, ty, tableHeaderText)
            canvas.drawText("Producto / detalle", colProductX, ty, tableHeaderText)
            canvas.drawText("Categoría", colCatX, ty, tableHeaderText)
            canvas.drawText("Cantidad", colQtyX, ty, tableHeaderText)
            canvas.drawText("Estado", colStatusX, ty, tableHeaderText)
            val impLabel = "Importe"
            canvas.drawText(impLabel, colAmountRightX - tableHeaderText.measureText(impLabel), ty, tableHeaderText)
            y += 20f
        }

        fun startNewPage(withTableHeader: Boolean) {
            drawFooter()
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            canvas = page.canvas
            y = MARGIN_TOP
            if (withTableHeader) {
                canvas.drawText("Historial de compras (continuación)", MARGIN_X, y + 10f, cellBold)
                y += 16f
                drawTableHeader()
            }
        }

        fun ellipsize(text: String, maxWidth: Float, paint: Paint): String {
            if (paint.measureText(text) <= maxWidth) return text
            val ellipsis = "…"
            var end = text.length
            while (end > 1 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
                end--
            }
            return text.substring(0, end).trimEnd() + ellipsis
        }

        // Brand header banner
        canvas.drawRoundRect(
            RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 54f),
            8f,
            8f,
            brandFill
        )
        canvas.drawText("MedFamily · Historial de Compras", MARGIN_X + 14f, y + 23f, whiteTitle)
        canvas.drawText(
            ellipsize("Alcance: $scopeLabel  |  Exportado: ${formatTimestamp(exportedAtMillis, zoneId)}", CONTENT_WIDTH - 28f, whiteSub),
            MARGIN_X + 14f,
            y + 39f,
            whiteSub
        )
        y += 64f

        // Active filters note (wrapped up to 2 lines)
        val filterText = "Filtros y orden: $filterSummary"
        val filterMaxW = CONTENT_WIDTH
        if (metaPaint.measureText(filterText) <= filterMaxW) {
            canvas.drawText(filterText, MARGIN_X, y + 8f, metaPaint)
            y += 16f
        } else {
            val words = filterText.split(" ")
            val line1 = StringBuilder()
            var splitIdx = words.size
            for (i in words.indices) {
                val cand = if (line1.isEmpty()) words[i] else "$line1 ${words[i]}"
                if (metaPaint.measureText(cand) <= filterMaxW) {
                    if (line1.isNotEmpty()) line1.append(' ')
                    line1.append(words[i])
                } else {
                    splitIdx = i
                    break
                }
            }
            canvas.drawText(line1.toString(), MARGIN_X, y + 8f, metaPaint)
            y += 11f
            val rest = words.drop(splitIdx).joinToString(" ")
            if (rest.isNotBlank()) {
                canvas.drawText(ellipsize(rest, filterMaxW, metaPaint), MARGIN_X, y + 8f, metaPaint)
                y += 14f
            } else {
                y += 6f
            }
        }

        // KPI strip (4 cards)
        val gap = 8f
        val cardW = (CONTENT_WIDTH - gap * 3f) / 4f
        val cardH = 40f
        val kpis = listOf(
            "COMPRAS" to summary.totalCount.toString(),
            "TOTAL ESTIMADO" to ShoppingHistoryPolicy.formatMoney(summary.totalAmount),
            "RECIBIDAS EN STOCK" to summary.receivedCount.toString(),
            "TICKET PROMEDIO" to ShoppingHistoryPolicy.formatMoney(summary.averageTicket)
        )
        kpis.forEachIndexed { idx, (label, value) ->
            val left = MARGIN_X + idx * (cardW + gap)
            val rect = RectF(left, y, left + cardW, y + cardH)
            canvas.drawRoundRect(rect, 6f, 6f, kpiBgPaint)
            canvas.drawRoundRect(rect, 6f, 6f, kpiBorderPaint)
            canvas.drawText(label, left + 8f, y + 14f, kpiLabelPaint)
            canvas.drawText(ellipsize(value, cardW - 16f, kpiValuePaint), left + 8f, y + 30f, kpiValuePaint)
        }
        y += cardH + 10f

        val breakdown = "Medicamentos: ${summary.medicationCount} (${ShoppingHistoryPolicy.formatMoney(summary.medicationAmount)})  ·  " +
            "Productos habituales: ${summary.generalCount} (${ShoppingHistoryPolicy.formatMoney(summary.generalAmount)})  ·  " +
            "Sin recibir: ${summary.purchasedPendingCount}  ·  Sin precio: ${summary.unpricedCount}"
        canvas.drawText(ellipsize(breakdown, CONTENT_WIDTH, metaPaint), MARGIN_X, y + 6f, metaPaint)
        y += 16f

        drawTableHeader()

        if (records.isEmpty()) {
            canvas.drawText("No hay compras registradas para los criterios seleccionados.", MARGIN_X + 8f, y + 20f, cellText)
            y += 32f
        } else {
            records.forEachIndexed { idx, rec ->
                val item = rec.item
                val subParts = mutableListOf<String>()
                if (item.marcaComercial.isNotBlank()) subParts += item.marcaComercial
                if (item.presentacion.isNotBlank()) subParts += item.presentacion
                if (rec.provider.isNotBlank()) subParts += rec.provider
                if (rec.paymentMethod.isNotBlank()) subParts += rec.paymentMethod
                val hasSub = subParts.isNotEmpty()
                val rowH = if (hasSub) 28f else 20f

                if (y + rowH > PAGE_HEIGHT - MARGIN_BOTTOM - 26f) {
                    startNewPage(withTableHeader = true)
                }

                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + rowH, zebraBg)
                }

                val textY = y + 12f
                canvas.drawText(formatDateOnly(rec.effectiveTimestamp, zoneId), colDateX, textY, cellText)
                canvas.drawText(ellipsize(item.nombre.ifBlank { "Producto" }, 190f, cellBold), colProductX, textY, cellBold)
                if (hasSub) {
                    canvas.drawText(ellipsize(subParts.joinToString(" · "), 190f, cellMuted), colProductX, y + 22f, cellMuted)
                }
                val catShort = if (item.isMedicationItem) "Medicam." else "Habitual"
                canvas.drawText(catShort, colCatX, textY, cellText)
                val qtyStr = "${ShoppingHistoryPolicy.formatQty(item.cantidad)} ${item.purchaseUnit.ifBlank { "u." }}"
                canvas.drawText(ellipsize(qtyStr, 56f, cellText), colQtyX, textY, cellText)
                val statusShort = when (rec.status) {
                    ShoppingPurchaseStatus.RECEIVED -> "Recibida"
                    ShoppingPurchaseStatus.PURCHASED -> "Comprada"
                    ShoppingPurchaseStatus.PENDING -> "Pendiente"
                    ShoppingPurchaseStatus.CANCELLED -> "Cancelada"
                    ShoppingPurchaseStatus.REFUNDED -> "Reembolso"
                }
                canvas.drawText(statusShort, colStatusX, textY, cellText)
                val amtStr = rec.subtotal?.let(ShoppingHistoryPolicy::formatMoney) ?: "—"
                canvas.drawText(amtStr, colAmountRightX - cellBold.measureText(amtStr), textY, cellBold)

                y += rowH
                canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, linePaint)
            }
        }

        // Totals bar
        if (y + 30f > PAGE_HEIGHT - MARGIN_BOTTOM) {
            startNewPage(withTableHeader = false)
        }
        y += 6f
        canvas.drawRoundRect(
            RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 26f),
            4f,
            4f,
            totalBarBg
        )
        canvas.drawText(
            "TOTAL (${summary.totalCount} registros · ${summary.pricedCount} con precio)",
            MARGIN_X + 10f,
            y + 16f,
            cellBold
        )
        val totalText = ShoppingHistoryPolicy.formatMoney(summary.totalAmount)
        canvas.drawText(totalText, colAmountRightX - cellBold.measureText(totalText), y + 16f, cellBold)

        drawFooter()
        doc.finishPage(page)

        val baos = ByteArrayOutputStream()
        doc.writeTo(baos)
        doc.close()
        return baos.toByteArray()
    }

    suspend fun exportAndSave(
        context: Context,
        records: List<ShoppingHistoryRecord>,
        format: ShoppingExportFormat,
        scopeLabel: String,
        filterSummary: String
    ): Result<ShoppingHistoryExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (records.isEmpty()) {
                throw IllegalStateException("No hay compras para exportar con el alcance seleccionado.")
            }
            val now = System.currentTimeMillis()
            val zone = ZoneId.systemDefault()
            val summary = ShoppingHistoryPolicy.summarize(records)
            val ts = Instant.ofEpochMilli(now).atZone(zone).format(FILE_TS_FMT)
            val fileName = "MedFamily_Compras_${sanitizeFileName(scopeLabel, 24)}_$ts.${format.extension}"

            val bytes = when (format) {
                ShoppingExportFormat.TXT -> formatAsTxt(records, summary, scopeLabel, filterSummary, now, zone)
                    .toByteArray(Charsets.UTF_8)
                ShoppingExportFormat.JSON -> formatAsJson(records, summary, scopeLabel, filterSummary, now, zone)
                    .toByteArray(Charsets.UTF_8)
                ShoppingExportFormat.PDF -> renderPdfBytes(records, summary, scopeLabel, filterSummary, now, zone)
            }

            // Reuses shared_reports/ already declared in res/xml/file_paths.xml for FileProvider
            val shareDir = File(context.cacheDir, "shared_reports").apply { mkdirs() }
            val shareFile = File(shareDir, fileName)
            FileOutputStream(shareFile).use { it.write(bytes) }

            val downloadLoc = ReportExporter.saveToDownloads(context, fileName, format.mimeType) { out ->
                out.write(bytes)
            }

            ShoppingHistoryExportResult(
                fileName = fileName,
                mimeType = format.mimeType,
                downloadLocation = downloadLoc,
                shareFile = shareFile,
                exportedCount = records.size,
                totalAmount = summary.totalAmount,
                formatLabel = format.label
            )
        }
    }

    fun shareExportedFile(context: Context, result: ShoppingHistoryExportResult) {
        runCatching {
            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                result.shareFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = result.mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "Historial de compras MedFamily: ${result.fileName}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartir ${result.fileName}"))
        }.onFailure { err ->
            Toast.makeText(context, "No se pudo compartir el archivo: ${err.message}", Toast.LENGTH_LONG).show()
        }
    }
}
