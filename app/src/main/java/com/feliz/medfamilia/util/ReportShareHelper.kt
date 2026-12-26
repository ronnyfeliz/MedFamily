package com.feliz.medfamilia.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder

data class ReportShareLaunchResult(
    val launchedApp: Boolean,
    val message: String,
    val fileName: String
)

typealias WhatsAppShareLaunchResult = ReportShareLaunchResult

object ReportShareHelper {

    private const val TEMP_MAX_AGE_MS = 12L * 60L * 60L * 1000L

    private enum class ShareTarget {
        WHATSAPP,
        TELEGRAM,
        SYSTEM_CHOOSER
    }

    private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")
    private val TELEGRAM_PACKAGES = listOf(
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.telegram.plus",
        "tw.nekomimi.nekogram"
    )

    fun buildWhatsAppMessage(data: ReportExportData): String = buildShareMessage(data, markdownBold = true)

    fun buildShareMessage(data: ReportExportData, markdownBold: Boolean = false): String = buildString {
        val b = if (markdownBold) "*" else ""
        val it = if (markdownBold) "_" else ""
        appendLine("${b}MEDFAMILY · Reporte de Salud (Innovatech)$b")
        appendLine("${b}Reporte:$b ${data.title}")
        appendLine("${b}Módulo:$b ${data.module}")
        appendLine("${b}Período:$b ${data.period}")
        if (data.scope.isNotBlank()) appendLine("${b}Alcance:$b ${data.scope}")
        appendLine()
        appendLine("${b}Resumen de resultados:$b")
        appendLine("• Cumplimiento general: ${b}${data.compliancePercent}%$b")
        appendLine("• Programadas: ${data.totalScheduled}")
        appendLine("• Completadas: ${data.completed}")
        appendLine("• Pendientes: ${data.pending}")
        appendLine("• Omitidas: ${data.missed}")
        if (data.outOfSchedule > 0) appendLine("• Fuera de horario: ${data.outOfSchedule}")
        if (data.notes.isNotBlank()) {
            appendLine()
            appendLine("${it}${data.notes.lines().first().take(180)}$it")
        }
        appendLine()
        append("${it}Generado el ${data.generatedAt} en MedFamily$it")
    }

    fun cleanupOldSharedFiles(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, "shared_reports")
            if (!dir.exists()) return
            val cutoff = System.currentTimeMillis() - TEMP_MAX_AGE_MS
            dir.listFiles()?.forEach { f ->
                if (f.lastModified() < cutoff) f.delete()
            }
        }
    }

    suspend fun shareViaWhatsApp(
        context: Context,
        data: ReportExportData,
        format: ExportFormat
    ): Result<ReportShareLaunchResult> = shareViaTarget(context, data, format, ShareTarget.WHATSAPP)

    suspend fun shareViaTelegram(
        context: Context,
        data: ReportExportData,
        format: ExportFormat
    ): Result<ReportShareLaunchResult> = shareViaTarget(context, data, format, ShareTarget.TELEGRAM)

    suspend fun shareViaSystemChooser(
        context: Context,
        data: ReportExportData,
        format: ExportFormat
    ): Result<ReportShareLaunchResult> = shareViaTarget(context, data, format, ShareTarget.SYSTEM_CHOOSER)

    private suspend fun shareViaTarget(
        context: Context,
        data: ReportExportData,
        format: ExportFormat,
        target: ShareTarget
    ): Result<ReportShareLaunchResult> = withContext(Dispatchers.IO) {
        runCatching {
            cleanupOldSharedFiles(context)
            val file = ReportExporter.writeToCacheFile(context, data, format).getOrThrow()
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareText = buildShareMessage(data, markdownBold = target == ShareTarget.WHATSAPP)

            withContext(Dispatchers.Main) {
                when (target) {
                    ShareTarget.SYSTEM_CHOOSER -> {
                        val sendIntent = buildSendIntent(uri, format.mimeType, shareText, data.title, targetPackage = null)
                        val chooser = Intent.createChooser(sendIntent, "Compartir reporte (${format.label})").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(chooser)
                        ReportShareLaunchResult(
                            launchedApp = true,
                            message = "Abriendo menú para compartir ${file.name} (${format.label}).",
                            fileName = file.name
                        )
                    }

                    ShareTarget.WHATSAPP -> {
                        launchMessagingTargetOrFallback(
                            context = context,
                            uri = uri,
                            format = format,
                            file = file,
                            shareText = shareText,
                            subject = data.title,
                            candidatePackages = WHATSAPP_PACKAGES,
                            appDisplayName = "WhatsApp",
                            webShareUrlPrefix = "https://wa.me/?text=",
                            chooserTitle = "Compartir reporte (WhatsApp / otras apps)"
                        )
                    }

                    ShareTarget.TELEGRAM -> {
                        launchMessagingTargetOrFallback(
                            context = context,
                            uri = uri,
                            format = format,
                            file = file,
                            shareText = shareText,
                            subject = data.title,
                            candidatePackages = TELEGRAM_PACKAGES,
                            appDisplayName = "Telegram",
                            webShareUrlPrefix = "https://t.me/share/url?url=&text=",
                            chooserTitle = "Compartir reporte (Telegram / otras apps)"
                        )
                    }
                }
            }
        }
    }

    private fun launchMessagingTargetOrFallback(
        context: Context,
        uri: Uri,
        format: ExportFormat,
        file: File,
        shareText: String,
        subject: String,
        candidatePackages: List<String>,
        appDisplayName: String,
        webShareUrlPrefix: String,
        chooserTitle: String
    ): ReportShareLaunchResult {
        val targetPkg = findInstalledPackage(context, candidatePackages)
        if (targetPkg != null) {
            val intent = buildSendIntent(uri, format.mimeType, shareText, subject, targetPackage = targetPkg)
            val launchedDirect = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launchedDirect) {
                return ReportShareLaunchResult(
                    launchedApp = true,
                    message = "Abriendo $appDisplayName con el reporte (${format.label}).",
                    fileName = file.name
                )
            }
        }

        val chooser = Intent.createChooser(
            buildSendIntent(uri, format.mimeType, shareText, subject, targetPackage = null),
            chooserTitle
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val resolvedChooser = runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)

        if (resolvedChooser) {
            return ReportShareLaunchResult(
                launchedApp = false,
                message = "$appDisplayName móvil no detectado directamente; se abrió el selector de aplicaciones para enviar ${file.name}.",
                fileName = file.name
            )
        }

        val encoded = URLEncoder.encode(shareText, "UTF-8")
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("$webShareUrlPrefix$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(webIntent)
        return ReportShareLaunchResult(
            launchedApp = false,
            message = "Abriendo $appDisplayName Web con el resumen preparado (el navegador no adjunta archivos automáticamente).",
            fileName = file.name
        )
    }

    private fun buildSendIntent(
        uri: Uri,
        mimeType: String,
        shareText: String,
        title: String,
        targetPackage: String?
    ): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, shareText)
            putExtra(Intent.EXTRA_SUBJECT, "MedFamily - $title")
            if (!targetPackage.isNullOrBlank()) {
                setPackage(targetPackage)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun findInstalledPackage(context: Context, packages: List<String>): String? {
        val pm = context.packageManager
        for (pkg in packages) {
            val installed = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
            }.isSuccess
            if (installed) return pkg
        }
        return null
    }
}
