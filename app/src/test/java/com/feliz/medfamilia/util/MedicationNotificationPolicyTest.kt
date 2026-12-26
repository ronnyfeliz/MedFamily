package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentSuspension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class MedicationNotificationPolicyTest {

    private val allEnabled = NotificationPreferencesSnapshot()

    @Test
    fun `1_source_preferences_prevent_or_bypass`() {
        assertTrue(MedicationNotificationPolicy.shouldScheduleMedicationSource(allEnabled, isTreatment = false))
        assertTrue(MedicationNotificationPolicy.shouldScheduleMedicationSource(allEnabled, isTreatment = true))

        // Desactivar tratamientos debe detener recordatorios de tratamientos incluso con meds activos
        val noTreatments = allEnabled.copy(treatmentRemindersEnabled = false)
        assertTrue(MedicationNotificationPolicy.shouldScheduleMedicationSource(noTreatments, isTreatment = false))
        assertFalse(MedicationNotificationPolicy.shouldScheduleMedicationSource(noTreatments, isTreatment = true))

        // Desactivar medicamentos detiene dosis sueltas y de tratamientos
        val noMeds = allEnabled.copy(medRemindersEnabled = false)
        assertFalse(MedicationNotificationPolicy.shouldScheduleMedicationSource(noMeds, isTreatment = false))
        assertFalse(MedicationNotificationPolicy.shouldScheduleMedicationSource(noMeds, isTreatment = true))

        // Interruptor maestro apaga todo
        val masterOff = allEnabled.copy(masterEnabled = false)
        assertFalse(MedicationNotificationPolicy.shouldScheduleMedicationSource(masterOff, isTreatment = false))
        assertFalse(MedicationNotificationPolicy.shouldScheduleMedicationSource(masterOff, isTreatment = true))
    }

    @Test
    fun `2_alarm_slots_respect_upcoming_and_pending_toggles`() {
        val noUpcoming = allEnabled.copy(upcomingDosesEnabled = false)
        assertFalse(MedicationNotificationPolicy.shouldAllowAlarmSlot(noUpcoming, "ANTES", isTreatment = true))
        assertTrue(MedicationNotificationPolicy.shouldAllowAlarmSlot(noUpcoming, "HORA", isTreatment = true))
        assertTrue(MedicationNotificationPolicy.shouldAllowAlarmSlot(noUpcoming, "PRE_CLOSE", isTreatment = true))
        assertTrue(MedicationNotificationPolicy.shouldAllowAlarmSlot(noUpcoming, "POST_CLOSE", isTreatment = true))

        val noPending = allEnabled.copy(pendingDosesEnabled = false)
        assertTrue(MedicationNotificationPolicy.shouldAllowAlarmSlot(noPending, "ANTES", isTreatment = true))
        assertTrue(MedicationNotificationPolicy.shouldAllowAlarmSlot(noPending, "HORA", isTreatment = true))
        assertFalse(MedicationNotificationPolicy.shouldAllowAlarmSlot(noPending, "PRE_CLOSE", isTreatment = true))
        assertFalse(MedicationNotificationPolicy.shouldAllowAlarmSlot(noPending, "POST_CLOSE", isTreatment = true))

        // Slots heredados quedan bloqueados incluso con todo encendido
        assertFalse(MedicationNotificationPolicy.shouldAllowAlarmSlot(allEnabled, "REC1", isTreatment = true))
        assertFalse(MedicationNotificationPolicy.shouldAllowAlarmSlot(allEnabled, "REC2", isTreatment = true))
        assertFalse(MedicationNotificationPolicy.shouldAllowAlarmSlot(allEnabled, "REC3", isTreatment = true))
        assertFalse(MedicationNotificationPolicy.shouldAllowAlarmSlot(allEnabled, "FINAL", isTreatment = true))
    }

    @Test
    fun `3_event_types_respect_exact_category_and_family_toggle`() {
        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(allEnabled.copy(missedDosesEnabled = false), "dose_missed", isFamilyEvent = false))
        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(allEnabled.copy(missedDosesEnabled = false), "dose_missed", isFamilyEvent = true))
        assertTrue(MedicationNotificationPolicy.shouldShowNotificationType(allEnabled.copy(stockAlertsEnabled = false), "dose_missed", isFamilyEvent = true))

        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(allEnabled.copy(stockAlertsEnabled = false), "stock", isFamilyEvent = false))
        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(allEnabled.copy(stockAlertsEnabled = false), "stock", isFamilyEvent = true))

        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(allEnabled.copy(infoEnabled = false), "generic", isFamilyEvent = false))
        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(allEnabled.copy(infoEnabled = false), "info", isFamilyEvent = false))

        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(allEnabled.copy(treatmentRemindersEnabled = false), "treatment_update", isFamilyEvent = true))
        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(allEnabled.copy(treatmentRemindersEnabled = false), "treatment_completed", isFamilyEvent = false))

        // Apagar Familia bloquea cualquier evento compartido entrante, pero no avisos personales
        val noFamily = allEnabled.copy(familyEnabled = false)
        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(noFamily, "dose_taken", isFamilyEvent = true))
        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(noFamily, "dose_missed", isFamilyEvent = true))
        assertFalse(MedicationNotificationPolicy.shouldShowNotificationType(noFamily, "stock", isFamilyEvent = true))
        assertTrue(MedicationNotificationPolicy.shouldShowNotificationType(noFamily, "dose_taken", isFamilyEvent = false))
        assertTrue(MedicationNotificationPolicy.shouldShowNotificationType(noFamily, "stock", isFamilyEvent = false))
    }

    @Test
    fun `4_unique_occurrence_ids_avoid_collisions_across_times_dates_and_treatments`() {
        val kMorning = MedicationNotificationPolicy.buildOccurrenceKey("med1", "trA", "sched1", "2026-12-26", "08:00")
        val kEvening = MedicationNotificationPolicy.buildOccurrenceKey("med1", "trA", "sched2", "2026-12-26", "20:00")
        val kTomorrow = MedicationNotificationPolicy.buildOccurrenceKey("med1", "trA", "sched1", "2026-12-27", "08:00")
        val kOtherTreat = MedicationNotificationPolicy.buildOccurrenceKey("med1", "trB", "sched1", "2026-12-26", "08:00")

        val keys = setOf(kMorning, kEvening, kTomorrow, kOtherTreat)
        assertEquals(4, keys.size)

        val notifIds = keys.map { MedicationNotificationPolicy.buildNotificationId(it, "HORA") }.toSet()
        val reqCodes = keys.map { MedicationNotificationPolicy.buildAlarmRequestCode(it, "HORA") }.toSet()
        assertEquals(4, notifIds.size)
        assertEquals(4, reqCodes.size)

        assertNotEquals(
            MedicationNotificationPolicy.buildNotificationId(kMorning, "ANTES"),
            MedicationNotificationPolicy.buildNotificationId(kMorning, "HORA")
        )
    }

    @Test
    fun `5_cancel_only_matches_target_dose_preserving_other_times_dates_and_treatments`() {
        val morning = ScheduledAlarmEntry(
            occurrenceKey = MedicationNotificationPolicy.buildOccurrenceKey("med1", "trA", "s_08", "2026-12-26", "08:00"),
            treatmentId = "trA",
            medicationId = "med1",
            scheduleKey = "s_08",
            date = "2026-12-26",
            timeHhMm = "08:00",
            slotTypes = setOf("ANTES", "HORA", "PRE_CLOSE", "POST_CLOSE")
        )
        val evening = ScheduledAlarmEntry(
            occurrenceKey = MedicationNotificationPolicy.buildOccurrenceKey("med1", "trA", "s_20", "2026-12-26", "20:00"),
            treatmentId = "trA",
            medicationId = "med1",
            scheduleKey = "s_20",
            date = "2026-12-26",
            timeHhMm = "20:00",
            slotTypes = setOf("ANTES", "HORA", "PRE_CLOSE", "POST_CLOSE")
        )
        val tomorrowMorning = morning.copy(
            occurrenceKey = MedicationNotificationPolicy.buildOccurrenceKey("med1", "trA", "s_08", "2026-12-27", "08:00"),
            date = "2026-12-27"
        )
        val otherTreatment = morning.copy(
            occurrenceKey = MedicationNotificationPolicy.buildOccurrenceKey("med1", "trB", "s_08", "2026-12-26", "08:00"),
            treatmentId = "trB"
        )

        assertTrue(MedicationNotificationPolicy.matchesDoseForCancellation(morning, "med1", "trA", "2026-12-26", "s_08", "8:00"))
        assertFalse(MedicationNotificationPolicy.matchesDoseForCancellation(evening, "med1", "trA", "2026-12-26", "s_08", "8:00"))
        assertFalse(MedicationNotificationPolicy.matchesDoseForCancellation(tomorrowMorning, "med1", "trA", "2026-12-26", "s_08", "8:00"))
        assertFalse(MedicationNotificationPolicy.matchesDoseForCancellation(otherTreatment, "med1", "trA", "2026-12-26", "s_08", "8:00"))

        // Plan-based cancellation by normalized horaProgramada
        val planMorning = morning.copy(scheduleKey = "plan_08:00")
        assertTrue(MedicationNotificationPolicy.matchesDoseForCancellation(planMorning, "med1", "trA", "2026-12-26", "", "8:00"))
        assertFalse(MedicationNotificationPolicy.matchesDoseForCancellation(evening.copy(scheduleKey = "plan_20:00"), "med1", "trA", "2026-12-26", "", "8:00"))
    }

    @Test
    fun `6_scheduled_entry_encode_decode_roundtrip`() {
        val original = ScheduledAlarmEntry(
            occurrenceKey = "trA|med1|s_08|2026-12-26|08:00",
            treatmentId = "trA",
            medicationId = "med1",
            scheduleKey = "s_08",
            date = "2026-12-26",
            timeHhMm = "08:00",
            slotTypes = setOf("ANTES", "HORA", "PRE_CLOSE", "POST_CLOSE")
        )
        val decoded = ScheduledAlarmEntry.decode(original.encode())
        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `7_remote_resolution_and_realtime_family_event_filtering`() {
        assertTrue(MedicationNotificationPolicy.isDoseAlreadyResolved("tomado"))
        assertTrue(MedicationNotificationPolicy.isDoseAlreadyResolved("OLVIDADO"))
        assertTrue(MedicationNotificationPolicy.isDoseAlreadyResolved("no_tomado"))
        assertTrue(MedicationNotificationPolicy.isDoseAlreadyResolved("omitido"))
        assertFalse(MedicationNotificationPolicy.isDoseAlreadyResolved("pendiente"))
        assertFalse(MedicationNotificationPolicy.isDoseAlreadyResolved(null))

        val now = 1_800_000_000_000L
        val base = AppNotification(
            id = "n1",
            userId = "uid_member",
            familyId = "fam_1",
            treatmentId = "tr_1",
            medicationId = "med_1",
            logId = "log_1",
            type = "dose_taken",
            mensaje = "Ana administró Losartán",
            createdAt = now - 2_000L
        )
        // Caso normal autorizado
        assertTrue(
            MedicationNotificationPolicy.shouldDisplayRealtimeFamilyEvent(
                notification = base,
                currentUid = "uid_member",
                authorizedFamilyIds = setOf("fam_1"),
                isInitialBaselineLoad = false,
                seenIds = emptySet(),
                locallyHandledIds = emptySet(),
                prefs = allEnabled,
                nowMillis = now
            )
        )
        // Carga inicial no genera pop-up
        assertFalse(
            MedicationNotificationPolicy.shouldDisplayRealtimeFamilyEvent(
                base, "uid_member", setOf("fam_1"), true, emptySet(), emptySet(), allEnabled, now
            )
        )
        // Duplicado o generado localmente no vuelve a mostrarse
        assertFalse(
            MedicationNotificationPolicy.shouldDisplayRealtimeFamilyEvent(
                base, "uid_member", setOf("fam_1"), false, setOf("n1"), emptySet(), allEnabled, now
            )
        )
        assertFalse(
            MedicationNotificationPolicy.shouldDisplayRealtimeFamilyEvent(
                base, "uid_member", setOf("fam_1"), false, emptySet(), setOf("n1"), allEnabled, now
            )
        )
        // Familia no autorizada / miembro removido / suspendido
        assertFalse(
            MedicationNotificationPolicy.shouldDisplayRealtimeFamilyEvent(
                base, "uid_member", setOf("other_fam"), false, emptySet(), emptySet(), allEnabled, now
            )
        )
        // Sesión cerrada
        assertFalse(
            MedicationNotificationPolicy.shouldDisplayRealtimeFamilyEvent(
                base, "", setOf("fam_1"), false, emptySet(), emptySet(), allEnabled, now
            )
        )
        // Notificación destinada a otro usuario
        assertFalse(
            MedicationNotificationPolicy.shouldDisplayRealtimeFamilyEvent(
                base.copy(userId = "uid_other"), "uid_member", setOf("fam_1"), false, emptySet(), emptySet(), allEnabled, now
            )
        )
        // Evento viejo (> 10 min)
        assertFalse(
            MedicationNotificationPolicy.shouldDisplayRealtimeFamilyEvent(
                base.copy(createdAt = now - 11 * 60 * 1000L), "uid_member", setOf("fam_1"), false, emptySet(), emptySet(), allEnabled, now
            )
        )
        // Evento personal (familyId vacío) no entra al monitor familiar
        assertFalse(
            MedicationNotificationPolicy.shouldDisplayRealtimeFamilyEvent(
                base.copy(familyId = ""), "uid_member", setOf("fam_1"), false, emptySet(), emptySet(), allEnabled, now
            )
        )
    }

    @Test
    fun `8_treatment_active_date_and_family_permissions_integration`() {
        val fam = Family(familyId = "fam1", name = "Familia Feliz", createdBy = "owner", ownerId = "owner")
        val authorizedCaregiver = FamilyMember(
            uid = "care1",
            role = "cuidador",
            permissions = FamilyPermissions.operational()
        )
        val suspendedMember = FamilyMember(
            uid = "susp1",
            role = "cuidador",
            permissions = FamilyPermissions.operational(),
            permissionsSuspended = true
        )
        val noViewMember = FamilyMember(
            uid = "none1",
            role = "readonly",
            permissions = FamilyPermissions(medView = false, treatView = false, medScheduleReminders = false)
        )
        val treatment = Treatment(
            treatmentId = "tr1",
            familyId = "fam1",
            ownerId = "owner",
            estado = "Activo",
            fechaInicio = "2026-12-20",
            fechaFin = "2026-12-30",
            suspensions = listOf(TreatmentSuspension(fromDate = "2026-12-24", toDate = "2026-12-25"))
        )

        assertTrue(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(fam, authorizedCaregiver, treatment, "care1"))
        assertFalse(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(fam, suspendedMember, treatment, "susp1"))
        assertFalse(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(fam, noViewMember, treatment, "none1"))

        assertFalse(MedicationNotificationPolicy.isTreatmentActiveOnDate(treatment, LocalDate.of(2026, 12, 19)))
        assertFalse(MedicationNotificationPolicy.isTreatmentActiveOnDate(treatment, LocalDate.of(2026, 12, 24)))
        assertTrue(MedicationNotificationPolicy.isTreatmentActiveOnDate(treatment, LocalDate.of(2026, 12, 26)))
        assertFalse(MedicationNotificationPolicy.isTreatmentActiveOnDate(treatment, LocalDate.of(2026, 12, 31)))

        // Comprobación de zona horaria distinta usando DoseAutoClosurePolicy
        val santoDomingo = ZoneId.of("America/Santo_Domingo")
        val utc = ZoneId.of("UTC")
        val msDr = DoseAutoClosurePolicy.computeScheduledAtMillis("2026-12-26", "08:00", santoDomingo)
        val msUtc = DoseAutoClosurePolicy.computeScheduledAtMillis("2026-12-26", "08:00", utc)
        assertNotNull(msDr)
        assertNotNull(msUtc)
        assertEquals(4 * 60 * 60 * 1000L, msDr!! - msUtc!!)
    }

    @Test
    fun `9_categories_and_routes_for_medication_and_treatment_events`() {
        val taken = AppNotification(id = "1", type = "dose_taken", treatmentId = "tr1", medicationId = "m1", logId = "l1")
        val missed = AppNotification(id = "2", type = "dose_missed", treatmentId = "tr1", medicationId = "m1", logId = "l1")
        val completed = AppNotification(id = "3", type = "treatment_completed", treatmentId = "tr1")
        val stock = AppNotification(id = "4", type = "stock", medicationId = "m1", targetRoute = "stock")
        val pendingAlarm = AppNotification(id = "5", type = MedicationNotificationPolicy.notificationTypeForSlot("POST_CLOSE"), treatmentId = "tr1")

        assertEquals(NotificationCategory.MEDICATIONS, NotificationCenterEngine.resolveCategory(taken))
        assertEquals(NotificationCategory.MEDICATIONS, NotificationCenterEngine.resolveCategory(missed))
        assertEquals(NotificationCategory.TREATMENTS, NotificationCenterEngine.resolveCategory(completed))
        assertEquals(NotificationCategory.STOCK_SHOPPING, NotificationCenterEngine.resolveCategory(stock))
        assertEquals(NotificationCategory.MEDICATIONS, NotificationCenterEngine.resolveCategory(pendingAlarm))
        assertEquals("treatment_home/tr1", NotificationNavigation.resolveRoute(taken))
        assertEquals("stock", NotificationNavigation.resolveRoute(stock))
    }

    @Test
    fun `10_midnight_crossing_before_and_after_slots_land_on_real_dates`() {
        // Caso 1: toma a las 00:05 -> ANTES debe disparar el día anterior a las 23:50
        val earlyMorning = java.time.LocalTime.of(0, 5)
        val earlySlots = MedicationFormSpec.computeAlarmSlots(earlyMorning, earlyMorning, minutesBefore = 15)
        val beforeSlot = earlySlots.first { it.type == "ANTES" }
        assertEquals(-15L, beforeSlot.offsetMinutes)
        val beforeDateTime = MedicationFormSpec.computeSlotTriggerDateTime(
            targetDate = LocalDate.of(2026, 12, 27),
            hora = earlyMorning,
            offsetMinutes = beforeSlot.offsetMinutes
        )
        assertEquals(java.time.LocalDateTime.of(2026, 12, 26, 23, 50), beforeDateTime)

        // Caso 2: ventana 23:45 -> 00:30 (45 min) -> PRE_CLOSE (00:15) y POST_CLOSE (00:45) caen al día siguiente
        val lateNight = java.time.LocalTime.of(23, 45)
        val windowEnd = java.time.LocalTime.of(0, 30)
        val lateSlots = MedicationFormSpec.computeAlarmSlots(lateNight, windowEnd, minutesBefore = 15)
        val byType = lateSlots.associateBy { it.type }
        val baseDate = LocalDate.of(2026, 12, 26)
        assertEquals(
            java.time.LocalDateTime.of(2026, 12, 26, 23, 30),
            MedicationFormSpec.computeSlotTriggerDateTime(baseDate, lateNight, byType.getValue("ANTES").offsetMinutes)
        )
        assertEquals(
            java.time.LocalDateTime.of(2026, 12, 26, 23, 45),
            MedicationFormSpec.computeSlotTriggerDateTime(baseDate, lateNight, byType.getValue("HORA").offsetMinutes)
        )
        assertEquals(
            java.time.LocalDateTime.of(2026, 12, 27, 0, 15),
            MedicationFormSpec.computeSlotTriggerDateTime(baseDate, lateNight, byType.getValue("PRE_CLOSE").offsetMinutes)
        )
        assertEquals(
            java.time.LocalDateTime.of(2026, 12, 27, 0, 45),
            MedicationFormSpec.computeSlotTriggerDateTime(baseDate, lateNight, byType.getValue("POST_CLOSE").offsetMinutes)
        )
    }

    @Test
    fun `11_custom_lead_times_short_window_and_alarm_display_labels`() {
        val h = java.time.LocalTime.of(8, 0)
        // minutesBefore = 0 omite ANTES
        val noLead = MedicationFormSpec.computeAlarmSlots(h, h, minutesBefore = 0)
        assertTrue(noLead.none { it.type == "ANTES" })
        assertTrue(noLead.any { it.type == "HORA" })
        assertTrue(noLead.any { it.type == "POST_CLOSE" })

        // minutesBefore = 60 -> -60 min, "En 1 hora"
        val hourLead = MedicationFormSpec.computeAlarmSlots(h, h, minutesBefore = 60).first { it.type == "ANTES" }
        assertEquals(-60L, hourLead.offsetMinutes)
        assertEquals("En 1 hora", hourLead.messagePrefix)

        // Ventana corta de 10 min omite PRE_CLOSE (evita sonar antes de HORA) y conserva POST_CLOSE (08:25)
        val shortWindow = MedicationFormSpec.computeAlarmSlots(h, java.time.LocalTime.of(8, 10))
        assertEquals(listOf("ANTES", "HORA", "POST_CLOSE"), shortWindow.map { it.type })
        assertEquals(listOf(-15L, 0L, 25L), shortWindow.map { it.offsetMinutes })

        // Etiqueta legible identifica medicamento + dosis + tratamiento
        assertEquals("1 tableta", MedicationFormSpec.formatDoseQuantityLabel(1.0, "tableta"))
        assertEquals("2.5 ml", MedicationFormSpec.formatDoseQuantityLabel(2.5, "ml"))
        assertEquals("", MedicationFormSpec.formatDoseQuantityLabel(0.0, "tableta"))
        assertEquals(
            "Losartán (1 tableta) · Hipertensión",
            MedicationFormSpec.formatAlarmDisplayLabel("Losartán", "1 tableta", "Hipertensión")
        )
        assertEquals(
            "Vitamina D (1 cápsula)",
            MedicationFormSpec.formatAlarmDisplayLabel("Vitamina D", "1 cápsula", "")
        )
    }

    @Test
    fun `12_coincident_meds_reprogramming_personal_isolation_and_assignments`() {
        // Dos medicamentos distintos a la misma hora 08:00 no colisionan
        val med1Key = MedicationNotificationPolicy.buildOccurrenceKey("med1", "trA", "s1", "2026-12-26", "08:00")
        val med2Key = MedicationNotificationPolicy.buildOccurrenceKey("med2", "trA", "s2", "2026-12-26", "08:00")
        assertNotEquals(med1Key, med2Key)
        assertNotEquals(
            MedicationNotificationPolicy.buildNotificationId(med1Key, "HORA"),
            MedicationNotificationPolicy.buildNotificationId(med2Key, "HORA")
        )
        assertNotEquals(
            MedicationNotificationPolicy.buildAlarmRequestCode(med1Key, "HORA"),
            MedicationNotificationPolicy.buildAlarmRequestCode(med2Key, "HORA")
        )

        // Reprogramar de 08:00 a 09:00 genera nueva clave para podar la obsoleta
        val oldKey = MedicationNotificationPolicy.buildOccurrenceKey("med1", "trA", "s1", "2026-12-26", "08:00")
        val newKey = MedicationNotificationPolicy.buildOccurrenceKey("med1", "trA", "s1", "2026-12-26", "09:00")
        assertNotEquals(oldKey, newKey)

        // Tratamiento personal: solo el propietario recibe recordatorios
        val personal = Treatment(treatmentId = "tp1", familyId = "", ownerId = "owner", estado = "Activo")
        assertTrue(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(null, null, personal, "owner"))
        assertFalse(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(null, null, personal, "stranger"))

        // Tratamiento familiar con asignación explícita: solo asignados + owner/admin principal
        val fam = Family(familyId = "f1", name = "F1", createdBy = "owner", ownerId = "owner")
        val assigned = FamilyMember(uid = "u_assigned", role = "cuidador", permissions = FamilyPermissions.operational())
        val unassigned = FamilyMember(uid = "u_other", role = "cuidador", permissions = FamilyPermissions.operational())
        val trAssigned = Treatment(
            treatmentId = "tf1",
            familyId = "f1",
            ownerId = "owner",
            estado = "Activo",
            assignedMemberUids = listOf("u_assigned")
        )
        assertTrue(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(fam, assigned, trAssigned, "u_assigned"))
        assertFalse(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(fam, unassigned, trAssigned, "u_other"))
        val recipients = FamilyPermissionsPolicy.filterAuthorizedNotificationRecipients(
            family = fam,
            members = listOf(assigned, unassigned),
            treatment = trAssigned,
            actorUid = "owner"
        )
        assertEquals(listOf("u_assigned"), recipients.map { it.uid })
    }

    @Test
    fun `13_quiet_hours_normal_midnight_and_medical_alert_protection`() {
        // Ventana nocturna 22:00 - 07:00 que cruza medianoche
        assertTrue(MedicationNotificationPolicy.isWithinQuietHours(java.time.LocalTime.of(22, 0), true, "22:00", "07:00"))
        assertTrue(MedicationNotificationPolicy.isWithinQuietHours(java.time.LocalTime.of(23, 30), true, "22:00", "07:00"))
        assertTrue(MedicationNotificationPolicy.isWithinQuietHours(java.time.LocalTime.of(3, 15), true, "22:00", "07:00"))
        assertFalse(MedicationNotificationPolicy.isWithinQuietHours(java.time.LocalTime.of(7, 0), true, "22:00", "07:00"))
        assertFalse(MedicationNotificationPolicy.isWithinQuietHours(java.time.LocalTime.of(12, 0), true, "22:00", "07:00"))

        // Ventana diurna 13:00 - 15:00
        assertTrue(MedicationNotificationPolicy.isWithinQuietHours(java.time.LocalTime.of(13, 0), true, "13:00", "15:00"))
        assertTrue(MedicationNotificationPolicy.isWithinQuietHours(java.time.LocalTime.of(14, 59), true, "13:00", "15:00"))
        assertFalse(MedicationNotificationPolicy.isWithinQuietHours(java.time.LocalTime.of(15, 0), true, "13:00", "15:00"))

        // Ventana vacía (inicio == fin) nunca silencia 24 h
        assertFalse(MedicationNotificationPolicy.isWithinQuietHours(java.time.LocalTime.of(2, 0), true, "08:00", "08:00"))
        assertFalse(MedicationNotificationPolicy.isWithinQuietHours(java.time.LocalTime.of(23, 30), false, "22:00", "07:00"))

        val quietPrefs = allEnabled.copy(quietHoursEnabled = true, quietHoursStart = "22:00", quietHoursEnd = "07:00")
        val midnight = java.time.LocalTime.of(23, 30)
        // Avisos no críticos se silencian en horario silencioso (canal silencioso, no eliminados)
        assertTrue(MedicationNotificationPolicy.shouldSilenceForQuietHours(quietPrefs, "info", midnight))
        assertTrue(MedicationNotificationPolicy.shouldSilenceForQuietHours(quietPrefs, "generic", midnight))
        assertTrue(MedicationNotificationPolicy.shouldSilenceForQuietHours(quietPrefs, "chat_message", midnight))
        assertTrue(MedicationNotificationPolicy.shouldSilenceForQuietHours(quietPrefs, "family", midnight))
        assertEquals(NotificationHelper.CHANNEL_INFO_QUIET_ID, MedicationNotificationPolicy.channelIdForType("info", quietPrefs, midnight))

        // Recordatorios médicos críticos NUNCA se silencian ni se omiten
        assertFalse(MedicationNotificationPolicy.shouldSilenceForQuietHours(quietPrefs, "medication_reminder", midnight))
        assertFalse(MedicationNotificationPolicy.shouldSilenceForQuietHours(quietPrefs, "dose_pending", midnight))
        assertFalse(MedicationNotificationPolicy.shouldSilenceForQuietHours(quietPrefs, "dose_missed", midnight))
        assertFalse(MedicationNotificationPolicy.shouldSilenceForQuietHours(quietPrefs, "dose_taken", midnight))
        assertFalse(MedicationNotificationPolicy.shouldSilenceForQuietHours(quietPrefs, "dose_reversal", midnight))
        assertFalse(MedicationNotificationPolicy.shouldSilenceForQuietHours(quietPrefs, "treatment_update", midnight))
        assertFalse(MedicationNotificationPolicy.shouldSilenceForQuietHours(quietPrefs, "stock", midnight))
        assertEquals(NotificationHelper.CHANNEL_ID, MedicationNotificationPolicy.channelIdForType("medication_reminder", quietPrefs, midnight))
    }

    @Test
    fun `14_exact_four_slots_short_windows_periodic_intervals_and_pending_toggle`() {
        val eightAm = java.time.LocalTime.of(8, 0)
        val nineAm = java.time.LocalTime.of(9, 0)
        val tenAm = java.time.LocalTime.of(10, 0)

        // Ventana estándar 60 min (08:00 -> 09:00): exactamente 4 avisos (07:45, 08:00, 08:45, 09:15)
        val stdSlots = MedicationFormSpec.computeAlarmSlots(eightAm, nineAm, minutesBefore = 15)
        assertEquals(listOf("ANTES", "HORA", "PRE_CLOSE", "POST_CLOSE"), stdSlots.map { it.type })
        assertEquals(listOf(-15L, 0L, 45L, 75L), stdSlots.map { it.offsetMinutes })

        // Ventana 120 min (08:00 -> 10:00): 07:45, 08:00, 09:45, 10:15
        val longSlots = MedicationFormSpec.computeAlarmSlots(eightAm, tenAm, minutesBefore = 15)
        assertEquals(listOf("ANTES", "HORA", "PRE_CLOSE", "POST_CLOSE"), longSlots.map { it.type })
        assertEquals(listOf(-15L, 0L, 105L, 135L), longSlots.map { it.offsetMinutes })

        // Ventana corta 25 min: 07:45, 08:00, 08:10, 08:40 (sin duplicados)
        val tightSlots = MedicationFormSpec.computeAlarmSlots(eightAm, java.time.LocalTime.of(8, 25), minutesBefore = 15)
        assertEquals(listOf("ANTES", "HORA", "PRE_CLOSE", "POST_CLOSE"), tightSlots.map { it.type })
        assertEquals(listOf(-15L, 0L, 10L, 40L), tightSlots.map { it.offsetMinutes })

        // Intervalos reales de `reminder_frequency`
        assertEquals(1L, MedicationNotificationPolicy.intervalDaysForReminderFrequency("daily"))
        assertEquals(3L, MedicationNotificationPolicy.intervalDaysForReminderFrequency("3_days"))
        assertEquals(5L, MedicationNotificationPolicy.intervalDaysForReminderFrequency("5_days"))
        assertEquals(7L, MedicationNotificationPolicy.intervalDaysForReminderFrequency("weekly"))
        assertEquals(14L, MedicationNotificationPolicy.intervalDaysForReminderFrequency("2_weeks"))
        assertEquals(null, MedicationNotificationPolicy.intervalDaysForReminderFrequency("off"))

        // PRE_CLOSE y POST_CLOSE se clasifican como dose_pending (crítico, no silenciado en horario silencioso)
        assertEquals("dose_pending", MedicationNotificationPolicy.notificationTypeForSlot("PRE_CLOSE"))
        assertEquals("dose_pending", MedicationNotificationPolicy.notificationTypeForSlot("POST_CLOSE"))
        assertFalse(MedicationNotificationPolicy.shouldAllowAlarmSlot(allEnabled.copy(pendingDosesEnabled = false), "PRE_CLOSE", true))
        assertFalse(MedicationNotificationPolicy.shouldAllowAlarmSlot(allEnabled.copy(pendingDosesEnabled = false), "POST_CLOSE", true))
        assertFalse(MedicationNotificationPolicy.shouldSilenceForQuietHours(
            allEnabled.copy(quietHoursEnabled = true, quietHoursStart = "22:00", quietHoursEnd = "07:00"),
            MedicationNotificationPolicy.notificationTypeForSlot("POST_CLOSE"),
            java.time.LocalTime.of(23, 30)
        ))
    }

    @Test
    fun `15_concurrent_log_reconciliation_never_overwrites_taken_or_reverted_states`() {
        val takenByOther = com.feliz.medfamilia.data.model.MedicationLog(
            logId = "med1_s1_2026-12-26",
            medicationId = "med1",
            scheduleId = "s1",
            treatmentId = "tr1",
            familyId = "fam1",
            userId = "care1",
            fecha = "2026-12-26",
            horaProgramada = "08:00",
            estado = "tomado",
            horaReal = "08:04"
        )
        val pendingCandidateSameId = takenByOther.copy(userId = "admin1", estado = "pendiente", horaReal = null)
        val pendingCandidateSameTime = takenByOther.copy(logId = "med1_plan_0800_2026-12-26", userId = "admin1", estado = "pendiente", horaReal = null, horaProgramada = "8:00")
        val missingEvening = takenByOther.copy(logId = "med1_s2_2026-12-26", scheduleId = "s2", horaProgramada = "20:00", estado = "pendiente", horaReal = null)

        val reconciled = DailyTreatmentDosePlanner.reconcileWithAuthoritativeLogs(
            authoritativeLogs = listOf(takenByOther),
            candidates = listOf(pendingCandidateSameId, pendingCandidateSameTime, missingEvening)
        )
        assertEquals(2, reconciled.size)
        val morning = reconciled.first { it.horaProgramada == "08:00" }
        assertEquals("tomado", morning.estado)
        assertEquals("08:04", morning.horaReal)
        assertEquals("care1", morning.userId)
        assertEquals("med1_s1_2026-12-26", morning.logId)
        assertEquals("20:00", reconciled[1].horaProgramada)
    }

    @Test
    fun `16_vibration_preference_routes_to_novib_channels_without_breaking_quiet_hours`() {
        val vibOn = allEnabled.copy(vibrationEnabled = true, quietHoursEnabled = false)
        val vibOff = allEnabled.copy(vibrationEnabled = false, quietHoursEnabled = false)
        val quietAndNoVib = allEnabled.copy(
            vibrationEnabled = false,
            quietHoursEnabled = true,
            quietHoursStart = "22:00",
            quietHoursEnd = "07:00"
        )

        assertEquals(NotificationHelper.CHANNEL_ID, MedicationNotificationPolicy.channelIdForType("dose_pending", vibOn))
        assertEquals(NotificationHelper.CHANNEL_ID_NO_VIB, MedicationNotificationPolicy.channelIdForType("dose_pending", vibOff))
        assertEquals(NotificationHelper.CHANNEL_TAKEN_ID_NO_VIB, MedicationNotificationPolicy.channelIdForType("dose_taken", vibOff))
        assertEquals(NotificationHelper.CHANNEL_NOT_TAKEN_ID_NO_VIB, MedicationNotificationPolicy.channelIdForType("dose_missed", vibOff))
        assertEquals(NotificationHelper.CHANNEL_STOCK_ID_NO_VIB, MedicationNotificationPolicy.channelIdForType("stock", vibOff))
        assertEquals(NotificationHelper.CHANNEL_ID_NO_VIB, NotificationHelper.resolveChannelId(NotificationHelper.CHANNEL_ID_NO_VIB, false))
        assertEquals(
            NotificationHelper.CHANNEL_INFO_QUIET_ID,
            MedicationNotificationPolicy.channelIdForType("info", quietAndNoVib, java.time.LocalTime.of(23, 30))
        )
        assertEquals(
            NotificationHelper.CHANNEL_ID_NO_VIB,
            MedicationNotificationPolicy.channelIdForType("dose_pending", quietAndNoVib, java.time.LocalTime.of(23, 30))
        )
    }
}
