package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.DoctorContact
import com.feliz.medfamilia.data.model.HealthFacilityContact
import com.feliz.medfamilia.data.model.PharmacyContact

object DirectoryFilters {
    fun filterDoctors(
        doctors: List<DoctorContact>,
        query: String,
        favOnly: Boolean,
        recentOnly: Boolean,
        sortAlpha: Boolean,
        specialtyFilter: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<DoctorContact> {
        val q = query.trim().lowercase()
        val recentCutoff = nowMs - 7L * 24 * 60 * 60 * 1000
        var list = doctors.filter { d ->
            (!favOnly || d.isFavorite) && (!recentOnly || d.createdAt >= recentCutoff) &&
                (specialtyFilter.isBlank() || d.specialty.equals(specialtyFilter, true)) &&
                (q.isBlank() || listOf(
                    d.fullName, d.specialty, d.subspecialty, d.primaryPhone, d.email,
                    d.professionalAddress, d.residenceAddress,
                    d.workplaces.joinToString(" ") { it.facilityName },
                    d.additionalPhones.joinToString(" ") { it.number }
                ).any { it.lowercase().contains(q) })
        }
        list = if (sortAlpha) list.sortedWith(compareByDescending<DoctorContact> { it.isFavorite }.thenBy { it.fullName.lowercase() })
        else list.sortedByDescending { it.updatedAt }
        return list
    }

    fun filterPharmacies(
        pharmacies: List<PharmacyContact>,
        query: String,
        favOnly: Boolean,
        recentOnly: Boolean,
        sortAlpha: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): List<PharmacyContact> {
        val q = query.trim().lowercase()
        val recentCutoff = nowMs - 7L * 24 * 60 * 60 * 1000
        var list = pharmacies.filter { p ->
            (!favOnly || p.isFavorite) && (!recentOnly || p.createdAt >= recentCutoff) &&
                (q.isBlank() || listOf(
                    p.commercialName, p.legalName, p.primaryPhone, p.address, p.locality, p.email,
                    p.additionalPhones.joinToString(" ") { it.number }
                ).any { it.lowercase().contains(q) })
        }
        list = if (sortAlpha) list.sortedWith(compareByDescending<PharmacyContact> { it.isFavorite }.thenBy { it.commercialName.lowercase() })
        else list.sortedByDescending { it.updatedAt }
        return list
    }

    fun filterFacilities(
        facilities: List<HealthFacilityContact>,
        query: String,
        favOnly: Boolean,
        recentOnly: Boolean,
        sortAlpha: Boolean,
        typeFilter: String,
        natureFilter: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<HealthFacilityContact> {
        val q = query.trim().lowercase()
        val recentCutoff = nowMs - 7L * 24 * 60 * 60 * 1000
        var list = facilities.filter { f ->
            (!favOnly || f.isFavorite) && (!recentOnly || f.createdAt >= recentCutoff) &&
                (typeFilter.isBlank() || f.type.equals(typeFilter, true)) &&
                (natureFilter.isBlank() || f.nature.equals(natureFilter, true)) &&
                (q.isBlank() || listOf(
                    f.name, f.type, f.nature, f.primaryPhone, f.address, f.locality, f.email,
                    f.additionalPhones.joinToString(" ") { it.number }
                ).any { it.lowercase().contains(q) })
        }
        list = if (sortAlpha) list.sortedWith(compareByDescending<HealthFacilityContact> { it.isFavorite }.thenBy { it.name.lowercase() })
        else list.sortedByDescending { it.updatedAt }
        return list
    }
}
