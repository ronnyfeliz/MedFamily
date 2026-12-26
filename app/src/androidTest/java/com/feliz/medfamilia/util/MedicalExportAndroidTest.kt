package com.feliz.medfamilia.util

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.feliz.medfamilia.R
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class MedicalExportAndroidTest {

    @Test
    fun officialV1_0LogoResourceExistsWithOriginal1to1Proportions() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, R.drawable.ic_logo_v1_0, opts)
        assertTrue("Logo v1.0 must have positive width", opts.outWidth >= 1000)
        assertEquals("Logo v1.0 must preserve exact 1:1 square proportions", opts.outWidth, opts.outHeight)
    }

    @Test
    fun generatesAllFourFormatsPdfMultiPagePngMultiPageJsonTxtAndShareIntents() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        val admins = (1..48).map { idx ->
            ExportedAdministrationRecord(
                logId = "log_and_$idx",
                sourceSystem = "administration_log",
                treatmentId = "tr_and_1",
                treatmentName = "Tratamiento Neurológico Continuo",
                patientId = "pat_and_1",
                patientName = "María Fernanda Núñez",
                medicationId = "med_and_1",
                medicationName = "Carbidopa / Levodopa 25-250 mg",
                scheduledDate = String.format("2026-12-%02d", ((idx - 1) % 28) + 1),
                scheduledTime = "08:00",
                actualTime = "08:15",
                administeredAtMillis = 1734000000000L + idx * 60_000L,
                estado = if (idx == 5) "Tomado con dosis diferente" else if (idx == 6) "No tomado" else "Tomado según lo indicado",
                prescribedQuantity = 1.0,
                administeredQuantity = if (idx == 5) 0.5 else if (idx == 6) 0.0 else 1.0,
                unitLabel = "Pastillas",
                isDifferentDose = idx == 5,
                isNotTaken = idx == 6,
                fueraDeHorario = idx == 5,
                motivoORazon = if (idx == 5) "Indicó reducción temporal" else if (idx == 6) "Ayuno de laboratorio" else "",
                observaciones = "Registro real verificado #$idx",
                responsibleName = "Juan Pérez",
                responsibleUid = "u_and_1",
                planId = "pl_1",
                planVersion = 2,
                correctsLogId = if (idx == 7) "log_and_6" else null,
                supersededByLogId = if (idx == 6) "log_and_7" else null
            )
        }

        val histDoc = MedicalHistoryExportDocument(
            documentId = "and_doc_001",
            title = "Historial médico completo: María Fernanda Núñez",
            subtitle = "Trazabilidad clínica",
            scope = MedicalHistoryExportScope.FULL_PATIENT,
            scopeLabel = MedicalHistoryExportScope.FULL_PATIENT.label,
            periodLabel = "Historial completo registrado",
            startDateIso = "",
            endDateIso = "",
            generatedAtDisplay = "15/12/2026 16:50:00",
            generatedAtIso = "2026-12-15T20:50:00Z",
            generatedByName = "Juan Pérez",
            generatedByUid = "u_and_1",
            appVersion = "1.0.1",
            patients = listOf(
                ExportedPatientRecord(
                    patientId = "pat_and_1",
                    familyId = "fam_and",
                    userId = "u_and_1",
                    nombre = "María Fernanda Núñez",
                    fechaNacimiento = "1955-06-12",
                    sexo = "Femenino",
                    parentesco = "Madre",
                    grupoSanguineo = "A+",
                    telefono = "809-555-1234",
                    email = "maria@ejemplo.org",
                    alergias = "Sulfa, Yodo",
                    condicionesMedicas = "Parkinson en seguimiento",
                    observaciones = "Control trimestral",
                    completedTreatments = emptyList()
                )
            ),
            treatments = listOf(
                ExportedTreatmentRecord(
                    treatmentId = "tr_and_1",
                    familyId = "fam_and",
                    userId = "u_and_1",
                    ownerId = "u_and_1",
                    patientId = "pat_and_1",
                    patientName = "María Fernanda Núñez",
                    nombre = "Tratamiento Neurológico Continuo",
                    tipoTratamiento = "Dosis progresiva",
                    description = "Control diario",
                    estado = "Activo",
                    fechaInicio = "2026-10-01",
                    fechaFin = "",
                    completedDate = "",
                    completedTime = "",
                    completionDurationText = "",
                    completionPercentage = 72,
                    responsibleProfessional = "Dr. Méndez",
                    assignedMemberNames = listOf("Juan Pérez"),
                    notas = "No suspender bruscamente",
                    suspendReason = "",
                    archived = false,
                    medications = listOf(
                        ExportedTreatmentMedication(
                            medicationId = "med_and_1",
                            nombre = "Carbidopa / Levodopa",
                            tipo = "pastilla",
                            presentacion = "Pastilla",
                            unidadMedida = "Pastillas",
                            dosisPrescrita = 1.0,
                            cantidadPorToma = 1.0,
                            frecuencia = "Cada 8h",
                            stockActual = 30.0,
                            stockMinimo = 5.0,
                            archived = false,
                            modalityCode = "PROGRESSIVE",
                            modalityLabel = "Dosis progresiva",
                            planVersion = 2,
                            effectiveFromDate = "2026-10-01",
                            effectiveUntilDate = null,
                            daysOfWeekLabels = listOf("Diario"),
                            schedules = listOf(ExportedScheduleSlot("s1", "08:00", "09:00", 1.0, listOf("diario"))),
                            phases = listOf(
                                ExportedDosePhase("p1", "Fase 1", "2026-10-01", "2026-10-31", 1.5, "Pastillas", listOf("08:00"), emptyList())
                            ),
                            customEntries = emptyList(),
                            prnDetails = null,
                            planVersions = emptyList()
                        )
                    )
                )
            ),
            administrations = admins,
            corrections = emptyList(),
            therapies = emptyList()
        )

        // 1. PDF multi-page + readable via PdfRenderer + FileProvider URI
        val pdfArt = MedicalDocumentRenderer.generateHistoryToCache(context, histDoc, MedicalExportFormat.PDF).getOrThrow()
        val pdfFile = pdfArt.files.single()
        assertTrue(pdfFile.exists() && pdfFile.length() > 2000L)
        val header = ByteArray(4)
        pdfFile.inputStream().use { it.read(header) }
        assertEquals("%PDF", String(header, Charsets.US_ASCII))
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                assertTrue("Expected multi-page PDF, got ${renderer.pageCount}", renderer.pageCount >= 2)
            }
        }
        val pdfPreview = MedicalDocumentRenderer.loadPreviewBitmaps(pdfArt)
        assertTrue(pdfPreview.size >= 2)
        val pdfShare = MedicalDocumentRenderer.createShareChooserIntent(context, pdfArt)
        assertEquals(Intent.ACTION_CHOOSER, pdfShare.action)

        // 2. PNG multi-page high resolution + decodable Bitmap + ACTION_SEND_MULTIPLE
        val pngArt = MedicalDocumentRenderer.generateHistoryToCache(context, histDoc, MedicalExportFormat.PNG).getOrThrow()
        assertTrue("Expected multi-page PNG output, got ${pngArt.files.size}", pngArt.files.size >= 2)
        pngArt.files.forEach { f ->
            assertTrue(f.exists() && f.length() > 5000L)
            val bmp = BitmapFactory.decodeFile(f.absolutePath)
            assertNotNull(bmp)
            assertTrue("PNG resolution must be readable/high-res", bmp.width >= 1200 && bmp.height >= 1700)
            bmp.recycle()
        }
        val pngShareAll = MedicalDocumentRenderer.createShareChooserIntent(context, pngArt, selectedPageIndex = null)
        val innerIntentAll = IntentCompat.getParcelableExtra(pngShareAll, Intent.EXTRA_INTENT, Intent::class.java)
        assertEquals(Intent.ACTION_SEND_MULTIPLE, innerIntentAll?.action)
        val pngShareOne = MedicalDocumentRenderer.createShareChooserIntent(context, pngArt, selectedPageIndex = 0)
        val innerIntentOne = IntentCompat.getParcelableExtra(pngShareOne, Intent.EXTRA_INTENT, Intent::class.java)
        assertEquals(Intent.ACTION_SEND, innerIntentOne?.action)

        // 3. JSON UTF-8
        val jsonArt = MedicalDocumentRenderer.generateHistoryToCache(context, histDoc, MedicalExportFormat.JSON).getOrThrow()
        val parsed = JSONObject(jsonArt.files.single().readText(Charsets.UTF_8))
        assertEquals(48, parsed.getJSONArray("administrations").length())
        assertEquals("Sulfa, Yodo", parsed.getJSONArray("patients").getJSONObject(0).getString("alergias"))

        // 4. TXT UTF-8
        val txtArt = MedicalDocumentRenderer.generateHistoryToCache(context, histDoc, MedicalExportFormat.TXT).getOrThrow()
        val txtContent = txtArt.files.single().readText(Charsets.UTF_8)
        assertTrue(txtContent.contains("María Fernanda Núñez"))
        assertTrue(txtContent.contains("Sulfa, Yodo"))
        assertTrue(txtContent.contains("Tomado con dosis diferente"))

        // Cleanup cache artifacts generated by test
        (pdfArt.files + pngArt.files + jsonArt.files + txtArt.files).forEach { File(it.absolutePath).delete() }
    }
}
