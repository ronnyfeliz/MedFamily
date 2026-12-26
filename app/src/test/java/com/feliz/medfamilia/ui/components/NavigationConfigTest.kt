package com.feliz.medfamilia.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationConfigTest {

    @Test
    fun `primary navigation and sidebar have no duplicate routes and preserve all 16 destinations`() {
        val primaryRoutes = primaryNavItems.map { it.route }.toSet()
        val drawerRoutes = drawerItems.map { it.route }.toSet()

        assertEquals(5, primaryRoutes.size)
        assertEquals(11, drawerRoutes.size)
        assertTrue(
            "La barra principal y el sidebar no deben duplicar opciones",
            primaryRoutes.intersect(drawerRoutes).isEmpty()
        )

        val expectedAll = setOf(
            "home", "treatments", "therapies", "family_chat", "shopping_list",
            "patients", "appointments", "medical_directory", "stock",
            "family", "notifications", "reports", "notes_general", "my_notes", "trash", "settings"
        )
        assertEquals(expectedAll, primaryRoutes + drawerRoutes)
    }

    @Test
    fun `primary navigation visibility handles auth, top-level sections, chat conversation and responsive layout`() {
        assertFalse(
            AppNavigationConfig.shouldShowPrimaryNavigation(
                isAuthenticated = false,
                isEmailVerified = true,
                currentRoute = "home",
                inChatConversation = false,
                isCompactWidth = true
            )
        )
        assertFalse(
            AppNavigationConfig.shouldShowPrimaryNavigation(
                isAuthenticated = true,
                isEmailVerified = true,
                currentRoute = "login",
                inChatConversation = false,
                isCompactWidth = true
            )
        )
        assertFalse(
            AppNavigationConfig.shouldShowPrimaryNavigation(
                isAuthenticated = true,
                isEmailVerified = true,
                currentRoute = "add_treatment",
                inChatConversation = false,
                isCompactWidth = true
            )
        )
        assertTrue(
            AppNavigationConfig.shouldShowPrimaryNavigation(
                isAuthenticated = true,
                isEmailVerified = true,
                currentRoute = "shopping_list",
                inChatConversation = false,
                isCompactWidth = true
            )
        )
        assertTrue(
            AppNavigationConfig.shouldShowPrimaryNavigation(
                isAuthenticated = true,
                isEmailVerified = true,
                currentRoute = "patients",
                inChatConversation = false,
                isCompactWidth = true
            )
        )
        assertFalse(
            AppNavigationConfig.shouldShowPrimaryNavigation(
                isAuthenticated = true,
                isEmailVerified = true,
                currentRoute = "family_chat",
                inChatConversation = true,
                isCompactWidth = true
            )
        )
        assertTrue(
            AppNavigationConfig.shouldShowPrimaryNavigation(
                isAuthenticated = true,
                isEmailVerified = true,
                currentRoute = "family_chat",
                inChatConversation = true,
                isCompactWidth = false
            )
        )
        assertEquals("family_chat", AppNavigationConfig.baseRoute("family_chat/fam123/msg1"))
        assertEquals("join_family", AppNavigationConfig.baseRoute("join_family?invite=ABC"))
        assertTrue(
            AppNavigationConfig.shouldShowPrimaryNavigation(
                isAuthenticated = true,
                isEmailVerified = true,
                currentRoute = "notes_general",
                inChatConversation = false,
                isCompactWidth = true
            )
        )
        assertTrue(
            AppNavigationConfig.shouldShowPrimaryNavigation(
                isAuthenticated = true,
                isEmailVerified = true,
                currentRoute = "my_notes",
                inChatConversation = false,
                isCompactWidth = true
            )
        )
        assertTrue(
            AppNavigationConfig.shouldShowPrimaryNavigation(
                isAuthenticated = true,
                isEmailVerified = true,
                currentRoute = "trash",
                inChatConversation = false,
                isCompactWidth = true
            )
        )
    }

    @Test
    fun `mis notas, notas generales and papelera never share saved backstack state across transitions`() {
        val myNotesItem = drawerItems.first { it.labelRes == com.feliz.medfamilia.R.string.nav_my_notes }
        val trashItem = drawerItems.first { it.labelRes == com.feliz.medfamilia.R.string.nav_trash }
        val generalNotesItem = drawerItems.first { it.labelRes == com.feliz.medfamilia.R.string.nav_general_notes }

        assertEquals("my_notes", myNotesItem.route)
        assertEquals("trash", trashItem.route)
        assertEquals("notes_general", generalNotesItem.route)

        assertTrue(AppNavigationConfig.isIndependentUtilityRoute("my_notes"))
        assertTrue(AppNavigationConfig.isIndependentUtilityRoute("notes_general"))
        assertTrue(AppNavigationConfig.isIndependentUtilityRoute("trash"))

        // Crucial regression check: navigating from Papelera -> Mis notas or Home -> Mis notas
        // must NEVER restore a stale stacked Trash screen onto Mis notas.
        assertFalse(AppNavigationConfig.shouldPreserveTabState("my_notes", "trash"))
        assertFalse(AppNavigationConfig.shouldPreserveTabState("home", "trash"))
        assertFalse(AppNavigationConfig.shouldPreserveTabState("my_notes", "home"))
        assertFalse(AppNavigationConfig.shouldPreserveTabState("trash", "my_notes"))
        assertFalse(AppNavigationConfig.shouldPreserveTabState("notes_general", "trash"))
        assertTrue(AppNavigationConfig.shouldPreserveTabState("treatments", "home"))

        assertTrue(AppNavigationConfig.shouldNavigateTopLevel("my_notes", "trash"))
        assertTrue(AppNavigationConfig.shouldNavigateTopLevel("trash", "my_notes"))
        assertFalse(AppNavigationConfig.shouldNavigateTopLevel("my_notes", "my_notes"))
    }
}
