package com.feliz.medfamilia.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import com.feliz.medfamilia.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GeneratedExportArtifact(
    val format: MedicalExportFormat,
    val title: String,
    val subtitle: String,
    val baseFileName: String,
    val files: List<File>,
    val textPreview: String? = null
) {
    val pageCount: Int get() = files.size.coerceAtLeast(1)
}

/**
 * Motor unificado de renderizado paginado (PDF vectorial seleccionable, PNG multipágina de alta
 * resolución, JSON UTF-8 y TXT estructurado) con el logotipo oficial MedFamily v1.0.
 */
object MedicalDocumentRenderer {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val PNG_SCALE = 2.2f // 1309 x 1852 px aprox. legible para compartir e imprimir
    private const val MARGIN = 30f
    private const val HEADER_H = 92f
    private const val FOOTER_Y = 816f
    private const val MAX_CONTENT_Y = 786f

    // Paleta clara de alta legibilidad para tema claro/oscuro e impresión
    private const val NAVY = 0xFF0F2942.toInt()
    private const val TEAL = 0xFF0F766E.toInt()
    private const val TEAL_SOFT = 0xFFE6F4F1.toInt()
    private const val BLUE = 0xFF1D4ED8.toInt()
    private const val BLUE_SOFT = 0xFFEFF6FF.toInt()
    private const val SURFACE_LIGHT = 0xFFF8FAFC.toInt()
    private const val LOGO_CREAM_BG = 0xFFFAF8F4.toInt()
    private const val BORDER = 0xFFD9E2EC.toInt()
    private const val TEXT_PRIMARY = 0xFF102A43.toInt()
    private const val TEXT_MUTED = 0xFF486581.toInt()
    private const val AMBER_SOFT = 0xFFFEF3C7.toInt()
    private const val AMBER_DARK = 0xFF92400E.toInt()
    private const val GREEN_SOFT = 0xFFDCFCE7.toInt()
    private const val GREEN_DARK = 0xFF166534.toInt()
    private const val RED_SOFT = 0xFFFEE2E2.toInt()
    private const val RED_DARK = 0xFF991B1B.toInt()

    private const val TEMP_DIR_NAME = "shared_reports"
    private const val TEMP_MAX_AGE_MS = 12L * 60L * 60L * 1000L

    fun cleanupTempExports(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, TEMP_DIR_NAME)
            if (!dir.exists()) return
            val cutoff = System.currentTimeMillis() - TEMP_MAX_AGE_MS
            dir.listFiles()?.forEach { f ->
                if (f.lastModified() < cutoff) f.delete()
            }
        }
    }

    suspend fun generateTreatmentsToCache(
        context: Context,
        doc: TreatmentExportDocument,
        format: MedicalExportFormat,
        onProgress: (Float) -> Unit = {}
    ): Result<GeneratedExportArtifact> = withContext(Dispatchers.IO) {
        runCatching {
            cleanupTempExports(context)
            onProgress(0.1f)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val baseName = "MedFamily_Tratamientos_${stamp}"
            val cacheDir = File(context.cacheDir, TEMP_DIR_NAME).apply { if (!exists()) mkdirs() }

            when (format) {
                MedicalExportFormat.JSON -> {
                    val content = MedicalExportFormatter.buildTreatmentJson(doc)
                    val outFile = File(cacheDir, "$baseName.json")
                    BufferedWriter(OutputStreamWriter(FileOutputStream(outFile), Charsets.UTF_8)).use { it.write(content) }
                    onProgress(1f)
                    GeneratedExportArtifact(format, doc.title, doc.scopeLabel, "$baseName.json", listOf(outFile), content)
                }
                MedicalExportFormat.TXT -> {
                    val content = MedicalExportFormatter.buildTreatmentTxt(doc)
                    val outFile = File(cacheDir, "$baseName.txt")
                    BufferedWriter(OutputStreamWriter(FileOutputStream(outFile), Charsets.UTF_8)).use { it.write(content) }
                    onProgress(1f)
                    GeneratedExportArtifact(format, doc.title, doc.scopeLabel, "$baseName.txt", listOf(outFile), content)
                }
                MedicalExportFormat.CSV -> {
                    val content = MedicalExportFormatter.buildTreatmentCsv(doc)
                    val outFile = File(cacheDir, "$baseName.csv")
                    FileOutputStream(outFile).use { fos ->
                        // BOM UTF-8 para compatibilidad directa de acentos y eñes en Excel
                        fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                        BufferedWriter(OutputStreamWriter(fos, Charsets.UTF_8)).use { it.write(content) }
                    }
                    onProgress(1f)
                    GeneratedExportArtifact(format, doc.title, doc.scopeLabel, "$baseName.csv", listOf(outFile), content)
                }
                MedicalExportFormat.XLSX -> {
                    val outFile = File(cacheDir, "$baseName.xlsx")
                    FileOutputStream(outFile).use { fos ->
                        MedicalExportFormatter.writeTreatmentXlsx(doc, fos, onProgress)
                    }
                    onProgress(1f)
                    GeneratedExportArtifact(
                        format = format,
                        title = doc.title,
                        subtitle = "Libro Excel con ${MedicalExportFormatter.TREATMENT_XLSX_SHEETS.size} hojas independientes",
                        baseFileName = "$baseName.xlsx",
                        files = listOf(outFile),
                        textPreview = null
                    )
                }
                MedicalExportFormat.PDF, MedicalExportFormat.PNG -> {
                    val layout = buildTreatmentLayoutPages(doc, includeCoverPage = (format == MedicalExportFormat.PDF))
                    onProgress(0.45f)
                    renderLayoutArtifact(
                        context = context,
                        layout = layout,
                        format = format,
                        cacheDir = cacheDir,
                        baseName = baseName,
                        docTitle = doc.title,
                        scopeLabel = doc.scopeLabel,
                        generatedDisplay = doc.generatedAtDisplay,
                        appVersion = doc.appVersion,
                        patientBanner = doc.patientFilterSummary,
                        onProgress = onProgress
                    )
                }
            }
        }
    }

    suspend fun generateHistoryToCache(
        context: Context,
        doc: MedicalHistoryExportDocument,
        format: MedicalExportFormat,
        onProgress: (Float) -> Unit = {}
    ): Result<GeneratedExportArtifact> = withContext(Dispatchers.IO) {
        runCatching {
            cleanupTempExports(context)
            onProgress(0.1f)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val baseName = "MedFamily_HistorialMedico_${stamp}"
            val cacheDir = File(context.cacheDir, TEMP_DIR_NAME).apply { if (!exists()) mkdirs() }

            when (format) {
                MedicalExportFormat.JSON -> {
                    val content = MedicalExportFormatter.buildHistoryJson(doc)
                    val outFile = File(cacheDir, "$baseName.json")
                    BufferedWriter(OutputStreamWriter(FileOutputStream(outFile), Charsets.UTF_8)).use { it.write(content) }
                    onProgress(1f)
                    GeneratedExportArtifact(format, doc.title, doc.scopeLabel, "$baseName.json", listOf(outFile), content)
                }
                MedicalExportFormat.TXT -> {
                    val content = MedicalExportFormatter.buildHistoryTxt(doc)
                    val outFile = File(cacheDir, "$baseName.txt")
                    BufferedWriter(OutputStreamWriter(FileOutputStream(outFile), Charsets.UTF_8)).use { it.write(content) }
                    onProgress(1f)
                    GeneratedExportArtifact(format, doc.title, doc.scopeLabel, "$baseName.txt", listOf(outFile), content)
                }
                MedicalExportFormat.CSV -> {
                    val content = MedicalExportFormatter.buildHistoryCsv(doc)
                    val outFile = File(cacheDir, "$baseName.csv")
                    FileOutputStream(outFile).use { fos ->
                        fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                        BufferedWriter(OutputStreamWriter(fos, Charsets.UTF_8)).use { it.write(content) }
                    }
                    onProgress(1f)
                    GeneratedExportArtifact(format, doc.title, doc.scopeLabel, "$baseName.csv", listOf(outFile), content)
                }
                MedicalExportFormat.XLSX -> {
                    val outFile = File(cacheDir, "$baseName.xlsx")
                    FileOutputStream(outFile).use { fos ->
                        MedicalExportFormatter.writeHistoryXlsx(doc, fos, onProgress)
                    }
                    onProgress(1f)
                    GeneratedExportArtifact(format, doc.title, doc.scopeLabel, "$baseName.xlsx", listOf(outFile), null)
                }
                MedicalExportFormat.PDF, MedicalExportFormat.PNG -> {
                    val layout = buildHistoryLayoutPages(doc)
                    onProgress(0.45f)
                    val patSummary = doc.patients.joinToString(", ") { it.nombre }.ifBlank { doc.scopeLabel }
                    renderLayoutArtifact(
                        context = context,
                        layout = layout,
                        format = format,
                        cacheDir = cacheDir,
                        baseName = baseName,
                        docTitle = doc.title,
                        scopeLabel = "${doc.scopeLabel} · ${doc.periodLabel}",
                        generatedDisplay = doc.generatedAtDisplay,
                        appVersion = doc.appVersion,
                        patientBanner = "Paciente(s): $patSummary",
                        onProgress = onProgress
                    )
                }
            }
        }
    }

    /**
     * Renderiza vistas previas bitmap de cada página desde un PDF o desde archivos PNG generados.
     */
    suspend fun loadPreviewBitmaps(artifact: GeneratedExportArtifact): List<Bitmap> = withContext(Dispatchers.IO) {
        when (artifact.format) {
            MedicalExportFormat.PNG -> {
                artifact.files.mapNotNull { file ->
                    runCatching { android.graphics.BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                }
            }
            MedicalExportFormat.PDF -> {
                val pdfFile = artifact.files.firstOrNull() ?: return@withContext emptyList()
                renderPdfToPreviewBitmaps(pdfFile)
            }
            else -> emptyList()
        }
    }

    private fun renderPdfToPreviewBitmaps(pdfFile: File): List<Bitmap> {
        val out = mutableListOf<Bitmap>()
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        try {
            pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            val count = renderer.pageCount
            for (i in 0 until count) {
                renderer.openPage(i).use { page ->
                    val w = (page.width * 2).coerceIn(595, 1300)
                    val h = (page.height * 2).coerceIn(842, 1850)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val c = Canvas(bmp)
                    c.drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    out.add(bmp)
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
        }
        return out
    }

    /**
     * Guarda en Descargas/MedFamily únicamente después de confirmación explícita del usuario.
     */
    suspend fun saveArtifactToDownloads(
        context: Context,
        artifact: GeneratedExportArtifact,
        selectedPageIndex: Int? = null
    ): Result<List<ExportOutputResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val targets = if (selectedPageIndex != null && selectedPageIndex in artifact.files.indices) {
                listOf(artifact.files[selectedPageIndex])
            } else {
                artifact.files
            }
            require(targets.isNotEmpty()) { "No hay archivos generados para guardar." }
            targets.map { srcFile ->
                val uriStr = ReportExporter.saveToDownloads(
                    context = context,
                    fileName = srcFile.name,
                    mimeType = artifact.format.mimeType
                ) { out ->
                    srcFile.inputStream().use { input -> input.copyTo(out) }
                    out.flush()
                }
                ExportOutputResult(
                    fileName = srcFile.name,
                    message = "Guardado en Descargas/MedFamily: ${srcFile.name}",
                    uriString = uriStr
                )
            }
        }
    }

    /**
     * Crea el Intent nativo de compartición Android usando FileProvider (solo lectura temporal).
     */
    fun createShareChooserIntent(
        context: Context,
        artifact: GeneratedExportArtifact,
        selectedPageIndex: Int? = null
    ): Intent {
        val targets = if (selectedPageIndex != null && selectedPageIndex in artifact.files.indices) {
            listOf(artifact.files[selectedPageIndex])
        } else {
            artifact.files
        }
        val uris = ArrayList<Uri>(targets.size)
        targets.forEach { file ->
            uris.add(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
        }
        val textBody = buildString {
            appendLine("MedFamily · INNOVATECH")
            appendLine(artifact.title)
            appendLine(artifact.subtitle)
            if (uris.size > 1) appendLine("Documento adjunto en ${uris.size} páginas (${artifact.format.label}).")
        }.trim()

        val sendIntent = if (uris.size <= 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = artifact.format.mimeType
                putExtra(Intent.EXTRA_STREAM, uris.first())
                putExtra(Intent.EXTRA_SUBJECT, "MedFamily - ${artifact.title}")
                putExtra(Intent.EXTRA_TEXT, textBody)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = artifact.format.mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_SUBJECT, "MedFamily - ${artifact.title}")
                putExtra(Intent.EXTRA_TEXT, textBody)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        return Intent.createChooser(sendIntent, "Compartir documento médico (${artifact.format.label})").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    // ==================== RENDERIZADO PDF & PNG MULTIPÁGINA ====================

    private fun renderLayoutArtifact(
        context: Context,
        layout: PagedDocumentLayout,
        format: MedicalExportFormat,
        cacheDir: File,
        baseName: String,
        docTitle: String,
        scopeLabel: String,
        generatedDisplay: String,
        appVersion: String,
        patientBanner: String,
        onProgress: (Float) -> Unit
    ): GeneratedExportArtifact {
        val totalPages = layout.pages.size.coerceAtLeast(1)
        val targetLogoPx = if (format == MedicalExportFormat.PNG) 148 else 68
        val logoMedFamily = ReportExporter.loadScaledLogo(context, R.drawable.ic_logo, targetLogoPx)
            ?: ReportExporter.loadScaledLogo(context, R.drawable.ic_logo_v1_0, targetLogoPx)
            ?: throw IllegalStateException("No se pudo cargar el logotipo oficial de MedFamily.")
        val logoInnovatech = ReportExporter.loadScaledLogo(context, R.drawable.ic_innovatech_logo, targetLogoPx)

        try {
            if (format == MedicalExportFormat.PDF) {
                val outFile = File(cacheDir, "$baseName.pdf")
                val pdfDoc = PdfDocument()
                try {
                    layout.pages.forEachIndexed { idx, ops ->
                        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, idx + 1).create()
                        val page = pdfDoc.startPage(pageInfo)
                        drawPageChrome(
                            canvas = page.canvas,
                            logoMed = logoMedFamily,
                            logoInnova = logoInnovatech,
                            docTitle = docTitle,
                            scopeLabel = scopeLabel,
                            patientBanner = patientBanner,
                            generatedDisplay = generatedDisplay,
                            appVersion = appVersion,
                            pageNum = idx + 1,
                            totalPages = totalPages
                        )
                        ops.forEach { drawOp -> drawOp(page.canvas) }
                        pdfDoc.finishPage(page)
                        onProgress(0.45f + 0.50f * ((idx + 1).toFloat() / totalPages.toFloat()))
                    }
                    FileOutputStream(outFile).use { pdfDoc.writeTo(it) }
                } finally {
                    pdfDoc.close()
                }
                onProgress(1f)
                return GeneratedExportArtifact(format, docTitle, scopeLabel, outFile.name, listOf(outFile), null)
            } else {
                val pngFiles = mutableListOf<File>()
                val pxW = (PAGE_W * PNG_SCALE).toInt()
                val pxH = (PAGE_H * PNG_SCALE).toInt()
                layout.pages.forEachIndexed { idx, ops ->
                    val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
                    try {
                        val canvas = Canvas(bmp)
                        canvas.drawColor(Color.WHITE)
                        canvas.save()
                        canvas.scale(PNG_SCALE, PNG_SCALE)
                        drawPageChrome(
                            canvas = canvas,
                            logoMed = logoMedFamily,
                            logoInnova = logoInnovatech,
                            docTitle = docTitle,
                            scopeLabel = scopeLabel,
                            patientBanner = patientBanner,
                            generatedDisplay = generatedDisplay,
                            appVersion = appVersion,
                            pageNum = idx + 1,
                            totalPages = totalPages
                        )
                        ops.forEach { drawOp -> drawOp(canvas) }
                        canvas.restore()

                        val suffix = if (totalPages == 1) "" else String.format(Locale.US, "_pag_%02d_de_%02d", idx + 1, totalPages)
                        val file = File(cacheDir, "${baseName}${suffix}.png")
                        FileOutputStream(file).use { out ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                            out.flush()
                        }
                        pngFiles.add(file)
                    } finally {
                        bmp.recycle()
                    }
                    onProgress(0.45f + 0.50f * ((idx + 1).toFloat() / totalPages.toFloat()))
                }
                onProgress(1f)
                return GeneratedExportArtifact(format, docTitle, scopeLabel, "${baseName}.png", pngFiles, null)
            }
        } finally {
            runCatching { logoMedFamily.recycle() }
            runCatching { logoInnovatech?.recycle() }
        }
    }

    private fun drawPageChrome(
        canvas: Canvas,
        logoMed: Bitmap,
        logoInnova: Bitmap?,
        docTitle: String,
        scopeLabel: String,
        patientBanner: String,
        generatedDisplay: String,
        appVersion: String,
        pageNum: Int,
        totalPages: Int
    ) {
        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SURFACE_LIGHT }
        val accentBand = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEAL }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        val creamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = LOGO_CREAM_BG }
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEAL
            textSize = 8.5f
            isFakeBoldText = true
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NAVY
            textSize = 14.5f
            isFakeBoldText = true
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_MUTED
            textSize = 8.4f
        }
        val metaBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_PRIMARY
            textSize = 8.6f
            isFakeBoldText = true
        }

        // Encabezado claro imprimible
        canvas.drawRect(0f, 0f, PAGE_W.toFloat(), HEADER_H, headerBg)
        canvas.drawRect(0f, HEADER_H - 3f, PAGE_W.toFloat(), HEADER_H, accentBand)

        // Logotipo oficial MedFamily (izquierda) y logotipo INNOVATECH (derecha)
        val boxSize = 62f
        val boxLeft = MARGIN
        val boxTop = (HEADER_H - 3f - boxSize) / 2f
        val logoBox = RectF(boxLeft, boxTop, boxLeft + boxSize, boxTop + boxSize)
        canvas.drawRoundRect(logoBox, 8f, 8f, creamPaint)
        canvas.drawRoundRect(logoBox, 8f, 8f, borderPaint)

        val innerPad = 3f
        val dstSize = boxSize - innerPad * 2f
        val logoDst = RectF(
            boxLeft + innerPad,
            boxTop + innerPad,
            boxLeft + innerPad + dstSize,
            boxTop + innerPad + dstSize
        )
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(logoMed, null, logoDst, bmpPaint)

        var rightLimit = PAGE_W - MARGIN
        if (logoInnova != null) {
            val iBoxSize = 54f
            val iLeft = PAGE_W - MARGIN - iBoxSize
            val iTop = (HEADER_H - 3f - iBoxSize) / 2f
            val iBox = RectF(iLeft, iTop, iLeft + iBoxSize, iTop + iBoxSize)
            canvas.drawRoundRect(iBox, 8f, 8f, creamPaint)
            canvas.drawRoundRect(iBox, 8f, 8f, borderPaint)
            val iDst = RectF(iLeft + 4f, iTop + 4f, iLeft + iBoxSize - 4f, iTop + iBoxSize - 4f)
            canvas.drawBitmap(logoInnova, null, iDst, bmpPaint)
            rightLimit = iLeft - 10f
        }

        val textX = boxLeft + boxSize + 12f
        val maxTextW = (rightLimit - textX).coerceAtLeast(160f)
        canvas.drawText("MEDFAMILY · INNOVATECH", textX, 23f, brandPaint)
        canvas.drawText(fitSingleLine(docTitle, maxTextW, titlePaint), textX, 41f, titlePaint)
        canvas.drawText(fitSingleLine(patientBanner.ifBlank { scopeLabel }, maxTextW, metaBold), textX, 56f, metaBold)
        canvas.drawText(
            fitSingleLine("$scopeLabel · Generado: $generatedDisplay", maxTextW, metaPaint),
            textX,
            71f,
            metaPaint
        )

        // Pie de página
        canvas.drawLine(MARGIN, FOOTER_Y - 12f, PAGE_W - MARGIN, FOOTER_Y - 12f, borderPaint)
        canvas.drawText("MedFamily v$appVersion · INNOVATECH · Documento médico confidencial", MARGIN, FOOTER_Y, metaPaint)
        val pageLbl = "Página $pageNum de $totalPages"
        canvas.drawText(pageLbl, PAGE_W - MARGIN - metaPaint.measureText(pageLbl), FOOTER_Y, metaPaint)
    }

    // ==================== MOTOR DE LAYOUT PAGINADO ====================

    private class PagedDocumentLayout {
        val pages: MutableList<MutableList<(Canvas) -> Unit>> = mutableListOf(mutableListOf())
        var y: Float = HEADER_H + 14f
        val contentWidth: Float = PAGE_W - MARGIN * 2f

        fun newPage() {
            pages.add(mutableListOf())
            y = HEADER_H + 14f
        }

        fun ensureSpace(height: Float) {
            if (y + height > MAX_CONTENT_Y && y > HEADER_H + 20f) {
                newPage()
            }
        }

        fun addOp(op: (Canvas) -> Unit) {
            pages.last().add(op)
        }

        fun addSpacer(h: Float) {
            y += h
        }
    }

    private fun buildTreatmentLayoutPages(doc: TreatmentExportDocument, includeCoverPage: Boolean = false): PagedDocumentLayout {
        val layout = PagedDocumentLayout()
        val pCoverBig = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NAVY; textSize = 20f; isFakeBoldText = true }
        val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NAVY; textSize = 11.5f; isFakeBoldText = true }
        val pSubTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEAL; textSize = 9.5f; isFakeBoldText = true }
        val pBody = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_PRIMARY; textSize = 8.6f }
        val pBold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_PRIMARY; textSize = 8.6f; isFakeBoldText = true }
        val pMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textSize = 7.9f }
        val pKpiNum = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NAVY; textSize = 18f; isFakeBoldText = true }
        val pTableHead = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 7.8f; isFakeBoldText = true }

        val totalMeds = doc.treatments.sumOf { it.medications.size }
        val archivedMeds = doc.treatments.sumOf { tr -> tr.medications.count { it.archived } }
        val activeTreatments = doc.treatments.count { it.estado.equals("Activo", true) }

        if (includeCoverPage) {
            // Portada profesional PDF con resumen ejecutivo e identificación de paciente(s)
            val cy0 = layout.y + 18f
            layout.addOp { c ->
                val band = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEAL_SOFT }
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER; style = Paint.Style.STROKE; strokeWidth = 1f }
                val coverRect = RectF(MARGIN, cy0, PAGE_W - MARGIN, cy0 + 190f)
                c.drawRoundRect(coverRect, 12f, 12f, band)
                c.drawRoundRect(coverRect, 12f, 12f, stroke)

                c.drawText("MEDFAMILY · INNOVATECH", MARGIN + 20f, cy0 + 36f, pSubTitle)
                c.drawText(fitSingleLine("INFORME OFICIAL DE TRATAMIENTOS", layout.contentWidth - 40f, pCoverBig), MARGIN + 20f, cy0 + 68f, pCoverBig)
                c.drawText(fitSingleLine(doc.title, layout.contentWidth - 40f, pTitle), MARGIN + 20f, cy0 + 96f, pTitle)
                c.drawText(fitSingleLine(doc.subtitle, layout.contentWidth - 40f, pBody), MARGIN + 20f, cy0 + 116f, pBody)
                c.drawText(fitSingleLine("Alcance: ${doc.scopeLabel} · Modo: ${if (doc.options.summaryOnly) "Solo resumen" else "Información completa"}", layout.contentWidth - 40f, pMuted), MARGIN + 20f, cy0 + 140f, pMuted)
                c.drawText(fitSingleLine("Generado por: ${doc.generatedByName} · ${doc.generatedAtDisplay}", layout.contentWidth - 40f, pMuted), MARGIN + 20f, cy0 + 158f, pMuted)
                c.drawText(fitSingleLine("ID documento: ${doc.documentId.take(12)} · MedFamily v${doc.appVersion}", layout.contentWidth - 40f, pMuted), MARGIN + 20f, cy0 + 174f, pMuted)
            }

            val patBoxY = cy0 + 216f
            val uniquePatients = doc.treatments.map {
                val bday = if (it.patientBirthDate.isNotBlank()) " (Nac.: ${it.patientBirthDate})" else ""
                "${it.patientName.ifBlank { "No asignado" }}$bday"
            }.distinct()
            val patLines = wrapText(uniquePatients.joinToString(", "), layout.contentWidth - 40f, pBody)
            val patBoxH = 54f + patLines.size * 12f
            layout.addOp { c ->
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SURFACE_LIGHT }
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER; style = Paint.Style.STROKE; strokeWidth = 0.9f }
                val r = RectF(MARGIN, patBoxY, PAGE_W - MARGIN, patBoxY + patBoxH)
                c.drawRoundRect(r, 10f, 10f, bg)
                c.drawRoundRect(r, 10f, 10f, stroke)
                c.drawText("IDENTIFICACIÓN DEL PACIENTE Y ALCANCE", MARGIN + 16f, patBoxY + 22f, pSubTitle)
                var ly = patBoxY + 42f
                patLines.forEach { ln -> c.drawText(ln, MARGIN + 16f, ly, pBold); ly += 12f }
            }

            val kpiY = patBoxY + patBoxH + 22f
            val kpis = listOf(
                "Tratamientos" to "${doc.treatments.size}",
                "Activos" to "$activeTreatments",
                "Medicamentos" to "$totalMeds",
                "Arch./Elim." to "$archivedMeds",
                "Administraciones" to if (doc.options.summaryOnly || !doc.options.includeAdministrationHistory) "Omitido" else "${doc.administrations.size}",
                "Evolución / Rev." to if (doc.options.summaryOnly) "Omitido" else "${doc.reversionsAndEvolution.size}"
            )
            val colW = (layout.contentWidth - 20f) / 3f
            layout.addOp { c ->
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BLUE_SOFT }
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER; style = Paint.Style.STROKE; strokeWidth = 0.8f }
                kpis.forEachIndexed { i, (label, value) ->
                    val col = i % 3
                    val row = i / 3
                    val x0 = MARGIN + col * (colW + 10f)
                    val y0 = kpiY + row * 68f
                    val r = RectF(x0, y0, x0 + colW, y0 + 58f)
                    c.drawRoundRect(r, 9f, 9f, bg)
                    c.drawRoundRect(r, 9f, 9f, stroke)
                    c.drawText(value, x0 + 12f, y0 + 29f, pKpiNum)
                    c.drawText(label, x0 + 12f, y0 + 46f, pMuted)
                }
            }

            val optY = kpiY + 158f
            layout.addOp { c ->
                c.drawText("CONTENIDO INCLUIDO", MARGIN, optY, pSubTitle)
                val items = listOf(
                    "• Historial de administraciones: ${if (!doc.options.summaryOnly && doc.options.includeAdministrationHistory) "Sí" else "No"}",
                    "• Reversiones y modificaciones: ${if (!doc.options.summaryOnly && doc.options.includeReversions) "Sí" else "No"}",
                    "• Observaciones e incidencias: ${if (doc.options.includeObservations) "Sí" else "No"}",
                    "• Información del profesional: ${if (doc.options.includeProfessionalInfo) "Sí" else "No"}",
                    "• Información financiera: ${if (doc.options.includeFinancialInfo) "Sí" else "No"}",
                    "• Trazabilidad de medicamentos archivados/eliminados: Preservada"
                )
                var oy = optY + 18f
                items.forEach { ln -> c.drawText(ln, MARGIN + 6f, oy, pBody); oy += 14f }
            }
            layout.newPage()
        } else {
            // Tarjetas KPI visuales para PNG multipágina
            val kpiStats = listOf(
                "Tratamientos" to "${doc.treatments.size}",
                "Activos" to "$activeTreatments",
                "Medicamentos" to "$totalMeds",
                "Toma/Hist." to "${doc.administrations.size}"
            )
            val cardW = (layout.contentWidth - 24f) / 4f
            val ky = layout.y
            layout.addOp { c ->
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEAL_SOFT }
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER; style = Paint.Style.STROKE; strokeWidth = 0.8f }
                kpiStats.forEachIndexed { idx, (lbl, v) ->
                    val x0 = MARGIN + idx * (cardW + 8f)
                    val r = RectF(x0, ky, x0 + cardW, ky + 48f)
                    c.drawRoundRect(r, 8f, 8f, bg)
                    c.drawRoundRect(r, 8f, 8f, stroke)
                    c.drawText(v, x0 + 10f, ky + 25f, pKpiNum)
                    c.drawText(lbl, x0 + 10f, ky + 39f, pMuted)
                }
            }
            layout.addSpacer(56f)
        }

        doc.treatments.forEachIndexed { tIdx, tr ->
            // Bloque encabezado de cada tratamiento
            val notesLines = buildList {
                if (tr.description.isNotBlank()) addAll(wrapText("Descripción: ${tr.description}", layout.contentWidth - 20f, pBody))
                if (tr.notas.isNotBlank()) addAll(wrapText("Observaciones: ${tr.notas}", layout.contentWidth - 20f, pBody))
                if (tr.suspendReason.isNotBlank()) addAll(wrapText("Motivo suspensión: ${tr.suspendReason}", layout.contentWidth - 20f, pBody))
                if (tr.finalizationReason.isNotBlank()) addAll(wrapText("Motivo finalización: ${tr.finalizationReason}", layout.contentWidth - 20f, pBody))
                if (tr.financialSummary.isNotBlank()) addAll(wrapText("Finanzas: ${tr.financialSummary}", layout.contentWidth - 20f, pBody))
            }
            val metaLines = 4 + notesLines.size
            val headerBlockH = 30f + metaLines * 11.5f + 10f
            layout.ensureSpace(headerBlockH)

            val by = layout.y
            layout.addOp { c ->
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SURFACE_LIGHT }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER; style = Paint.Style.STROKE; strokeWidth = 0.9f }
                val r = RectF(MARGIN, by, PAGE_W - MARGIN, by + headerBlockH)
                c.drawRoundRect(r, 8f, 8f, bg)
                c.drawRoundRect(r, 8f, 8f, border)

                c.drawText(
                    fitSingleLine("${tIdx + 1}. ${tr.nombre.ifBlank { "Tratamiento" }}", layout.contentWidth - 110f, pTitle),
                    MARGIN + 10f,
                    by + 18f,
                    pTitle
                )
                drawStatusPill(c, PAGE_W - MARGIN - 10f, by + 7f, tr.estado)

                var ly = by + 33f
                val endDisplay = tr.fechaFin.ifBlank { tr.completedDate.ifBlank { "En curso / sin fecha de finalización" } }
                val birthTxt = if (tr.patientBirthDate.isNotBlank()) " · Nac.: ${tr.patientBirthDate}" else ""
                c.drawText(
                    fitSingleLine("Paciente: ${tr.patientName.ifBlank { "No asignado" }}$birthTxt · Familia: ${tr.familyName.ifBlank { "Personal" }}", layout.contentWidth - 20f, pBold),
                    MARGIN + 10f,
                    ly,
                    pBold
                )
                ly += 11.5f
                c.drawText(
                    fitSingleLine("Creación: ${tr.createdAtDisplay.ifBlank { "—" }} · Inicio: ${tr.fechaInicio.ifBlank { "—" }} · Fin: $endDisplay", layout.contentWidth - 20f, pBody),
                    MARGIN + 10f,
                    ly,
                    pBody
                )
                ly += 11.5f
                c.drawText(
                    fitSingleLine("Dur. calendario: ${tr.duracionCalendario.ifBlank { "—" }} · Dur. efectiva: ${tr.duracionEfectiva.ifBlank { "—" }} · Susp.: ${tr.tiempoSuspensionAcumulado.ifBlank { "0 días" }}", layout.contentWidth - 20f, pBody),
                    MARGIN + 10f,
                    ly,
                    pBody
                )
                ly += 11.5f
                val profMembers = listOfNotNull(
                    tr.creatorName.takeIf { it.isNotBlank() }?.let { "Creador: $it" },
                    tr.responsibleProfessional.takeIf { it.isNotBlank() }?.let { "Prof.: $it" },
                    tr.assignedMemberNames.takeIf { it.isNotEmpty() }?.let { "Resp.: ${it.joinToString(", ")}" }
                ).joinToString(" · ").ifBlank { "Seguimiento familiar MedFamily" }
                c.drawText(fitSingleLine(profMembers, layout.contentWidth - 20f, pMuted), MARGIN + 10f, ly, pMuted)
                ly += 12.5f
                notesLines.forEach { nl ->
                    c.drawText(nl, MARGIN + 10f, ly, pBody)
                    ly += 11.2f
                }
            }
            layout.addSpacer(headerBlockH + 8f)

            if (tr.medications.isEmpty()) {
                layout.ensureSpace(22f)
                val ey = layout.y
                layout.addOp { c -> c.drawText("Sin medicamentos asociados a este tratamiento.", MARGIN + 6f, ey + 12f, pMuted) }
                layout.addSpacer(22f)
            } else {
                // Tabla de medicamentos
                val medColW = floatArrayOf(120f, 92f, 95f, 118f, 110f) // = 535f (PAGE_W 595 - 60 = 535)
                val medHeaders = listOf("Medicamento", "Presentación/Unid.", "Dosis / Frec.", "Modalidad", "Horarios / Días")
                drawTableHeader(layout, medColW, medHeaders, pTableHead)

                tr.medications.forEachIndexed { mIdx, m ->
                    val statusTag = if (m.archived || !m.estadoMedicamento.equals("Activo", true)) "\n[${m.estadoMedicamento}]" else ""
                    val concTxt = if (m.concentracion.isNotBlank()) "\n${m.concentracion}" else ""
                    val col1 = wrapText("${m.nombre}$statusTag$concTxt", medColW[0] - 8f, pBold)
                    val routeTxt = if (m.viaAdministracion.isNotBlank()) "\nVía: ${m.viaAdministracion}" else ""
                    val col2 = wrapText("${m.presentacion}\n(${m.unidadMedida})$routeTxt", medColW[1] - 8f, pBody)
                    val datesTxt = if (m.fechaInicio.isNotBlank()) "\n${m.fechaInicio}→${m.fechaFin.ifBlank { "En curso" }}" else ""
                    val col3 = wrapText("${ExportPermissionGuard.formatQuantity(m.dosisPrescrita)} ${m.unidadMedida}\n${m.frecuencia.ifBlank { "Según plan" }}$datesTxt", medColW[2] - 8f, pBody)
                    val col4 = wrapText("${m.modalityLabel}\nPlan v${m.planVersion}", medColW[3] - 8f, pBody)
                    val schStr = buildString {
                        if (m.schedules.isNotEmpty()) {
                            append(m.schedules.joinToString(", ") { "${it.hora} (${ExportPermissionGuard.formatQuantity(it.dosis)})" })
                        }
                        if (m.daysOfWeekLabels.isNotEmpty()) {
                            if (isNotEmpty()) append("\n")
                            append(m.daysOfWeekLabels.joinToString(", "))
                        }
                        if (isEmpty()) append("Ver detalle abajo")
                    }
                    val col5 = wrapText(schStr, medColW[4] - 8f, pBody)
                    val lineCount = maxOf(col1.size, col2.size, col3.size, col4.size, col5.size)
                    val rowH = (lineCount * 10.5f + 10f).coerceAtLeast(24f)

                    if (layout.y + rowH > MAX_CONTENT_Y) {
                        layout.newPage()
                        drawTableHeader(layout, medColW, medHeaders, pTableHead)
                    }
                    drawTableRow(layout, medColW, listOf(col1, col2, col3, col4, col5), rowH, mIdx % 2 == 1, listOf(pBold, pBody, pBody, pBody, pBody))
                }
                layout.addSpacer(6f)

                // Sub-tablas de fases progresivas, calendarios personalizados y PRN
                tr.medications.forEach { m ->
                    if (m.phases.isNotEmpty()) {
                        layout.ensureSpace(34f)
                        val pyTitle = layout.y
                        layout.addOp { c ->
                            c.drawText("Fases y dosis progresivas · ${m.nombre}", MARGIN + 4f, pyTitle + 12f, pSubTitle)
                        }
                        layout.addSpacer(18f)
                        val phColW = floatArrayOf(115f, 120f, 95f, 205f)
                        val phHeaders = listOf("Fase / Etapa", "Fechas vigencia", "Dosis prescrita", "Horarios y días")
                        drawTableHeader(layout, phColW, phHeaders, pTableHead)
                        m.phases.forEachIndexed { pIdx, ph ->
                            val c1 = wrapText(ph.name, phColW[0] - 8f, pBold)
                            val c2 = wrapText("${ph.startDate} → ${ph.endDate?.ifBlank { "Sin fin" } ?: "Sin fin"}", phColW[1] - 8f, pBody)
                            val c3 = wrapText("${ExportPermissionGuard.formatQuantity(ph.quantity)} ${ph.unitLabel}", phColW[2] - 8f, pBody)
                            val c4Text = buildString {
                                if (ph.schedules.isNotEmpty()) append(ph.schedules.joinToString(", "))
                                if (ph.daysOfWeekLabels.isNotEmpty()) {
                                    if (isNotEmpty()) append(" · ")
                                    append(ph.daysOfWeekLabels.joinToString(", "))
                                }
                                if (isEmpty()) append("Diario")
                            }
                            val c4 = wrapText(c4Text, phColW[3] - 8f, pBody)
                            val maxLines = maxOf(c1.size, c2.size, c3.size, c4.size)
                            val rH = (maxLines * 10.5f + 9f).coerceAtLeast(22f)
                            if (layout.y + rH > MAX_CONTENT_Y) {
                                layout.newPage()
                                drawTableHeader(layout, phColW, phHeaders, pTableHead)
                            }
                            drawTableRow(layout, phColW, listOf(c1, c2, c3, c4), rH, pIdx % 2 == 1, listOf(pBold, pBody, pBody, pBody))
                        }
                        layout.addSpacer(6f)
                    }

                    if (m.customEntries.isNotEmpty()) {
                        layout.ensureSpace(34f)
                        val cyTitle = layout.y
                        layout.addOp { c ->
                            c.drawText("Calendario personalizado · ${m.nombre}", MARGIN + 4f, cyTitle + 12f, pSubTitle)
                        }
                        layout.addSpacer(18f)
                        val ceColW = floatArrayOf(105f, 80f, 110f, 240f)
                        val ceHeaders = listOf("Fecha", "Hora", "Cantidad / Unidad", "Observaciones")
                        drawTableHeader(layout, ceColW, ceHeaders, pTableHead)
                        m.customEntries.forEachIndexed { cIdx, ce ->
                            val c1 = wrapText(ce.date, ceColW[0] - 8f, pBold)
                            val c2 = wrapText(ce.time, ceColW[1] - 8f, pBody)
                            val c3 = wrapText("${ExportPermissionGuard.formatQuantity(ce.quantity)} ${ce.unitLabel}", ceColW[2] - 8f, pBody)
                            val c4 = wrapText(ce.notes.ifBlank { "—" }, ceColW[3] - 8f, pBody)
                            val maxLines = maxOf(c1.size, c2.size, c3.size, c4.size)
                            val rH = (maxLines * 10.5f + 9f).coerceAtLeast(22f)
                            if (layout.y + rH > MAX_CONTENT_Y) {
                                layout.newPage()
                                drawTableHeader(layout, ceColW, ceHeaders, pTableHead)
                            }
                            drawTableRow(layout, ceColW, listOf(c1, c2, c3, c4), rH, cIdx % 2 == 1, listOf(pBold, pBody, pBody, pBody))
                        }
                        layout.addSpacer(6f)
                    }

                    m.prnDetails?.let { prn ->
                        val text = "PRN (${m.nombre}) — Indicación: ${prn.indication.ifBlank { "Según necesidad" }} · " +
                            "Intervalo mínimo: ${prn.minIntervalMinutes?.let { "$it min" } ?: "N/D"} · " +
                            "Máximo diario: ${ExportPermissionGuard.formatQuantity(prn.maxDailyQuantity)} ${m.unidadMedida}"
                        val lines = wrapText(text, layout.contentWidth - 16f, pBody)
                        val boxH = lines.size * 11f + 12f
                        layout.ensureSpace(boxH)
                        val py = layout.y
                        layout.addOp { c ->
                            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BLUE_SOFT }
                            val st = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER; style = Paint.Style.STROKE; strokeWidth = 0.7f }
                            val r = RectF(MARGIN, py, PAGE_W - MARGIN, py + boxH)
                            c.drawRoundRect(r, 6f, 6f, bg)
                            c.drawRoundRect(r, 6f, 6f, st)
                            var ty = py + 13f
                            lines.forEach { ln -> c.drawText(ln, MARGIN + 8f, ty, pBody); ty += 11f }
                        }
                        layout.addSpacer(boxH + 6f)
                    }
                }
            }
            layout.addSpacer(8f)
        }

        // Historial completo de administraciones (si está habilitado)
        if (!doc.options.summaryOnly && doc.options.includeAdministrationHistory) {
            layout.ensureSpace(46f)
            val ay = layout.y
            layout.addOp { c ->
                c.drawText("HISTORIAL DE ADMINISTRACIONES (${doc.administrations.size})", MARGIN, ay + 12f, pSubTitle)
            }
            layout.addSpacer(18f)
            if (doc.administrations.isEmpty()) {
                layout.ensureSpace(22f)
                val ey = layout.y
                layout.addOp { c -> c.drawText("No hay registros de administración disponibles para este alcance.", MARGIN + 4f, ey + 12f, pMuted) }
                layout.addSpacer(20f)
            } else {
                val admCols = floatArrayOf(82f, 118f, 92f, 98f, 145f)
                val admHeaders = listOf("Fecha / Hora", "Tratamiento / Med.", "Dosis Prog./Real", "Estado", "Resp. / Observaciones")
                drawTableHeader(layout, admCols, admHeaders, pTableHead)
                doc.administrations.forEachIndexed { idx, a ->
                    val c1 = wrapText("${a.scheduledDate}\nProg: ${a.scheduledTime}\nReal: ${a.actualTime.ifBlank { "—" }}", admCols[0] - 8f, pBody)
                    val c2 = wrapText("${a.treatmentName}\n${a.medicationName}", admCols[1] - 8f, pBold)
                    val pDose = a.prescribedQuantity?.let { "${ExportPermissionGuard.formatQuantity(it)} ${a.unitLabel}".trim() } ?: "—"
                    val aDose = a.administeredQuantity?.let { "${ExportPermissionGuard.formatQuantity(it)} ${a.unitLabel}".trim() } ?: "—"
                    val c3 = wrapText("Prog: $pDose\nReal: $aDose", admCols[2] - 8f, pBody)
                    val stTxt = a.estado + if (!a.correctsLogId.isNullOrBlank()) "\n• Reversión" else ""
                    val c4 = wrapText(stTxt, admCols[3] - 8f, pBold)
                    val obs = listOfNotNull(
                        a.responsibleName.takeIf { it.isNotBlank() }?.let { "Resp.: $it" },
                        a.motivoORazon.takeIf { it.isNotBlank() }?.let { "Motivo: $it" },
                        a.observaciones.takeIf { it.isNotBlank() }?.let { "Obs.: $it" }
                    ).joinToString("\n").ifBlank { "—" }
                    val c5 = wrapText(obs, admCols[4] - 8f, pBody)
                    val rH = (maxOf(c1.size, c2.size, c3.size, c4.size, c5.size) * 10.3f + 9f).coerceAtLeast(26f)
                    if (layout.y + rH > MAX_CONTENT_Y) {
                        layout.newPage()
                        drawTableHeader(layout, admCols, admHeaders, pTableHead)
                    }
                    drawTableRow(layout, admCols, listOf(c1, c2, c3, c4, c5), rH, idx % 2 == 1, listOf(pBody, pBold, pBody, pBold, pBody))
                }
                layout.addSpacer(8f)
            }
        }

        // Evolución, reversiones y modificaciones
        if (!doc.options.summaryOnly && doc.reversionsAndEvolution.isNotEmpty()) {
            layout.ensureSpace(46f)
            val evY = layout.y
            layout.addOp { c ->
                c.drawText("EVOLUCIÓN, REVERSIONES Y MODIFICACIONES (${doc.reversionsAndEvolution.size})", MARGIN, evY + 12f, pSubTitle)
            }
            layout.addSpacer(18f)
            val evCols = floatArrayOf(78f, 108f, 130f, 132f, 87f)
            val evHeaders = listOf("Fecha / Hora", "Categoría / Entidad", "Cambio de estado", "Motivo / Detalle", "Responsable")
            drawTableHeader(layout, evCols, evHeaders, pTableHead)
            doc.reversionsAndEvolution.forEachIndexed { idx, ev ->
                val c1 = wrapText("${ev.date}\n${ev.time}", evCols[0] - 8f, pBody)
                val c2 = wrapText("${ev.category}\n${ev.entityName}", evCols[1] - 8f, pBold)
                val c3 = wrapText("${ev.previousState} → ${ev.newState}", evCols[2] - 8f, pBody)
                val c4 = wrapText(ev.reason.ifBlank { "—" }, evCols[3] - 8f, pBody)
                val c5 = wrapText(ev.responsibleName.ifBlank { "—" }, evCols[4] - 8f, pBody)
                val rH = (maxOf(c1.size, c2.size, c3.size, c4.size, c5.size) * 10.3f + 9f).coerceAtLeast(24f)
                if (layout.y + rH > MAX_CONTENT_Y) {
                    layout.newPage()
                    drawTableHeader(layout, evCols, evHeaders, pTableHead)
                }
                drawTableRow(layout, evCols, listOf(c1, c2, c3, c4, c5), rH, idx % 2 == 1, listOf(pBody, pBold, pBody, pBody, pBody))
            }
        }
        return layout
    }

    private fun buildHistoryLayoutPages(doc: MedicalHistoryExportDocument): PagedDocumentLayout {
        val layout = PagedDocumentLayout()
        val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NAVY; textSize = 11.5f; isFakeBoldText = true }
        val pSubTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEAL; textSize = 9.5f; isFakeBoldText = true }
        val pBody = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_PRIMARY; textSize = 8.4f }
        val pBold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_PRIMARY; textSize = 8.4f; isFakeBoldText = true }
        val pMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textSize = 7.8f }
        val pTableHead = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 7.7f; isFakeBoldText = true }

        // 1. Fichas de pacientes
        doc.patients.forEach { pat ->
            val allergiesLines = wrapText("Alergias: ${pat.alergias.ifBlank { "Ninguna registrada" }}", layout.contentWidth - 20f, pBold)
            val condLines = wrapText("Condiciones médicas: ${pat.condicionesMedicas.ifBlank { "Ninguna registrada" }}", layout.contentWidth - 20f, pBody)
            val obsLines = if (pat.observaciones.isNotBlank()) wrapText("Observaciones: ${pat.observaciones}", layout.contentWidth - 20f, pBody) else emptyList()
            val cardH = 54f + (allergiesLines.size + condLines.size + obsLines.size) * 11.2f + 10f
            layout.ensureSpace(cardH)
            val py = layout.y
            layout.addOp { c ->
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SURFACE_LIGHT }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER; style = Paint.Style.STROKE; strokeWidth = 0.9f }
                val r = RectF(MARGIN, py, PAGE_W - MARGIN, py + cardH)
                c.drawRoundRect(r, 8f, 8f, bg)
                c.drawRoundRect(r, 8f, 8f, border)
                c.drawText(fitSingleLine("Paciente: ${pat.nombre} (${pat.parentesco})", layout.contentWidth - 20f, pTitle), MARGIN + 10f, py + 17f, pTitle)
                val demographics = listOfNotNull(
                    pat.fechaNacimiento.takeIf { it.isNotBlank() }?.let { "Nac.: $it" },
                    pat.sexo.takeIf { it.isNotBlank() }?.let { "Sexo: $it" },
                    pat.grupoSanguineo.takeIf { it.isNotBlank() }?.let { "Grupo: $it" },
                    pat.telefono.takeIf { it.isNotBlank() }?.let { "Tel.: $it" },
                    pat.email.takeIf { it.isNotBlank() }?.let { "Correo: $it" }
                ).joinToString(" · ").ifBlank { "ID: ${pat.patientId}" }
                c.drawText(fitSingleLine(demographics, layout.contentWidth - 20f, pMuted), MARGIN + 10f, py + 31f, pMuted)

                var ly = py + 47f
                if (pat.alergias.isNotBlank()) {
                    val alertPaint = Paint(pBold).apply { color = RED_DARK }
                    allergiesLines.forEach { ln -> c.drawText(ln, MARGIN + 10f, ly, alertPaint); ly += 11.2f }
                } else {
                    allergiesLines.forEach { ln -> c.drawText(ln, MARGIN + 10f, ly, pBody); ly += 11.2f }
                }
                condLines.forEach { ln -> c.drawText(ln, MARGIN + 10f, ly, pBody); ly += 11.2f }
                obsLines.forEach { ln -> c.drawText(ln, MARGIN + 10f, ly, pBody); ly += 11.2f }
            }
            layout.addSpacer(cardH + 8f)
        }

        // 2. Tratamientos y medicamentos asociados
        if (doc.treatments.isNotEmpty()) {
            layout.ensureSpace(44f)
            val ty = layout.y
            layout.addOp { c -> c.drawText("TRATAMIENTOS Y MEDICAMENTOS REGISTRADOS (${doc.treatments.size})", MARGIN, ty + 12f, pSubTitle) }
            layout.addSpacer(18f)

            val trCols = floatArrayOf(120f, 95f, 88f, 70f, 162f)
            val trHeaders = listOf("Tratamiento", "Paciente", "Fechas", "Estado", "Medicamentos y modalidades")
            drawTableHeader(layout, trCols, trHeaders, pTableHead)

            doc.treatments.forEachIndexed { idx, tr ->
                val c1 = wrapText(tr.nombre.ifBlank { "Tratamiento" }, trCols[0] - 8f, pBold)
                val c2 = wrapText(tr.patientName.ifBlank { "—" }, trCols[1] - 8f, pBody)
                val endLbl = tr.fechaFin.ifBlank { tr.completedDate.ifBlank { "En curso" } }
                val c3 = wrapText("${tr.fechaInicio.ifBlank { "—" }}\n→ $endLbl", trCols[2] - 8f, pBody)
                val c4 = wrapText(tr.estado, trCols[3] - 8f, pBold)
                val medsText = if (tr.medications.isEmpty()) "Sin medicamentos" else {
                    tr.medications.joinToString("\n") { m ->
                        val base = "• ${m.nombre}: ${ExportPermissionGuard.formatQuantity(m.dosisPrescrita)} ${m.unidadMedida} [${m.modalityLabel}]"
                        if (m.phases.isNotEmpty()) "$base (${m.phases.size} fases)" else base
                    }
                }
                val c5 = wrapText(medsText, trCols[4] - 8f, pBody)
                val maxLines = maxOf(c1.size, c2.size, c3.size, c4.size, c5.size)
                val rH = (maxLines * 10.4f + 9f).coerceAtLeast(24f)
                if (layout.y + rH > MAX_CONTENT_Y) {
                    layout.newPage()
                    drawTableHeader(layout, trCols, trHeaders, pTableHead)
                }
                drawTableRow(layout, trCols, listOf(c1, c2, c3, c4, c5), rH, idx % 2 == 1, listOf(pBold, pBody, pBody, pBold, pBody))
            }
            layout.addSpacer(10f)
        }

        // 3. Terapias si aplican
        if (doc.therapies.isNotEmpty()) {
            layout.ensureSpace(44f)
            val thy = layout.y
            layout.addOp { c -> c.drawText("TERAPIAS REGISTRADAS (${doc.therapies.size})", MARGIN, thy + 12f, pSubTitle) }
            layout.addSpacer(18f)
            val thCols = floatArrayOf(135f, 100f, 100f, 80f, 120f)
            val thHeaders = listOf("Terapia", "Paciente", "Profesional", "Estado", "Progreso / Fechas")
            drawTableHeader(layout, thCols, thHeaders, pTableHead)
            doc.therapies.forEachIndexed { idx, th ->
                val c1 = wrapText("${th.name} (${th.type})", thCols[0] - 8f, pBold)
                val c2 = wrapText(th.patientName, thCols[1] - 8f, pBody)
                val c3 = wrapText(th.professional.ifBlank { "—" }, thCols[2] - 8f, pBody)
                val c4 = wrapText(th.statusLabel, thCols[3] - 8f, pBold)
                val c5 = wrapText("${th.progressPercent.toInt()}% (${th.completedSessions}/${th.plannedSessions})\n${th.startDate}", thCols[4] - 8f, pBody)
                val rH = (maxOf(c1.size, c2.size, c3.size, c4.size, c5.size) * 10.4f + 9f).coerceAtLeast(22f)
                if (layout.y + rH > MAX_CONTENT_Y) {
                    layout.newPage()
                    drawTableHeader(layout, thCols, thHeaders, pTableHead)
                }
                drawTableRow(layout, thCols, listOf(c1, c2, c3, c4, c5), rH, idx % 2 == 1, listOf(pBold, pBody, pBody, pBold, pBody))
            }
            layout.addSpacer(10f)
        }

        // 4. Historial cronológico de administraciones
        layout.ensureSpace(44f)
        val ay = layout.y
        layout.addOp { c -> c.drawText("HISTORIAL CRONOLÓGICO DE ADMINISTRACIONES (${doc.administrations.size})", MARGIN, ay + 12f, pSubTitle) }
        layout.addSpacer(18f)

        if (doc.administrations.isEmpty()) {
            layout.ensureSpace(22f)
            val ey = layout.y
            layout.addOp { c -> c.drawText("No hay registros de administración de medicamentos en este período o alcance.", MARGIN + 4f, ey + 12f, pMuted) }
            layout.addSpacer(20f)
        } else {
            val admCols = floatArrayOf(82f, 118f, 92f, 98f, 145f)
            val admHeaders = listOf("Fecha / Hora", "Paciente / Med.", "Dosis Presc. / Real", "Estado / Trazab.", "Motivo / Observaciones")
            drawTableHeader(layout, admCols, admHeaders, pTableHead)

            doc.administrations.forEachIndexed { idx, a ->
                val c1 = wrapText("${a.scheduledDate}\nProg: ${a.scheduledTime}\nReal: ${a.actualTime.ifBlank { "—" }}", admCols[0] - 8f, pBody)
                val c2 = wrapText("${a.patientName}\n${a.medicationName}\n(${a.treatmentName})", admCols[1] - 8f, pBold)
                val pDose = a.prescribedQuantity?.let { "${ExportPermissionGuard.formatQuantity(it)} ${a.unitLabel}".trim() } ?: "—"
                val aDose = a.administeredQuantity?.let { "${ExportPermissionGuard.formatQuantity(it)} ${a.unitLabel}".trim() } ?: "—"
                val c3 = wrapText("Presc: $pDose\nAdmin: $aDose", admCols[2] - 8f, pBody)
                val stStr = buildString {
                    append(a.estado)
                    if (a.fueraDeHorario) append("\n• Fuera de horario")
                    if (!a.correctsLogId.isNullOrBlank()) append("\n• Corrección")
                    if (!a.supersededByLogId.isNullOrBlank()) append("\n• Sustituido (trazabilidad)")
                }
                val c4 = wrapText(stStr, admCols[3] - 8f, pBold)
                val obsStr = listOfNotNull(
                    a.motivoORazon.takeIf { it.isNotBlank() }?.let { "Motivo: $it" },
                    a.observaciones.takeIf { it.isNotBlank() }?.let { "Obs: $it" },
                    a.responsibleName.takeIf { it.isNotBlank() }?.let { "Resp.: $it" }
                ).joinToString("\n").ifBlank { "—" }
                val c5 = wrapText(obsStr, admCols[4] - 8f, pBody)

                val rH = (maxOf(c1.size, c2.size, c3.size, c4.size, c5.size) * 10.3f + 9f).coerceAtLeast(28f)
                if (layout.y + rH > MAX_CONTENT_Y) {
                    layout.newPage()
                    drawTableHeader(layout, admCols, admHeaders, pTableHead)
                }
                drawTableRow(layout, admCols, listOf(c1, c2, c3, c4, c5), rH, idx % 2 == 1, listOf(pBody, pBold, pBody, pBold, pBody))
            }
            layout.addSpacer(10f)
        }

        // 5. Correcciones y reversiones (Trazabilidad íntegra)
        if (doc.corrections.isNotEmpty()) {
            layout.ensureSpace(44f)
            val cy = layout.y
            layout.addOp { c -> c.drawText("REGISTRO DE CORRECCIONES Y REVERSIONES (${doc.corrections.size})", MARGIN, cy + 12f, pSubTitle) }
            layout.addSpacer(18f)
            val corCols = floatArrayOf(80f, 110f, 130f, 130f, 85f)
            val corHeaders = listOf("Fecha / Hora", "Tipo / Concepto", "Cambio de estado", "Motivo", "Responsable")
            drawTableHeader(layout, corCols, corHeaders, pTableHead)
            doc.corrections.forEachIndexed { idx, cr ->
                val c1 = wrapText("${cr.date}\n${cr.time}", corCols[0] - 8f, pBody)
                val c2 = wrapText("${cr.category}\n${cr.entityName}", corCols[1] - 8f, pBold)
                val c3 = wrapText("${cr.previousState} → ${cr.newState}", corCols[2] - 8f, pBody)
                val c4 = wrapText(cr.reason.ifBlank { "—" }, corCols[3] - 8f, pBody)
                val c5 = wrapText(cr.responsibleName.ifBlank { "—" }, corCols[4] - 8f, pBody)
                val rH = (maxOf(c1.size, c2.size, c3.size, c4.size, c5.size) * 10.3f + 9f).coerceAtLeast(24f)
                if (layout.y + rH > MAX_CONTENT_Y) {
                    layout.newPage()
                    drawTableHeader(layout, corCols, corHeaders, pTableHead)
                }
                drawTableRow(layout, corCols, listOf(c1, c2, c3, c4, c5), rH, idx % 2 == 1, listOf(pBody, pBold, pBody, pBody, pBody))
            }
        }

        return layout
    }

    private fun drawTableHeader(
        layout: PagedDocumentLayout,
        colWidths: FloatArray,
        headers: List<String>,
        headPaint: Paint
    ) {
        val h = 21f
        layout.ensureSpace(h + 22f)
        val topY = layout.y
        layout.addOp { c ->
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NAVY }
            c.drawRect(MARGIN, topY, PAGE_W - MARGIN, topY + h, bg)
            var x = MARGIN + 4f
            headers.forEachIndexed { i, title ->
                c.drawText(fitSingleLine(title, colWidths[i] - 8f, headPaint), x, topY + 13.5f, headPaint)
                x += colWidths[i]
            }
        }
        layout.addSpacer(h)
    }

    private fun drawTableRow(
        layout: PagedDocumentLayout,
        colWidths: FloatArray,
        cellLines: List<List<String>>,
        rowHeight: Float,
        zebra: Boolean,
        paints: List<Paint>
    ) {
        val topY = layout.y
        layout.addOp { c ->
            if (zebra) {
                val zPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SURFACE_LIGHT }
                c.drawRect(MARGIN, topY, PAGE_W - MARGIN, topY + rowHeight, zPaint)
            }
            val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER; style = Paint.Style.STROKE; strokeWidth = 0.65f }
            c.drawRect(MARGIN, topY, PAGE_W - MARGIN, topY + rowHeight, border)

            var x = MARGIN + 4f
            cellLines.forEachIndexed { colIdx, lines ->
                val p = paints.getOrElse(colIdx) { paints.last() }
                var lineY = topY + 12f
                lines.forEach { ln ->
                    c.drawText(ln, x, lineY, p)
                    lineY += 10.3f
                }
                if (colIdx < colWidths.lastIndex) {
                    val divX = x - 4f + colWidths[colIdx]
                    c.drawLine(divX, topY, divX, topY + rowHeight, border)
                }
                x += colWidths[colIdx]
            }
        }
        layout.addSpacer(rowHeight)
    }

    private fun drawStatusPill(c: Canvas, rightX: Float, topY: Float, status: String) {
        val (bgClr, fgClr) = when {
            status.equals("Activo", ignoreCase = true) -> GREEN_SOFT to GREEN_DARK
            status.equals("Suspendido", ignoreCase = true) -> AMBER_SOFT to AMBER_DARK
            status.equals("Cancelado", ignoreCase = true) -> RED_SOFT to RED_DARK
            else -> BLUE_SOFT to BLUE
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgClr
            textSize = 7.8f
            isFakeBoldText = true
        }
        val label = status.uppercase(Locale.ROOT)
        val w = (textPaint.measureText(label) + 14f).coerceAtLeast(52f)
        val r = RectF(rightX - w, topY, rightX, topY + 16f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgClr }
        c.drawRoundRect(r, 8f, 8f, bgPaint)
        c.drawText(label, rightX - w + 7f, topY + 10.8f, textPaint)
    }

    private fun wrapText(text: String, maxWidth: Float, paint: Paint): List<String> {
        if (text.isBlank()) return listOf("—")
        val out = mutableListOf<String>()
        text.split('\n').forEach { paragraph ->
            val trimmed = paragraph.trim()
            if (trimmed.isEmpty()) return@forEach
            var start = 0
            while (start < trimmed.length) {
                val count = paint.breakText(trimmed, start, trimmed.length, true, maxWidth.coerceAtLeast(24f), null)
                    .coerceAtLeast(1)
                var end = start + count
                if (end < trimmed.length) {
                    val lastSpace = trimmed.lastIndexOf(' ', end - 1)
                    if (lastSpace > start + 2) {
                        end = lastSpace + 1
                    }
                }
                out.add(trimmed.substring(start, end).trimEnd())
                start = end
                while (start < trimmed.length && trimmed[start] == ' ') start++
            }
        }
        return if (out.isEmpty()) listOf("—") else out
    }

    private fun fitSingleLine(text: String, maxWidth: Float, paint: Paint): String {
        if (paint.measureText(text) <= maxWidth) return text
        val suffix = "..."
        val target = (maxWidth - paint.measureText(suffix)).coerceAtLeast(16f)
        val count = paint.breakText(text, true, target, null).coerceIn(0, text.length)
        return text.substring(0, count).trimEnd() + suffix
    }
}
