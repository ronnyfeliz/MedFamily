package com.feliz.medfamilia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas unitarias de justificaciones obligatorias y verificación del caso de referencia
 * «LA VERDE» (stockInicial=30, cantidadPorToma=1, dosis=1, horarios 00:00..20:00 ventana 60 min).
 */
class DoseJustificationPolicyTest {

    // Parámetros reales de «LA VERDE» verificados en Firestore (treatment_medications/b2f7646a-...)
    private val laVerdeInitialStock = 30.0
    private val laVerdeDose = 1.0
    private val laVerdeFecha = DateTimeUtils.getTodayString()
    private val laVerdeHoraProg = "12:00"
    private val laVerdeVentanaInicio = "12:00"
    private val laVerdeVentanaFin = "13:00"

    @Test
    fun `1_reversion_con_justificacion_se_acepta_y_restaura_stock_LA_VERDE_sin_duplicar`() {
        val take = DoseStockPolicy.computeDeduction(doseAmount = laVerdeDose, currentStock = laVerdeInitialStock)
        assertEquals(1.0, take.actualDeducted, 1e-6)
        assertEquals(29.0, take.newStock, 1e-6)

        val reasonRes = DoseJustificationPolicy.validateMandatoryReason("  Marcada por error  ")
        assertTrue(reasonRes.isSuccess)
        assertEquals("Marcada por error", reasonRes.getOrNull())

        val rev = DoseStockPolicy.computeReversal(
            previousState = "TOMADO",
            savedStockDeducted = take.actualDeducted,
            doseAmount = laVerdeDose,
            currentStock = take.newStock
        )
        assertEquals(1.0, rev.delta, 1e-6)
        assertEquals(30.0, rev.newStock, 1e-6)
        assertEquals(0.0, rev.stockDeductedAfter, 1e-6)

        val obs = DoseJustificationPolicy.buildReversalObservation("TOMADO", "PENDIENTE", reasonRes.getOrThrow())
        assertTrue(obs.contains("TOMADO → PENDIENTE"))
        assertTrue(obs.contains("Marcada por error"))
    }

    @Test
    fun `1b_reversion_de_no_tomado_a_pendiente_no_modifica_stock_LA_VERDE`() {
        val rev = DoseStockPolicy.computeReversal(
            previousState = "NO TOMADO",
            savedStockDeducted = 0.0,
            doseAmount = laVerdeDose,
            currentStock = laVerdeInitialStock
        )
        assertEquals(0.0, rev.delta, 1e-6)
        assertEquals(laVerdeInitialStock, rev.newStock, 1e-6)
        assertEquals(0.0, rev.stockDeductedAfter, 1e-6)
        assertFalse(rev.isLegacyUnknown)

        val obs = DoseJustificationPolicy.buildReversalObservation("NO TOMADO", "PENDIENTE", "Me equivoqué")
        assertTrue(obs.contains("NO TOMADO → PENDIENTE"))
        assertTrue(obs.contains("Me equivoqué"))
    }

    @Test
    fun `2_reversion_sin_justificacion_o_solo_espacios_se_bloquea`() {
        assertTrue(DoseJustificationPolicy.validateMandatoryReason(null).isFailure)
        assertTrue(DoseJustificationPolicy.validateMandatoryReason("").isFailure)
        assertTrue(DoseJustificationPolicy.validateMandatoryReason("    \n\t  ").isFailure)
        assertTrue(DoseJustificationPolicy.validateMandatoryReason("x".repeat(501)).isFailure)
    }

    @Test
    fun `3_toma_dentro_del_horario_LA_VERDE_no_pide_justificacion_y_descuenta_1`() {
        val outside = DateTimeUtils.isOutsideScheduleWindow(
            fechaLog = laVerdeFecha,
            horaReal = "12:30",
            horaProgramada = laVerdeHoraProg,
            ventanaInicio = laVerdeVentanaInicio,
            ventanaFin = laVerdeVentanaFin
        )
        assertFalse(outside)
        val reason = DoseJustificationPolicy.validateOffScheduleReason(outside, null)
        assertTrue(reason.isSuccess)
        assertNull(reason.getOrNull())

        val deduction = DoseStockPolicy.computeDeduction(doseAmount = laVerdeDose, currentStock = laVerdeInitialStock)
        assertEquals(1.0, deduction.actualDeducted, 1e-6)
        assertEquals(29.0, deduction.newStock, 1e-6)
    }

    @Test
    fun `4_y_5_toma_fuera_de_horario_LA_VERDE_exige_justificacion_y_bloquea_si_falta`() {
        val outside = DateTimeUtils.isOutsideScheduleWindow(
            fechaLog = laVerdeFecha,
            horaReal = "15:10",
            horaProgramada = laVerdeHoraProg,
            ventanaInicio = laVerdeVentanaInicio,
            ventanaFin = laVerdeVentanaFin
        )
        assertTrue(outside)
        assertTrue(DoseJustificationPolicy.validateOffScheduleReason(outside, "").isFailure)
        assertTrue(DoseJustificationPolicy.validateOffScheduleReason(outside, "   ").isFailure)

        val valid = DoseJustificationPolicy.validateOffScheduleReason(outside, "Estaba fuera de casa")
        assertTrue(valid.isSuccess)
        assertEquals("Estaba fuera de casa", valid.getOrNull())
    }

    @Test
    fun `6_cancelar_o_detectar_transicion_de_reversion`() {
        assertTrue(DoseJustificationPolicy.isReversalTransition("tomado", "pendiente"))
        assertTrue(DoseJustificationPolicy.isReversalTransition("olvidado", "pendiente"))
        assertTrue(DoseJustificationPolicy.isReversalTransition("no_tomado", "pendiente"))
        assertTrue(DoseJustificationPolicy.isReversalTransition("no tomado", "pendiente"))
        assertTrue(DoseJustificationPolicy.isReversalTransition("tomado", "olvidado"))
        assertTrue(DoseJustificationPolicy.isReversalTransition("olvidado", "tomado"))
        assertTrue(DoseJustificationPolicy.isReversalTransition("no_tomado", "tomado"))
        assertFalse(DoseJustificationPolicy.isReversalTransition("pendiente", "tomado"))
        assertFalse(DoseJustificationPolicy.isReversalTransition("pendiente", "olvidado"))
        assertFalse(DoseJustificationPolicy.isReversalTransition("tomado", "tomado"))
    }
}
