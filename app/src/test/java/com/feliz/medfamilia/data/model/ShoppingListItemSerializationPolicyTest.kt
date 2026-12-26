package com.feliz.medfamilia.data.model

import com.google.firebase.firestore.Exclude
import org.junit.Assert.assertTrue
import org.junit.Test

class ShoppingListItemSerializationPolicyTest {

    @Test
    fun computedGettersCarryFirestoreExcludeAnnotation() {
        val methods = ShoppingListItem::class.java.declaredMethods.associateBy { it.name }
        val expectedExcludedGetters = listOf(
            "getPendingInventoryUnits",
            "getCategoryEnum",
            "isMedicationItem"
        )
        expectedExcludedGetters.forEach { getterName ->
            val method = methods[getterName]
                ?: error("Expected getter '$getterName' not found on ShoppingListItem")
            assertTrue(
                "Getter '$getterName' must be annotated with @get:Exclude to match validShoppingItem hasOnly allowlist",
                method.isAnnotationPresent(Exclude::class.java)
            )
        }
    }
}
