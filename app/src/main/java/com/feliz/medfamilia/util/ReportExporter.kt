package com.feliz.medfamilia.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.DailyReportStat
import com.feliz.medfamilia.data.model.ReportGapPeriod
import com.feliz.medfamilia.data.model.ReportMedicationSummary
import com.feliz.medfamilia.data.model.ReportReversionEvent
import com.feliz.medfamilia.data.model.ReportTherapySummary
import com.feliz.medfamilia.data.model.ReportTreatmentSummary
import java.io.BufferedOutputStream
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.ceil

data class ReportExportData(
    val title: String,
    val period: String,
    val generatedAt: String = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date()),
    val scope: String = "",
    val filters: String = "",
    val totalScheduled: Int,
    val completed: Int,
    val pending: Int,
    val missed: Int,
    val outOfSchedule: Int = 0,
    val missedAuto: Int = 0,
    val missedManual: Int = 0,
    val compliancePercent: Int,
    val notes: String = "",
    val rows: List<ReportExportRow> = emptyList(),
    val startDate: String = "",
    val endDate: String = "",
    val periodModality: String = "",
    val module: String = "Tratamientos",
    val dailyBreakdown: List<DailyReportStat> = emptyList(),
    val generatedBy: String = "",
    val isFullHistory: Boolean = false,
    val reportSubtitle: String = "",
    val patientSummaryName: String = "",
    val treatmentSummaryName: String = "",
    val treatmentStartDate: String = "",
    val treatmentEndDateOrStatus: String = "",
    val totalDurationLabel: String = "",
    val reversionsCount: Int = 0,
    val modificationsCount: Int = 0,
    val reversionsAndModifications: List<ReportReversionEvent> = emptyList(),
    val medicationSummaries: List<ReportMedicationSummary> = emptyList(),
    val therapySummaries: List<ReportTherapySummary> = emptyList(),
    val treatmentSummaries: List<ReportTreatmentSummary> = emptyList(),
    val gapPeriods: List<ReportGapPeriod> = emptyList(),
    val conclusions: List<String> = emptyList(),
    val validationWarnings: List<String> = emptyList()
)

data class ReportExportRow(
    val date: String,
    val time: String,
    val patient: String,
    val treatment: String,
    val medication: String,
    val status: String,
    val responsible: String,
    val observation: String = "",
    val entryType: String = "Registro original",
    val doseDetail: String = "",
    val isoDate: String = "",
    val isRevision: Boolean = false
)

enum class ExportFormat(val ext: String, val mimeType: String, val label: String) {
    PNG("png", "image/png", "Imagen PNG"),
    PDF("pdf", "application/pdf", "Documento PDF"),
    EXCEL("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Excel (.xlsx)"),
    CSV("csv", "text/csv", "Archivo CSV"),
    JSON("json", "application/json", "Datos JSON"),
    TXT("txt", "text/plain", "Texto plano TXT")
}

data class ExportOutputResult(
    val fileName: String,
    val message: String,
    val uriString: String = ""
)

object ReportExporter {

    private const val CORP_NAVY = 0xFF0F2942.toInt()
    private const val CORP_BLUE = 0xFF1D4ED8.toInt()
    private const val CORP_LIGHT_BG = 0xFFF4F7FB.toInt()
    private const val CORP_BORDER = 0xFFD9E2EC.toInt()
    private const val CORP_MUTED = 0xFF52606D.toInt()
    private const val CORP_TEXT = 0xFF102A43.toInt()
    private const val SUCCESS_GREEN = 0xFF16A34A.toInt()
    private const val INFO_BLUE = 0xFF0284C7.toInt()
    private const val DANGER_RED = 0xFFDC2626.toInt()

    fun buildFileName(data: ReportExportData, format: ExportFormat): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val safeModule = data.module.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "salud" }
        return "MedFamily_${safeModule}_${timestamp}.${format.ext}"
    }

    fun export(context: Context, data: ReportExportData, format: ExportFormat): Result<String> {
        return exportDetailed(context, data, format).map { it.message }
    }

    fun validateForExport(data: ReportExportData): Result<Unit> = runCatching {
        val errors = TreatmentReportSummaryHelper.validateExportData(
            module = data.module,
            patientSummaryName = data.patientSummaryName,
            treatmentSummaryName = data.treatmentSummaryName,
            treatmentSummaries = data.treatmentSummaries,
            validationWarnings = data.validationWarnings,
            rowCount = data.rows.size
        )
        if (errors.isNotEmpty()) {
            throw IllegalStateException(
                errors.joinToString("\n• ", prefix = "No se puede exportar por datos incompletos en tratamientos:\n• ")
            )
        }
    }

    fun exportDetailed(
        context: Context,
        data: ReportExportData,
        format: ExportFormat,
        onProgress: (Float) -> Unit = {}
    ): Result<ExportOutputResult> {
        return runCatching {
            validateForExport(data).getOrThrow()
            val fileName = buildFileName(data, format)
            val savedUri = saveToDownloads(context, fileName, format.mimeType) { out ->
                writeToStream(context, data, format, out, onProgress)
            }
            ExportOutputResult(
                fileName = fileName,
                message = "Guardado en Descargas/MedFamily: $fileName",
                uriString = savedUri
            )
        }
    }

    fun writeToCacheFile(
        context: Context,
        data: ReportExportData,
        format: ExportFormat,
        onProgress: (Float) -> Unit = {}
    ): Result<File> {
        return runCatching {
            validateForExport(data).getOrThrow()
            val dir = File(context.cacheDir, "shared_reports")
            if (!dir.exists()) dir.mkdirs()
            val fileName = buildFileName(data, format)
            val target = File(dir, fileName)
            FileOutputStream(target).use { out ->
                writeToStream(context, data, format, out, onProgress)
            }
            target
        }
    }

    private fun writeToStream(
        context: Context,
        data: ReportExportData,
        format: ExportFormat,
        out: OutputStream,
        onProgress: (Float) -> Unit = {}
    ) {
        when (format) {
            ExportFormat.PNG -> {
                writePng(context, data, out)
                onProgress(1f)
            }
            ExportFormat.PDF -> writePdf(context, data, out, onProgress)
            ExportFormat.EXCEL -> {
                writeExcelXlsx(data, out, onProgress)
                onProgress(1f)
            }
            ExportFormat.CSV -> {
                writeCsv(data, out)
                onProgress(1f)
            }
            ExportFormat.JSON -> {
                writeJson(data, out)
                onProgress(1f)
            }
            ExportFormat.TXT -> {
                writeTxt(data, out)
                onProgress(1f)
            }
        }
        out.flush()
    }

    internal fun saveToDownloads(
        context: Context,
        fileName: String,
        mimeType: String,
        writer: (OutputStream) -> Unit
    ): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MedFamily")
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("No se pudo crear el archivo en Descargas")
            context.contentResolver.openOutputStream(uri)?.use(writer)
                ?: throw IllegalStateException("No se pudo abrir el flujo de escritura")
            return uri.toString()
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "MedFamily")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, fileName)
            FileOutputStream(file).use(writer)
            return file.absolutePath
        }
    }

    internal fun loadScaledLogo(context: Context, resId: Int, targetMaxPx: Int): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, resId, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
            var inSampleSize = 1
            while ((opts.outHeight / inSampleSize) > targetMaxPx * 2 ||
                (opts.outWidth / inSampleSize) > targetMaxPx * 2
            ) {
                inSampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
            val decoded = BitmapFactory.decodeResource(context.resources, resId, decodeOpts) ?: return null
            val scale = minOf(
                targetMaxPx.toFloat() / decoded.width.toFloat(),
                targetMaxPx.toFloat() / decoded.height.toFloat()
            )
            val scaledW = (decoded.width * scale).toInt().coerceAtLeast(1)
            val scaledH = (decoded.height * scale).toInt().coerceAtLeast(1)
            if (scaledW == decoded.width && scaledH == decoded.height) {
                decoded
            } else {
                val scaled = Bitmap.createScaledBitmap(decoded, scaledW, scaledH, true)
                if (scaled !== decoded) decoded.recycle()
                scaled
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun writePng(context: Context, data: ReportExportData, out: OutputStream) {
        val width = 1200
        val previewRows = data.rows.take(15)
        val previewTreatments = data.treatmentSummaries.take(8)
        val previewTherapies = data.therapySummaries.take(5)
        val hasDailyChart = data.dailyBreakdown.isNotEmpty()
        val headerH = 220
        val kpiAndChartH = 380
        val dailyChartH = if (hasDailyChart) 230 else 0
        val treatmentSectionH = if (previewTreatments.isNotEmpty()) 96 + previewTreatments.size * 44 else 0
        val therapySectionH = if (previewTherapies.isNotEmpty()) 62 + previewTherapies.size * 52 else 0
        val tableHeaderH = 95
        val rowsH = (previewRows.size.coerceAtLeast(1)) * 52 + 70
        val notesH = if (data.notes.isNotBlank()) 90 else 0
        val footerH = 85
        val height = (headerH + kpiAndChartH + dailyChartH + treatmentSectionH + therapySectionH + tableHeaderH + rowsH + notesH + footerH)
            .coerceIn(1080, 3200)

        var bitmap: Bitmap? = null
        var logoInnova: Bitmap? = null
        var logoMed: Bitmap? = null
        try {
            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            logoInnova = loadScaledLogo(context, R.drawable.ic_innovatech_logo, 110)
            logoMed = loadScaledLogo(context, R.drawable.ic_logo, 110)

            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CORP_NAVY }
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CORP_BLUE }
            val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CORP_LIGHT_BG }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_BORDER
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
            val titleWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 36f
                isFakeBoldText = true
            }
            val subWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFD9E2EC.toInt()
                textSize = 21f
            }
            val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_NAVY
                textSize = 26f
                isFakeBoldText = true
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_TEXT
                textSize = 21f
            }
            val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_TEXT
                textSize = 21f
                isFakeBoldText = true
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_MUTED
                textSize = 19f
            }
            val kpiNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_NAVY
                textSize = 38f
                isFakeBoldText = true
            }

            // Corporate header band
            canvas.drawRect(0f, 0f, width.toFloat(), headerH.toFloat(), headerPaint)
            canvas.drawRect(0f, headerH - 8f, width.toFloat(), headerH.toFloat(), accentPaint)

            var leftTextX = 48f
            logoMed?.let { bmp ->
                val top = (headerH - bmp.height) / 2f
                canvas.drawBitmap(bmp, 44f, top, null)
                leftTextX = 44f + bmp.width + 22f
            }
            val rightLimitX = logoInnova?.let { bmp ->
                val top = (headerH - bmp.height) / 2f
                val x = width - 44f - bmp.width
                canvas.drawBitmap(bmp, x, top, null)
                x - 24f
            } ?: (width - 48f)

            val maxTitleW = (rightLimitX - leftTextX).coerceAtLeast(300f)
            val brandHeader = if (data.reportSubtitle.isNotBlank()) {
                "MEDFAMILY · INNOVATECH · ${data.reportSubtitle}"
            } else {
                "MEDFAMILY · INNOVATECH"
            }
            canvas.drawText(fitText(brandHeader, maxTitleW, subWhitePaint), leftTextX, 54f, subWhitePaint)
            canvas.drawText(fitText(data.title, maxTitleW, titleWhitePaint), leftTextX, 98f, titleWhitePaint)
            canvas.drawText(fitText("Período: ${data.period}", maxTitleW, subWhitePaint), leftTextX, 134f, subWhitePaint)
            val metaLine = buildString {
                append("Módulo: ${data.module}")
                if (data.patientSummaryName.isNotBlank()) append(" · Paciente: ${data.patientSummaryName}")
                else if (data.scope.isNotBlank()) append(" · ${data.scope}")
            }
            canvas.drawText(fitText(metaLine, maxTitleW, subWhitePaint), leftTextX, 166f, subWhitePaint)
            val dateGenLine = buildString {
                append("Generado: ${data.generatedAt}")
                if (data.totalDurationLabel.isNotBlank()) append(" · Duración: ${data.totalDurationLabel}")
            }
            canvas.drawText(fitText(dateGenLine, maxTitleW, subWhitePaint), leftTextX, 198f, subWhitePaint)

            var y = headerH + 34f

            // Executive KPI + Gauge Card
            canvas.drawRoundRect(RectF(44f, y, 740f, y + 320f), 18f, 18f, cardBgPaint)
            canvas.drawRoundRect(RectF(44f, y, 740f, y + 320f), 18f, 18f, borderPaint)
            canvas.drawText("Indicadores clave de cumplimiento", 68f, y + 40f, sectionTitlePaint)

            val kpis = listOf(
                Triple("Programadas", data.totalScheduled.toString(), CORP_NAVY),
                Triple("Completadas", data.completed.toString(), SUCCESS_GREEN),
                Triple("Pendientes", data.pending.toString(), INFO_BLUE),
                Triple("Omitidas", data.missed.toString(), DANGER_RED),
                Triple("Auto 24h / Man.", "${data.missedAuto}/${data.missedManual}", 0xFFD97706.toInt()),
                Triple("Fuera horario", data.outOfSchedule.toString(), 0xFFD97706.toInt()),
                Triple("Registros", data.rows.size.toString(), CORP_NAVY)
            )
            val cellW = 205f
            kpis.forEachIndexed { idx, (lbl, value, clr) ->
                val col = idx % 3
                val row = idx / 3
                val kx = 68f + col * cellW
                val ky = y + 92f + row * 80f
                kpiNumPaint.color = clr
                canvas.drawText(value, kx, ky, kpiNumPaint)
                canvas.drawText(lbl, kx, ky + 26f, subPaint)
            }

            // Compliance donut card
            canvas.drawRoundRect(RectF(764f, y, width - 44f, y + 320f), 18f, 18f, cardBgPaint)
            canvas.drawRoundRect(RectF(764f, y, width - 44f, y + 320f), 18f, 18f, borderPaint)
            canvas.drawText("Cumplimiento general", 794f, y + 40f, sectionTitlePaint)
            drawComplianceDonut(
                canvas = canvas,
                cx = 960f,
                cy = y + 178f,
                radius = 86f,
                percent = data.compliancePercent
            )

            // Distribution horizontal stacked bar inside bottom of KPI area
            y += 338f
            drawDistributionBar(canvas, 44f, y, width - 88f, 20f, data)
            y += 42f

            // Daily trend chart
            if (hasDailyChart) {
                canvas.drawRoundRect(RectF(44f, y, width - 44f, y + 205f), 16f, 16f, cardBgPaint)
                canvas.drawRoundRect(RectF(44f, y, width - 44f, y + 205f), 16f, 16f, borderPaint)
                canvas.drawText("Comportamiento por fecha", 68f, y + 36f, sectionTitlePaint)
                drawDailyBarChart(canvas, 68f, y + 52f, width - 136f, 125f, data.dailyBreakdown, subPaint)
                y += 225f
            }

            // Optional notes box
            if (data.notes.isNotBlank()) {
                canvas.drawRoundRect(RectF(44f, y, width - 44f, y + 72f), 12f, 12f, cardBgPaint)
                canvas.drawRoundRect(RectF(44f, y, width - 44f, y + 72f), 12f, 12f, borderPaint)
                canvas.drawText(
                    fitText("Resumen / Notas: ${data.notes.replace("\n", " · ")}", width - 128f, bodyPaint),
                    68f,
                    y + 44f,
                    bodyPaint
                )
                y += 90f
            }

            // Consolidated Patient Treatment Identification & Tracking Table (for PNG)
            if (previewTreatments.isNotEmpty()) {
                val tBoxH = 84f + previewTreatments.size * 44f
                canvas.drawRoundRect(RectF(44f, y, width - 44f, y + tBoxH), 14f, 14f, cardBgPaint)
                canvas.drawRoundRect(RectF(44f, y, width - 44f, y + tBoxH), 14f, 14f, borderPaint)
                canvas.drawText(
                    "Identificación y seguimiento de tratamientos (${data.treatmentSummaries.size})",
                    64f,
                    y + 30f,
                    sectionTitlePaint
                )
                val tCols = floatArrayOf(64f, 300f, 595f, 775f, 975f)
                val tHdrY = y + 40f
                canvas.drawRect(56f, tHdrY, width - 56f, tHdrY + 34f, headerPaint)
                val tHdrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 18f
                    isFakeBoldText = true
                }
                canvas.drawText("Paciente", tCols[0], tHdrY + 23f, tHdrPaint)
                canvas.drawText("Tratamiento", tCols[1], tHdrY + 23f, tHdrPaint)
                canvas.drawText("Fecha inicio", tCols[2], tHdrY + 23f, tHdrPaint)
                canvas.drawText("Finalización", tCols[3], tHdrY + 23f, tHdrPaint)
                canvas.drawText("Estado", tCols[4], tHdrY + 23f, tHdrPaint)
                var tryY = tHdrY + 62f
                previewTreatments.forEachIndexed { idx, ts ->
                    if (idx % 2 == 1) {
                        canvas.drawRect(56f, tryY - 26f, width - 56f, tryY + 14f, cardBgPaint)
                    }
                    canvas.drawText(fitText(ts.patientName, 224f, bodyPaint), tCols[0], tryY, bodyPaint)
                    canvas.drawText(fitText(ts.treatmentName, 282f, boldBodyPaint), tCols[1], tryY, boldBodyPaint)
                    canvas.drawText(fitText(ts.startDate, 168f, bodyPaint), tCols[2], tryY, bodyPaint)
                    canvas.drawText(fitText(ts.endDate, 188f, bodyPaint), tCols[3], tryY, bodyPaint)
                    boldBodyPaint.color = statusColorFor(ts.status)
                    canvas.drawText(fitText(ts.status, 155f, boldBodyPaint), tCols[4], tryY, boldBodyPaint)
                    boldBodyPaint.color = CORP_TEXT
                    tryY += 42f
                }
                y += tBoxH + 14f
            }

            // Consolidated Patient Therapy Breakdown (for PNG)
            if (previewTherapies.isNotEmpty()) {
                canvas.drawRoundRect(RectF(44f, y, width - 44f, y + 48f + previewTherapies.size * 48f), 14f, 14f, cardBgPaint)
                canvas.drawRoundRect(RectF(44f, y, width - 44f, y + 48f + previewTherapies.size * 48f), 14f, 14f, borderPaint)
                canvas.drawText("Terapias incluidas (${data.therapySummaries.size})", 68f, y + 32f, sectionTitlePaint)
                var ty = y + 66f
                previewTherapies.forEach { ts ->
                    val line = buildString {
                        append("• ${ts.therapyName} (${ts.statusLabel}) — ${ts.progressLabel} (${ts.completedCount}/${ts.plannedCount})")
                        if (ts.therapistName.isNotBlank()) append(" · ${ts.therapistName}")
                        if (ts.scheduleSummary.isNotBlank()) append(" · ${ts.scheduleSummary}")
                        if (ts.costSummary.isNotBlank()) append(" · ${ts.costSummary}")
                    }
                    canvas.drawText(fitText(line, width - 136f, bodyPaint), 68f, ty, bodyPaint)
                    ty += 44f
                }
                y += 62f + previewTherapies.size * 48f
            }

            // Detailed Table Preview
            canvas.drawText("Detalle de registros (${data.rows.size})", 44f, y + 28f, sectionTitlePaint)
            y += 46f

            // Table Header
            canvas.drawRect(44f, y, width - 44f, y + 44f, headerPaint)
            val headerTxtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 19f
                isFakeBoldText = true
            }
            val cols = floatArrayOf(56f, 195f, 305f, 520f, 800f, 995f)
            canvas.drawText("Fecha", cols[0], y + 29f, headerTxtPaint)
            canvas.drawText("Hora", cols[1], y + 29f, headerTxtPaint)
            canvas.drawText("Paciente", cols[2], y + 29f, headerTxtPaint)
            canvas.drawText("Tratamiento / Med.", cols[3], y + 29f, headerTxtPaint)
            canvas.drawText("Estado", cols[4], y + 29f, headerTxtPaint)
            canvas.drawText("Responsable", cols[5], y + 29f, headerTxtPaint)
            y += 46f

            if (previewRows.isEmpty()) {
                canvas.drawRect(44f, y, width - 44f, y + 50f, cardBgPaint)
                canvas.drawText("No hay registros detallados en el período seleccionado.", 60f, y + 32f, subPaint)
                y += 56f
            } else {
                previewRows.forEachIndexed { idx, row ->
                    if (idx % 2 == 1) {
                        canvas.drawRect(44f, y, width - 44f, y + 48f, cardBgPaint)
                    }
                    canvas.drawText(fitText(row.date, 130f, bodyPaint), cols[0], y + 31f, bodyPaint)
                    canvas.drawText(fitText(row.time, 100f, bodyPaint), cols[1], y + 31f, bodyPaint)
                    canvas.drawText(fitText(row.patient, 205f, bodyPaint), cols[2], y + 31f, bodyPaint)
                    val medCombo = listOf(row.treatment, row.medication).filter { it.isNotBlank() }.joinToString(" · ")
                    canvas.drawText(fitText(medCombo, 270f, bodyPaint), cols[3], y + 31f, bodyPaint)
                    boldBodyPaint.color = statusColorFor(row.status)
                    canvas.drawText(fitText(row.status, 185f, boldBodyPaint), cols[4], y + 31f, boldBodyPaint)
                    canvas.drawText(fitText(row.responsible, 150f, bodyPaint), cols[5], y + 31f, bodyPaint)
                    canvas.drawLine(44f, y + 48f, width - 44f, y + 48f, borderPaint)
                    y += 50f
                }
                if (data.rows.size > previewRows.size) {
                    canvas.drawText(
                        "... y ${data.rows.size - previewRows.size} registros adicionales disponibles en PDF, Excel (.xlsx), CSV, JSON y TXT.",
                        44f,
                        y + 24f,
                        subPaint
                    )
                }
            }

            // Footer
            canvas.drawLine(44f, height - 62f, width - 44f, height - 62f, borderPaint)
            val footerLeft = buildString {
                append("MEDFAMILY · Una aplicación de INNOVATECH")
                if (data.generatedBy.isNotBlank()) append(" · Usuario: ${data.generatedBy}")
            }
            canvas.drawText(footerLeft, 44f, height - 30f, subPaint)
            val rightFooter = "Datos reales verificados · ${data.generatedAt}"
            val rfW = subPaint.measureText(rightFooter)
            canvas.drawText(rightFooter, width - 44f - rfW, height - 30f, subPaint)

            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } finally {
            bitmap?.recycle()
            logoInnova?.recycle()
            logoMed?.recycle()
        }
    }

    private fun writePdf(
        context: Context,
        data: ReportExportData,
        out: OutputStream,
        onProgress: (Float) -> Unit = {}
    ) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val hasObsRows = data.rows.any { it.observation.isNotBlank() }
        val rowsPerPage = if (hasObsRows) 18 else 23
        val hasAnalyticsPage = data.medicationSummaries.isNotEmpty() ||
            data.gapPeriods.isNotEmpty() ||
            data.conclusions.isNotEmpty() ||
            data.isFullHistory
        val treatmentChunks = data.treatmentSummaries.chunked(22)
        val therapyChunks = data.therapySummaries.chunked(4)
        val medPages = if (!hasAnalyticsPage) 0 else 1
        val detailPages = if (data.rows.isEmpty()) 0 else ceil(data.rows.size.toDouble() / rowsPerPage).toInt()
        val revRowsPerPage = 20
        val reversionPages = if (data.reversionsAndModifications.isEmpty()) 0 else ceil(data.reversionsAndModifications.size.toDouble() / revRowsPerPage).toInt()
        val totalPages = 1 + treatmentChunks.size + therapyChunks.size + medPages + detailPages + reversionPages

        var doc: PdfDocument? = null
        var logoInnova: Bitmap? = null
        var logoMed: Bitmap? = null
        try {
            doc = PdfDocument()
            logoInnova = loadScaledLogo(context, R.drawable.ic_innovatech_logo, 64)
            logoMed = loadScaledLogo(context, R.drawable.ic_logo, 64)

            val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CORP_NAVY }
            val blueAccent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CORP_BLUE }
            val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CORP_LIGHT_BG }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_BORDER
                style = Paint.Style.STROKE
                strokeWidth = 0.9f
            }
            val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 17f
                isFakeBoldText = true
            }
            val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFD9E2EC.toInt()
                textSize = 9.2f
            }
            val sectionTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_NAVY
                textSize = 12.5f
                isFakeBoldText = true
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_TEXT
                textSize = 9.2f
            }
            val boldBody = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_TEXT
                textSize = 9.2f
                isFakeBoldText = true
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_MUTED
                textSize = 8.2f
            }
            val kpiBig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_NAVY
                textSize = 18f
                isFakeBoldText = true
            }

            // ── PAGE 1: Portada Corporativa & Resumen Ejecutivo ──
            val coverInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val coverPage = doc.startPage(coverInfo)
            val c = coverPage.canvas

            c.drawRect(0f, 0f, pageWidth.toFloat(), 126f, navyPaint)
            c.drawRect(0f, 122f, pageWidth.toFloat(), 126f, blueAccent)

            var titleX = margin
            logoMed?.let { bmp ->
                val yLogo = (122f - bmp.height) / 2f
                c.drawBitmap(bmp, margin, yLogo, null)
                titleX = margin + bmp.width + 12f
            }
            val maxW = (logoInnova?.let { bmp ->
                val xLogo = pageWidth - margin - bmp.width
                val yLogo = (122f - bmp.height) / 2f
                c.drawBitmap(bmp, xLogo, yLogo, null)
                xLogo - titleX - 10f
            } ?: (pageWidth - margin - titleX))

            val headerKicker = if (data.reportSubtitle.isNotBlank()) {
                "MEDFAMILY · INNOVATECH · ${data.reportSubtitle}"
            } else {
                "MEDFAMILY · UNA SOLUCIÓN DE INNOVATECH"
            }
            c.drawText(fitText(headerKicker, maxW, whiteSub), titleX, 32f, whiteSub)
            c.drawText(fitText(data.title, maxW, whiteTitle), titleX, 58f, whiteTitle)
            c.drawText(fitText("Módulo: ${data.module} · ${data.periodModality.ifBlank { "Reporte" }}", maxW, whiteSub), titleX, 78f, whiteSub)
            c.drawText("Generado: ${data.generatedAt} · Páginas: $totalPages", titleX, 98f, whiteSub)

            var y = 142f

            // Metadata Portada Box
            c.drawRoundRect(RectF(margin, y, pageWidth - margin, y + 106f), 8f, 8f, cardBg)
            c.drawRoundRect(RectF(margin, y, pageWidth - margin, y + 106f), 8f, 8f, borderPaint)
            c.drawText("IDENTIFICACIÓN DEL HISTORIAL Y ALCANCE", margin + 12f, y + 18f, sectionTitle)
            val singleTr = data.treatmentSummaries.singleOrNull()
            val patientTxt = singleTr?.patientName
                ?: data.patientSummaryName.ifBlank { data.generatedBy.ifBlank { "MedFamily" } }
            val treatmentTxt = singleTr?.treatmentName
                ?: if (data.treatmentSummaries.size > 1) "${data.treatmentSummaries.size} tratamientos (tabla en página 2)"
                else data.treatmentSummaryName.ifBlank { data.module }
            c.drawText(
                fitText("Paciente: $patientTxt   |   Tratamiento / Módulo: $treatmentTxt", pageWidth - margin * 2 - 24f, boldBody),
                margin + 12f, y + 36f, boldBody
            )
            val initTxt = singleTr?.startDate
                ?: data.treatmentStartDate.ifBlank {
                    if (data.startDate.isNotBlank()) DateTimeUtils.formatDateDisplay(data.startDate) else "Inicio histórico"
                }
            val endTxt = singleTr?.let { "${it.endDate} · Estado: ${it.status}" }
                ?: data.treatmentEndDateOrStatus.ifBlank {
                    if (data.endDate.isNotBlank()) DateTimeUtils.formatDateDisplay(data.endDate) else "Fecha actual"
                }
            c.drawText(
                fitText("Fecha de inicio: $initTxt   |   Finalización: $endTxt", pageWidth - margin * 2 - 24f, bodyPaint),
                margin + 12f, y + 52f, bodyPaint
            )
            val durStr = buildString {
                if (data.totalDurationLabel.isNotBlank()) append("Duración: ${data.totalDurationLabel}   |   ")
                append("Período: ${data.period}")
            }
            c.drawText(fitText(durStr, pageWidth - margin * 2 - 24f, bodyPaint), margin + 12f, y + 68f, bodyPaint)
            val scopeFilters = listOfNotNull(
                data.scope.takeIf { it.isNotBlank() }?.let { "Alcance: $it" },
                data.filters.takeIf { it.isNotBlank() }?.let { "Filtros: $it" }
            ).joinToString(" · ").ifBlank { "Generado por: ${data.generatedBy.ifBlank { "MedFamily" }}" }
            c.drawText(fitText(scopeFilters, pageWidth - margin * 2 - 24f, mutedPaint), margin + 12f, y + 86f, mutedPaint)
            y += 120f

            // Executive KPI + Chart
            c.drawRoundRect(RectF(margin, y, 368f, y + 184f), 8f, 8f, cardBg)
            c.drawRoundRect(RectF(margin, y, 368f, y + 184f), 8f, 8f, borderPaint)
            c.drawText("RESUMEN EJECUTIVO Y ESTADÍSTICAS", margin + 12f, y + 22f, sectionTitle)

            val pdfKpis = listOf(
                Triple("Programadas", data.totalScheduled.toString(), CORP_NAVY),
                Triple("Completadas", data.completed.toString(), SUCCESS_GREEN),
                Triple("Pendientes", data.pending.toString(), INFO_BLUE),
                Triple("Omitidas", data.missed.toString(), DANGER_RED),
                Triple("Auto 24h / Man.", "${data.missedAuto}/${data.missedManual}", 0xFFD97706.toInt()),
                Triple("Reversiones/Mod.", "${data.reversionsCount}/${data.modificationsCount}", 0xFFD97706.toInt()),
                Triple("Registros totales", data.rows.size.toString(), CORP_NAVY)
            )
            pdfKpis.forEachIndexed { idx, (lbl, v, clr) ->
                val col = idx % 3
                val row = idx / 3
                val kx = margin + 14f + col * 105f
                val ky = y + 54f + row * 46f
                kpiBig.color = clr
                c.drawText(v, kx, ky, kpiBig)
                c.drawText(lbl, kx, ky + 14f, mutedPaint)
            }

            c.drawRoundRect(RectF(378f, y, pageWidth - margin, y + 184f), 8f, 8f, cardBg)
            c.drawRoundRect(RectF(378f, y, pageWidth - margin, y + 184f), 8f, 8f, borderPaint)
            c.drawText("CUMPLIMIENTO", 390f, y + 22f, sectionTitle)
            drawComplianceDonut(
                canvas = c,
                cx = 469f,
                cy = y + 106f,
                radius = 48f,
                percent = data.compliancePercent,
                labelSize = 18f,
                subSize = 8f
            )

            y += 196f
            drawDistributionBar(c, margin, y, pageWidth - margin * 2, 12f, data)
            y += 24f

            if (data.dailyBreakdown.isNotEmpty()) {
                c.drawRoundRect(RectF(margin, y, pageWidth - margin, y + 148f), 8f, 8f, cardBg)
                c.drawRoundRect(RectF(margin, y, pageWidth - margin, y + 148f), 8f, 8f, borderPaint)
                c.drawText("LÍNEA DE TIEMPO EVOLUTIVA", margin + 12f, y + 20f, sectionTitle)
                drawDailyBarChart(
                    canvas = c,
                    left = margin + 14f,
                    top = y + 34f,
                    width = pageWidth - margin * 2 - 28f,
                    height = 96f,
                    stats = data.dailyBreakdown,
                    labelPaint = mutedPaint
                )
                y += 160f
            }

            val firstConclusionBlock = if (data.conclusions.isNotEmpty()) {
                data.conclusions.take(4).joinToString("\n") { "• $it" }
            } else data.notes
            if (firstConclusionBlock.isNotBlank() && y < 740f) {
                val noteLines = wrapText(firstConclusionBlock, pageWidth - margin * 2 - 24f, bodyPaint)
                    .take(((770f - y) / 13f).toInt().coerceIn(1, 7))
                val boxH = 28f + noteLines.size * 13f
                c.drawRoundRect(RectF(margin, y, pageWidth - margin, y + boxH), 8f, 8f, cardBg)
                c.drawRoundRect(RectF(margin, y, pageWidth - margin, y + boxH), 8f, 8f, borderPaint)
                c.drawText("CONCLUSIONES ESTADÍSTICAS", margin + 12f, y + 18f, sectionTitle)
                noteLines.forEachIndexed { idx, line ->
                    c.drawText(line, margin + 12f, y + 34f + idx * 13f, bodyPaint)
                }
            }

            drawPdfFooter(c, pageWidth, pageHeight, margin, 1, totalPages, data.generatedAt, mutedPaint, borderPaint)
            doc.finishPage(coverPage)
            onProgress(1f / totalPages.toFloat())

            var currentPageNum = 2

            // ── TREATMENT IDENTIFICATION & TRACKING PAGES (MANDATORY TABLE) ──
            treatmentChunks.forEachIndexed { chunkIdx, chunk ->
                val trInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNum).create()
                val trPage = doc.startPage(trInfo)
                val trc = trPage.canvas
                val trSub = if (treatmentChunks.size > 1) {
                    "Identificación y seguimiento de tratamientos (${chunkIdx + 1}/${treatmentChunks.size})"
                } else {
                    "Identificación y seguimiento de tratamientos (${data.treatmentSummaries.size})"
                }
                drawPdfContinuationHeader(trc, pageWidth, margin, data, trSub, navyPaint, blueAccent, whiteTitle, whiteSub)
                var tryY = 74f
                trc.drawText("IDENTIFICACIÓN Y SEGUIMIENTO DE TRATAMIENTOS (${data.treatmentSummaries.size})", margin, tryY + 12f, sectionTitle)
                tryY += 22f

                trc.drawRect(margin, tryY, pageWidth - margin, tryY + 24f, navyPaint)
                val trHdrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 8.4f
                    isFakeBoldText = true
                }
                val trCols = floatArrayOf(margin + 6f, margin + 120f, margin + 276f, margin + 356f, margin + 448f)
                trc.drawText("Paciente", trCols[0], tryY + 15f, trHdrPaint)
                trc.drawText("Tratamiento", trCols[1], tryY + 15f, trHdrPaint)
                trc.drawText("Fecha de inicio", trCols[2], tryY + 15f, trHdrPaint)
                trc.drawText("Fecha de finalización", trCols[3], tryY + 15f, trHdrPaint)
                trc.drawText("Estado", trCols[4], tryY + 15f, trHdrPaint)
                tryY += 26f

                chunk.forEachIndexed { idx, ts ->
                    if (idx % 2 == 1) trc.drawRect(margin, tryY, pageWidth - margin, tryY + 26f, cardBg)
                    trc.drawText(fitText(ts.patientName, 110f, bodyPaint), trCols[0], tryY + 16f, bodyPaint)
                    trc.drawText(fitText(ts.treatmentName, 152f, boldBody), trCols[1], tryY + 16f, boldBody)
                    trc.drawText(fitText(ts.startDate, 76f, bodyPaint), trCols[2], tryY + 16f, bodyPaint)
                    trc.drawText(fitText(ts.endDate, 88f, bodyPaint), trCols[3], tryY + 16f, bodyPaint)
                    val stPaint = Paint(boldBody).apply { color = statusColorFor(ts.status) }
                    trc.drawText(fitText(ts.status, pageWidth - margin - trCols[4] - 4f, stPaint), trCols[4], tryY + 16f, stPaint)
                    trc.drawLine(margin, tryY + 26f, pageWidth - margin, tryY + 26f, borderPaint)
                    tryY += 27f
                }

                drawPdfFooter(trc, pageWidth, pageHeight, margin, currentPageNum, totalPages, data.generatedAt, mutedPaint, borderPaint)
                doc.finishPage(trPage)
                onProgress(currentPageNum.toFloat() / totalPages.toFloat())
                currentPageNum++
            }

            // ── CONSOLIDATED / INDIVIDUAL THERAPY PAGES (PAGINATED WITHOUT TRUNCATION) ──
            therapyChunks.forEachIndexed { chunkIdx, chunk ->
                val tInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNum).create()
                val tPage = doc.startPage(tInfo)
                val tc = tPage.canvas
                val sub = if (therapyChunks.size > 1) {
                    "Desglose clínico de terapias (${chunkIdx + 1}/${therapyChunks.size})"
                } else {
                    "Desglose clínico independiente de terapias (${data.therapySummaries.size})"
                }
                drawPdfContinuationHeader(tc, pageWidth, margin, data, sub, navyPaint, blueAccent, whiteTitle, whiteSub)
                var ty = 74f
                tc.drawText("RESUMEN CLÍNICO POR TERAPIA, HORARIOS, OBJETIVOS Y FINANZAS (${data.therapySummaries.size})", margin, ty + 12f, sectionTitle)
                ty += 20f
                chunk.forEach { ts ->
                    val blockStartY = ty
                    val contentLines = mutableListOf<String>()
                    contentLines += "Terapia: ${ts.therapyName} (${ts.therapyType}) · Estado: ${ts.statusLabel}"
                    contentLines += "Paciente: ${ts.patientName} · Profesional(es): ${ts.therapistName.ifBlank { "No asignado" }} · Centro: ${ts.centerName.ifBlank { "N/A" }}"
                    if (ts.scheduleSummary.isNotBlank()) {
                        contentLines += wrapText("Horarios: ${ts.scheduleSummary}", pageWidth - margin * 2 - 16f, bodyPaint).take(1).first()
                    }
                    contentLines += "Inicio: ${ts.startDate} · ${ts.endDateOrStatus} | Progreso: ${ts.progressLabel} (${ts.completedCount}/${ts.plannedCount}) | Ausencias: ${ts.missedCount} | Canc.: ${ts.cancelledCount}"
                    if (ts.objectives.isNotBlank()) {
                        contentLines += wrapText("Objetivos: ${ts.objectives}", pageWidth - margin * 2 - 16f, bodyPaint).take(2)
                    }
                    if (ts.evolutionSummary.isNotBlank()) {
                        contentLines += wrapText("Evolución: ${ts.evolutionSummary}", pageWidth - margin * 2 - 16f, bodyPaint).take(2)
                    }
                    if (ts.therapistNotesSummary.isNotBlank()) {
                        contentLines += wrapText("Observaciones terapeuta: ${ts.therapistNotesSummary}", pageWidth - margin * 2 - 16f, bodyPaint).take(2)
                    }
                    if (ts.costSummary.isNotBlank()) {
                        contentLines += "Finanzas: ${ts.costSummary}"
                    }
                    val boxH = 12f + contentLines.size * 12f
                    if (blockStartY + boxH <= 780f) {
                        tc.drawRoundRect(RectF(margin, blockStartY, pageWidth - margin, blockStartY + boxH), 6f, 6f, cardBg)
                        tc.drawRoundRect(RectF(margin, blockStartY, pageWidth - margin, blockStartY + boxH), 6f, 6f, borderPaint)
                        var lineY = blockStartY + 14f
                        contentLines.forEachIndexed { lIdx, txtLine ->
                            val paintToUse = if (lIdx == 0) boldBody else bodyPaint
                            tc.drawText(fitText(txtLine, pageWidth - margin * 2 - 16f, paintToUse), margin + 8f, lineY, paintToUse)
                            lineY += 12f
                        }
                        ty = blockStartY + boxH + 10f
                    }
                }
                drawPdfFooter(tc, pageWidth, pageHeight, margin, currentPageNum, totalPages, data.generatedAt, mutedPaint, borderPaint)
                doc.finishPage(tPage)
                onProgress(currentPageNum.toFloat() / totalPages.toFloat())
                currentPageNum++
            }

            if (hasAnalyticsPage) {
                val aInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNum).create()
                val aPage = doc.startPage(aInfo)
                val ac = aPage.canvas
                drawPdfContinuationHeader(ac, pageWidth, margin, data, "Resumen analítico, medicamentos, brechas y conclusiones", navyPaint, blueAccent, whiteTitle, whiteSub)

                var ay = 74f

                if (data.medicationSummaries.isNotEmpty() && ay < 620f) {
                    ac.drawText("RESUMEN HISTÓRICO DE MEDICAMENTOS (${data.medicationSummaries.size})", margin, ay + 12f, sectionTitle)
                    ay += 20f
                    ac.drawRect(margin, ay, pageWidth - margin, ay + 20f, navyPaint)
                    val mHdr = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 8f; isFakeBoldText = true }
                    val mCols = floatArrayOf(margin + 6f, margin + 116f, margin + 216f, margin + 356f, margin + 432f)
                    ac.drawText("Medicamento", mCols[0], ay + 13f, mHdr)
                    ac.drawText("Inicio / Estado", mCols[1], ay + 13f, mHdr)
                    ac.drawText("Dosis y horarios", mCols[2], ay + 13f, mHdr)
                    ac.drawText("Cumpl.", mCols[3], ay + 13f, mHdr)
                    ac.drawText("Rev./Stock", mCols[4], ay + 13f, mHdr)
                    ay += 21f

                    data.medicationSummaries.take(11).forEachIndexed { idx, ms ->
                        if (idx % 2 == 1) ac.drawRect(margin, ay, pageWidth - margin, ay + 22f, cardBg)
                        ac.drawText(fitText(ms.medicationName, 106f, boldBody), mCols[0], ay + 14f, boldBody)
                        ac.drawText(fitText("${ms.startDate} · ${ms.endDateOrStatus}", 96f, bodyPaint), mCols[1], ay + 14f, bodyPaint)
                        ac.drawText(fitText(ms.doseScheduleSummary.ifBlank { ms.frequency }, 136f, bodyPaint), mCols[2], ay + 14f, bodyPaint)
                        val compStr = "${ms.completedCount}/${ms.totalRecorded} (Om:${ms.missedCount})"
                        ac.drawText(fitText(compStr, 72f, bodyPaint), mCols[3], ay + 14f, bodyPaint)
                        ac.drawText(fitText("Rev:${ms.reversionsCount} · ${ms.currentStockLabel}", pageWidth - margin - mCols[4] - 4f, bodyPaint), mCols[4], ay + 14f, bodyPaint)
                        ac.drawLine(margin, ay + 22f, pageWidth - margin, ay + 22f, borderPaint)
                        ay += 23f
                    }
                    ay += 14f
                }

                if (data.gapPeriods.isNotEmpty() && ay < 640f) {
                    ac.drawText("PERÍODOS SIN REGISTROS DETECTADOS (${data.gapPeriods.size})", margin, ay + 12f, sectionTitle)
                    ay += 20f
                    data.gapPeriods.take(7).forEach { gap ->
                        if (ay < 700f) {
                            ac.drawText(
                                fitText("• ${gap.startDate} al ${gap.endDate}: ${gap.description}", pageWidth - margin * 2, bodyPaint),
                                margin + 6f, ay + 12f, bodyPaint
                            )
                            ay += 15f
                        }
                    }
                    ay += 12f
                }

                if (data.conclusions.isNotEmpty() && ay < 730f) {
                    ac.drawText("CONCLUSIONES BASADAS EN DATOS REALES", margin, ay + 12f, sectionTitle)
                    ay += 20f
                    data.conclusions.forEach { line ->
                        wrapText("• $line", pageWidth - margin * 2 - 12f, bodyPaint).forEach { wl ->
                            if (ay < 775f) {
                                ac.drawText(wl, margin + 6f, ay + 12f, bodyPaint)
                                ay += 14f
                            }
                        }
                    }
                }

                drawPdfFooter(ac, pageWidth, pageHeight, margin, currentPageNum, totalPages, data.generatedAt, mutedPaint, borderPaint)
                doc.finishPage(aPage)
                onProgress(currentPageNum.toFloat() / totalPages.toFloat())
                currentPageNum++
            }

            // ── DETAILED CHRONOLOGICAL TABLE PAGES ──
            for (pageIndex in 0 until detailPages) {
                val pInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNum).create()
                val page = doc.startPage(pInfo)
                val pc = page.canvas

                drawPdfContinuationHeader(pc, pageWidth, margin, data, "Historial cronológico completo (${data.rows.size} registros)", navyPaint, blueAccent, whiteTitle, whiteSub)

                var py = 74f
                pc.drawRect(margin, py, pageWidth - margin, py + 24f, navyPaint)
                val colHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 8f
                    isFakeBoldText = true
                }
                val cols = floatArrayOf(margin + 4f, margin + 68f, margin + 104f, margin + 162f, margin + 236f, margin + 356f, margin + 432f)
                pc.drawText("Fecha", cols[0], py + 15f, colHeaderPaint)
                pc.drawText("Hora", cols[1], py + 15f, colHeaderPaint)
                pc.drawText("Tipo", cols[2], py + 15f, colHeaderPaint)
                pc.drawText("Paciente", cols[3], py + 15f, colHeaderPaint)
                pc.drawText("Tratamiento / Med.", cols[4], py + 15f, colHeaderPaint)
                pc.drawText("Estado", cols[5], py + 15f, colHeaderPaint)
                pc.drawText("Responsable", cols[6], py + 15f, colHeaderPaint)
                py += 26f

                val fromIdx = pageIndex * rowsPerPage
                val toIdx = minOf(data.rows.size, fromIdx + rowsPerPage)
                val rowStep = if (hasObsRows) 36f else 28f
                val bgH = if (hasObsRows) 35f else 27f
                for (rIdx in fromIdx until toIdx) {
                    val row = data.rows[rIdx]
                    if ((rIdx - fromIdx) % 2 == 1) {
                        pc.drawRect(margin, py, pageWidth - margin, py + bgH, cardBg)
                    }
                    pc.drawText(fitText(row.date, 60f, bodyPaint), cols[0], py + 14f, bodyPaint)
                    pc.drawText(fitText(row.time, 33f, bodyPaint), cols[1], py + 14f, bodyPaint)
                    val typeColor = if (row.isRevision) 0xFFD97706.toInt() else CORP_MUTED
                    val typePaint = Paint(mutedPaint).apply { color = typeColor }
                    pc.drawText(fitText(row.entryType, 55f, typePaint), cols[2], py + 14f, typePaint)
                    pc.drawText(fitText(row.patient, 70f, bodyPaint), cols[3], py + 14f, bodyPaint)
                    val medStr = listOf(row.treatment, row.medication, row.doseDetail).filter { it.isNotBlank() }.joinToString(" · ")
                    pc.drawText(fitText(medStr, 116f, bodyPaint), cols[4], py + 14f, bodyPaint)
                    boldBody.color = statusColorFor(row.status)
                    pc.drawText(fitText(row.status, 72f, boldBody), cols[5], py + 14f, boldBody)
                    pc.drawText(fitText(row.responsible, pageWidth - margin - cols[6] - 4f, bodyPaint), cols[6], py + 14f, bodyPaint)
                    if (hasObsRows && row.observation.isNotBlank()) {
                        pc.drawText(
                            fitText("Detalle: ${row.observation}", pageWidth - margin * 2 - 12f, mutedPaint),
                            cols[0] + 2f,
                            py + 28f,
                            mutedPaint
                        )
                    }
                    pc.drawLine(margin, py + bgH, pageWidth - margin, py + bgH, borderPaint)
                    py += rowStep
                }

                drawPdfFooter(pc, pageWidth, pageHeight, margin, currentPageNum, totalPages, data.generatedAt, mutedPaint, borderPaint)
                doc.finishPage(page)
                onProgress(currentPageNum.toFloat() / totalPages.toFloat())
                currentPageNum++
            }

            // ── REVERSIONS & MODIFICATIONS PAGES ──
            for (revPageIndex in 0 until reversionPages) {
                val pInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNum).create()
                val page = doc.startPage(pInfo)
                val rc = page.canvas

                drawPdfContinuationHeader(rc, pageWidth, margin, data, "Incidencias, reversiones y cambios de programación (${data.reversionsAndModifications.size})", navyPaint, blueAccent, whiteTitle, whiteSub)

                var ry = 74f
                rc.drawRect(margin, ry, pageWidth - margin, ry + 24f, navyPaint)
                val rHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 8f; isFakeBoldText = true }
                val rCols = floatArrayOf(margin + 4f, margin + 68f, margin + 104f, margin + 188f, margin + 286f, margin + 432f)
                rc.drawText("Fecha", rCols[0], ry + 15f, rHeaderPaint)
                rc.drawText("Hora", rCols[1], ry + 15f, rHeaderPaint)
                rc.drawText("Tipo", rCols[2], ry + 15f, rHeaderPaint)
                rc.drawText("Concepto / Med.", rCols[3], ry + 15f, rHeaderPaint)
                rc.drawText("Cambio / Motivo", rCols[4], ry + 15f, rHeaderPaint)
                rc.drawText("Responsable", rCols[5], ry + 15f, rHeaderPaint)
                ry += 26f

                val fromIdx = revPageIndex * revRowsPerPage
                val toIdx = minOf(data.reversionsAndModifications.size, fromIdx + revRowsPerPage)
                for (i in fromIdx until toIdx) {
                    val ev = data.reversionsAndModifications[i]
                    if ((i - fromIdx) % 2 == 1) rc.drawRect(margin, ry, pageWidth - margin, ry + 29f, cardBg)
                    rc.drawText(fitText(ev.date, 60f, bodyPaint), rCols[0], ry + 17f, bodyPaint)
                    rc.drawText(fitText(ev.time, 33f, bodyPaint), rCols[1], ry + 17f, bodyPaint)
                    boldBody.color = if (ev.eventType.contains("Reversión", true)) DANGER_RED else 0xFFD97706.toInt()
                    rc.drawText(fitText(ev.eventType, 80f, boldBody), rCols[2], ry + 17f, boldBody)
                    rc.drawText(fitText(ev.entityName, 94f, bodyPaint), rCols[3], ry + 17f, bodyPaint)
                    val changeText = "${ev.previousState} -> ${ev.newState}" + if (ev.reasonOrDetail.isNotBlank()) " (${ev.reasonOrDetail})" else ""
                    rc.drawText(fitText(changeText, 142f, bodyPaint), rCols[4], ry + 17f, bodyPaint)
                    rc.drawText(fitText(ev.responsible, pageWidth - margin - rCols[5] - 4f, bodyPaint), rCols[5], ry + 17f, bodyPaint)
                    rc.drawLine(margin, ry + 29f, pageWidth - margin, ry + 29f, borderPaint)
                    ry += 30f
                }

                drawPdfFooter(rc, pageWidth, pageHeight, margin, currentPageNum, totalPages, data.generatedAt, mutedPaint, borderPaint)
                doc.finishPage(page)
                onProgress(currentPageNum.toFloat() / totalPages.toFloat())
                currentPageNum++
            }

            doc.writeTo(out)
        } finally {
            doc?.close()
            logoInnova?.recycle()
            logoMed?.recycle()
        }
    }

    private fun drawPdfContinuationHeader(
        canvas: Canvas,
        pageWidth: Int,
        margin: Float,
        data: ReportExportData,
        subtitle: String,
        navyPaint: Paint,
        blueAccent: Paint,
        whiteTitle: Paint,
        whiteSub: Paint
    ) {
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 58f, navyPaint)
        canvas.drawRect(0f, 56f, pageWidth.toFloat(), 58f, blueAccent)
        canvas.drawText("MEDFAMILY · INNOVATECH", margin, 21f, whiteSub)
        val savedSize = whiteTitle.textSize
        whiteTitle.textSize = 12.5f
        canvas.drawText(fitText("${data.title} — $subtitle", pageWidth - margin * 2, whiteTitle), margin, 42f, whiteTitle)
        whiteTitle.textSize = savedSize
    }

    private fun drawPdfFooter(
        canvas: Canvas,
        pageWidth: Int,
        pageHeight: Int,
        margin: Float,
        pageNum: Int,
        totalPages: Int,
        generatedAt: String,
        mutedPaint: Paint,
        borderPaint: Paint
    ) {
        val fy = pageHeight - 28f
        canvas.drawLine(margin, fy - 12f, pageWidth - margin, fy - 12f, borderPaint)
        canvas.drawText("MedFamily · Innovatech · Generado $generatedAt", margin, fy, mutedPaint)
        val pText = "Página $pageNum de $totalPages"
        val pW = mutedPaint.measureText(pText)
        canvas.drawText(pText, pageWidth - margin - pW, fy, mutedPaint)
    }

    private fun drawComplianceDonut(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        percent: Int,
        labelSize: Float = 36f,
        subSize: Float = 17f
    ) {
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = CORP_BORDER
            style = Paint.Style.STROKE
            strokeWidth = radius * 0.28f
        }
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when {
                percent >= 80 -> SUCCESS_GREEN
                percent >= 50 -> INFO_BLUE
                else -> DANGER_RED
            }
            style = Paint.Style.STROKE
            strokeWidth = radius * 0.28f
            strokeCap = Paint.Cap.ROUND
        }
        val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(oval, 0f, 360f, false, trackPaint)
        val sweep = (percent.coerceIn(0, 100) / 100f) * 360f
        if (sweep > 0f) {
            canvas.drawArc(oval, -90f, sweep, false, arcPaint)
        }
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = CORP_NAVY
            textSize = labelSize
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = CORP_MUTED
            textSize = subSize
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("${percent}%", cx, cy + (labelSize * 0.3f), numPaint)
        canvas.drawText("Cumplido", cx, cy + radius + subSize * 1.4f, lblPaint)
    }

    private fun drawDistributionBar(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        data: ReportExportData
    ) {
        val total = (data.completed + data.pending + data.missed).coerceAtLeast(1)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = CORP_BORDER
        canvas.drawRoundRect(RectF(x, y, x + w, y + h), h / 2f, h / 2f, p)

        var curX = x
        val segs = listOf(
            data.completed to SUCCESS_GREEN,
            data.pending to INFO_BLUE,
            data.missed to DANGER_RED
        )
        segs.forEach { (count, color) ->
            if (count > 0) {
                val segW = (count.toFloat() / total.toFloat()) * w
                p.color = color
                canvas.drawRect(curX, y, curX + segW, y + h, p)
                curX += segW
            }
        }
    }

    private fun drawDailyBarChart(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        stats: List<DailyReportStat>,
        labelPaint: Paint
    ) {
        if (stats.isEmpty()) return
        val shown = if (stats.size <= 14) {
            stats
        } else {
            val bucketSize = ceil(stats.size / 14.0).toInt().coerceAtLeast(1)
            stats.chunked(bucketSize).map { chunk ->
                DailyReportStat(
                    date = chunk.first().date,
                    label = chunk.first().label,
                    total = chunk.sumOf { it.total },
                    completed = chunk.sumOf { it.completed },
                    missed = chunk.sumOf { it.missed },
                    pending = chunk.sumOf { it.pending }
                )
            }
        }
        val maxVal = shown.maxOf { it.total.coerceAtLeast(it.completed + it.missed + it.pending) }.coerceAtLeast(1)
        val slotW = width / shown.size.toFloat()
        val barW = (slotW * 0.56f).coerceIn(8f, 34f)
        val baseline = top + height - 22f
        val maxBarH = (height - 32f).coerceAtLeast(24f)

        val compPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUCCESS_GREEN }
        val pendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INFO_BLUE }
        val missPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DANGER_RED }
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CORP_BORDER; strokeWidth = 1.5f }
        canvas.drawLine(left, baseline, left + width, baseline, axisPaint)

        val centeredLbl = Paint(labelPaint).apply { textAlign = Paint.Align.CENTER }
        shown.forEachIndexed { idx, stat ->
            val cx = left + slotW * idx + slotW / 2f
            val bx0 = cx - barW / 2f
            val bx1 = cx + barW / 2f
            var curY = baseline
            listOf(
                stat.completed to compPaint,
                stat.pending to pendPaint,
                stat.missed to missPaint
            ).forEach { (v, paint) ->
                if (v > 0) {
                    val segH = (v.toFloat() / maxVal.toFloat()) * maxBarH
                    canvas.drawRect(bx0, curY - segH, bx1, curY, paint)
                    curY -= segH
                }
            }
            canvas.drawText(stat.label.take(6), cx, baseline + 15f, centeredLbl)
        }
    }

    private fun statusColorFor(status: String): Int = when {
        status.contains("Tomado", ignoreCase = true) || status.contains("Complet", ignoreCase = true) -> SUCCESS_GREEN
        status.contains("Omit", ignoreCase = true) || status.contains("Cancel", ignoreCase = true) -> DANGER_RED
        status.contains("Suspend", ignoreCase = true) || status.contains("Pendient", ignoreCase = true) -> 0xFFD97706.toInt()
        else -> INFO_BLUE
    }

    internal fun fitText(text: String, maxWidthPx: Float, paint: Paint): String {
        if (paint.measureText(text) <= maxWidthPx) return text
        var end = text.length
        while (end > 3 && paint.measureText(text.substring(0, end) + "…") > maxWidthPx) {
            end--
        }
        return if (end <= 3) text.take(3) else text.substring(0, end) + "…"
    }

    private fun wrapText(text: String, maxWidthPx: Float, paint: Paint): List<String> {
        if (text.isBlank()) return emptyList()
        val lines = mutableListOf<String>()
        for (paragraph in text.split("\n")) {
            val words = paragraph.split(Regex("\\s+")).filter { it.isNotBlank() }
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidthPx) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) lines += current.toString()
                    current = StringBuilder(word)
                }
            }
            if (current.isNotEmpty()) lines += current.toString()
        }
        return lines
    }

    // ─── Pure String Builders (Excel XML, CSV, JSON, TXT) ──────────────────

    internal fun xmlEscape(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when {
                ch == '&' -> append("&amp;")
                ch == '<' -> append("&lt;")
                ch == '>' -> append("&gt;")
                ch == '"' -> append("&quot;")
                ch == '\'' -> append("&apos;")
                ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r' -> Unit
                else -> append(ch)
            }
        }
    }

    internal fun excelColName(colIndexZeroBased: Int): String {
        var idx = colIndexZeroBased
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.append(('A'.code + (idx % 26)).toChar())
            idx = (idx / 26) - 1
        }
        return sb.reverse().toString()
    }

    fun buildExcelXlsxBytes(data: ReportExportData): ByteArray {
        val baos = ByteArrayOutputStream()
        writeExcelXlsx(data, baos)
        return baos.toByteArray()
    }

    fun writeExcelXlsx(
        data: ReportExportData,
        out: OutputStream,
        onProgress: (Float) -> Unit = {}
    ) {
        val zip = ZipOutputStream(BufferedOutputStream(out))

        fun writeEntry(name: String, writerAction: (BufferedWriter) -> Unit) {
            zip.putNextEntry(ZipEntry(name))
            val w = BufferedWriter(OutputStreamWriter(zip, Charsets.UTF_8))
            writerAction(w)
            w.flush()
            zip.closeEntry()
        }

        fun writeStrCell(w: BufferedWriter, col: Int, row: Int, value: String, styleId: Int = 0) {
            val ref = "${excelColName(col)}$row"
            val stAttr = if (styleId > 0) """ s="$styleId"""" else ""
            w.append("""<c r="$ref" t="inlineStr"$stAttr><is><t>${xmlEscape(value)}</t></is></c>""")
        }

        fun writeNumCell(w: BufferedWriter, col: Int, row: Int, value: Number, styleId: Int = 0) {
            val ref = "${excelColName(col)}$row"
            val stAttr = if (styleId > 0) """ s="$styleId"""" else ""
            w.append("""<c r="$ref"$stAttr><v>$value</v></c>""")
        }

        // [Content_Types].xml
        writeEntry("[Content_Types].xml") { w ->
            w.append(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet3.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""
            )
        }

        // _rels/.rels
        writeEntry("_rels/.rels") { w ->
            w.append(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )
        }

        // xl/_rels/workbook.xml.rels
        writeEntry("xl/_rels/workbook.xml.rels") { w ->
            w.append(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet3.xml"/>
  <Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
            )
        }

        // xl/styles.xml (0=normal, 1=title bold, 2=header navy fill white bold, 3=bold)
        writeEntry("xl/styles.xml") { w ->
            w.append(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="4">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="14"/><color rgb="FF0F2942"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0F2942"/></patternFill></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="4">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="2" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
    <xf numFmtId="0" fontId="3" fillId="0" borderId="0" xfId="0" applyFont="1"/>
  </cellXfs>
</styleSheet>"""
            )
        }

        // xl/workbook.xml
        writeEntry("xl/workbook.xml") { w ->
            w.append(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Resumen" sheetId="1" r:id="rId1"/>
    <sheet name="Historial_Completo" sheetId="2" r:id="rId2"/>
    <sheet name="Reversiones_y_Cambios" sheetId="3" r:id="rId3"/>
  </sheets>
</workbook>"""
            )
        }

        // Sheet 1: Resumen
        onProgress(0.15f)
        writeEntry("xl/worksheets/sheet1.xml") { w ->
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            w.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            w.append("""<cols><col min="1" max="1" width="28" customWidth="1"/><col min="2" max="2" width="34" customWidth="1"/><col min="3" max="5" width="22" customWidth="1"/><col min="6" max="14" width="22" customWidth="1"/></cols>""")
            w.append("<sheetData>")
            var r = 1
            fun kvStr(k: String, v: String, styleK: Int = 3, styleV: Int = 0) {
                w.append("""<row r="$r">""")
                writeStrCell(w, 0, r, k, styleK)
                writeStrCell(w, 1, r, v, styleV)
                w.append("</row>")
                r++
            }
            fun kvNum(k: String, v: Number, styleK: Int = 0) {
                w.append("""<row r="$r">""")
                writeStrCell(w, 0, r, k, styleK)
                writeNumCell(w, 1, r, v, styleK)
                w.append("</row>")
                r++
            }

            w.append("""<row r="$r">"""); writeStrCell(w, 0, r, "MEDFAMILY · INNOVATECH", 1); w.append("</row>"); r++
            w.append("""<row r="$r">"""); writeStrCell(w, 0, r, data.title, 3); w.append("</row>"); r++
            if (data.reportSubtitle.isNotBlank()) kvStr("Subtítulo", data.reportSubtitle)
            kvStr("Módulo", data.module)
            kvStr("Modalidad", data.periodModality.ifBlank { "Reporte" })
            kvStr("Período", data.period)
            if (data.patientSummaryName.isNotBlank()) kvStr("Paciente", data.patientSummaryName)
            if (data.treatmentSummaryName.isNotBlank()) kvStr("Tratamiento / Alcance", data.treatmentSummaryName)
            if (data.treatmentStartDate.isNotBlank()) kvStr("Fecha de inicio", data.treatmentStartDate)
            if (data.treatmentEndDateOrStatus.isNotBlank()) kvStr("Fin / Estado", data.treatmentEndDateOrStatus)
            if (data.totalDurationLabel.isNotBlank()) kvStr("Duración total", data.totalDurationLabel)
            if (data.startDate.isNotBlank()) kvStr("Fecha inicial (ISO)", data.startDate)
            if (data.endDate.isNotBlank()) kvStr("Fecha final (ISO)", data.endDate)
            kvStr("Alcance", data.scope)
            kvStr("Filtros", data.filters)
            kvStr("Generado por", data.generatedBy.ifBlank { "MedFamily" })
            kvStr("Generado el", data.generatedAt)
            r++

            w.append("""<row r="$r">""")
            writeStrCell(w, 0, r, "Indicador estadístico", 2)
            writeStrCell(w, 1, r, "Valor", 2)
            w.append("</row>"); r++
            kvNum("Actividades / Tomas programadas", data.totalScheduled)
            kvNum("Completadas", data.completed)
            kvNum("Pendientes", data.pending)
            kvNum("Omitidas / Canceladas", data.missed)
            kvNum("Omitidas automáticas (24 h)", data.missedAuto)
            kvNum("Omitidas manuales", data.missedManual)
            kvNum("Fuera de horario", data.outOfSchedule)
            kvNum("Cumplimiento (%)", data.compliancePercent, 3)
            kvNum("Reversiones / Correcciones", data.reversionsCount)
            kvNum("Modificaciones / Cambios de programación", data.modificationsCount)
            kvNum("Total de registros exportados", data.rows.size, 3)

            if (data.treatmentSummaries.isNotEmpty()) {
                r++
                w.append("""<row r="$r">"""); writeStrCell(w, 0, r, "IDENTIFICACIÓN Y SEGUIMIENTO DE TRATAMIENTOS", 1); w.append("</row>"); r++
                val trHeaders = listOf("Paciente", "Tratamiento", "Fecha de inicio", "Fecha de finalización", "Estado")
                w.append("""<row r="$r">""")
                trHeaders.forEachIndexed { idx, h -> writeStrCell(w, idx, r, h, 2) }
                w.append("</row>"); r++
                data.treatmentSummaries.forEach { ts ->
                    w.append("""<row r="$r">""")
                    writeStrCell(w, 0, r, ts.patientName)
                    writeStrCell(w, 1, r, ts.treatmentName)
                    writeStrCell(w, 2, r, ts.startDate)
                    writeStrCell(w, 3, r, ts.endDate)
                    writeStrCell(w, 4, r, ts.status, 3)
                    w.append("</row>"); r++
                }
            }

            if (data.medicationSummaries.isNotEmpty()) {
                r++
                w.append("""<row r="$r">"""); writeStrCell(w, 0, r, "RESUMEN POR MEDICAMENTO", 1); w.append("</row>"); r++
                val mHeaders = listOf("Medicamento", "Origen / Tratamiento", "Inicio", "Fin / Estado", "Dosis y horarios", "Frecuencia", "Completadas/Total", "Reversiones / Stock")
                w.append("""<row r="$r">""")
                mHeaders.forEachIndexed { idx, h -> writeStrCell(w, idx, r, h, 2) }
                w.append("</row>"); r++
                data.medicationSummaries.forEach { ms ->
                    w.append("""<row r="$r">""")
                    writeStrCell(w, 0, r, ms.medicationName)
                    writeStrCell(w, 1, r, ms.sourceLabel)
                    writeStrCell(w, 2, r, ms.startDate)
                    writeStrCell(w, 3, r, ms.endDateOrStatus)
                    writeStrCell(w, 4, r, ms.doseScheduleSummary)
                    writeStrCell(w, 5, r, ms.frequency)
                    writeStrCell(w, 6, r, "${ms.completedCount}/${ms.totalRecorded} (Om:${ms.missedCount})")
                    writeStrCell(w, 7, r, "Rev:${ms.reversionsCount} · ${ms.currentStockLabel}")
                    w.append("</row>"); r++
                }
            }

            if (data.therapySummaries.isNotEmpty()) {
                r++
                w.append("""<row r="$r">"""); writeStrCell(w, 0, r, "RESUMEN CLÍNICO DE TERAPIAS, OBJETIVOS Y EVOLUCIÓN", 1); w.append("</row>"); r++
                val tHeaders = listOf(
                    "Terapia", "Tipo de terapia", "Paciente", "Terapeuta(s)", "Centro",
                    "Horarios", "Inicio", "Fin / Estado", "Progreso (%)", "Asist. / Ausenc. / Canc.",
                    "Objetivos terapéuticos", "Evolución y seguimiento", "Observaciones del terapeuta", "Finanzas"
                )
                w.append("""<row r="$r">""")
                tHeaders.forEachIndexed { idx, h -> writeStrCell(w, idx, r, h, 2) }
                w.append("</row>"); r++
                data.therapySummaries.forEach { ts ->
                    w.append("""<row r="$r">""")
                    writeStrCell(w, 0, r, ts.therapyName)
                    writeStrCell(w, 1, r, ts.therapyType)
                    writeStrCell(w, 2, r, ts.patientName)
                    writeStrCell(w, 3, r, ts.therapistName)
                    writeStrCell(w, 4, r, ts.centerName)
                    writeStrCell(w, 5, r, ts.scheduleSummary)
                    writeStrCell(w, 6, r, ts.startDate)
                    writeStrCell(w, 7, r, ts.endDateOrStatus)
                    writeStrCell(w, 8, r, ts.progressLabel)
                    writeStrCell(w, 9, r, "Realizadas:${ts.completedCount} | No real.:${ts.missedCount} | Canc.:${ts.cancelledCount} | Pend.:${ts.pendingCount}")
                    writeStrCell(w, 10, r, ts.objectives)
                    writeStrCell(w, 11, r, ts.evolutionSummary)
                    writeStrCell(w, 12, r, ts.therapistNotesSummary)
                    writeStrCell(w, 13, r, ts.costSummary)
                    w.append("</row>"); r++
                }
            }

            if (data.conclusions.isNotEmpty() || data.notes.isNotBlank()) {
                r++
                w.append("""<row r="$r">"""); writeStrCell(w, 0, r, "CONCLUSIONES ESTADÍSTICAS", 1); w.append("</row>"); r++
                val lines = if (data.conclusions.isNotEmpty()) data.conclusions else data.notes.lines().filter { it.isNotBlank() }
                lines.forEach { line -> kvStr("Conclusión", line, 0, 0) }
            }

            w.append("</sheetData></worksheet>")
        }

        // Sheet 2: Historial_Completo (all chronological records streamed)
        onProgress(0.35f)
        writeEntry("xl/worksheets/sheet2.xml") { w ->
            val treatmentMetaByKey = data.treatmentSummaries.associateBy {
                "${it.patientName.trim().lowercase(Locale.ROOT)}|${it.treatmentName.trim().lowercase(Locale.ROOT)}"
            }
            val treatmentMetaByName = data.treatmentSummaries.associateBy {
                it.treatmentName.trim().lowercase(Locale.ROOT)
            }
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            w.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            w.append("""<cols><col min="1" max="1" width="15" customWidth="1"/><col min="2" max="2" width="10" customWidth="1"/><col min="3" max="3" width="18" customWidth="1"/><col min="4" max="6" width="24" customWidth="1"/><col min="7" max="7" width="22" customWidth="1"/><col min="8" max="9" width="20" customWidth="1"/><col min="10" max="10" width="32" customWidth="1"/><col min="11" max="13" width="20" customWidth="1"/></cols>""")
            w.append("<sheetData>")
            val headers = listOf(
                "Fecha", "Hora", "Tipo de registro", "Paciente", "Tratamiento",
                "Medicamento / Concepto", "Dosis / Detalle", "Estado", "Responsable", "Observación",
                "Fecha inicio tratamiento", "Fecha fin tratamiento", "Estado del tratamiento"
            )
            w.append("""<row r="1">""")
            headers.forEachIndexed { idx, h -> writeStrCell(w, idx, 1, h, 2) }
            w.append("</row>")

            val totalRows = data.rows.size.coerceAtLeast(1)
            data.rows.forEachIndexed { index, row ->
                val trMeta = treatmentMetaByKey["${row.patient.trim().lowercase(Locale.ROOT)}|${row.treatment.trim().lowercase(Locale.ROOT)}"]
                    ?: treatmentMetaByName[row.treatment.trim().lowercase(Locale.ROOT)]
                val rowNum = index + 2
                w.append("""<row r="$rowNum">""")
                writeStrCell(w, 0, rowNum, row.date)
                writeStrCell(w, 1, rowNum, row.time)
                writeStrCell(w, 2, rowNum, row.entryType)
                writeStrCell(w, 3, rowNum, row.patient)
                writeStrCell(w, 4, rowNum, row.treatment)
                writeStrCell(w, 5, rowNum, row.medication)
                writeStrCell(w, 6, rowNum, row.doseDetail)
                writeStrCell(w, 7, rowNum, row.status)
                writeStrCell(w, 8, rowNum, row.responsible)
                writeStrCell(w, 9, rowNum, row.observation)
                writeStrCell(w, 10, rowNum, trMeta?.startDate.orEmpty())
                writeStrCell(w, 11, rowNum, trMeta?.endDate.orEmpty())
                writeStrCell(w, 12, rowNum, trMeta?.status.orEmpty())
                w.append("</row>")
                if (index % 250 == 0) {
                    onProgress(0.35f + 0.50f * (index.toFloat() / totalRows.toFloat()))
                }
            }
            w.append("</sheetData></worksheet>")
        }

        // Sheet 3: Reversiones_y_Cambios + Gap Periods
        onProgress(0.88f)
        writeEntry("xl/worksheets/sheet3.xml") { w ->
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            w.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            w.append("""<cols><col min="1" max="2" width="14" customWidth="1"/><col min="3" max="4" width="24" customWidth="1"/><col min="5" max="6" width="22" customWidth="1"/><col min="7" max="8" width="32" customWidth="1"/></cols>""")
            w.append("<sheetData>")
            var r = 1
            w.append("""<row r="$r">"""); writeStrCell(w, 0, r, "REVERSIONES, CORRECCIONES Y CAMBIOS DE PROGRAMACIÓN", 1); w.append("</row>"); r++
            val revHeaders = listOf("Fecha", "Hora", "Tipo", "Medicamento / Concepto", "Estado anterior", "Estado nuevo", "Responsable", "Detalle / Motivo")
            w.append("""<row r="$r">""")
            revHeaders.forEachIndexed { idx, h -> writeStrCell(w, idx, r, h, 2) }
            w.append("</row>"); r++

            if (data.reversionsAndModifications.isEmpty()) {
                w.append("""<row r="$r">"""); writeStrCell(w, 0, r, "Sin reversiones ni modificaciones registradas en el período."); w.append("</row>"); r++
            } else {
                data.reversionsAndModifications.forEach { ev ->
                    w.append("""<row r="$r">""")
                    writeStrCell(w, 0, r, ev.date)
                    writeStrCell(w, 1, r, ev.time)
                    writeStrCell(w, 2, r, ev.eventType)
                    writeStrCell(w, 3, r, ev.entityName)
                    writeStrCell(w, 4, r, ev.previousState)
                    writeStrCell(w, 5, r, ev.newState)
                    writeStrCell(w, 6, r, ev.responsible)
                    writeStrCell(w, 7, r, ev.reasonOrDetail)
                    w.append("</row>"); r++
                }
            }

            r++
            w.append("""<row r="$r">"""); writeStrCell(w, 0, r, "PERÍODOS SIN REGISTROS DETECTADOS", 1); w.append("</row>"); r++
            val gapHeaders = listOf("Desde", "Hasta", "Días sin registros", "Descripción")
            w.append("""<row r="$r">""")
            gapHeaders.forEachIndexed { idx, h -> writeStrCell(w, idx, r, h, 2) }
            w.append("</row>"); r++

            if (data.gapPeriods.isEmpty()) {
                w.append("""<row r="$r">"""); writeStrCell(w, 0, r, "Sin brechas significativas de registro en el intervalo."); w.append("</row>")
            } else {
                data.gapPeriods.forEach { g ->
                    w.append("""<row r="$r">""")
                    writeStrCell(w, 0, r, g.startDate)
                    writeStrCell(w, 1, r, g.endDate)
                    writeNumCell(w, 2, r, g.missingDays)
                    writeStrCell(w, 3, r, g.description)
                    w.append("</row>"); r++
                }
            }
            w.append("</sheetData></worksheet>")
        }

        zip.finish()
        zip.flush()
    }

    fun buildExcelXmlContent(data: ReportExportData): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<?mso-application progid="Excel.Sheet"?>""")
        sb.appendLine("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")
        sb.appendLine(""" <Styles>""")
        sb.appendLine("""  <Style ss:ID="Title"><Font ss:Bold="1" ss:Size="14" ss:Color="#0F2942"/></Style>""")
        sb.appendLine("""  <Style ss:ID="Header"><Font ss:Bold="1" ss:Color="#FFFFFF"/><Interior ss:Color="#0F2942" ss:Pattern="Solid"/></Style>""")
        sb.appendLine("""  <Style ss:ID="Bold"><Font ss:Bold="1"/></Style>""")
        sb.appendLine(""" </Styles>""")

        fun strCell(v: String, style: String = ""): String {
            val st = if (style.isNotBlank()) """ ss:StyleID="$style"""" else ""
            return """   <Cell$st><Data ss:Type="String">${xmlEscape(v)}</Data></Cell>"""
        }
        fun numCell(v: Number, style: String = ""): String {
            val st = if (style.isNotBlank()) """ ss:StyleID="$style"""" else ""
            return """   <Cell$st><Data ss:Type="Number">$v</Data></Cell>"""
        }

        // Worksheet 1: Resumen
        sb.appendLine(""" <Worksheet ss:Name="Resumen">""")
        sb.appendLine("""  <Table>""")
        sb.appendLine("""   <Row>${strCell("MEDFAMILY - INNOVATECH", "Title")}</Row>""")
        sb.appendLine("""   <Row>${strCell(data.title, "Bold")}</Row>""")
        sb.appendLine("""   <Row>${strCell("Módulo")}${strCell(data.module)}</Row>""")
        sb.appendLine("""   <Row>${strCell("Modalidad")}${strCell(data.periodModality.ifBlank { "Reporte" })}</Row>""")
        sb.appendLine("""   <Row>${strCell("Período")}${strCell(data.period)}</Row>""")
        if (data.startDate.isNotBlank()) sb.appendLine("""   <Row>${strCell("Fecha inicial (DESDE)")}${strCell(data.startDate)}</Row>""")
        if (data.endDate.isNotBlank()) sb.appendLine("""   <Row>${strCell("Fecha final (HASTA)")}${strCell(data.endDate)}</Row>""")
        sb.appendLine("""   <Row>${strCell("Alcance")}${strCell(data.scope)}</Row>""")
        sb.appendLine("""   <Row>${strCell("Filtros")}${strCell(data.filters)}</Row>""")
        sb.appendLine("""   <Row>${strCell("Generado")}${strCell(data.generatedAt)}</Row>""")
        sb.appendLine("""   <Row></Row>""")
        sb.appendLine("""   <Row>${strCell("Indicador", "Header")}${strCell("Valor", "Header")}</Row>""")
        sb.appendLine("""   <Row>${strCell("Tomas / actividades programadas")}${numCell(data.totalScheduled)}</Row>""")
        sb.appendLine("""   <Row>${strCell("Completadas")}${numCell(data.completed)}</Row>""")
        sb.appendLine("""   <Row>${strCell("Pendientes")}${numCell(data.pending)}</Row>""")
        sb.appendLine("""   <Row>${strCell("Omitidas")}${numCell(data.missed)}</Row>""")
        sb.appendLine("""   <Row>${strCell("Omitidas automáticas (24 h)")}${numCell(data.missedAuto)}</Row>""")
        sb.appendLine("""   <Row>${strCell("Omitidas manuales")}${numCell(data.missedManual)}</Row>""")
        sb.appendLine("""   <Row>${strCell("Fuera de horario")}${numCell(data.outOfSchedule)}</Row>""")
        sb.appendLine("""   <Row>${strCell("Cumplimiento (%)", "Bold")}${numCell(data.compliancePercent, "Bold")}</Row>""")
        sb.appendLine("""   <Row>${strCell("Reversiones")}${numCell(data.reversionsCount)}</Row>""")
        sb.appendLine("""   <Row>${strCell("Registros en detalle")}${numCell(data.rows.size)}</Row>""")
        if (data.notes.isNotBlank()) sb.appendLine("""   <Row>${strCell("Observaciones")}${strCell(data.notes)}</Row>""")
        if (data.treatmentSummaries.isNotEmpty()) {
            sb.appendLine("""   <Row></Row>""")
            sb.appendLine("""   <Row>${strCell("IDENTIFICACIÓN Y SEGUIMIENTO DE TRATAMIENTOS", "Title")}</Row>""")
            sb.appendLine("""   <Row>${listOf("Paciente", "Tratamiento", "Fecha de inicio", "Fecha de finalización", "Estado").joinToString("") { strCell(it, "Header") }}</Row>""")
            data.treatmentSummaries.forEach { ts ->
                sb.appendLine("""   <Row>${listOf(ts.patientName, ts.treatmentName, ts.startDate, ts.endDate, ts.status).joinToString("") { strCell(it) }}</Row>""")
            }
        }
        sb.appendLine("""  </Table>""")
        sb.appendLine(""" </Worksheet>""")

        // Worksheet 2: Detalle
        val xmlTrMetaByKey = data.treatmentSummaries.associateBy {
            "${it.patientName.trim().lowercase(Locale.ROOT)}|${it.treatmentName.trim().lowercase(Locale.ROOT)}"
        }
        val xmlTrMetaByName = data.treatmentSummaries.associateBy {
            it.treatmentName.trim().lowercase(Locale.ROOT)
        }
        sb.appendLine(""" <Worksheet ss:Name="Detalle">""")
        sb.appendLine("""  <Table>""")
        sb.appendLine("""   <Row>${listOf("Fecha", "Hora", "Tipo", "Paciente", "Tratamiento", "Medicamento / Concepto", "Dosis / Detalle", "Estado", "Responsable", "Observación", "Fecha inicio tratamiento", "Fecha fin tratamiento", "Estado del tratamiento").joinToString("") { strCell(it, "Header") }}</Row>""")
        data.rows.forEach { r ->
            val trMeta = xmlTrMetaByKey["${r.patient.trim().lowercase(Locale.ROOT)}|${r.treatment.trim().lowercase(Locale.ROOT)}"]
                ?: xmlTrMetaByName[r.treatment.trim().lowercase(Locale.ROOT)]
            sb.appendLine("""   <Row>${listOf(r.date, r.time, r.entryType, r.patient, r.treatment, r.medication, r.doseDetail, r.status, r.responsible, r.observation, trMeta?.startDate.orEmpty(), trMeta?.endDate.orEmpty(), trMeta?.status.orEmpty()).joinToString("") { strCell(it) }}</Row>""")
        }
        sb.appendLine("""  </Table>""")
        sb.appendLine(""" </Worksheet>""")
        sb.appendLine("""</Workbook>""")
        return sb.toString()
    }

    internal fun csv(value: String): String {
        val v = value.replace("\"", "\"\"")
        return "\"$v\""
    }

    fun buildCsvContent(data: ReportExportData): String = buildString {
        appendCsvTo(this, data)
    }

    fun appendCsvTo(out: Appendable, data: ReportExportData) {
        out.append("MEDFAMILY - ").append(csv(data.title)).append('\n')
        if (data.reportSubtitle.isNotBlank()) out.append("Modalidad,").append(csv(data.reportSubtitle)).append('\n')
        out.append("Empresa,").append(csv("INNOVATECH")).append('\n')
        out.append("Módulo,").append(csv(data.module)).append('\n')
        out.append("Período,").append(csv(data.period)).append('\n')
        if (data.patientSummaryName.isNotBlank()) out.append("Paciente,").append(csv(data.patientSummaryName)).append('\n')
        if (data.treatmentSummaryName.isNotBlank()) out.append("Tratamiento,").append(csv(data.treatmentSummaryName)).append('\n')
        if (data.totalDurationLabel.isNotBlank()) out.append("Duración,").append(csv(data.totalDurationLabel)).append('\n')
        if (data.startDate.isNotBlank()) out.append("Desde,").append(csv(data.startDate)).append('\n')
        if (data.endDate.isNotBlank()) out.append("Hasta,").append(csv(data.endDate)).append('\n')
        out.append("Alcance,").append(csv(data.scope)).append('\n')
        out.append("Filtros,").append(csv(data.filters)).append('\n')
        out.append("Generado,").append(csv(data.generatedAt)).append('\n')
        out.append('\n')
        out.append("Métrica,Valor\n")
        out.append("Programadas,${data.totalScheduled}\n")
        out.append("Completadas,${data.completed}\n")
        out.append("Pendientes,${data.pending}\n")
        out.append("Omitidas,${data.missed}\n")
        out.append("Omitidas automáticas (24 h),${data.missedAuto}\n")
        out.append("Omitidas manuales,${data.missedManual}\n")
        out.append("Fuera de horario,${data.outOfSchedule}\n")
        out.append("Cumplimiento (%),${data.compliancePercent}\n")
        out.append("Reversiones,${data.reversionsCount}\n")
        out.append("Modificaciones,${data.modificationsCount}\n")
        out.append("Registros incluidos,${data.rows.size}\n")
        if (data.notes.isNotBlank()) out.append("Observación,").append(csv(data.notes)).append('\n')
        if (data.treatmentSummaries.isNotEmpty()) {
            out.append('\n')
            out.append("Identificación y seguimiento de tratamientos\n")
            out.append("Paciente,Tratamiento,Fecha de inicio,Fecha de finalización,Estado\n")
            data.treatmentSummaries.forEach { ts ->
                out.append(listOf(ts.patientName, ts.treatmentName, ts.startDate, ts.endDate, ts.status).joinToString(",") { csv(it) })
                out.append('\n')
            }
        }
        out.append('\n')
        out.append("Fecha,Hora,Tipo,Paciente,Tratamiento,Medicamento,Dosis,Estado,Responsable,Observación\n")
        data.rows.forEach { r ->
            out.append(listOf(r.date, r.time, r.entryType, r.patient, r.treatment, r.medication, r.doseDetail, r.status, r.responsible, r.observation).joinToString(",") { csv(it) })
            out.append('\n')
        }
        if (data.therapySummaries.isNotEmpty()) {
            out.append('\n')
            out.append("Resumen clínico de terapias\n")
            out.append("Terapia,Tipo,Paciente,Terapeuta,Centro,Horarios,Inicio,Estado,Progreso,Realizadas,No realizadas,Canceladas,Objetivos,Evolución,Observaciones,Finanzas\n")
            data.therapySummaries.forEach { ts ->
                out.append(
                    listOf(
                        ts.therapyName, ts.therapyType, ts.patientName, ts.therapistName, ts.centerName,
                        ts.scheduleSummary, ts.startDate, ts.endDateOrStatus, ts.progressLabel,
                        ts.completedCount.toString(), ts.missedCount.toString(), ts.cancelledCount.toString(),
                        ts.objectives, ts.evolutionSummary, ts.therapistNotesSummary, ts.costSummary
                    ).joinToString(",") { csv(it) }
                )
                out.append('\n')
            }
        }
        if (data.reversionsAndModifications.isNotEmpty()) {
            out.append('\n')
            out.append("Reversiones y modificaciones\n")
            out.append("Fecha,Hora,Tipo,Concepto,Estado anterior,Estado nuevo,Responsable,Detalle\n")
            data.reversionsAndModifications.forEach { ev ->
                out.append(listOf(ev.date, ev.time, ev.eventType, ev.entityName, ev.previousState, ev.newState, ev.responsible, ev.reasonOrDetail).joinToString(",") { csv(it) })
                out.append('\n')
            }
        }
        if (data.gapPeriods.isNotEmpty()) {
            out.append('\n')
            out.append("Períodos sin registros\n")
            out.append("Desde,Hasta,Días sin registros,Descripción\n")
            data.gapPeriods.forEach { g ->
                out.append(listOf(g.startDate, g.endDate, g.missingDays.toString(), g.description).joinToString(",") { csv(it) })
                out.append('\n')
            }
        }
    }

    private fun writeCsv(data: ReportExportData, out: OutputStream) {
        out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        val writer = BufferedWriter(OutputStreamWriter(out, Charsets.UTF_8))
        appendCsvTo(writer, data)
        writer.flush()
    }

    internal fun jsonStr(value: String): String = buildString(value.length + 2) {
        append('"')
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append(String.format(Locale.US, "\\u%04x", ch.code)) else append(ch)
            }
        }
        append('"')
    }

    fun buildJsonContent(data: ReportExportData): String = buildString {
        appendJsonTo(this, data)
    }

    fun appendJsonTo(out: Appendable, data: ReportExportData) {
        out.append("{\n")
        out.append("""  "schemaVersion": "2.0",""").append('\n')
        out.append("""  "system": {""").append('\n')
        out.append("""    "application": "MedFamily",""").append('\n')
        out.append("""    "developer": "Innovatech",""").append('\n')
        out.append("""    "source": "Firebase / Local verified data"""").append('\n')
        out.append("""  },""").append('\n')
        out.append("""  "report": {""").append('\n')
        out.append("""    "title": ${jsonStr(data.title)},""").append('\n')
        out.append("""    "isFullHistory": ${data.isFullHistory},""").append('\n')
        out.append("""    "subtitle": ${jsonStr(data.reportSubtitle)},""").append('\n')
        out.append("""    "module": ${jsonStr(data.module)},""").append('\n')
        out.append("""    "periodModality": ${jsonStr(data.periodModality)},""").append('\n')
        out.append("""    "period": ${jsonStr(data.period)},""").append('\n')
        out.append("""    "startDate": ${jsonStr(data.startDate)},""").append('\n')
        out.append("""    "endDate": ${jsonStr(data.endDate)},""").append('\n')
        out.append("""    "patient": ${jsonStr(data.patientSummaryName)},""").append('\n')
        out.append("""    "treatment": ${jsonStr(data.treatmentSummaryName)},""").append('\n')
        out.append("""    "treatmentStartDate": ${jsonStr(data.treatmentStartDate)},""").append('\n')
        out.append("""    "treatmentEndDateOrStatus": ${jsonStr(data.treatmentEndDateOrStatus)},""").append('\n')
        out.append("""    "totalDurationLabel": ${jsonStr(data.totalDurationLabel)},""").append('\n')
        out.append("""    "scope": ${jsonStr(data.scope)},""").append('\n')
        out.append("""    "filters": ${jsonStr(data.filters)},""").append('\n')
        if (data.generatedBy.isNotBlank()) {
            out.append("""    "generatedBy": ${jsonStr(data.generatedBy)},""").append('\n')
        }
        out.append("""    "generatedAt": ${jsonStr(data.generatedAt)}""").append('\n')
        out.append("""  },""").append('\n')
        out.append("""  "summary": {""").append('\n')
        out.append("""    "totalScheduled": ${data.totalScheduled},""").append('\n')
        out.append("""    "completed": ${data.completed},""").append('\n')
        out.append("""    "pending": ${data.pending},""").append('\n')
        out.append("""    "missed": ${data.missed},""").append('\n')
        out.append("""    "missedAuto": ${data.missedAuto},""").append('\n')
        out.append("""    "missedManual": ${data.missedManual},""").append('\n')
        out.append("""    "outOfSchedule": ${data.outOfSchedule},""").append('\n')
        out.append("""    "compliancePercent": ${data.compliancePercent},""").append('\n')
        out.append("""    "reversionsCount": ${data.reversionsCount},""").append('\n')
        out.append("""    "modificationsCount": ${data.modificationsCount},""").append('\n')
        out.append("""    "totalRecords": ${data.rows.size}""").append('\n')
        out.append("""  },""").append('\n')
        if (data.notes.isNotBlank()) {
            out.append("""  "notes": ${jsonStr(data.notes)},""").append('\n')
        }
        out.append("""  "conclusions": [""").append('\n')
        data.conclusions.forEachIndexed { idx, line ->
            val comma = if (idx < data.conclusions.lastIndex) "," else ""
            out.append("    ").append(jsonStr(line)).append(comma).append('\n')
        }
        out.append("""  ],""").append('\n')
        out.append("""  "treatmentSummaries": [""").append('\n')
        data.treatmentSummaries.forEachIndexed { idx, ts ->
            val comma = if (idx < data.treatmentSummaries.lastIndex) "," else ""
            out.append("""    {"treatmentId": ${jsonStr(ts.treatmentId)}, "patient": ${jsonStr(ts.patientName)}, "treatment": ${jsonStr(ts.treatmentName)}, "startDate": ${jsonStr(ts.startDate)}, "endDate": ${jsonStr(ts.endDate)}, "status": ${jsonStr(ts.status)}}$comma""").append('\n')
        }
        out.append("""  ],""").append('\n')
        out.append("""  "medicationSummaries": [""").append('\n')
        data.medicationSummaries.forEachIndexed { idx, m ->
            val comma = if (idx < data.medicationSummaries.lastIndex) "," else ""
            out.append("""    {"medicationId": ${jsonStr(m.medicationId)}, "medicationName": ${jsonStr(m.medicationName)}, "sourceLabel": ${jsonStr(m.sourceLabel)}, "startDate": ${jsonStr(m.startDate)}, "endDateOrStatus": ${jsonStr(m.endDateOrStatus)}, "doseScheduleSummary": ${jsonStr(m.doseScheduleSummary)}, "frequency": ${jsonStr(m.frequency)}, "totalRecorded": ${m.totalRecorded}, "completedCount": ${m.completedCount}, "missedCount": ${m.missedCount}, "pendingCount": ${m.pendingCount}, "reversionsCount": ${m.reversionsCount}, "scheduleChangesCount": ${m.scheduleChangesCount}, "currentStock": ${jsonStr(m.currentStockLabel)}}$comma""").append('\n')
        }
        out.append("""  ],""").append('\n')
        out.append("""  "therapySummaries": [""").append('\n')
        data.therapySummaries.forEachIndexed { idx, ts ->
            val comma = if (idx < data.therapySummaries.lastIndex) "," else ""
            out.append("""    {"therapyId": ${jsonStr(ts.therapyId)}, "therapyName": ${jsonStr(ts.therapyName)}, "therapyType": ${jsonStr(ts.therapyType)}, "patientName": ${jsonStr(ts.patientName)}, "therapistName": ${jsonStr(ts.therapistName)}, "centerName": ${jsonStr(ts.centerName)}, "scheduleSummary": ${jsonStr(ts.scheduleSummary)}, "statusLabel": ${jsonStr(ts.statusLabel)}, "startDate": ${jsonStr(ts.startDate)}, "endDateOrStatus": ${jsonStr(ts.endDateOrStatus)}, "progressPercent": ${ts.progressPercent}, "progressLabel": ${jsonStr(ts.progressLabel)}, "completedCount": ${ts.completedCount}, "missedCount": ${ts.missedCount}, "cancelledCount": ${ts.cancelledCount}, "pendingCount": ${ts.pendingCount}, "objectives": ${jsonStr(ts.objectives)}, "evolutionSummary": ${jsonStr(ts.evolutionSummary)}, "therapistNotesSummary": ${jsonStr(ts.therapistNotesSummary)}, "costSummary": ${jsonStr(ts.costSummary)}}$comma""").append('\n')
        }
        out.append("""  ],""").append('\n')
        out.append("""  "reversionsAndModifications": [""").append('\n')
        data.reversionsAndModifications.forEachIndexed { idx, ev ->
            val comma = if (idx < data.reversionsAndModifications.lastIndex) "," else ""
            out.append("""    {"date": ${jsonStr(ev.date)}, "time": ${jsonStr(ev.time)}, "isoDate": ${jsonStr(ev.isoDate)}, "eventType": ${jsonStr(ev.eventType)}, "entityName": ${jsonStr(ev.entityName)}, "previousState": ${jsonStr(ev.previousState)}, "newState": ${jsonStr(ev.newState)}, "responsible": ${jsonStr(ev.responsible)}, "reasonOrDetail": ${jsonStr(ev.reasonOrDetail)}, "source": ${jsonStr(ev.source)}}$comma""").append('\n')
        }
        out.append("""  ],""").append('\n')
        out.append("""  "gapPeriods": [""").append('\n')
        data.gapPeriods.forEachIndexed { idx, g ->
            val comma = if (idx < data.gapPeriods.lastIndex) "," else ""
            out.append("""    {"startDate": ${jsonStr(g.startDate)}, "endDate": ${jsonStr(g.endDate)}, "missingDays": ${g.missingDays}, "description": ${jsonStr(g.description)}}$comma""").append('\n')
        }
        out.append("""  ],""").append('\n')
        out.append("""  "dailyBreakdown": [""").append('\n')
        data.dailyBreakdown.forEachIndexed { idx, d ->
            val comma = if (idx < data.dailyBreakdown.lastIndex) "," else ""
            out.append("""    {"date": ${jsonStr(d.date)}, "label": ${jsonStr(d.label)}, "total": ${d.total}, "completed": ${d.completed}, "missed": ${d.missed}, "pending": ${d.pending}}$comma""").append('\n')
        }
        out.append("""  ],""").append('\n')
        out.append("""  "rows": [""").append('\n')
        data.rows.forEachIndexed { idx, r ->
            val comma = if (idx < data.rows.lastIndex) "," else ""
            out.append("""    {"date": ${jsonStr(r.date)}, "isoDate": ${jsonStr(r.isoDate)}, "time": ${jsonStr(r.time)}, "entryType": ${jsonStr(r.entryType)}, "isRevision": ${r.isRevision}, "patient": ${jsonStr(r.patient)}, "treatment": ${jsonStr(r.treatment)}, "medication": ${jsonStr(r.medication)}, "doseDetail": ${jsonStr(r.doseDetail)}, "status": ${jsonStr(r.status)}, "responsible": ${jsonStr(r.responsible)}, "observation": ${jsonStr(r.observation)}}$comma""").append('\n')
        }
        out.append("""  ]""").append('\n')
        out.append("}")
    }

    private fun writeJson(data: ReportExportData, out: OutputStream) {
        val writer = BufferedWriter(OutputStreamWriter(out, Charsets.UTF_8))
        appendJsonTo(writer, data)
        writer.flush()
    }

    fun buildTxtContent(data: ReportExportData): String = buildString {
        appendTxtTo(this, data)
    }

    fun appendTxtTo(out: Appendable, data: ReportExportData) {
        val barFilled = ((data.compliancePercent.coerceIn(0, 100) / 100.0) * 20).toInt()
        val barGauge = "█".repeat(barFilled) + "░".repeat(20 - barFilled)
        out.append("========================================================================\n")
        out.append("                     MEDFAMILY  |  INNOVATECH                           \n")
        out.append("           SISTEMA DE SEGUIMIENTO DE SALUD FAMILIAR                     \n")
        if (data.reportSubtitle.isNotBlank()) {
            out.append("             ").append(data.reportSubtitle).append('\n')
        }
        out.append("========================================================================\n")
        out.append("REPORTE     : ${data.title}\n")
        out.append("MÓDULO      : ${data.module}\n")
        out.append("PERÍODO     : ${data.period}\n")
        if (data.patientSummaryName.isNotBlank()) out.append("PACIENTE    : ${data.patientSummaryName}\n")
        if (data.treatmentSummaryName.isNotBlank()) out.append("TRATAMIENTO : ${data.treatmentSummaryName}\n")
        if (data.treatmentStartDate.isNotBlank()) out.append("INICIO      : ${data.treatmentStartDate}\n")
        if (data.treatmentEndDateOrStatus.isNotBlank()) out.append("FIN / ESTADO: ${data.treatmentEndDateOrStatus}\n")
        if (data.totalDurationLabel.isNotBlank()) out.append("DURACIÓN    : ${data.totalDurationLabel}\n")
        if (data.startDate.isNotBlank() && data.endDate.isNotBlank()) {
            out.append("INTERVALO   : Desde ${DateTimeUtils.formatDateDisplay(data.startDate)} hasta ${DateTimeUtils.formatDateDisplay(data.endDate)}\n")
        }
        if (data.scope.isNotBlank()) out.append("ALCANCE     : ${data.scope}\n")
        if (data.filters.isNotBlank()) out.append("FILTROS     : ${data.filters}\n")
        if (data.generatedBy.isNotBlank()) out.append("GENERADO POR: ${data.generatedBy}\n")
        out.append("FECHA GEN.  : ${data.generatedAt}\n")
        out.append("------------------------------------------------------------------------\n\n")
        out.append("RESUMEN EJECUTIVO Y ESTADÍSTICAS GENERALES\n")
        out.append("  Cumplimiento general   : [$barGauge] ${data.compliancePercent}%\n")
        out.append("  Actividades program.   : ${data.totalScheduled}\n")
        out.append("  Completadas            : ${data.completed}\n")
        out.append("  Pendientes             : ${data.pending}\n")
        out.append("  Omitidas / Canceladas  : ${data.missed}\n")
        out.append("    - Automáticas (24 h) : ${data.missedAuto}\n")
        out.append("    - Manuales           : ${data.missedManual}\n")
        out.append("  Fuera de horario       : ${data.outOfSchedule}\n")
        out.append("  Reversiones/Correcciones: ${data.reversionsCount}\n")
        out.append("  Cambios/Modificaciones : ${data.modificationsCount}\n")
        out.append("  Total de registros     : ${data.rows.size}\n")

        if (data.treatmentSummaries.isNotEmpty()) {
            val patW = maxOf(18, data.treatmentSummaries.maxOf { it.patientName.length })
            val trW = maxOf(20, data.treatmentSummaries.maxOf { it.treatmentName.length })
            val stW = maxOf(10, data.treatmentSummaries.maxOf { it.status.length })
            out.append("\nIDENTIFICACIÓN Y SEGUIMIENTO DE TRATAMIENTOS (${data.treatmentSummaries.size})\n")
            out.append("-".repeat(maxOf(72, patW + trW + 38 + stW))).append('\n')
            out.append(
                "  " + "Paciente".padEnd(patW) + " | " +
                    "Tratamiento".padEnd(trW) + " | " +
                    "Fecha inicio".padEnd(12) + " | " +
                    "Finalización".padEnd(13) + " | " +
                    "Estado".padEnd(stW)
            ).append('\n')
            out.append("  " + "-".repeat(maxOf(70, patW + trW + 36 + stW))).append('\n')
            data.treatmentSummaries.forEach { ts ->
                out.append(
                    "  " + ts.patientName.padEnd(patW) + " | " +
                        ts.treatmentName.padEnd(trW) + " | " +
                        ts.startDate.padEnd(12) + " | " +
                        ts.endDate.padEnd(13) + " | " +
                        ts.status.padEnd(stW)
                ).append('\n')
            }
        }

        if (data.medicationSummaries.isNotEmpty()) {
            out.append("\nRESUMEN HISTÓRICO DE MEDICAMENTOS\n")
            data.medicationSummaries.forEach { m ->
                out.append("  • ${m.medicationName} (${m.sourceLabel}) | Inicio: ${m.startDate} | Estado: ${m.endDateOrStatus}\n")
                out.append("    Dosis/Horario: ${m.doseScheduleSummary.ifBlank { m.frequency }} | Completadas: ${m.completedCount}/${m.totalRecorded} | Omitidas: ${m.missedCount} | Rev.: ${m.reversionsCount} | Stock: ${m.currentStockLabel}\n")
            }
        }

        if (data.therapySummaries.isNotEmpty()) {
            out.append("\nRESUMEN CLÍNICO DE TERAPIAS, OBJETIVOS Y EVOLUCIÓN\n")
            data.therapySummaries.forEach { ts ->
                out.append("  • ${ts.therapyName} (${ts.therapyType}) | Paciente: ${ts.patientName} | Terapeuta(s): ${ts.therapistName.ifBlank { "N/A" }} | ${ts.endDateOrStatus}\n")
                if (ts.scheduleSummary.isNotBlank()) out.append("    Horarios     : ${ts.scheduleSummary}\n")
                out.append("    Progreso: ${ts.progressLabel} (${ts.completedCount}/${ts.plannedCount} activas) | Ausencias: ${ts.missedCount} | Canceladas: ${ts.cancelledCount}\n")
                if (ts.objectives.isNotBlank()) out.append("    Objetivos    : ${ts.objectives}\n")
                if (ts.evolutionSummary.isNotBlank()) out.append("    Evolución    : ${ts.evolutionSummary}\n")
                if (ts.therapistNotesSummary.isNotBlank()) out.append("    Observaciones: ${ts.therapistNotesSummary}\n")
                if (ts.costSummary.isNotBlank()) out.append("    Finanzas     : ${ts.costSummary}\n")
            }
        }

        if (data.gapPeriods.isNotEmpty()) {
            out.append("\nPERÍODOS SIN REGISTROS DETECTADOS (${data.gapPeriods.size})\n")
            data.gapPeriods.forEach { g ->
                out.append("  • ${g.startDate} al ${g.endDate} (${g.missingDays} días): ${g.description}\n")
            }
        }

        val concLines = if (data.conclusions.isNotEmpty()) data.conclusions else data.notes.lines().filter { it.isNotBlank() }
        if (concLines.isNotEmpty()) {
            out.append("\nCONCLUSIONES ESTADÍSTICAS Y NOTAS\n")
            concLines.forEach { out.append("  • $it\n") }
        }

        if (data.reversionsAndModifications.isNotEmpty()) {
            out.append("\n------------------------------------------------------------------------\n")
            out.append("INCIDENCIAS, REVERSIONES Y MODIFICACIONES (${data.reversionsAndModifications.size})\n")
            out.append("------------------------------------------------------------------------\n")
            data.reversionsAndModifications.forEach { ev ->
                out.append("  ${ev.date} ${ev.time} | ${ev.eventType} | ${ev.entityName} | ${ev.previousState} -> ${ev.newState} | Resp: ${ev.responsible}\n")
                if (ev.reasonOrDetail.isNotBlank()) out.append("    Detalle: ${ev.reasonOrDetail}\n")
            }
        }

        out.append("\n------------------------------------------------------------------------\n")
        out.append("DETALLE CRONOLÓGICO DE REGISTROS (MÁS ANTIGUO AL MÁS RECIENTE)\n")
        out.append("------------------------------------------------------------------------\n")
        out.append(String.format(Locale.US, "%-13s | %-6s | %-16s | %-15s | %-22s | %-16s | %-14s", "Fecha", "Hora", "Tipo", "Paciente", "Tratamiento/Med.", "Estado", "Responsable")).append('\n')
        out.append("-".repeat(116)).append('\n')
        if (data.rows.isEmpty()) {
            out.append("  (Sin registros detallados en el período seleccionado)\n")
        } else {
            data.rows.forEach { r ->
                val item = listOf(r.treatment, r.medication, r.doseDetail).filter { it.isNotBlank() }.joinToString(" / ")
                out.append(
                    String.format(
                        Locale.US,
                        "%-13s | %-6s | %-16s | %-15s | %-22s | %-16s | %-14s",
                        r.date.take(13),
                        r.time.take(6),
                        r.entryType.take(16),
                        r.patient.take(15),
                        item.take(22),
                        r.status.take(16),
                        r.responsible.take(14)
                    )
                ).append('\n')
                if (r.observation.isNotBlank()) {
                    out.append("    Obs: ${r.observation}\n")
                }
            }
        }
        out.append("\n========================================================================\n")
        out.append("Generado por MedFamily (Innovatech) · Datos reales verificados del sistema\n")
        out.append("========================================================================\n")
    }

    private fun writeTxt(data: ReportExportData, out: OutputStream) {
        val writer = BufferedWriter(OutputStreamWriter(out, Charsets.UTF_8))
        appendTxtTo(writer, data)
        writer.flush()
    }
}
