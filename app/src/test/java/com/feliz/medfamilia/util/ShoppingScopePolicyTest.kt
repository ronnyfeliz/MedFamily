package com.feliz.medfamilia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShoppingScopePolicyTest {

    @Test
    fun personalLinkedMedNeverFallsBackToUserFamily() {
        val resolved = ShoppingScopePolicy.resolveTargetFamilyIdForNewItem(
            isEditing = false,
            initialFamilyId = "",
            defaultFamilyId = "HoQGHbN2hYFhDfg7dG9G",
            linkedMedFamilyId = "",
            hasLinkedMedication = true
        )
        assertEquals("", resolved)
    }

    @Test
    fun familyLinkedMedAlwaysUsesMedicationFamily() {
        val resolved = ShoppingScopePolicy.resolveTargetFamilyIdForNewItem(
            isEditing = false,
            initialFamilyId = "",
            defaultFamilyId = "",
            linkedMedFamilyId = "famA",
            hasLinkedMedication = true
        )
        assertEquals("famA", resolved)
    }

    @Test
    fun freeFormGeneralItemUsesDefaultFamily() {
        val resolved = ShoppingScopePolicy.resolveTargetFamilyIdForNewItem(
            isEditing = false,
            initialFamilyId = "",
            defaultFamilyId = "famA",
            linkedMedFamilyId = "",
            hasLinkedMedication = false
        )
        assertEquals("famA", resolved)
    }

    @Test
    fun editingAlwaysPreservesOriginalScope() {
        val resolved = ShoppingScopePolicy.resolveTargetFamilyIdForNewItem(
            isEditing = true,
            initialFamilyId = "famA",
            defaultFamilyId = "",
            linkedMedFamilyId = "",
            hasLinkedMedication = true
        )
        assertEquals("famA", resolved)
    }

    @Test
    fun validateLinkedScopeRejectsFamilyPurchaseForPersonalInventory() {
        val res = ShoppingScopePolicy.validateLinkedScope(
            shoppingFamilyId = "HoQGHbN2hYFhDfg7dG9G",
            resolvedInventoryFamilyId = "",
            resolvedTreatmentMedFamilyId = "HoQGHbN2hYFhDfg7dG9G"
        )
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is SecurityException)
    }

    @Test
    fun validateLinkedScopeAllowsMatchingPersonalAndLegacyFallback() {
        assertTrue(
            ShoppingScopePolicy.validateLinkedScope(
                shoppingFamilyId = "",
                resolvedInventoryFamilyId = "",
                resolvedTreatmentMedFamilyId = "famA"
            ).isSuccess
        )
        assertTrue(
            ShoppingScopePolicy.validateLinkedScope(
                shoppingFamilyId = "famA",
                resolvedInventoryFamilyId = null,
                resolvedTreatmentMedFamilyId = "famA"
            ).isSuccess
        )
    }

    @Test
    fun validateLinkedScopeRejectsCrossFamilyAndMissingAuthoritativeScope() {
        assertTrue(
            ShoppingScopePolicy.validateLinkedScope(
                shoppingFamilyId = "famA",
                resolvedInventoryFamilyId = "famB"
            ).isFailure
        )
        assertTrue(
            ShoppingScopePolicy.validateLinkedScope(
                shoppingFamilyId = "",
                resolvedInventoryFamilyId = null,
                resolvedTreatmentMedFamilyId = null
            ).isFailure
        )
    }

    @Test
    fun validateAddOptionScopeBlocksSilentRewrite() {
        assertTrue(ShoppingScopePolicy.validateAddOptionScope("", "famA").isFailure)
        assertTrue(ShoppingScopePolicy.validateAddOptionScope("famA", "famB").isFailure)
        assertEquals("", ShoppingScopePolicy.validateAddOptionScope("", "").getOrThrow())
        assertEquals("famA", ShoppingScopePolicy.validateAddOptionScope("famA", "famA").getOrThrow())
    }
}
