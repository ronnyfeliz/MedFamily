package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.DoctorContact
import org.junit.Assert.*
import org.junit.Test

class DirectoryFiltersTest {
    @Test
    fun `favorites filter shows only favorites and can combine with search`() {
        val list = listOf(
            DoctorContact(doctorId = "1", fullName = "Ana Perez", specialty = "Pediatría", primaryPhone = "1", isFavorite = true, createdAt = 100, updatedAt = 100),
            DoctorContact(doctorId = "2", fullName = "Luis Gomez", specialty = "Cardiología", primaryPhone = "2", isFavorite = false, createdAt = 100, updatedAt = 100),
            DoctorContact(doctorId = "3", fullName = "Ana Ruiz", specialty = "Cardiología", primaryPhone = "3", isFavorite = true, createdAt = 100, updatedAt = 100)
        )
        val favOnly = DirectoryFilters.filterDoctors(list, query = "", favOnly = true, recentOnly = false, sortAlpha = true, specialtyFilter = "", nowMs = 200)
        assertEquals(listOf("1","3"), favOnly.map { it.doctorId })

        val combined = DirectoryFilters.filterDoctors(list, query = "ruiz", favOnly = true, recentOnly = false, sortAlpha = true, specialtyFilter = "", nowMs = 200)
        assertEquals(listOf("3"), combined.map { it.doctorId })

        val all = DirectoryFilters.filterDoctors(list, query = "", favOnly = false, recentOnly = false, sortAlpha = true, specialtyFilter = "", nowMs = 200)
        assertEquals(3, all.size)
    }
}
