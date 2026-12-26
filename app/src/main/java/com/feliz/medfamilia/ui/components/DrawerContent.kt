package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.StringRes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.components.designsystem.MedIconButton
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.ContextualHelpSize
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme

enum class DrawerSection(@StringRes val titleRes: Int) {
    CLINICAL(R.string.nav_section_clinical),
    FAMILY(R.string.nav_section_family),
    SYSTEM(R.string.nav_section_system)
}

data class DrawerItem(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val route: String,
    val section: DrawerSection = DrawerSection.CLINICAL
)

data class PrimaryNavItem(
    @StringRes val labelRes: Int,
    @StringRes val contentDescriptionRes: Int,
    val icon: ImageVector,
    val route: String
)

object AppNavigationConfig {
    val primaryRouteIds: List<String> = listOf(
        "home",
        "treatments",
        "therapies",
        "family_chat",
        "shopping_list"
    )

    val secondaryTopLevelRoutes: Set<String> = setOf(
        "patients",
        "appointments",
        "medical_directory",
        "stock",
        "family",
        "notifications",
        "reports",
        "notes_general",
        "my_notes",
        "trash",
        "settings"
    )

    val independentUtilityRoutes: Set<String> = setOf(
        "notes_general",
        "my_notes",
        "trash"
    )

    fun baseRoute(route: String): String =
        route.substringBefore("/").substringBefore("?").trim()

    fun isPrimaryRoute(route: String): Boolean =
        baseRoute(route) in primaryRouteIds

    fun isIndependentUtilityRoute(route: String): Boolean =
        baseRoute(route) in independentUtilityRoutes

    fun shouldPreserveTabState(targetRoute: String, currentRoute: String): Boolean {
        val targetBase = baseRoute(targetRoute)
        val currentBase = baseRoute(currentRoute)
        if (targetBase in independentUtilityRoutes || currentBase in independentUtilityRoutes) {
            return false
        }
        return targetBase in primaryRouteIds && currentBase in primaryRouteIds
    }

    fun shouldNavigateTopLevel(targetRoute: String, currentRoute: String): Boolean {
        val cleanTarget = targetRoute.trim()
        return cleanTarget.isNotBlank() && cleanTarget != currentRoute
    }

    fun isTopLevelDestination(route: String): Boolean {
        val base = baseRoute(route)
        return base in primaryRouteIds || base in secondaryTopLevelRoutes
    }

    fun shouldShowPrimaryNavigation(
        isAuthenticated: Boolean,
        isEmailVerified: Boolean,
        currentRoute: String,
        inChatConversation: Boolean,
        isCompactWidth: Boolean
    ): Boolean {
        if (!isAuthenticated || !isEmailVerified) return false
        val base = baseRoute(currentRoute)
        if (base in setOf("login", "register", "email_verification")) return false
        if (isCompactWidth && (currentRoute.startsWith("family_chat/") || (base == "family_chat" && inChatConversation))) {
            return false
        }
        return base in primaryRouteIds || base in secondaryTopLevelRoutes
    }
}

val primaryNavItems = listOf(
    PrimaryNavItem(R.string.nav_home, R.string.nav_home, MedIcons.Home, "home"),
    PrimaryNavItem(R.string.nav_treatments, R.string.nav_treatments, MedIcons.Treatment, "treatments"),
    PrimaryNavItem(R.string.nav_therapies, R.string.nav_therapies, MedIcons.Therapy, "therapies"),
    PrimaryNavItem(R.string.nav_chat, R.string.nav_chat_desc, MedIcons.Chat, "family_chat"),
    PrimaryNavItem(R.string.nav_shopping, R.string.nav_shopping_desc, MedIcons.ShoppingCart, "shopping_list")
)

val drawerItems = listOf(
    DrawerItem(R.string.nav_patients, MedIcons.Patients, "patients", DrawerSection.CLINICAL),
    DrawerItem(R.string.nav_appointments, MedIcons.Appointment, "appointments", DrawerSection.CLINICAL),
    DrawerItem(R.string.nav_directory, MedIcons.Hospital, "medical_directory", DrawerSection.CLINICAL),
    DrawerItem(R.string.nav_stock, MedIcons.Stock, "stock", DrawerSection.CLINICAL),
    DrawerItem(R.string.nav_family, MedIcons.Family, "family", DrawerSection.FAMILY),
    DrawerItem(R.string.nav_notifications, MedIcons.Notifications, "notifications", DrawerSection.FAMILY),
    DrawerItem(R.string.nav_reports, MedIcons.Reports, "reports", DrawerSection.FAMILY),
    DrawerItem(R.string.nav_general_notes, MedIcons.Notes, "notes_general", DrawerSection.SYSTEM),
    DrawerItem(R.string.nav_my_notes, MedIcons.Folder, "my_notes", DrawerSection.SYSTEM),
    DrawerItem(R.string.nav_trash, MedIcons.Delete, "trash", DrawerSection.SYSTEM),
    DrawerItem(R.string.nav_settings, MedIcons.Settings, "settings", DrawerSection.SYSTEM)
)

@Composable
fun DrawerContent(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    onLogout: () -> Unit,
    unreadNotificationsCount: Int = 0
) {
    val activeBase = AppNavigationConfig.baseRoute(currentRoute)
    ModalDrawerSheet(
        modifier = Modifier.width(280.dp),
        drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MedTheme.colors.brandBlue.copy(alpha = 0.25f)),
                    tonalElevation = 2.dp,
                    shadowElevation = 1.dp
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_logo),
                        contentDescription = stringResource(R.string.nav_logo_desc),
                        modifier = Modifier.size(48.dp).clip(MaterialTheme.shapes.medium),
                        contentScale = ContentScale.Fit
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MedFamily",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.nav_drawer_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ContextualHelpIcon(
                    topic = HelpTopic.NAVIGATION_DRAWER,
                    size = ContextualHelpSize.INLINE
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp)
        ) {
            DrawerSection.entries.forEachIndexed { index, section ->
                val sectionItems = drawerItems.filter { it.section == section }
                if (sectionItems.isNotEmpty()) {
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        )
                    }
                    Text(
                        text = stringResource(section.titleRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
                    )
                    sectionItems.forEach { item ->
                        val itemLabel = stringResource(item.labelRes)
                        NavigationDrawerItem(
                            icon = { Icon(item.icon, contentDescription = itemLabel) },
                            label = { Text(itemLabel, style = MaterialTheme.typography.labelLarge) },
                            badge = if (item.route == "notifications" && unreadNotificationsCount > 0) {
                                {
                                    CircularCounterBadge(
                                        count = unreadNotificationsCount,
                                        tone = CounterBadgeTone.ALERT,
                                        size = CounterBadgeSize.STANDARD
                                    )
                                }
                            } else null,
                            selected = activeBase == item.route,
                            onClick = { onNavigate(item.route) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MedTheme.colors.subtleDivider)
        Spacer(modifier = Modifier.height(8.dp))
        NavigationDrawerItem(
            icon = { Icon(MedIcons.Logout, contentDescription = stringResource(R.string.action_logout)) },
            label = { Text(stringResource(R.string.action_logout), fontWeight = FontWeight.Medium) },
            selected = false,
            onClick = onLogout,
            modifier = Modifier.padding(horizontal = 12.dp),
            shape = MaterialTheme.shapes.medium,
            colors = NavigationDrawerItemDefaults.colors(
                unselectedIconColor = MedTheme.colors.danger,
                unselectedTextColor = MedTheme.colors.danger
            )
        )
        Spacer(modifier = Modifier.height(14.dp))
    }
}

@Composable
fun MedFamilyBottomNavigationBar(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    unreadChatCount: Int = 0
) {
    val activeBase = AppNavigationConfig.baseRoute(currentRoute)
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MedTheme.colors.subtleDivider)
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            windowInsets = NavigationBarDefaults.windowInsets
        ) {
            primaryNavItems.forEach { item ->
                val selected = activeBase == item.route
                val badgeCount = if (item.route == "family_chat") unreadChatCount else 0
                NavigationBarItem(
                    selected = selected,
                    onClick = { onNavigate(item.route) },
                    icon = {
                        BadgedNavIcon(
                            count = badgeCount,
                            tone = CounterBadgeTone.CHAT,
                            badgeBorderColor = MaterialTheme.colorScheme.surface
                        ) {
                            Icon(item.icon, contentDescription = stringResource(item.contentDescriptionRes))
                        }
                    },
                    label = {
                        Text(
                            text = stringResource(item.labelRes),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            }
        }
    }
}

@Composable
fun MedFamilyNavigationRail(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    onOpenDrawer: () -> Unit,
    unreadChatCount: Int = 0
) {
    val activeBase = AppNavigationConfig.baseRoute(currentRoute)
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        header = {
            MedIconButton(
                icon = MedIcons.Menu,
                contentDescription = stringResource(R.string.nav_open_menu),
                tint = MaterialTheme.colorScheme.onSurface,
                onClick = onOpenDrawer,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    ) {
        Spacer(Modifier.weight(0.5f))
        primaryNavItems.forEach { item ->
            val selected = activeBase == item.route
            val badgeCount = if (item.route == "family_chat") unreadChatCount else 0
            NavigationRailItem(
                selected = selected,
                onClick = { onNavigate(item.route) },
                icon = {
                    BadgedNavIcon(
                        count = badgeCount,
                        tone = CounterBadgeTone.CHAT,
                        badgeBorderColor = MaterialTheme.colorScheme.surface
                    ) {
                        Icon(item.icon, contentDescription = stringResource(item.contentDescriptionRes))
                    }
                },
                label = {
                    Text(
                        text = stringResource(item.labelRes),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
fun MedFamilyResponsiveNavShell(
    isAuthenticated: Boolean,
    isEmailVerified: Boolean,
    currentRoute: String,
    inChatConversation: Boolean,
    onPrimaryNavigate: (String) -> Unit,
    onOpenDrawer: () -> Unit,
    unreadChatCount: Int = 0,
    content: @Composable () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompactWidth = maxWidth < 720.dp
        val showPrimaryNav = AppNavigationConfig.shouldShowPrimaryNavigation(
            isAuthenticated = isAuthenticated,
            isEmailVerified = isEmailVerified,
            currentRoute = currentRoute,
            inChatConversation = inChatConversation,
            isCompactWidth = isCompactWidth
        )
        if (isCompactWidth) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .let { mod ->
                            if (showPrimaryNav) {
                                mod.consumeWindowInsets(
                                    WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
                                )
                            } else mod
                        }
                ) {
                    content()
                }
                if (showPrimaryNav) {
                    MedFamilyBottomNavigationBar(
                        currentRoute = currentRoute,
                        onNavigate = onPrimaryNavigate,
                        unreadChatCount = unreadChatCount
                    )
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                if (showPrimaryNav) {
                    MedFamilyNavigationRail(
                        currentRoute = currentRoute,
                        onNavigate = onPrimaryNavigate,
                        onOpenDrawer = onOpenDrawer,
                        unreadChatCount = unreadChatCount
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    content()
                }
            }
        }
    }
}
