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
import com.feliz.medfamilia.data.model.StockMovement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class StockMovementExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String
) {
    TXT("TXT", "txt", "text/plain"),
    PDF("PDF", "pdf", "application/pdf")
}

data class StockMovementExportResult(
    val fileName: String,
    val mimeType: String,
    val downloadLocation: String,
    val shareFile: File,
    val exportedCount: Int,
    val formatLabel: String,
    val filterDescription: String
)

/**
 * Exportador TXT y PDF para el historial de movimientos de Stock e Inventario.
 * Recibe exactamente los movimientos ya filtrados por StockMovementPolicy.filterAndSort(...)
 * para garantizar paridad total entre la interfaz y el reporte generado.
 */
object StockMovementExportEngine {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 30f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_X * 2f
    private const val MARGIN_TOP = 32f
    private const val MARGIN_BOTTOM = 38f

    private val TS_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    private val FILE_TS_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    fun formatTimestamp(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        if (millis <= 0L) return "Sin fecha"
        return runCatching {
            Instant.ofEpochMilli(millis).atZone(zoneId).format(TS_FMT)
        }.getOrDefault("Sin fecha")
    }

    fun sanitizeFileName(raw: String, maxLen: Int = 36): String {
        val normalized = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val cleaned = normalized
            .replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1F]"), "_")
            .replace(Regex("[\\s_]+"), "_")
            .trim('_', '.', ' ')
            .take(maxLen)
        return if (cleaned.isBlank()) "Movimientos" else cleaned
    }

    fun formatAsTxt(
        movements: List<StockMovement>,
        filterDescription: String,
        familyNames: Map<String, String> = emptyMap(),
        treatmentNames: Map<String, String> = emptyMap(),
        exportedAtMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String = buildString {
        val summary = StockMovementPolicy.summarize(movements)
        val ajustesCount = movements.count {
            StockMovementPolicy.matchesTypeFilter(it, StockMovementTypeFilter.AJUSTE)
        }
        val devCount = movements.count {
            StockMovementPolicy.matchesTypeFilter(it, StockMovementTypeFilter.DEVOLUCION)
        }
        appendLine("============================================================")
        appendLine("MEDFAMILY - STOCK E INVENTARIO")
        appendLine("HISTORIAL DE MOVIMIENTOS DE INVENTARIO")
        appendLine("============================================================")
        appendLine("Fecha y hora de generación: ${formatTimestamp(exportedAtMillis, zoneId)}")
        appendLine("Criterios de filtrado: $filterDescription")
        appendLine("Total de movimientos exportados: ${summary.total}")
        appendLine(
            "Resumen: Entradas=${summary.entradas} | Salidas=${summary.salidas} | " +
                "Eliminaciones=${summary.eliminaciones} | Ajustes=$ajustesCount | Devoluciones=$devCount"
        )
        appendLine("============================================================")
        appendLine()

        if (movements.isEmpty()) {
            appendLine("No hay movimientos que coincidan con los criterios aplicados.")
        } else {
            movements.forEachIndexed { idx, mov ->
                val cat = StockMovementPolicy.resolveCategory(mov)
                val actionTitle = StockMovementPolicy.actionDisplayTitle(mov)
                val delta = StockMovementPolicy.formatQuantityDelta(mov)
                val unitSuffix = if (mov.unit.isNotBlank()) " ${mov.unit}" else ""
                val code = StockMovementPolicy.resolveProductCode(mov)
                val scopeLabel = StockMovementPolicy.resolveScopeLabel(mov.familyId, familyNames)
                val userLabel = UserDisplayNameResolver.resolveDisplayName(mov.usuarioResponsable, mov.userId)
                val prevStock = mov.estadoAnterior.ifBlank {
                    mov.stockBefore?.let { StockMovementPolicy.formatNumber(it) } ?: "No registrado"
                }
                val nextStock = mov.estadoNuevo.ifBlank {
                    mov.stockAfter?.let { StockMovementPolicy.formatNumber(it) }
                        ?: if (cat == StockMovementCategory.ELIMINACION) "0 (Eliminado)" else "No registrado"
                }
                val itemKind = if (mov.itemType.equals(MedicalSupplyPolicy.ITEM_TYPE_SUPPLY, true)) {
                    "Insumo médico"
                } else {
                    "Medicamento"
                }
                appendLine("${idx + 1}. ${mov.medicationName.ifBlank { "Producto" }} ($itemKind)")
                if (code.isNotBlank()) appendLine("   Código / ID: $code")
                appendLine("   Tipo de movimiento: ${cat.label} — $actionTitle")
                appendLine("   Cantidad: $delta$unitSuffix")
                appendLine("   Stock anterior: $prevStock | Stock resultante: $nextStock")
                appendLine("   Ámbito / Origen: $scopeLabel")
                if (mov.treatmentId.isNotBlank()) {
                    appendLine("   Tratamiento asociado: ${treatmentNames[mov.treatmentId] ?: mov.treatmentId}")
                }
                appendLine("   Usuario responsable: $userLabel")
                appendLine("   Fecha y hora: ${StockMovementPolicy.formatDateTimeLabel(mov)}")
                if (mov.undone) {
                    val undoneBy = mov.undoneByName.ifBlank { mov.undoneByUid }
                    appendLine("   Estado: Deshecho${if (undoneBy.isNotBlank()) " por $undoneBy" else ""}")
                }
                if (mov.observaciones.isNotBlank()) {
                    appendLine("   Motivo / Observaciones: ${mov.observaciones}")
                }
                appendLine("------------------------------------------------------------")
            }
        }
    }

    fun renderPdfBytes(
        movements: List<StockMovement>,
        filterDescription: String,
        familyNames: Map<String, String> = emptyMap(),
        treatmentNames: Map<String, String> = emptyMap(),
        exportedAtMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ByteArray {
        val doc = PdfDocument()
        val summary = StockMovementPolicy.summarize(movements)
        val ajustesCount = movements.count {
            StockMovementPolicy.matchesTypeFilter(it, StockMovementTypeFilter.AJUSTE)
        }

        val brandFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(21, 94, 117) }
        val kpiBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(241, 245, 249) }
        val kpiBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(203, 213, 225)
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val tableHeaderBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(15, 76, 92) }
        val zebraBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(248, 250, 252) }
        val linePaint = Paint().apply {
            color = AndroidColor.rgb(226, 232, 240)
            strokeWidth = 0.6f
        }

        val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(224, 242, 254)
            textSize = 8.2f
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(71, 85, 105)
            textSize = 7.6f
        }
        val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(100, 116, 139)
            textSize = 6.9f
        }
        val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(15, 23, 42)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val thText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = 7.1f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(30, 41, 59)
            textSize = 6.9f
        }
        val cellBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(15, 23, 42)
            textSize = 7.0f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(100, 116, 139)
            textSize = 6.3f
        }

        // Column X offsets summing across CONTENT_WIDTH (535f)
        val colDateX = MARGIN_X + 3f       // ~68f
        val colProdX = MARGIN_X + 74f      // ~140f
        val colTypeX = MARGIN_X + 216f     // ~74f
        val colQtyX = MARGIN_X + 292f      // ~46f
        val colStockX = MARGIN_X + 340f    // ~56f
        val colScopeX = MARGIN_X + 398f    // ~66f
        val colUserX = MARGIN_X + 466f     // ~69f

        fun ellipsize(text: String, maxWidth: Float, paint: Paint): String {
            if (paint.measureText(text) <= maxWidth) return text
            val ellipsis = "…"
            var end = text.length
            while (end > 1 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
                end--
            }
            return text.substring(0, end).trimEnd() + ellipsis
        }

        // Pre-calculate criteria height and row metadata so footer prints exact "Página X de Y"
        val rowMeta = movements.map { mov ->
            val subParts = mutableListOf<String>()
            val code = StockMovementPolicy.resolveProductCode(mov)
            if (code.isNotBlank()) subParts += "ID: ${code.take(16)}"
            if (mov.treatmentId.isNotBlank()) {
                subParts += "Trat: ${treatmentNames[mov.treatmentId] ?: mov.treatmentId.take(14)}"
            }
            if (mov.undone) subParts += "DESHECHO"
            if (mov.observaciones.isNotBlank()) subParts += mov.observaciones
            val hasSub = subParts.isNotEmpty()
            val rowH = if (hasSub) 25f else 17f
            mov to (subParts.joinToString(" · ") to rowH)
        }

        val criteriaTxt = "Filtros aplicados: $filterDescription"
        val criteriaHeight = if (metaPaint.measureText(criteriaTxt) <= CONTENT_WIDTH) 16f else 26f
        val firstPageStartY = MARGIN_TOP + 62f + criteriaHeight + 44f + 20f
        val contPageStartY = MARGIN_TOP + 16f + 20f
        val maxY = PAGE_HEIGHT - MARGIN_BOTTOM - 8f
        var simPage = 1
        var simY = firstPageStartY
        rowMeta.forEach { (_, pair) ->
            val rowH = pair.second
            if (simY + rowH > maxY) {
                simPage++
                simY = contPageStartY
            }
            simY += rowH
        }
        val totalPages = simPage

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas
        var y = MARGIN_TOP

        fun drawFooter() {
            canvas.drawLine(MARGIN_X, PAGE_HEIGHT - 26f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 26f, linePaint)
            canvas.drawText(
                "MedFamily · Stock e Inventario · ${formatTimestamp(exportedAtMillis, zoneId)}",
                MARGIN_X,
                PAGE_HEIGHT - 14f,
                metaPaint
            )
            val pageLbl = "Página $pageNum de $totalPages"
            canvas.drawText(pageLbl, PAGE_WIDTH - MARGIN_X - metaPaint.measureText(pageLbl), PAGE_HEIGHT - 14f, metaPaint)
        }

        fun drawTableHeader() {
            canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 20f, tableHeaderBg)
            val ty = y + 13f
            canvas.drawText("Fecha / Hora", colDateX, ty, thText)
            canvas.drawText("Producto / detalle", colProdX, ty, thText)
            canvas.drawText("Tipo", colTypeX, ty, thText)
            canvas.drawText("Cant.", colQtyX, ty, thText)
            canvas.drawText("Stock", colStockX, ty, thText)
            canvas.drawText("Ámbito", colScopeX, ty, thText)
            canvas.drawText("Responsable", colUserX, ty, thText)
            y += 20f
        }

        fun nextPage() {
            drawFooter()
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            canvas = page.canvas
            y = MARGIN_TOP
            canvas.drawText("Historial de movimientos de inventario (continuación)", MARGIN_X, y + 10f, cellBold)
            y += 16f
            drawTableHeader()
        }

        // Brand banner
        canvas.drawRoundRect(RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 52f), 8f, 8f, brandFill)
        canvas.drawText("MedFamily · Stock e Inventario", MARGIN_X + 12f, y + 20f, whiteTitle)
        canvas.drawText(
            ellipsize("Historial de movimientos de inventario  |  Generado: ${formatTimestamp(exportedAtMillis, zoneId)}", CONTENT_WIDTH - 24f, whiteSub),
            MARGIN_X + 12f,
            y + 37f,
            whiteSub
        )
        y += 62f

        // Criteria note (up to 2 lines)
        if (metaPaint.measureText(criteriaTxt) <= CONTENT_WIDTH) {
            canvas.drawText(criteriaTxt, MARGIN_X, y + 7f, metaPaint)
            y += 16f
        } else {
            val words = criteriaTxt.split(" ")
            val l1 = StringBuilder()
            var idxSplit = words.size
            for (i in words.indices) {
                val cand = if (l1.isEmpty()) words[i] else "$l1 ${words[i]}"
                if (metaPaint.measureText(cand) <= CONTENT_WIDTH) {
                    if (l1.isNotEmpty()) l1.append(' ')
                    l1.append(words[i])
                } else {
                    idxSplit = i
                    break
                }
            }
            canvas.drawText(l1.toString(), MARGIN_X, y + 7f, metaPaint)
            y += 10f
            val rest = words.drop(idxSplit).joinToString(" ")
            canvas.drawText(ellipsize(rest, CONTENT_WIDTH, metaPaint), MARGIN_X, y + 7f, metaPaint)
            y += 16f
        }

        // KPI strip
        val gap = 7f
        val kpiW = (CONTENT_WIDTH - gap * 4f) / 5f
        val kpiH = 36f
        val kpis = listOf(
            "TOTAL" to summary.total.toString(),
            "ENTRADAS" to summary.entradas.toString(),
            "SALIDAS" to summary.salidas.toString(),
            "AJUSTES" to ajustesCount.toString(),
            "ELIMINACIONES" to summary.eliminaciones.toString()
        )
        kpis.forEachIndexed { idx, (lbl, value) ->
            val left = MARGIN_X + idx * (kpiW + gap)
            val rect = RectF(left, y, left + kpiW, y + kpiH)
            canvas.drawRoundRect(rect, 5f, 5f, kpiBgPaint)
            canvas.drawRoundRect(rect, 5f, 5f, kpiBorderPaint)
            canvas.drawText(lbl, left + 7f, y + 12f, kpiLabelPaint)
            canvas.drawText(value, left + 7f, y + 28f, kpiValuePaint)
        }
        y += kpiH + 8f

        drawTableHeader()

        if (rowMeta.isEmpty()) {
            canvas.drawText("No hay movimientos para exportar con los filtros aplicados.", MARGIN_X + 6f, y + 16f, cellText)
        } else {
            rowMeta.forEachIndexed { idx, (mov, pair) ->
                val (subLine, rowH) = pair
                if (y + rowH > maxY) {
                    nextPage()
                }
                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + rowH, zebraBg)
                }

                val cat = StockMovementPolicy.resolveCategory(mov)
                val ty = y + 11f
                val dateLbl = StockMovementPolicy.formatDateTimeLabel(mov).replace(" · ", " ")
                canvas.drawText(ellipsize(dateLbl, 68f, cellText), colDateX, ty, cellText)
                canvas.drawText(ellipsize(mov.medicationName.ifBlank { "Producto" }, 138f, cellBold), colProdX, ty, cellBold)
                if (subLine.isNotBlank()) {
                    canvas.drawText(ellipsize(subLine, 355f, cellMuted), colProdX, y + 20.5f, cellMuted)
                }
                canvas.drawText(ellipsize("${cat.label}", 72f, cellText), colTypeX, ty, cellText)
                val delta = StockMovementPolicy.formatQuantityDelta(mov)
                val qtyTxt = if (mov.unit.isNotBlank()) "$delta ${mov.unit}" else delta
                canvas.drawText(ellipsize(qtyTxt, 44f, cellBold), colQtyX, ty, cellBold)
                val prev = mov.estadoAnterior.ifBlank { mov.stockBefore?.let(StockMovementPolicy::formatNumber) ?: "—" }
                val next = mov.estadoNuevo.ifBlank {
                    mov.stockAfter?.let(StockMovementPolicy::formatNumber)
                        ?: if (cat == StockMovementCategory.ELIMINACION) "Elim." else "—"
                }
                canvas.drawText(ellipsize("$prev→$next", 54f, cellText), colStockX, ty, cellText)
                val scopeShort = if (mov.familyId.isBlank()) "Personal" else (familyNames[mov.familyId] ?: mov.familyId)
                canvas.drawText(ellipsize(scopeShort, 64f, cellText), colScopeX, ty, cellText)
                val userShort = UserDisplayNameResolver.resolveDisplayName(mov.usuarioResponsable, mov.userId)
                canvas.drawText(ellipsize(userShort, 64f, cellText), colUserX, ty, cellText)

                y += rowH
                canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, linePaint)
            }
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
        movements: List<StockMovement>,
        format: StockMovementExportFormat,
        filterDescription: String,
        familyNames: Map<String, String> = emptyMap(),
        treatmentNames: Map<String, String> = emptyMap()
    ): Result<StockMovementExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (movements.isEmpty()) {
                throw IllegalStateException("No hay movimientos que coincidan con los filtros para exportar.")
            }
            val now = System.currentTimeMillis()
            val zone = ZoneId.systemDefault()
            val ts = Instant.ofEpochMilli(now).atZone(zone).format(FILE_TS_FMT)
            val fileName = "MedFamily_Movimientos_Stock_$ts.${format.extension}"

            val bytes = when (format) {
                StockMovementExportFormat.TXT -> formatAsTxt(
                    movements = movements,
                    filterDescription = filterDescription,
                    familyNames = familyNames,
                    treatmentNames = treatmentNames,
                    exportedAtMillis = now,
                    zoneId = zone
                ).toByteArray(Charsets.UTF_8)
                StockMovementExportFormat.PDF -> renderPdfBytes(
                    movements = movements,
                    filterDescription = filterDescription,
                    familyNames = familyNames,
                    treatmentNames = treatmentNames,
                    exportedAtMillis = now,
                    zoneId = zone
                )
            }

            // Reuses shared_reports/ already registered in res/xml/file_paths.xml for FileProvider
            val shareDir = File(context.cacheDir, "shared_reports").apply { mkdirs() }
            val shareFile = File(shareDir, fileName)
            FileOutputStream(shareFile).use { it.write(bytes) }

            val downloadLoc = ReportExporter.saveToDownloads(context, fileName, format.mimeType) { out ->
                out.write(bytes)
            }

            StockMovementExportResult(
                fileName = fileName,
                mimeType = format.mimeType,
                downloadLocation = downloadLoc,
                shareFile = shareFile,
                exportedCount = movements.size,
                formatLabel = format.label,
                filterDescription = filterDescription
            )
        }
    }

    fun shareExportedFile(context: Context, result: StockMovementExportResult) {
        runCatching {
            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                result.shareFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = result.mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "Historial de movimientos MedFamily: ${result.fileName}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartir ${result.fileName}"))
        }.onFailure { err ->
            Toast.makeText(context, "No se pudo compartir el archivo: ${err.message}", Toast.LENGTH_LONG).show()
        }
    }
}
