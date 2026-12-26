package com.feliz.medfamilia.util

data class MedicationPresentation(
    val form: String,
    val category: String,
    val purchaseUnit: String,
    val inventoryUnit: String,
    val dispenseUnit: String,
    val unitsPerPurchase: Double = 1.0,    // 1 compra -> N inventario
    val dispensePerInventory: Double = 1.0, // 1 inventario -> N dispensación
    val allowsFractional: Boolean = false
)

object MedicationCatalog {
    // Catálogo base ampliable. Se puede ampliar sin tocar lógica; también puede fusionarse con Firestore.
    val presentations: List<MedicationPresentation> = listOf(
        MedicationPresentation("tableta", "Sólidos orales", "caja", "tableta", "tableta", 10.0, 1.0, false),
        MedicationPresentation("comprimido", "Sólidos orales", "caja", "comprimido", "comprimido", 10.0, 1.0, false),
        MedicationPresentation("pastilla", "Sólidos orales", "caja", "pastilla", "pastilla", 10.0, 1.0, false),
        MedicationPresentation("capsula", "Sólidos orales", "caja", "cápsula", "cápsula", 10.0, 1.0, false),
        MedicationPresentation("gragea", "Sólidos orales", "caja", "gragea", "gragea", 10.0, 1.0, false),
        MedicationPresentation("polvo", "Sólidos orales", "sobre", "sobre", "sobre", 1.0, 1.0, false),

        MedicationPresentation("jarabe", "Líquidos orales", "frasco", "ml", "ml", 120.0, 1.0, true),
        MedicationPresentation("solucion_oral", "Líquidos orales", "frasco", "ml", "ml", 100.0, 1.0, true),
        MedicationPresentation("suspension", "Líquidos orales", "frasco", "ml", "ml", 100.0, 1.0, true),
        MedicationPresentation("gotas", "Líquidos orales", "frasco", "ml", "gota", 20.0, 20.0, true),
        MedicationPresentation("gotas_orales", "Líquidos orales", "frasco", "ml", "gota", 20.0, 20.0, true),

        MedicationPresentation("ampolla", "Inyectables", "ampolla", "ampolla", "ml", 1.0, 1.0, true),
        MedicationPresentation("vial", "Inyectables", "vial", "vial", "ml", 1.0, 1.0, true),
        MedicationPresentation("inyeccion", "Inyectables", "ampolla", "ampolla", "ml", 1.0, 1.0, true),
        MedicationPresentation("inyectable", "Inyectables", "ampolla", "ampolla", "ml", 1.0, 1.0, true),
        MedicationPresentation("polvo_reconstitucion", "Inyectables", "vial", "vial", "dosis", 1.0, 1.0, false),

        MedicationPresentation("crema", "Tópicos", "tubo", "g", "aplicación", 30.0, 1.0, true),
        MedicationPresentation("pomada", "Tópicos", "tubo", "g", "aplicación", 30.0, 1.0, true),
        MedicationPresentation("unguento", "Tópicos", "tubo", "g", "aplicación", 30.0, 1.0, true),
        MedicationPresentation("gel", "Tópicos", "tubo", "g", "aplicación", 30.0, 1.0, true),
        MedicationPresentation("locion", "Tópicos", "frasco", "ml", "aplicación", 100.0, 1.0, true),

        MedicationPresentation("colirio", "Oftálmicos", "frasco", "ml", "gota", 10.0, 20.0, true),
        MedicationPresentation("solucion_oftalmica", "Oftálmicos", "frasco", "ml", "gota", 10.0, 20.0, true),
        MedicationPresentation("unguento_oftalmico", "Oftálmicos", "tubo", "g", "aplicación", 5.0, 1.0, true),

        MedicationPresentation("gotas_oticas", "Óticos", "frasco", "ml", "gota", 10.0, 20.0, true),
        MedicationPresentation("solucion_otica", "Óticos", "frasco", "ml", "gota", 10.0, 20.0, true),

        MedicationPresentation("spray_nasal", "Nasales", "frasco", "dosis", "dosis", 120.0, 1.0, false),
        MedicationPresentation("gotas_nasales", "Nasales", "frasco", "ml", "gota", 15.0, 20.0, true),
        MedicationPresentation("spray", "Nasales/Inhalatorios", "frasco", "dosis", "dosis", 120.0, 1.0, false),

        MedicationPresentation("inhalador", "Inhalatorios", "inhalador", "dosis", "dosis", 200.0, 1.0, false),
        MedicationPresentation("aerosol", "Inhalatorios", "inhalador", "dosis", "dosis", 200.0, 1.0, false),
        MedicationPresentation("nebulizacion", "Inhalatorios", "ampolla", "ml", "ml", 5.0, 1.0, true),

        MedicationPresentation("supositorio", "Rectales", "caja", "supositorio", "supositorio", 10.0, 1.0, false),
        MedicationPresentation("enema", "Rectales", "unidad", "unidad", "unidad", 1.0, 1.0, false),

        MedicationPresentation("ovulo", "Vaginales", "caja", "óvulo", "óvulo", 10.0, 1.0, false),
        MedicationPresentation("crema_vaginal", "Vaginales", "tubo", "g", "aplicación", 30.0, 1.0, true),
        MedicationPresentation("tableta_vaginal", "Vaginales", "caja", "tableta", "tableta", 10.0, 1.0, false),

        MedicationPresentation("parche", "Transdérmicos", "caja", "parche", "parche", 10.0, 1.0, false),

        MedicationPresentation("sublingual", "Sublinguales y bucales", "caja", "tableta", "tableta", 10.0, 1.0, false),
        MedicationPresentation("bucal", "Sublinguales y bucales", "frasco", "ml", "ml", 100.0, 1.0, true),

        MedicationPresentation("kit", "Otros", "kit", "kit", "kit", 1.0, 1.0, false),
        MedicationPresentation("dispositivo", "Otros", "unidad", "unidad", "unidad", 1.0, 1.0, false),
        MedicationPresentation("otro", "Otros", "unidad", "unidad", "unidad", 1.0, 1.0, false)
    )

    fun byForm(form: String): MedicationPresentation {
        val key = form.trim().lowercase()
        return presentations.firstOrNull { it.form == key }
            ?: presentations.firstOrNull { key.contains(it.form) || it.form.contains(key) }
            ?: presentations.first { it.form == "otro" }
    }

    fun forms(): List<String> = presentations.map { it.form }.distinct()
    fun grouped(): Map<String, List<MedicationPresentation>> = presentations.groupBy { it.category }

    fun suggestedPurchaseQuantity(stockActual: Double, stockMinimo: Double, form: String): Double {
        val p = byForm(form)
        val deficitInventoryUnits = (stockMinimo - stockActual).coerceAtLeast(0.0)
        val base = if (deficitInventoryUnits <= 0.0) p.unitsPerPurchase else deficitInventoryUnits
        return kotlin.math.ceil(base / p.unitsPerPurchase).coerceAtLeast(1.0)
    }

    fun toInventoryUnits(purchaseQty: Double, form: String, unitsPerPurchaseOverride: Double? = null): Double {
        val p = byForm(form)
        val factor = (unitsPerPurchaseOverride ?: p.unitsPerPurchase).takeIf { it > 0 } ?: 1.0
        return purchaseQty * factor
    }
}
