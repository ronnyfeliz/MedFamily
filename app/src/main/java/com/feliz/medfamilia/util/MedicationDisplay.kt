package com.feliz.medfamilia.util

/**
 * Resolución segura del nombre de un medicamento para vistas e historiales.
 *
 * Regla de oro: nunca se muestra un identificador interno (UUID / documentId)
 * al usuario. Si no existe nombre histórico ni nombre actual, se usa una
 * etiqueta legible.
 */
object MedicationDisplay {

    const val FALLBACK = "Medicamento"

    /**
     * Prioriza la copia histórica guardada en el registro de administración;
     * si no existe, usa el nombre resuelto desde el catálogo actual.
     */
    fun name(historicalName: String?, resolvedName: String?): String {
        val historical = historicalName?.trim().orEmpty()
        if (historical.isNotEmpty()) return historical
        val resolved = resolvedName?.trim().orEmpty()
        if (resolved.isNotEmpty()) return resolved
        return FALLBACK
    }
}
