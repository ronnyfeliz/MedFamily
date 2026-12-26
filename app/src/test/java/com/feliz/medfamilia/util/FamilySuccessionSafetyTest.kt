package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentSuspension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Escenarios obligatorios de administración familiar.
 *
 * La regla de oro: la eliminación de una familia, la salida de un integrante o
 * una transferencia administrativa nunca pierden información médica histórica.
 */
class FamilySuccessionSafetyTest {

    private fun family(
        createdBy: String = "creator",
        ownerId: String = "creator"
    ) = Family(
        familyId = "fam-1",
        name = "Familia Pérez",
        createdBy = createdBy,
        ownerId = ownerId
    )

    private fun member(uid: String, role: String, joinedAt: Long) =
        FamilyMember(uid = uid, role = role, joinedAt = joinedAt)

    // 1. El creador sale cuando existen administradores designados.
    @Test
    fun `creador sale con administradores y hereda el administrador mas antiguo`() {
        val members = listOf(
            member("creator", "admin", 1),
            member("admin-viejo", "admin", 10),
            member("admin-nuevo", "admin", 50),
            member("cuidador", "cuidador", 5)
        )

        val successor = FamilySuccessionPolicy.selectOwnerSuccessor(members, "creator")

        assertEquals("admin-viejo", successor)
    }

    // 2. El creador sale sin administradores designados.
    @Test
    fun `creador sale sin administradores y hereda el integrante mas antiguo`() {
        val members = listOf(
            member("creator", "admin", 1),
            member("antiguo", "cuidador", 10),
            member("reciente", "readonly", 99)
        )

        val successor = FamilySuccessionPolicy.selectOwnerSuccessor(members, "creator")

        assertEquals("antiguo", successor)
    }

    // 3. La salida de un administrador distinto del propietario no cambia la propiedad.
    @Test
    fun `salida de un administrador distinto no altera la propiedad`() {
        val f = family(ownerId = "creator")
        val members = listOf(
            member("creator", "admin", 1),
            member("admin-2", "admin", 10),
            member("cuidador", "cuidador", 20)
        )

        assertFalse(FamilySuccessionPolicy.shouldTransferOnLeave(f, members, "admin-2"))
        assertEquals("creator", FamilySuccessionPolicy.ownerId(f))
    }

    // 4. El último administrador que sale transfiere la administración.
    @Test
    fun `ultimo administrador que sale transfiere al integrante mas antiguo`() {
        val f = family(createdBy = "fundador", ownerId = "fundador")
        val members = listOf(
            member("admin-unico", "admin", 5),
            member("cuidador", "cuidador", 30)
        )

        assertTrue(FamilySuccessionPolicy.shouldTransferOnLeave(f, members, "admin-unico"))
        assertEquals(
            "cuidador",
            FamilySuccessionPolicy.selectOwnerSuccessor(members, "admin-unico")
        )
    }

    // 5. Un administrador no puede expulsar al creador original.
    @Test
    fun `administrador no puede expulsar al creador original`() {
        val f = family(createdBy = "creator", ownerId = "otro-admin")
        val creator = member("creator", "admin", 1)
        val otherAdmin = member("otro-admin", "admin", 10)

        assertFalse(
            FamilySuccessionPolicy.canRemoveMember(f, "otro-admin", "admin", creator)
        )
        assertTrue(
            FamilySuccessionPolicy.canRemoveMember(f, "otro-admin", "admin", member("cuidador", "cuidador", 20))
        )
        assertFalse(
            FamilySuccessionPolicy.canRemoveMember(f, "cuidador", "cuidador", otherAdmin)
        )
    }

    // 6. Solo el propietario puede eliminar la familia (y la eliminación es lógica).
    @Test
    fun `solo el propietario puede eliminar la familia`() {
        val f = family(ownerId = "creator")

        assertTrue(TreatmentPolicies.canDeleteFamily(f, "creator"))
        assertFalse(TreatmentPolicies.canDeleteFamily(f, "admin-2"))
        assertFalse(TreatmentPolicies.canDeleteFamily(f, ""))
    }

    // 7. Un integrante que sale conserva la autoría de sus tratamientos compartidos.
    @Test
    fun `integrante con tratamientos compartidos conserva la autoria al salir`() {
        val shared = Treatment(
            treatmentId = "t-1",
            familyId = "fam-1",
            userId = "",
            createdBy = "miembro",
            ownerId = "miembro",
            nombre = "Tratamiento del miembro"
        )

        val detached = TreatmentPolicies.privatize(shared)

        assertEquals("", detached.familyId)
        assertEquals("miembro", detached.createdBy)
        assertEquals("miembro", TreatmentPolicies.ownerId(detached))
        assertEquals("miembro", detached.userId)
    }

    // 8. Desvincular un tratamiento lo privatiza sin duplicarlo.
    @Test
    fun `desvincular tratamiento compartido lo convierte en privado sin duplicarlo`() {
        val shared = Treatment(
            treatmentId = "t-2",
            familyId = "fam-1",
            userId = "",
            createdBy = "creador",
            ownerId = "creador",
            nombre = "Quimioterapia"
        )

        val detached = TreatmentPolicies.privatize(shared)

        assertEquals(shared.treatmentId, detached.treatmentId)
        assertEquals("", detached.familyId)
        assertEquals("creador", detached.ownerId)
        assertEquals(1, listOf(detached).map { it.treatmentId }.distinct().size)
    }

    // 9. Eliminar una familia con varios tratamientos conserva cada propietario.
    @Test
    fun `eliminar familia con varios tratamientos conserva cada propietario`() {
        val treatments = listOf(
            Treatment(treatmentId = "t-1", familyId = "fam-1", userId = "", createdBy = "ana", ownerId = "ana"),
            Treatment(treatmentId = "t-2", familyId = "fam-1", userId = "", createdBy = "luis", ownerId = "luis"),
            Treatment(treatmentId = "t-3", familyId = "fam-1", userId = "", createdBy = "ana", ownerId = "ana")
        )

        val detached = treatments.map { TreatmentPolicies.privatize(it) }

        assertEquals(3, detached.size)
        assertEquals(3, detached.map { it.treatmentId }.distinct().size)
        assertTrue(detached.all { it.familyId.isEmpty() })
        assertEquals(listOf("ana", "luis", "ana"), detached.map { it.ownerId })
    }

    // 10. La desvinculación conserva fechas, notas y suspensiones históricas.
    @Test
    fun `la desvinculacion conserva fechas notas y suspensiones`() {
        val suspensions = listOf(
            TreatmentSuspension(fromDate = "2026-02-01", toDate = "2026-02-10", reason = "Cirugía")
        )
        val treatment = Treatment(
            treatmentId = "t-4",
            familyId = "fam-1",
            createdBy = "ana",
            ownerId = "ana",
            fechaInicio = "2026-01-01",
            fechaFin = "2026-06-01",
            notas = "Control mensual",
            suspensions = suspensions
        )

        val detached = TreatmentPolicies.privatize(treatment)

        assertEquals("2026-01-01", detached.fechaInicio)
        assertEquals("2026-06-01", detached.fechaFin)
        assertEquals("Control mensual", detached.notas)
        assertEquals(suspensions, detached.suspensions)
        assertNotEquals("fam-1", detached.familyId)
    }
}
