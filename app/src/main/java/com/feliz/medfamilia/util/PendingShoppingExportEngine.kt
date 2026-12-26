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
import com.feliz.medfamilia.data.model.ShoppingListItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

enum class PendingShoppingExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String
) {
    TXT("TXT", "txt", "text/plain"),
    PDF("PDF", "pdf", "application/pdf")
}

data class PendingMedicationPurchaseEntry(
    val itemId: String,
    val nombre: String,
    val presentacion: String,
    val marcaComercial: String,
    val pendingQuantity: Double,
    val originalQuantity: Double,
    val purchaseUnit: String,
    val remainingInventoryUnits: Double,
    val inventoryUnit: String,
    val isPartial: Boolean,
    val descripcion: String
) {
    val displayTitle: String
        get() = buildString {
            val cleanName = nombre.trim().ifBlank { "Medicamento" }
            append(cleanName)
            val cleanPres = presentacion.trim()
            if (cleanPres.isNotBlank() && !cleanName.contains(cleanPres, ignoreCase = true)) {
                append(" ")
                append(cleanPres)
            }
        }

    val quantityLabel: String
        get() {
            val qtyStr = PendingShoppingExportEngine.formatQty(pendingQuantity)
            val unitStr = purchaseUnit.trim()
            return if (unitStr.isNotBlank()) {
                "$qtyStr ${MedicationFormSpec.pluralizeUnit(pendingQuantity, unitStr)}"
            } else qtyStr
        }
}

data class PendingShoppingExportResult(
    val fileName: String,
    val mimeType: String,
    val downloadLocation: String,
    val shareFile: File,
    val exportedCount: Int,
    val formatLabel: String
)

/**
 * Extrae exclusivamente medicamentos pendientes de compra (excluyendo comprados, recibidos en stock
 * y productos no medicamentos), descontando cantidades parcialmente recibidas.
 * Provee paridad exacta entre el mensaje compartido (ACTION_SEND text/plain), TXT (UTF-8) y PDF.
 */
object PendingShoppingExportEngine {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_X * 2f
    private const val MARGIN_TOP = 36f
    private const val MARGIN_BOTTOM = 42f

    private val TS_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    private val FILE_TS_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    fun formatQty(value: Double): String =
        if (abs(value - round(value)) < 1e-6) {
            round(value).toLong().toString()
        } else {
            String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
        }

    fun formatTimestamp(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        if (millis <= 0L) return "Sin fecha"
        return runCatching {
            Instant.ofEpochMilli(millis).atZone(zoneId).format(TS_FMT)
        }.getOrDefault("Sin fecha")
    }

    /**
     * Calcula la lista única de medicamentos pendientes de compra.
     * - Excluye totalmente artículos con `comprado == true` o `stockConfirmado == true`.
     * - Excluye productos habituales (`!isMedicationItem`).
     * - Para compras/recepciones parciales (`quantityToReceiveInventoryUnits > 0`),
     *   calcula únicamente la cantidad restante pendiente en unidad de compra.
     */
    fun extractPendingMedications(
        items: List<ShoppingListItem>,
        sortAlphabetically: Boolean = true
    ): List<PendingMedicationPurchaseEntry> {
        val entries = items.mapNotNull { item ->
            if (!item.isMedicationItem) return@mapNotNull null
            if (item.comprado || item.stockConfirmado) return@mapNotNull null
            if (item.cantidad <= 0.0) return@mapNotNull null

            val factor = item.unitsPerPurchase.takeIf { it > 0.0 } ?: 1.0
            val receivedInv = item.quantityToReceiveInventoryUnits.coerceAtLeast(0.0)
            val isPartial = receivedInv > 1e-6

            val remainingInv = if (isPartial) {
                (item.cantidad * factor - receivedInv).coerceAtLeast(0.0)
            } else {
                item.cantidad * factor
            }
            if (isPartial && remainingInv <= 1e-6) {
                // La cantidad total ya fue cubierta parcialmente hasta llegar a 0 pendiente.
                return@mapNotNull null
            }

            val pendingQtyRaw = if (isPartial) remainingInv / factor else item.cantidad
            val pendingQty = BigDecimal.valueOf(pendingQtyRaw)
                .setScale(3, RoundingMode.HALF_UP)
                .toDouble()
            if (pendingQty <= 0.0) return@mapNotNull null

            PendingMedicationPurchaseEntry(
                itemId = item.itemId,
                nombre = item.nombre.trim(),
                presentacion = item.presentacion.trim(),
                marcaComercial = item.marcaComercial.trim(),
                pendingQuantity = pendingQty,
                originalQuantity = item.cantidad,
                purchaseUnit = item.purchaseUnit.trim().ifBlank { "unidad" },
                remainingInventoryUnits = BigDecimal.valueOf(remainingInv)
                    .setScale(3, RoundingMode.HALF_UP)
                    .toDouble(),
                inventoryUnit = item.inventoryUnit.trim(),
                isPartial = isPartial,
                descripcion = item.descripcion.trim()
            )
        }
        return if (sortAlphabetically) {
            entries.sortedBy { it.nombre.lowercase(Locale.ROOT) }
        } else entries
    }

    /**
     * Genera el mensaje de texto plano optimizado para WhatsApp, Telegram, correo y Share Sheet nativo.
     */
    fun formatShareMessage(entries: List<PendingMedicationPurchaseEntry>): String = buildString {
        appendLine("LISTA DE COMPRA DE MEDICAMENTOS")
        appendLine()
        appendLine("Medicamentos pendientes de compra: ${entries.size}")
        appendLine()
        entries.forEach { entry ->
            val partialSuffix = if (entry.isPartial) " (pendiente parcial)" else ""
            appendLine("${entry.displayTitle} - Cantidad: ${entry.quantityLabel}$partialSuffix")
        }
        appendLine()
        append("Total de medicamentos pendientes: ${entries.size}.")
    }

    /**
     * Genera el archivo TXT en UTF-8 con todos los detalles requeridos de medicamentos pendientes.
     */
    fun formatAsTxt(
        entries: List<PendingMedicationPurchaseEntry>,
        generatedAtMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String = buildString {
        appendLine("============================================================")
        appendLine("LISTA DE COMPRA DE MEDICAMENTOS")
        appendLine("============================================================")
        appendLine("Fecha de generación: ${formatTimestamp(generatedAtMillis, zoneId)}")
        appendLine("Total de medicamentos pendientes: ${entries.size}")
        appendLine("============================================================")
        appendLine()
        entries.forEachIndexed { idx, entry ->
            appendLine("${idx + 1}. ${entry.nombre.ifBlank { "Medicamento" }}")
            if (entry.marcaComercial.isNotBlank()) {
                appendLine("   Marca: ${entry.marcaComercial}")
            }
            if (entry.presentacion.isNotBlank()) {
                appendLine("   Presentación / concentración: ${entry.presentacion}")
            }
            appendLine("   Cantidad pendiente de compra: ${entry.quantityLabel}")
            if (entry.isPartial) {
                val origStr = "${formatQty(entry.originalQuantity)} ${MedicationFormSpec.pluralizeUnit(entry.originalQuantity, entry.purchaseUnit)}"
                appendLine("   Nota: compra parcial (cantidad original: $origStr)")
            }
            if (entry.descripcion.isNotBlank()) {
                appendLine("   Observaciones: ${entry.descripcion}")
            }
            appendLine("------------------------------------------------------------")
        }
        appendLine("Total de medicamentos pendientes: ${entries.size}.")
    }

    fun renderPdfBytes(
        entries: List<PendingMedicationPurchaseEntry>,
        generatedAtMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ByteArray {
        val doc = PdfDocument()

        val brandFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(0, 84, 166) }
        val summaryBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(241, 245, 249) }
        val summaryBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(203, 213, 225)
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(15, 76, 92) }
        val zebraBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(248, 250, 252) }
        val linePaint = Paint().apply {
            color = AndroidColor.rgb(226, 232, 240)
            strokeWidth = 0.7f
        }

        val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(224, 242, 254)
            textSize = 8.8f
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(71, 85, 105)
            textSize = 8.2f
        }
        val summaryValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(15, 23, 42)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val thText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(15, 23, 42)
            textSize = 8.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(30, 41, 59)
            textSize = 8.4f
        }
        val cellMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(100, 116, 139)
            textSize = 7.4f
        }

        // Columns inside CONTENT_WIDTH (523f)
        val colIdxX = MARGIN_X + 6f       // 26f
        val colNameX = MARGIN_X + 34f     // 215f
        val colPresX = MARGIN_X + 252f    // 155f
        val colQtyRightX = PAGE_WIDTH - MARGIN_X - 8f // right-aligned (~110f)

        fun ellipsize(text: String, maxWidth: Float, paint: Paint): String {
            if (paint.measureText(text) <= maxWidth) return text
            val ellipsis = "…"
            var end = text.length
            while (end > 1 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
                end--
            }
            return text.substring(0, end).trimEnd() + ellipsis
        }

        val rowHeights = entries.map { entry ->
            val hasNote = entry.isPartial || entry.marcaComercial.isNotBlank() || entry.descripcion.isNotBlank()
            if (hasNote) 32f else 22f
        }

        val firstPageStartY = MARGIN_TOP + 66f + 36f + 22f
        val contPageStartY = MARGIN_TOP + 18f + 22f
        val maxY = PAGE_HEIGHT - MARGIN_BOTTOM - 8f
        var simPage = 1
        var simY = firstPageStartY
        rowHeights.forEach { rh ->
            if (simY + rh > maxY) {
                simPage++
                simY = contPageStartY
            }
            simY += rh
        }
        val totalPages = simPage

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas
        var y = MARGIN_TOP

        fun drawFooter() {
            canvas.drawLine(MARGIN_X, PAGE_HEIGHT - 28f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 28f, linePaint)
            canvas.drawText(
                "MedFamily · Lista de compra de medicamentos · ${formatTimestamp(generatedAtMillis, zoneId)}",
                MARGIN_X,
                PAGE_HEIGHT - 15f,
                metaPaint
            )
            val pText = "Página $pageNum de $totalPages"
            canvas.drawText(pText, PAGE_WIDTH - MARGIN_X - metaPaint.measureText(pText), PAGE_HEIGHT - 15f, metaPaint)
        }

        fun drawTableHeader() {
            canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 22f, headerBg)
            val ty = y + 14.5f
            canvas.drawText("#", colIdxX, ty, thText)
            canvas.drawText("Medicamento", colNameX, ty, thText)
            canvas.drawText("Presentación / concentración", colPresX, ty, thText)
            val qLabel = "Cantidad pendiente"
            canvas.drawText(qLabel, colQtyRightX - thText.measureText(qLabel), ty, thText)
            y += 22f
        }

        fun nextPage() {
            drawFooter()
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            canvas = page.canvas
            y = MARGIN_TOP
            canvas.drawText("Lista de compra de medicamentos (continuación)", MARGIN_X, y + 11f, cellBold)
            y += 18f
            drawTableHeader()
        }

        // Brand header
        canvas.drawRoundRect(RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 54f), 8f, 8f, brandFill)
        canvas.drawText("Lista de compra de medicamentos", MARGIN_X + 14f, y + 23f, whiteTitle)
        canvas.drawText(
            "MedFamily · Generado: ${formatTimestamp(generatedAtMillis, zoneId)}",
            MARGIN_X + 14f,
            y + 40f,
            whiteSub
        )
        y += 66f

        // Summary bar
        canvas.drawRoundRect(RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 28f), 6f, 6f, summaryBg)
        canvas.drawRoundRect(RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 28f), 6f, 6f, summaryBorder)
        canvas.drawText(
            "Total de medicamentos pendientes de compra: ${entries.size}",
            MARGIN_X + 12f,
            y + 18f,
            summaryValuePaint
        )
        y += 36f

        drawTableHeader()

        entries.forEachIndexed { idx, entry ->
            val rh = rowHeights[idx]
            if (y + rh > maxY) {
                nextPage()
            }
            if (idx % 2 == 1) {
                canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + rh, zebraBg)
            }
            val ty = y + 14f
            canvas.drawText("${idx + 1}", colIdxX, ty, cellText)
            canvas.drawText(ellipsize(entry.nombre.ifBlank { "Medicamento" }, 212f, cellBold), colNameX, ty, cellBold)
            val presDisplay = entry.presentacion.ifBlank { "—" }
            canvas.drawText(ellipsize(presDisplay, 150f, cellText), colPresX, ty, cellText)
            val qtyStr = entry.quantityLabel
            canvas.drawText(ellipsize(qtyStr, 110f, cellBold), colQtyRightX - cellBold.measureText(ellipsize(qtyStr, 110f, cellBold)), ty, cellBold)

            val noteParts = mutableListOf<String>()
            if (entry.marcaComercial.isNotBlank()) noteParts += "Marca: ${entry.marcaComercial}"
            if (entry.isPartial) noteParts += "Compra parcial pendiente"
            if (entry.descripcion.isNotBlank()) noteParts += entry.descripcion
            if (noteParts.isNotEmpty()) {
                canvas.drawText(ellipsize(noteParts.joinToString(" · "), CONTENT_WIDTH - 42f, cellMuted), colNameX, y + 25f, cellMuted)
            }

            y += rh
            canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, linePaint)
        }

        drawFooter()
        doc.finishPage(page)

        val baos = ByteArrayOutputStream()
        doc.writeTo(baos)
        doc.close()
        return baos.toByteArray()
    }

    suspend fun exportAndSave(
        context: Context,
        entries: List<PendingMedicationPurchaseEntry>,
        format: PendingShoppingExportFormat
    ): Result<PendingShoppingExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (entries.isEmpty()) {
                throw IllegalStateException("No hay medicamentos pendientes de compra para exportar.")
            }
            val now = System.currentTimeMillis()
            val zone = ZoneId.systemDefault()
            val ts = Instant.ofEpochMilli(now).atZone(zone).format(FILE_TS_FMT)
            val fileName = "MedFamily_Medicamentos_Pendientes_$ts.${format.extension}"

            val bytes = when (format) {
                PendingShoppingExportFormat.TXT -> formatAsTxt(entries, now, zone).toByteArray(Charsets.UTF_8)
                PendingShoppingExportFormat.PDF -> renderPdfBytes(entries, now, zone)
            }

            val shareDir = File(context.cacheDir, "shared_reports").apply { mkdirs() }
            val shareFile = File(shareDir, fileName)
            FileOutputStream(shareFile).use { it.write(bytes) }

            val downloadLoc = ReportExporter.saveToDownloads(context, fileName, format.mimeType) { out ->
                out.write(bytes)
            }

            PendingShoppingExportResult(
                fileName = fileName,
                mimeType = format.mimeType,
                downloadLocation = downloadLoc,
                shareFile = shareFile,
                exportedCount = entries.size,
                formatLabel = format.label
            )
        }
    }

    fun sharePendingTextMessage(
        context: Context,
        entries: List<PendingMedicationPurchaseEntry>
    ): Result<Unit> = runCatching {
        if (entries.isEmpty()) {
            throw IllegalStateException("No hay medicamentos pendientes de compra para compartir.")
        }
        val text = formatShareMessage(entries)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Lista de compra de medicamentos (${entries.size} pendientes)")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, "Compartir lista de compra de medicamentos")
        context.startActivity(chooser)
    }

    fun shareExportedFile(context: Context, result: PendingShoppingExportResult) {
        runCatching {
            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                result.shareFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = result.mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "Lista de compra de medicamentos: ${result.fileName}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartir ${result.fileName}"))
        }.onFailure { err ->
            Toast.makeText(context, "No se pudo compartir el archivo: ${err.message}", Toast.LENGTH_LONG).show()
        }
    }
}
