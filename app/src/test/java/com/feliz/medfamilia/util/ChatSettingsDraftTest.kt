package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatClosedWritePolicy
import com.feliz.medfamilia.data.model.ChatDayScheduleConfig
import com.feliz.medfamilia.data.model.ChatUserPrefs
import com.feliz.medfamilia.data.model.ChatWallpaperType
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.PresenceVisibilityMode
import com.feliz.medfamilia.ui.components.UnsavedChangesController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatSettingsDraftTest {

    @Test
    fun `ChatSettingsDraft detects dirty state minimally and distinguishes admin vs member`() {
        val cfg = FamilyChatConfig(
            allowMemberPin = true,
            allowMemberUnpin = false,
            adminOnly = false,
            disappearingDurationSeconds = ChatPolicies.TTL_OFF
        )
        val prefs = ChatUserPrefs(readReceiptsEnabled = true, notifyOnChatOpen = false)
        val orig = ChatSettingsDraft.fromState(cfg, prefs, PresenceVisibilityMode.ALL_FAMILIES, 5)

        // Sin cambios: limpio
        assertFalse(orig.hasChangesComparedTo(orig, isAdmin = true))
        assertFalse(orig.hasChangesComparedTo(orig, isAdmin = false))
        assertTrue(orig.diffAdminConfigUpdates(orig).first.isEmpty())

        // Cambio en preferencia personal: sucio para ambos y sin diff de admin
        val toggledReceipt = orig.copy(readReceiptsEnabled = false)
        assertTrue(toggledReceipt.hasUserPrefsChanges(orig))
        assertFalse(toggledReceipt.hasPresenceChanges(orig))
        assertTrue(toggledReceipt.hasChangesComparedTo(orig, isAdmin = false))
        assertTrue(toggledReceipt.diffAdminConfigUpdates(orig).first.isEmpty())

        // Cambio de privacidad/inactividad (clamping 1..60)
        val sameClamped = orig.copy(awayMinutes = 5)
        assertFalse(sameClamped.hasPresenceChanges(orig))
        val changedPresence = orig.copy(presenceVisibility = PresenceVisibilityMode.HIDDEN, awayMinutes = 15)
        assertTrue(changedPresence.hasPresenceChanges(orig))

        // Cambio en permiso de grupo: solo envía claves modificadas y solo aplica si isAdmin
        val changedAdmin = orig.copy(
            allowMemberPin = false,
            disappearingDurationSeconds = ChatPolicies.TTL_7_DAYS
        )
        assertTrue(changedAdmin.hasChangesComparedTo(orig, isAdmin = true))
        assertFalse(changedAdmin.hasChangesComparedTo(orig, isAdmin = false))
        val (updates, _) = changedAdmin.diffAdminConfigUpdates(orig)
        assertEquals(setOf("allowMemberPin", "disappearingDurationSeconds"), updates.keys)
        assertEquals(false, updates["allowMemberPin"])
        assertEquals(ChatPolicies.TTL_7_DAYS, updates["disappearingDurationSeconds"])

        // Revertir al valor original vuelve a limpio
        val reverted = changedAdmin.copy(
            allowMemberPin = true,
            disappearingDurationSeconds = ChatPolicies.TTL_OFF
        )
        assertFalse(reverted.hasChangesComparedTo(orig, isAdmin = true))
    }

    @Test
    fun `ChatScheduleDraft normalizes values and tracks dirty changes accurately`() {
        val baseDays = ChatScheduleEvaluator.applyScheduleToAllDays(7 * 60, 22 * 60, enabled = true)
        val cfg = FamilyChatConfig(
            autoScheduleEnabled = false,
            scheduleTimeZone = "America/Santo_Domingo",
            closedWritePolicy = ChatClosedWritePolicy.ADMINS_ONLY.name,
            daySchedules = baseDays
        )
        val orig = ChatScheduleDraft.fromConfig(cfg)
        val sameWithWhitespace = orig.copy(scheduleTimeZone = "  America/Santo_Domingo  ")
        assertFalse(sameWithWhitespace.hasChangesComparedTo(orig))

        val toggledEnabled = orig.copy(autoScheduleEnabled = true)
        assertTrue(toggledEnabled.hasChangesComparedTo(orig))

        val modifiedDay = orig.copy(
            daySchedules = baseDays.toMutableMap().apply {
                put("1", ChatDayScheduleConfig(enabled = true, openMinute = 8 * 60, closeMinute = 20 * 60))
            }
        )
        assertTrue(modifiedDay.hasChangesComparedTo(orig))
        assertFalse(modifiedDay.copy(daySchedules = baseDays).hasChangesComparedTo(orig))

        // Cambios en zona horaria, política de cierre y día deshabilitado
        assertTrue(orig.copy(scheduleTimeZone = "UTC").hasChangesComparedTo(orig))
        assertTrue(orig.copy(closedWritePolicy = ChatClosedWritePolicy.NO_ONE).hasChangesComparedTo(orig))
        val disabledMonday = orig.copy(
            daySchedules = baseDays.toMutableMap().apply {
                put("1", ChatDayScheduleConfig(enabled = false, openMinute = 7 * 60, closeMinute = 22 * 60))
            }
        )
        assertTrue(disabledMonday.hasChangesComparedTo(orig))

        // Acciones manuales (override / pausa) no alteran la igualdad del borrador de configuración
        val afterManualPause = cfg.copy(
            autoSchedulePaused = true,
            manualOverrideMode = "MANUAL_CLOSED"
        )
        assertFalse(ChatScheduleDraft.fromConfig(afterManualPause).hasChangesComparedTo(orig))

        // Validación del borrador
        assertTrue(orig.isValid())
        assertFalse(orig.copy(scheduleTimeZone = "").isValid())
        assertFalse(orig.copy(scheduleTimeZone = "Invalid/Zone_XYZ").isValid())
        assertFalse(
            orig.copy(
                daySchedules = baseDays.toMutableMap().apply {
                    put("2", ChatDayScheduleConfig(enabled = true, openMinute = -1, closeMinute = 1200))
                }
            ).isValid()
        )
        assertFalse(
            orig.copy(
                daySchedules = baseDays.toMutableMap().apply {
                    put("3", ChatDayScheduleConfig(enabled = true, openMinute = 60, closeMinute = 1440))
                }
            ).isValid()
        )
    }

    @Test
    fun `ChatWallpaperSelection treats null and DEFAULT identically`() {
        val defaultOpt = ChatWallpaperOption(
            id = "",
            title = "Predeterminado",
            subtitle = "",
            type = ChatWallpaperType.DEFAULT,
            colors = emptyList()
        )
        val solidOpt = ChatWallpaperOption(
            id = "sage_mist",
            title = "Verde salvia",
            subtitle = "",
            type = ChatWallpaperType.SOLID_COLOR,
            colors = listOf(0xFF9CAF88L)
        )
        assertEquals(ChatWallpaperSelection.keyFor(null), ChatWallpaperSelection.keyFor(defaultOpt))
        assertFalse(ChatWallpaperSelection.keyFor(solidOpt) == ChatWallpaperSelection.keyFor(null))
    }

    @Test
    fun `UnsavedChangesController guards exit and section switches, respects continue, discard, and markSaved`() {
        var dirty = false
        var exited = 0
        var navigatedToSchedule = 0
        val controller = UnsavedChangesController(
            hasUnsavedChangesProvider = { dirty },
            onConfirmExitProvider = { exited++ }
        )

        // Sin cambios: sale directo sin mostrar diálogo
        controller.requestExit()
        assertFalse(controller.showDialog)
        assertEquals(1, exited)

        // Con cambios: abre diálogo y no sale
        dirty = true
        controller.requestExit()
        assertTrue(controller.showDialog)
        assertEquals(1, exited)

        // "Seguir editando": cierra diálogo y conserva cambios (no sale)
        controller.dismissDialog()
        assertFalse(controller.showDialog)
        assertEquals(1, exited)

        // Intento de cambiar de sección con cambios pendientes: retiene la acción
        controller.requestAction { navigatedToSchedule++ }
        assertTrue(controller.showDialog)
        assertEquals(0, navigatedToSchedule)

        // "Descartar cambios": ejecuta la acción pendiente y cierra el diálogo
        controller.confirmDiscard()
        assertFalse(controller.showDialog)
        assertEquals(1, navigatedToSchedule)
        assertEquals(1, exited)

        // Tras guardar correctamente: no vuelve a pedir confirmación
        controller.markSaved()
        controller.requestExit()
        assertFalse(controller.showDialog)
        assertEquals(2, exited)

        // Al reentrar en edición: resetSaved reactiva la protección
        controller.resetSaved()
        controller.requestExit()
        assertTrue(controller.showDialog)
        assertEquals(2, exited)
    }
}
