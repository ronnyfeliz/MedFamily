package com.feliz.medfamilia.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.DoctorContact
import com.feliz.medfamilia.data.model.HealthFacilityContact
import com.feliz.medfamilia.data.model.PharmacyContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class DirectoryExportScope(val label: String, val description: String) {
    CURRENT_FILTERED(
        "Vista actual filtrada",
        "Exporta los registros visibles de acuerdo con tu pestaña, búsqueda y filtros activos."
    ),
    COMPLETE_ALL(
        "Directorio completo",
        "Incluye todos los médicos, establecimientos de salud y farmacias registrados."
    ),
    BY_SPECIALTY(
        "Por especialidad específica",
        "Exporta únicamente los médicos registrados bajo la especialidad seleccionada."
    ),
    BY_FACILITY(
        "Por centro médico específico",
        "Incluye el establecimiento médico seleccionado y los médicos vinculados a ese centro."
    ),
    SELECTED_RECORDS(
        "Registros seleccionados",
        "Exporta únicamente los registros elegidos manualmente."
    )
}

data class DirectoryExportRecord(
    val id: String,
    val category: String,
    val name: String,
    val specialtyOrType: String,
    val subclassificationOrGroup: String,
    val primaryPhone: String,
    val additionalPhones: String,
    val email: String,
    val address: String,
    val locality: String,
    val workplaces: String,
    val schedule: String,
    val whatsapp: String,
    val telegram: String,
    val instagram: String,
    val website: String,
    val mapsUrl: String,
    val latitude: Double?,
    val longitude: Double?,
    val homeDelivery: Boolean?,
    val isFavorite: Boolean,
    val notesOrDescription: String
)

data class DirectoryExportDataset(
    val title: String = "MEDFAMILY — Directorio Médico",
    val scope: DirectoryExportScope,
    val scopeLabel: String,
    val filterSummary: String,
    val generatedBy: String,
    val generatedAt: String,
    val doctorsCount: Int,
    val facilitiesCount: Int,
    val pharmaciesCount: Int,
    val records: List<DirectoryExportRecord>
) {
    val totalCount: Int get() = records.size
}

object MedicalDirectoryExporter {

    private const val CORP_NAVY = 0xFF0F2942.toInt()
    private const val CORP_BLUE = 0xFF1D4ED8.toInt()
    private const val CORP_LIGHT_BG = 0xFFF4F7FB.toInt()
    private const val CORP_BORDER = 0xFFD9E2EC.toInt()
    private const val CORP_MUTED = 0xFF52606D.toInt()
    private const val CORP_TEXT = 0xFF102A43.toInt()

    val supportedFormats: List<ExportFormat> = listOf(
        ExportFormat.PDF,
        ExportFormat.EXCEL,
        ExportFormat.CSV,
        ExportFormat.TXT,
        ExportFormat.JSON
    )

    fun buildDataset(
        scope: DirectoryExportScope,
        allDoctors: List<DoctorContact>,
        allFacilities: List<HealthFacilityContact>,
        allPharmacies: List<PharmacyContact>,
        filteredDoctors: List<DoctorContact> = allDoctors,
        filteredFacilities: List<HealthFacilityContact> = allFacilities,
        filteredPharmacies: List<PharmacyContact> = allPharmacies,
        activeTabCategory: String = "DOCTORS", // DOCTORS, FACILITIES, PHARMACIES
        activeFilterDescription: String = "",
        targetSpecialty: String = "",
        targetFacilityId: String = "",
        selectedIds: Set<String> = emptySet(),
        generatedBy: String = "",
        generatedAt: String = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
    ): Result<DirectoryExportDataset> {
        val chosenDoctors: List<DoctorContact>
        val chosenFacilities: List<HealthFacilityContact>
        val chosenPharmacies: List<PharmacyContact>
        val filterDesc: String

        when (scope) {
            DirectoryExportScope.CURRENT_FILTERED -> {
                when (activeTabCategory.uppercase(Locale.ROOT)) {
                    "FACILITIES" -> {
                        chosenDoctors = emptyList()
                        chosenFacilities = filteredFacilities
                        chosenPharmacies = emptyList()
                    }
                    "PHARMACIES" -> {
                        chosenDoctors = emptyList()
                        chosenFacilities = emptyList()
                        chosenPharmacies = filteredPharmacies
                    }
                    else -> {
                        chosenDoctors = filteredDoctors
                        chosenFacilities = emptyList()
                        chosenPharmacies = emptyList()
                    }
                }
                filterDesc = activeFilterDescription.ifBlank { "Pestaña activa ($activeTabCategory)" }
            }

            DirectoryExportScope.COMPLETE_ALL -> {
                chosenDoctors = allDoctors
                chosenFacilities = allFacilities
                chosenPharmacies = allPharmacies
                filterDesc = "Todos los registros sin restricciones"
            }

            DirectoryExportScope.BY_SPECIALTY -> {
                val spec = targetSpecialty.trim()
                if (spec.isBlank()) {
                    return Result.failure(IllegalArgumentException("Selecciona una especialidad para exportar."))
                }
                chosenDoctors = allDoctors.filter {
                    it.specialty.equals(spec, ignoreCase = true) ||
                        it.subspecialty.equals(spec, ignoreCase = true)
                }
                chosenFacilities = emptyList()
                chosenPharmacies = emptyList()
                filterDesc = "Especialidad: $spec"
            }

            DirectoryExportScope.BY_FACILITY -> {
                val facId = targetFacilityId.trim()
                if (facId.isBlank()) {
                    return Result.failure(IllegalArgumentException("Selecciona un centro médico para exportar."))
                }
                val fac = allFacilities.firstOrNull { it.facilityId == facId }
                chosenFacilities = listOfNotNull(fac)
                chosenDoctors = allDoctors.filter { d ->
                    facId in d.workplaceFacilityIds ||
                        d.workplaces.any { w ->
                            w.facilityId == facId ||
                                (fac != null && w.facilityName.equals(fac.name, ignoreCase = true))
                        }
                }
                chosenPharmacies = emptyList()
                filterDesc = "Centro médico: ${fac?.name ?: facId}"
            }

            DirectoryExportScope.SELECTED_RECORDS -> {
                if (selectedIds.isEmpty()) {
                    return Result.failure(IllegalArgumentException("Selecciona al menos un registro del directorio para exportar."))
                }
                chosenDoctors = allDoctors.filter { it.doctorId in selectedIds }
                chosenFacilities = allFacilities.filter { it.facilityId in selectedIds }
                chosenPharmacies = allPharmacies.filter { it.pharmacyId in selectedIds }
                filterDesc = "Selección manual (${selectedIds.size} IDs)"
            }
        }

        val records = buildList {
            chosenDoctors.forEach { d ->
                val addPhones = d.additionalPhones.joinToString(" | ") { ph ->
                    listOf(ph.label, ph.number).filter { it.isNotBlank() }.joinToString(": ")
                }
                val addr = listOf(d.professionalAddress, d.residenceAddress)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" / ")
                val wp = d.workplaces.joinToString(", ") { w ->
                    if (w.isExternal) "${w.facilityName} (Externo)" else w.facilityName
                }
                add(
                    DirectoryExportRecord(
                        id = d.doctorId,
                        category = "Médico",
                        name = d.fullName,
                        specialtyOrType = d.specialty,
                        subclassificationOrGroup = d.subspecialty,
                        primaryPhone = d.primaryPhone,
                        additionalPhones = addPhones,
                        email = d.email,
                        address = addr,
                        locality = "",
                        workplaces = wp,
                        schedule = "",
                        whatsapp = d.whatsapp,
                        telegram = d.telegram,
                        instagram = d.instagram,
                        website = "",
                        mapsUrl = "",
                        latitude = null,
                        longitude = null,
                        homeDelivery = null,
                        isFavorite = d.isFavorite,
                        notesOrDescription = d.notes
                    )
                )
            }
            chosenFacilities.forEach { f ->
                val addPhones = f.additionalPhones.joinToString(" | ") { ph ->
                    listOf(ph.label, ph.number).filter { it.isNotBlank() }.joinToString(": ")
                }
                add(
                    DirectoryExportRecord(
                        id = f.facilityId,
                        category = "Establecimiento médico",
                        name = f.name,
                        specialtyOrType = f.type,
                        subclassificationOrGroup = f.nature,
                        primaryPhone = f.primaryPhone,
                        additionalPhones = addPhones,
                        email = f.email,
                        address = f.address,
                        locality = f.locality,
                        workplaces = "",
                        schedule = f.schedule,
                        whatsapp = f.whatsapp,
                        telegram = f.telegram,
                        instagram = f.instagram,
                        website = f.website,
                        mapsUrl = f.mapsUrl,
                        latitude = f.latitude,
                        longitude = f.longitude,
                        homeDelivery = null,
                        isFavorite = f.isFavorite,
                        notesOrDescription = f.description
                    )
                )
            }
            chosenPharmacies.forEach { p ->
                val addPhones = p.additionalPhones.joinToString(" | ") { ph ->
                    listOf(ph.label, ph.number).filter { it.isNotBlank() }.joinToString(": ")
                }
                add(
                    DirectoryExportRecord(
                        id = p.pharmacyId,
                        category = "Farmacia",
                        name = p.commercialName,
                        specialtyOrType = if (p.isBranch) "Sucursal" else "Farmacia",
                        subclassificationOrGroup = p.legalName,
                        primaryPhone = p.primaryPhone,
                        additionalPhones = addPhones,
                        email = p.email,
                        address = p.address,
                        locality = p.locality,
                        workplaces = p.branchGroupId,
                        schedule = p.schedule,
                        whatsapp = p.whatsapp,
                        telegram = p.telegram,
                        instagram = p.instagram,
                        website = p.website,
                        mapsUrl = p.mapsUrl,
                        latitude = p.latitude,
                        longitude = p.longitude,
                        homeDelivery = p.homeDelivery,
                        isFavorite = p.isFavorite,
                        notesOrDescription = p.description
                    )
                )
            }
        }

        if (records.isEmpty()) {
            return Result.failure(IllegalStateException("No hay registros reales que coincidan con el alcance seleccionado."))
        }

        return Result.success(
            DirectoryExportDataset(
                scope = scope,
                scopeLabel = scope.label,
                filterSummary = filterDesc,
                generatedBy = generatedBy,
                generatedAt = generatedAt,
                doctorsCount = chosenDoctors.size,
                facilitiesCount = chosenFacilities.size,
                pharmaciesCount = chosenPharmacies.size,
                records = records
            )
        )
    }

    fun buildFileName(scope: DirectoryExportScope, format: ExportFormat): String {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val tag = scope.name.lowercase(Locale.ROOT)
        return "MedFamily_DirectorioMedico_${tag}_${ts}.${format.ext}"
    }

    fun buildCsvBytes(dataset: DirectoryExportDataset): ByteArray {
        val baos = ByteArrayOutputStream()
        writeCsv(dataset, baos)
        return baos.toByteArray()
    }

    fun writeCsv(dataset: DirectoryExportDataset, out: OutputStream) {
        out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        val w = BufferedWriter(OutputStreamWriter(out, Charsets.UTF_8))
        val c = ReportExporter::csv
        w.append("MEDFAMILY - ").append(c(dataset.title)).append('\n')
        w.append("Empresa,").append(c("INNOVATECH")).append('\n')
        w.append("Alcance,").append(c(dataset.scopeLabel)).append('\n')
        w.append("Filtros,").append(c(dataset.filterSummary)).append('\n')
        if (dataset.generatedBy.isNotBlank()) w.append("Generado por,").append(c(dataset.generatedBy)).append('\n')
        w.append("Generado el,").append(c(dataset.generatedAt)).append('\n')
        w.append("Médicos,${dataset.doctorsCount}\n")
        w.append("Establecimientos,${dataset.facilitiesCount}\n")
        w.append("Farmacias,${dataset.pharmaciesCount}\n")
        w.append("Total registros,${dataset.totalCount}\n\n")

        w.append(
            listOf(
                "Categoría", "Nombre", "Especialidad / Tipo", "Subespecialidad / Naturaleza / Razón social",
                "Teléfono principal", "Teléfonos adicionales", "Correo electrónico", "Dirección",
                "Localidad", "Lugares vinculados / Grupo", "Horario", "WhatsApp", "Telegram",
                "Instagram", "Sitio web", "Maps", "Entrega a domicilio", "Favorito", "Notas / Descripción"
            ).joinToString(",") { c(it) }
        ).append('\n')

        dataset.records.forEach { rec ->
            val deliveryStr = when (rec.homeDelivery) {
                true -> "Sí"
                false -> "No"
                null -> ""
            }
            w.append(
                listOf(
                    rec.category, rec.name, rec.specialtyOrType, rec.subclassificationOrGroup,
                    rec.primaryPhone, rec.additionalPhones, rec.email, rec.address,
                    rec.locality, rec.workplaces, rec.schedule, rec.whatsapp, rec.telegram,
                    rec.instagram, rec.website, rec.mapsUrl, deliveryStr,
                    if (rec.isFavorite) "Sí" else "No", rec.notesOrDescription
                ).joinToString(",") { c(it) }
            ).append('\n')
        }
        w.flush()
    }

    fun buildJsonString(dataset: DirectoryExportDataset): String = buildString {
        val j = ReportExporter::jsonStr
        append("{\n")
        append("""  "schemaVersion": "1.0",""").append('\n')
        append("""  "metadata": {""").append('\n')
        append("""    "application": "MedFamily",""").append('\n')
        append("""    "developer": "INNOVATECH",""").append('\n')
        append("""    "title": ${j(dataset.title)},""").append('\n')
        append("""    "scope": ${j(dataset.scopeLabel)},""").append('\n')
        append("""    "filters": ${j(dataset.filterSummary)},""").append('\n')
        if (dataset.generatedBy.isNotBlank()) {
            append("""    "generatedBy": ${j(dataset.generatedBy)},""").append('\n')
        }
        append("""    "generatedAt": ${j(dataset.generatedAt)},""").append('\n')
        append("""    "doctorsCount": ${dataset.doctorsCount},""").append('\n')
        append("""    "facilitiesCount": ${dataset.facilitiesCount},""").append('\n')
        append("""    "pharmaciesCount": ${dataset.pharmaciesCount},""").append('\n')
        append("""    "totalRecords": ${dataset.totalCount}""").append('\n')
        append("""  },""").append('\n')
        append("""  "records": [""")
        if (dataset.records.isNotEmpty()) append('\n')
        dataset.records.forEachIndexed { idx, rec ->
            append("    {\n")
            append("""      "id": ${j(rec.id)},""").append('\n')
            append("""      "category": ${j(rec.category)},""").append('\n')
            append("""      "name": ${j(rec.name)},""").append('\n')
            append("""      "specialtyOrType": ${j(rec.specialtyOrType)},""").append('\n')
            append("""      "subclassificationOrGroup": ${j(rec.subclassificationOrGroup)},""").append('\n')
            append("""      "primaryPhone": ${j(rec.primaryPhone)},""").append('\n')
            append("""      "additionalPhones": ${j(rec.additionalPhones)},""").append('\n')
            append("""      "email": ${j(rec.email)},""").append('\n')
            append("""      "address": ${j(rec.address)},""").append('\n')
            append("""      "locality": ${j(rec.locality)},""").append('\n')
            append("""      "workplaces": ${j(rec.workplaces)},""").append('\n')
            append("""      "schedule": ${j(rec.schedule)},""").append('\n')
            append("""      "whatsapp": ${j(rec.whatsapp)},""").append('\n')
            append("""      "telegram": ${j(rec.telegram)},""").append('\n')
            append("""      "instagram": ${j(rec.instagram)},""").append('\n')
            append("""      "website": ${j(rec.website)},""").append('\n')
            append("""      "mapsUrl": ${j(rec.mapsUrl)},""").append('\n')
            append("""      "latitude": ${rec.latitude?.toString() ?: "null"},""").append('\n')
            append("""      "longitude": ${rec.longitude?.toString() ?: "null"},""").append('\n')
            append("""      "homeDelivery": ${rec.homeDelivery?.toString() ?: "null"},""").append('\n')
            append("""      "isFavorite": ${rec.isFavorite},""").append('\n')
            append("""      "notesOrDescription": ${j(rec.notesOrDescription)}""").append('\n')
            append("    }")
            if (idx < dataset.records.lastIndex) append(",")
            append('\n')
        }
        append("  ]\n")
        append("}\n")
    }

    fun buildTxtString(dataset: DirectoryExportDataset): String = buildString {
        appendLine("==================================================================")
        appendLine("  MEDFAMILY · ${dataset.title}")
        appendLine("  Desarrollado por INNOVATECH")
        appendLine("==================================================================")
        appendLine("Alcance      : ${dataset.scopeLabel}")
        appendLine("Filtros      : ${dataset.filterSummary}")
        if (dataset.generatedBy.isNotBlank()) appendLine("Generado por : ${dataset.generatedBy}")
        appendLine("Fecha/Hora   : ${dataset.generatedAt}")
        appendLine("Resumen      : ${dataset.doctorsCount} médicos | ${dataset.facilitiesCount} centros | ${dataset.pharmaciesCount} farmacias (Total: ${dataset.totalCount})")
        appendLine("==================================================================")
        appendLine()
        dataset.records.forEachIndexed { idx, rec ->
            appendLine("${idx + 1}. [${rec.category}] ${rec.name}")
            if (rec.specialtyOrType.isNotBlank() || rec.subclassificationOrGroup.isNotBlank()) {
                appendLine("   Clasificación : ${listOf(rec.specialtyOrType, rec.subclassificationOrGroup).filter { it.isNotBlank() }.joinToString(" / ")}")
            }
            if (rec.primaryPhone.isNotBlank()) appendLine("   Teléfono      : ${rec.primaryPhone}")
            if (rec.additionalPhones.isNotBlank()) appendLine("   Otros tel.    : ${rec.additionalPhones}")
            if (rec.email.isNotBlank()) appendLine("   Correo        : ${rec.email}")
            if (rec.address.isNotBlank()) appendLine("   Dirección     : ${rec.address}")
            if (rec.locality.isNotBlank()) appendLine("   Localidad     : ${rec.locality}")
            if (rec.workplaces.isNotBlank()) appendLine("   Lugares/Grupo : ${rec.workplaces}")
            if (rec.schedule.isNotBlank()) appendLine("   Horario       : ${rec.schedule}")
            if (rec.whatsapp.isNotBlank()) appendLine("   WhatsApp      : ${rec.whatsapp}")
            if (rec.telegram.isNotBlank()) appendLine("   Telegram      : ${rec.telegram}")
            if (rec.instagram.isNotBlank()) appendLine("   Instagram     : ${rec.instagram}")
            if (rec.website.isNotBlank()) appendLine("   Web           : ${rec.website}")
            if (rec.mapsUrl.isNotBlank()) appendLine("   Google Maps   : ${rec.mapsUrl}")
            if (rec.homeDelivery != null) appendLine("   A domicilio   : ${if (rec.homeDelivery) "Sí" else "No"}")
            if (rec.isFavorite) appendLine("   Favorito      : Sí")
            if (rec.notesOrDescription.isNotBlank()) appendLine("   Notas         : ${rec.notesOrDescription}")
            appendLine("------------------------------------------------------------------")
        }
    }

    fun buildXlsxBytes(dataset: DirectoryExportDataset): ByteArray {
        val baos = ByteArrayOutputStream()
        writeExcelXlsx(dataset, baos)
        return baos.toByteArray()
    }

    fun writeExcelXlsx(dataset: DirectoryExportDataset, out: OutputStream) {
        val zip = ZipOutputStream(BufferedOutputStream(out))
        val xmlEsc = ReportExporter::xmlEscape
        val colName = ReportExporter::excelColName

        fun writeEntry(name: String, block: (BufferedWriter) -> Unit) {
            zip.putNextEntry(ZipEntry(name))
            val w = BufferedWriter(OutputStreamWriter(zip, Charsets.UTF_8))
            block(w)
            w.flush()
            zip.closeEntry()
        }

        fun strCell(w: BufferedWriter, col: Int, row: Int, value: String, styleId: Int = 0) {
            val ref = "${colName(col)}$row"
            val st = if (styleId > 0) """ s="$styleId"""" else ""
            w.append("""<c r="$ref" t="inlineStr"$st><is><t>${xmlEsc(value)}</t></is></c>""")
        }

        fun numCell(w: BufferedWriter, col: Int, row: Int, value: Number, styleId: Int = 0) {
            val ref = "${colName(col)}$row"
            val st = if (styleId > 0) """ s="$styleId"""" else ""
            w.append("""<c r="$ref"$st><v>$value</v></c>""")
        }

        writeEntry("[Content_Types].xml") { w ->
            w.append(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-officedocument.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""
            )
        }

        writeEntry("_rels/.rels") { w ->
            w.append(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )
        }

        writeEntry("xl/_rels/workbook.xml.rels") { w ->
            w.append(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
            )
        }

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

        writeEntry("xl/workbook.xml") { w ->
            w.append(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Resumen" sheetId="1" r:id="rId1"/>
    <sheet name="Directorio_Medico" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>"""
            )
        }

        // Sheet 1: Resumen
        writeEntry("xl/worksheets/sheet1.xml") { w ->
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            w.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            w.append("""<cols><col min="1" max="1" width="28" customWidth="1"/><col min="2" max="2" width="52" customWidth="1"/></cols>""")
            w.append("<sheetData>")
            var r = 1
            w.append("""<row r="$r">"""); strCell(w, 0, r, "MEDFAMILY — ${dataset.title}", 1); w.append("</row>"); r++
            val metaPairs = listOf(
                "Empresa" to "INNOVATECH",
                "Alcance" to dataset.scopeLabel,
                "Filtros" to dataset.filterSummary,
                "Generado por" to dataset.generatedBy,
                "Fecha y hora" to dataset.generatedAt
            ).filter { it.second.isNotBlank() }
            metaPairs.forEach { (k, v) ->
                w.append("""<row r="$r">"""); strCell(w, 0, r, k, 3); strCell(w, 1, r, v, 0); w.append("</row>"); r++
            }
            r++
            w.append("""<row r="$r">"""); strCell(w, 0, r, "Categoría", 2); strCell(w, 1, r, "Cantidad", 2); w.append("</row>"); r++
            listOf(
                "Médicos" to dataset.doctorsCount,
                "Establecimientos médicos" to dataset.facilitiesCount,
                "Farmacias" to dataset.pharmaciesCount,
                "Total general" to dataset.totalCount
            ).forEach { (lbl, count) ->
                w.append("""<row r="$r">"""); strCell(w, 0, r, lbl, 3); numCell(w, 1, r, count, 0); w.append("</row>"); r++
            }
            w.append("</sheetData></worksheet>")
        }

        // Sheet 2: Directorio_Medico con filtros automaticos
        val headers = listOf(
            "Categoría", "Nombre", "Especialidad / Tipo", "Subespecialidad / Naturaleza",
            "Teléfono principal", "Teléfonos adicionales", "Correo electrónico", "Dirección",
            "Localidad", "Lugares / Grupo", "Horario", "WhatsApp", "Telegram",
            "Instagram", "Sitio web", "Domicilio", "Favorito", "Notas / Descripción"
        )
        writeEntry("xl/worksheets/sheet2.xml") { w ->
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            w.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            w.append("<cols>")
            listOf(22, 28, 24, 24, 18, 24, 26, 32, 18, 28, 22, 18, 18, 18, 26, 12, 12, 34).forEachIndexed { idx, width ->
                w.append("""<col min="${idx + 1}" max="${idx + 1}" width="$width" customWidth="1"/>""")
            }
            w.append("</cols>")
            w.append("<sheetData>")
            w.append("""<row r="1">""")
            headers.forEachIndexed { colIdx, h -> strCell(w, colIdx, 1, h, 2) }
            w.append("</row>")

            dataset.records.forEachIndexed { rowOffset, rec ->
                val rowNum = rowOffset + 2
                val deliv = when (rec.homeDelivery) {
                    true -> "Sí"
                    false -> "No"
                    null -> ""
                }
                val vals = listOf(
                    rec.category, rec.name, rec.specialtyOrType, rec.subclassificationOrGroup,
                    rec.primaryPhone, rec.additionalPhones, rec.email, rec.address,
                    rec.locality, rec.workplaces, rec.schedule, rec.whatsapp, rec.telegram,
                    rec.instagram, rec.website, deliv, if (rec.isFavorite) "Sí" else "No", rec.notesOrDescription
                )
                w.append("""<row r="$rowNum">""")
                vals.forEachIndexed { colIdx, v -> strCell(w, colIdx, rowNum, v, 0) }
                w.append("</row>")
            }
            w.append("</sheetData>")
            val lastCol = colName(headers.lastIndex)
            w.append("""<autoFilter ref="A1:${lastCol}${dataset.records.size + 1}"/>""")
            w.append("</worksheet>")
        }

        zip.finish()
        zip.flush()
    }

    private fun writePdf(context: Context, dataset: DirectoryExportDataset, out: OutputStream) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val rowsPerPage = 16
        val chunks = dataset.records.chunked(rowsPerPage)
        val totalPages = chunks.size.coerceAtLeast(1)

        var doc: PdfDocument? = null
        var logoInnova: Bitmap? = null
        var logoMed: Bitmap? = null
        try {
            doc = PdfDocument()
            logoInnova = ReportExporter.loadScaledLogo(context, R.drawable.ic_innovatech_logo, 64)
            logoMed = ReportExporter.loadScaledLogo(context, R.drawable.ic_logo, 64)

            val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CORP_NAVY }
            val blueAccent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CORP_BLUE }
            val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CORP_LIGHT_BG }
            val zebraBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF8FAFC.toInt() }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_BORDER
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 15.5f
                isFakeBoldText = true
            }
            val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFD9E2EC.toInt()
                textSize = 8.8f
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_TEXT
                textSize = 8.4f
            }
            val boldBody = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_TEXT
                textSize = 8.4f
                isFakeBoldText = true
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_MUTED
                textSize = 7.6f
            }
            val headerCell = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 8.2f
                isFakeBoldText = true
            }
            val kpiNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CORP_NAVY
                textSize = 14f
                isFakeBoldText = true
            }
            val fit = ReportExporter::fitText

            chunks.forEachIndexed { pageIdx, pageRecords ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIdx + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas

                // Corporate Banner
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), 76f, navyPaint)
                canvas.drawRect(0f, 76f, pageWidth.toFloat(), 80f, blueAccent)
                var textStartX = margin
                logoInnova?.let {
                    canvas.drawBitmap(it, null, Rect(margin.toInt(), 18, (margin + 36).toInt(), 54), null)
                    textStartX = margin + 44f
                }
                logoMed?.let {
                    val rightX = (pageWidth - margin - 36).toInt()
                    canvas.drawBitmap(it, null, Rect(rightX, 18, (pageWidth - margin).toInt(), 54), null)
                }
                canvas.drawText(fit(dataset.title, pageWidth - textStartX - margin - 44f, whiteTitle), textStartX, 34f, whiteTitle)
                canvas.drawText(fit("${dataset.scopeLabel} · ${dataset.filterSummary}", pageWidth - textStartX - margin - 44f, whiteSub), textStartX, 50f, whiteSub)
                canvas.drawText("Generado: ${dataset.generatedAt} · INNOVATECH / MedFamily", textStartX, 63f, whiteSub)

                var curY = 92f
                if (pageIdx == 0) {
                    val cardW = (pageWidth - margin * 2 - 24f) / 4f
                    val kpis = listOf(
                        "Médicos" to dataset.doctorsCount,
                        "Centros de salud" to dataset.facilitiesCount,
                        "Farmacias" to dataset.pharmaciesCount,
                        "Total registros" to dataset.totalCount
                    )
                    kpis.forEachIndexed { idx, (label, value) ->
                        val x0 = margin + idx * (cardW + 8f)
                        val rect = RectF(x0, curY, x0 + cardW, curY + 46f)
                        canvas.drawRoundRect(rect, 8f, 8f, cardBg)
                        canvas.drawRoundRect(rect, 8f, 8f, borderPaint)
                        canvas.drawText(value.toString(), x0 + 10f, curY + 21f, kpiNumPaint)
                        canvas.drawText(fit(label, cardW - 18f, mutedPaint), x0 + 10f, curY + 37f, mutedPaint)
                    }
                    curY += 58f
                }

                // Columns: Categoria(84), Nombre(126), Esp/Tipo(106), Telefono(82), Direccion/Correo(125) = 523
                val colWidths = floatArrayOf(84f, 126f, 106f, 82f, 125f)
                val colTitles = arrayOf("Categoría", "Nombre", "Esp. / Tipo", "Teléfono", "Dirección / Correo")
                val rowH = if (pageIdx == 0) 36f else 39f

                canvas.drawRect(margin, curY, pageWidth - margin, curY + 22f, navyPaint)
                var hx = margin + 4f
                colTitles.forEachIndexed { idx, title ->
                    canvas.drawText(fit(title, colWidths[idx] - 6f, headerCell), hx, curY + 14.5f, headerCell)
                    hx += colWidths[idx]
                }
                curY += 22f

                pageRecords.forEachIndexed { rowIdx, rec ->
                    if (rowIdx % 2 == 1) {
                        canvas.drawRect(margin, curY, pageWidth - margin, curY + rowH, zebraBg)
                    }
                    canvas.drawRect(margin, curY, pageWidth - margin, curY + rowH, borderPaint)

                    val catText = rec.category + if (rec.isFavorite) " ★" else ""
                    val specText = listOf(rec.specialtyOrType, rec.subclassificationOrGroup)
                        .filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "—" }
                    val phoneText = rec.primaryPhone.ifBlank { "—" }
                    val contactLine1 = rec.address.ifBlank { rec.locality }.ifBlank { rec.email }.ifBlank { "—" }
                    val contactLine2 = rec.email.takeIf { it.isNotBlank() && it != contactLine1 }
                        ?: rec.workplaces.ifBlank { rec.schedule }

                    var cx = margin + 4f
                    canvas.drawText(fit(catText, colWidths[0] - 6f, bodyPaint), cx, curY + 14f, bodyPaint)
                    cx += colWidths[0]
                    canvas.drawText(fit(rec.name, colWidths[1] - 6f, boldBody), cx, curY + 14f, boldBody)
                    if (rec.additionalPhones.isNotBlank()) {
                        canvas.drawText(fit("Alt: ${rec.additionalPhones}", colWidths[1] - 6f, mutedPaint), cx, curY + 27f, mutedPaint)
                    }
                    cx += colWidths[1]
                    canvas.drawText(fit(specText, colWidths[2] - 6f, bodyPaint), cx, curY + 14f, bodyPaint)
                    if (rec.notesOrDescription.isNotBlank()) {
                        canvas.drawText(fit(rec.notesOrDescription, colWidths[2] - 6f, mutedPaint), cx, curY + 27f, mutedPaint)
                    }
                    cx += colWidths[2]
                    canvas.drawText(fit(phoneText, colWidths[3] - 6f, bodyPaint), cx, curY + 14f, bodyPaint)
                    if (rec.whatsapp.isNotBlank()) {
                        canvas.drawText(fit("WA: ${rec.whatsapp}", colWidths[3] - 6f, mutedPaint), cx, curY + 27f, mutedPaint)
                    }
                    cx += colWidths[3]
                    canvas.drawText(fit(contactLine1, colWidths[4] - 6f, bodyPaint), cx, curY + 14f, bodyPaint)
                    if (contactLine2.isNotBlank()) {
                        canvas.drawText(fit(contactLine2, colWidths[4] - 6f, mutedPaint), cx, curY + 27f, mutedPaint)
                    }
                    curY += rowH
                }

                // Footer
                canvas.drawText(
                    "Documento oficial generado con datos reales de MEDFAMILY · INNOVATECH",
                    margin,
                    pageHeight - 24f,
                    mutedPaint
                )
                val pageLabel = "Página ${pageIdx + 1} de $totalPages"
                canvas.drawText(pageLabel, pageWidth - margin - mutedPaint.measureText(pageLabel), pageHeight - 24f, mutedPaint)

                doc.finishPage(page)
            }
            doc.writeTo(out)
        } finally {
            runCatching { doc?.close() }
            runCatching { logoInnova?.recycle() }
            runCatching { logoMed?.recycle() }
        }
    }

    suspend fun exportToDownloads(
        context: Context,
        dataset: DirectoryExportDataset,
        format: ExportFormat
    ): ExportOutputResult = withContext(Dispatchers.IO) {
        val fileName = buildFileName(dataset.scope, format)
        val uriString = ReportExporter.saveToDownloads(context, fileName, format.mimeType) { out ->
            when (format) {
                ExportFormat.PDF -> writePdf(context, dataset, out)
                ExportFormat.EXCEL -> writeExcelXlsx(dataset, out)
                ExportFormat.CSV -> writeCsv(dataset, out)
                ExportFormat.JSON -> out.write(buildJsonString(dataset).toByteArray(Charsets.UTF_8))
                ExportFormat.TXT, ExportFormat.PNG -> out.write(buildTxtString(dataset).toByteArray(Charsets.UTF_8))
            }
            out.flush()
        }
        ExportOutputResult(
            fileName = fileName,
            message = "Directorio exportado correctamente en Descargas/MedFamily/$fileName",
            uriString = uriString
        )
    }

    fun shareExportedDirectory(context: Context, result: ExportOutputResult, format: ExportFormat) {
        runCatching {
            val uri = if (result.uriString.startsWith("content://")) {
                Uri.parse(result.uriString)
            } else {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(result.uriString))
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Directorio Médico MEDFAMILY — ${result.fileName}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Compartir directorio médico"))
        }.onFailure {
            Toast.makeText(context, "No se pudo compartir el archivo exportado.", Toast.LENGTH_SHORT).show()
        }
    }
}
