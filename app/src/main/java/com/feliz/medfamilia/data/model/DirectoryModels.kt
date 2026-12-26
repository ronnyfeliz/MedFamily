package com.feliz.medfamilia.data.model

data class ContactPhone(
    val number: String = "",
    val label: String = "Móvil", // Móvil, Fijo, Trabajo, Recepción, Emergencia, Otro
    val isPrimary: Boolean = false,
    val normalized: String = ""
)

data class WorkLocationLink(
    val facilityId: String = "",      // ID del establecimiento en directory_facilities (vacío si externo)
    val facilityName: String = "",    // Nombre mostrado
    val isExternal: Boolean = false   // true cuando no existe en directorio
)

data class DoctorContact(
    val doctorId: String = "",
    val userId: String = "",
    val fullName: String = "",
    val primaryPhone: String = "",
    val primaryPhoneNormalized: String = "",
    val additionalPhones: List<ContactPhone> = emptyList(),
    val email: String = "",
    val specialty: String = "",
    val subspecialty: String = "",
    val workplaces: List<WorkLocationLink> = emptyList(),
    val workplaceFacilityIds: List<String> = emptyList(),
    val residenceAddress: String = "",
    val professionalAddress: String = "",
    val whatsapp: String = "",
    val telegram: String = "",
    val instagram: String = "",
    val notes: String = "",
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class PharmacyContact(
    val pharmacyId: String = "",
    val userId: String = "",
    val commercialName: String = "",
    val legalName: String = "",
    val primaryPhone: String = "",
    val primaryPhoneNormalized: String = "",
    val additionalPhones: List<ContactPhone> = emptyList(),
    val address: String = "",
    val locality: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val mapsUrl: String = "",
    val email: String = "",
    val whatsapp: String = "",
    val telegram: String = "",
    val instagram: String = "",
    val website: String = "",
    val schedule: String = "",
    val description: String = "",
    val homeDelivery: Boolean = false,
    val branchGroupId: String = "",   // agrupa sucursales de la misma farmacia
    val isBranch: Boolean = false,
    val parentPharmacyId: String = "", // farmacia principal (opcional)
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class HealthFacilityContact(
    val facilityId: String = "",
    val userId: String = "",
    val name: String = "",
    val type: String = "",
    val nature: String = "",
    val address: String = "",
    val locality: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val mapsUrl: String = "",
    val primaryPhone: String = "",
    val primaryPhoneNormalized: String = "",
    val additionalPhones: List<ContactPhone> = emptyList(),
    val email: String = "",
    val website: String = "",
    val whatsapp: String = "",
    val telegram: String = "",
    val instagram: String = "",
    val schedule: String = "",
    val description: String = "",
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class DirectoryCatalogs(
    val specialties: List<String> = DefaultDirectoryCatalogs.specialties,
    val facilityTypes: List<String> = DefaultDirectoryCatalogs.facilityTypes,
    val facilityNatures: List<String> = DefaultDirectoryCatalogs.facilityNatures,
    val phoneLabels: List<String> = DefaultDirectoryCatalogs.phoneLabels
)

object DefaultDirectoryCatalogs {
    val specialties: List<String> = listOf(
        "Medicina general", "Medicina familiar", "Pediatría", "Ginecología y obstetricia",
        "Cardiología", "Dermatología", "Endocrinología", "Gastroenterología", "Neurología",
        "Psiquiatría", "Psicología", "Oftalmología", "Otorrinolaringología", "Traumatología",
        "Ortopedia", "Urología", "Nefrología", "Neumología", "Oncología", "Reumatología",
        "Cirugía general", "Medicina interna", "Geriatría", "Nutrición", "Odontología",
        "Fisiatría", "Infectología", "Alergología", "Hematología", "Anestesiología",
        "Radiología", "Medicina de emergencia", "Otra"
    )

    val facilityTypes: List<String> = listOf(
        "Hospital general",
        "Hospital especializado",
        "Clínica general",
        "Clínica especializada",
        "Centro médico",
        "Centro de diagnóstico",
        "Centro de atención primaria",
        "Unidad de atención primaria",
        "Consultorio médico",
        "Laboratorio clínico",
        "Centro de imágenes diagnósticas",
        "Centro de rehabilitación",
        "Centro odontológico",
        "Centro de atención de urgencias",
        "Centro de salud público",
        "Otro establecimiento sanitario"
    )

    val facilityNatures: List<String> = listOf(
        "Público", "Privado", "Mixto", "Organización sin fines de lucro", "Otro"
    )

    val phoneLabels: List<String> = listOf(
        "Móvil", "Fijo", "Trabajo", "Recepción", "Emergencia", "WhatsApp", "Otro"
    )
}

