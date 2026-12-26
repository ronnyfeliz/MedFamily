package com.feliz.medfamilia

import android.util.Log
import com.feliz.medfamilia.util.NetworkUtils
import com.feliz.medfamilia.util.PresenceManager
import com.feliz.medfamilia.service.MedicationForegroundService
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.res.stringResource
import com.feliz.medfamilia.util.AppLocaleManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.feliz.medfamilia.data.model.ParsedInviteInput
import com.feliz.medfamilia.data.repository.ChatRepository
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.util.ChatBadgeStore
import com.feliz.medfamilia.util.ChatMessageNotifier
import com.feliz.medfamilia.util.FamilyGovernancePolicy
import com.feliz.medfamilia.util.FamilyMedicationNotifier
import com.feliz.medfamilia.util.NotificationDestination
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.NotificationHistory
import com.feliz.medfamilia.util.NotificationNavigation
import com.feliz.medfamilia.ui.components.DrawerContent
import com.feliz.medfamilia.ui.components.MedFamilyResponsiveNavShell
import com.feliz.medfamilia.ui.screens.AddMedicationScreen
import com.feliz.medfamilia.ui.screens.AddTreatmentMedicationScreen
import com.feliz.medfamilia.ui.screens.AddTreatmentScreen
import com.feliz.medfamilia.ui.screens.EditMedicationScreen
import com.feliz.medfamilia.ui.components.AppNavigationConfig
import com.feliz.medfamilia.ui.screens.FamilyScreen
import com.feliz.medfamilia.ui.screens.FeedbackScreen
import com.feliz.medfamilia.ui.screens.SupportMedFamilyScreen
import com.feliz.medfamilia.ui.screens.FamilyPermissionsAdminScreen
import com.feliz.medfamilia.ui.screens.FamilyChatScreen
import com.feliz.medfamilia.ui.screens.HomeScreen
import com.feliz.medfamilia.ui.screens.JoinFamilyScreen
import com.feliz.medfamilia.ui.screens.LoginScreen
import com.feliz.medfamilia.ui.screens.NotificationsScreen
import com.feliz.medfamilia.ui.screens.RegisterScreen
import com.feliz.medfamilia.ui.screens.ReportsScreen
import com.feliz.medfamilia.ui.screens.AboutInnovatechScreen
import com.feliz.medfamilia.ui.screens.AboutMedFamilyScreen
import com.feliz.medfamilia.ui.screens.AppointmentsScreen
import com.feliz.medfamilia.ui.screens.AvatarPickerScreen
import com.feliz.medfamilia.ui.screens.ChangeEmailScreen
import com.feliz.medfamilia.ui.screens.ChangePasswordScreen
import com.feliz.medfamilia.ui.screens.ChangeUsernameScreen
import com.feliz.medfamilia.ui.screens.ProfileScreen
import com.feliz.medfamilia.ui.screens.CreditsScreen
import com.feliz.medfamilia.ui.screens.DosingPlanScreen
import com.feliz.medfamilia.ui.screens.EmailVerificationScreen
import com.feliz.medfamilia.ui.screens.ForgotPasswordScreen
import com.feliz.medfamilia.ui.screens.InnovatechFaqScreen
import com.feliz.medfamilia.ui.screens.LegalCenterScreen
import com.feliz.medfamilia.ui.screens.LegalDocumentScreen
import com.feliz.medfamilia.ui.screens.LicensesScreen
import com.feliz.medfamilia.ui.screens.MedFamilyFaqScreen
import com.feliz.medfamilia.ui.screens.MedicalHistoryScreen
import com.feliz.medfamilia.ui.screens.MedicalDirectoryScreen
import com.feliz.medfamilia.ui.screens.PatientsScreen
import com.feliz.medfamilia.ui.screens.AuditLogScreen
import com.feliz.medfamilia.ui.screens.SettingsScreen
import com.feliz.medfamilia.ui.screens.ShoppingListScreen
import com.feliz.medfamilia.ui.screens.UserGuideScreen
import com.feliz.medfamilia.ui.screens.SplashScreen
import com.feliz.medfamilia.ui.screens.StockScreen
import com.feliz.medfamilia.ui.screens.TherapyCalendarScreen
import com.feliz.medfamilia.ui.screens.TherapyDetailScreen
import com.feliz.medfamilia.ui.screens.TherapyFormScreen
import com.feliz.medfamilia.ui.screens.TherapyListScreen
import com.feliz.medfamilia.ui.screens.TrashScreen
import com.feliz.medfamilia.ui.screens.TreatmentDetailScreen
import com.feliz.medfamilia.ui.screens.TreatmentHomeScreen
import com.feliz.medfamilia.ui.screens.TreatmentListScreen
import com.feliz.medfamilia.ui.screens.notes.ChatNotesScreen
import com.feliz.medfamilia.ui.screens.notes.GeneralNotesScreen
import com.feliz.medfamilia.ui.screens.notes.MyNotesScreen
import com.feliz.medfamilia.ui.screens.notes.TreatmentNotesScreen
import com.feliz.medfamilia.ui.viewmodel.HomeViewModel
import com.feliz.medfamilia.ui.viewmodel.HomeViewModelFactory
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModel
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModelFactory
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.ui.components.designsystem.MedDangerButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.theme.MedFamilyTheme
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.SettingsManager
import com.google.firebase.auth.FirebaseAuth
import androidx.compose.material3.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private var latestNotificationIntent by mutableStateOf<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        latestNotificationIntent = intent
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase, SettingsManager.peekLanguage(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Log.d("MainActivity", "App starting...")
        latestNotificationIntent = intent

        NetworkUtils.register(this)
        MedicationForegroundService.start(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            val themeMode by SettingsManager.themeModeFlow.collectAsState()
            val isDark = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            DisposableEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                onDispose {}
            }
            MedFamilyTheme(darkTheme = isDark) {
                MedFamilyApp(
                    onThemeChanged = { _ -> },
                    notificationIntent = latestNotificationIntent,
                    onNotificationHandled = { latestNotificationIntent = null }
                )
            }
        }
    }
}

@Composable
fun MedFamilyApp(
    onThemeChanged: (Boolean) -> Unit = {},
    notificationIntent: Intent? = null,
    onNotificationHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val sharedViewModel: HomeViewModel = viewModel(factory = HomeViewModelFactory(context))
    val treatmentViewModel: TreatmentViewModel = viewModel(factory = TreatmentViewModelFactory(context))
    val navController = rememberNavController()
    val auth = FirebaseAuth.getInstance()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var showSplash by remember { mutableStateOf(true) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    val isAuthenticated = auth.currentUser != null
    val coroutineScope = rememberCoroutineScope()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: "home"
    val isNetworkConnected by NetworkUtils.isConnected.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, isAuthenticated) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    ChatMessageNotifier.setAppForeground(true)
                    if (auth.currentUser?.isEmailVerified == true) {
                        PresenceManager.onAppForeground()
                        ChatMessageNotifier.startMonitor(context)
                        FamilyMedicationNotifier.startMonitor(context, forceRefreshFamilies = true)
                        com.feliz.medfamilia.util.ReminderRescheduleWorker.syncPeriodicSchedule(context)
                        com.feliz.medfamilia.util.PeriodicReminderWorker.syncSchedule(context)
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    ChatMessageNotifier.setAppForeground(false)
                    PresenceManager.onAppBackground()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isNetworkConnected, isAuthenticated) {
        if (isAuthenticated && auth.currentUser?.isEmailVerified == true) {
            if (isNetworkConnected) PresenceManager.onNetworkRestored()
            else PresenceManager.onNetworkLost()
        }
    }

    val openDrawer: () -> Unit = {
        coroutineScope.launch { drawerState.open() }
    }
    var inChatConversation by remember { mutableStateOf(false) }
    val unreadNotificationsCount by NotificationHistory.unreadCountFlow.collectAsState()
    val unreadChatCount by ChatBadgeStore.unreadChatCount.collectAsState()

    LaunchedEffect(currentRoute) {
        if (!currentRoute.startsWith("family_chat")) {
            inChatConversation = false
            PresenceManager.setChatContext(inChatNow = false, familyId = "")
            ChatMessageNotifier.setActiveChat(null, null)
        }
    }

    val navigateTopLevel: (String) -> Unit = { route ->
        val cleanRoute = route.trim()
        Log.d("MainActivity", "Navigating top-level to: $cleanRoute from $currentRoute")
        if (AppNavigationConfig.shouldNavigateTopLevel(cleanRoute, currentRoute)) {
            val preserveState = AppNavigationConfig.shouldPreserveTabState(cleanRoute, currentRoute)
            try {
                navController.navigate(cleanRoute) {
                    popUpTo("home") {
                        inclusive = false
                        saveState = preserveState
                    }
                    launchSingleTop = true
                    restoreState = preserveState
                }
            } catch (e: Exception) {
                Log.e("MainActivity", "Navigation failed to $cleanRoute", e)
            }
        }
    }

    var pendingNotificationDestination by remember { mutableStateOf<NotificationDestination?>(NotificationNavigation.fromIntent(notificationIntent)) }
    var pendingFamilyInvite by remember {
        val fromIntent = extractFamilyInvitePayload(notificationIntent)
        if (!fromIntent.isNullOrBlank()) {
            SettingsManager.setPendingFamilyInvite(fromIntent)
        }
        mutableStateOf(SettingsManager.getPendingFamilyInvite())
    }
    var lastHandledNotificationId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(notificationIntent) {
        val invitePayload = extractFamilyInvitePayload(notificationIntent)
        if (!invitePayload.isNullOrBlank()) {
            SettingsManager.setPendingFamilyInvite(invitePayload)
            pendingFamilyInvite = invitePayload
            if (!isAuthenticated || auth.currentUser?.isEmailVerified != true) {
                Toast.makeText(
                    context,
                    context.getString(R.string.auth_invite_login_required),
                    Toast.LENGTH_LONG
                ).show()
            }
            onNotificationHandled()
        } else {
            pendingNotificationDestination = NotificationNavigation.fromIntent(notificationIntent)
        }
    }

    LaunchedEffect(isAuthenticated, auth.currentUser?.isEmailVerified, pendingFamilyInvite) {
        val currentUser = auth.currentUser
        if (isAuthenticated && currentUser != null && currentUser.isEmailVerified && pendingFamilyInvite.isNotBlank()) {
            val payload = SettingsManager.consumePendingFamilyInvite()
            pendingFamilyInvite = ""
            if (payload.isNotBlank()) {
                runCatching {
                    navController.navigate("join_family?invite=${Uri.encode(payload)}") {
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    LaunchedEffect(isAuthenticated, pendingNotificationDestination) {
        val destination = pendingNotificationDestination ?: return@LaunchedEffect
        if (!isAuthenticated) return@LaunchedEffect
        if (destination.notificationId.isNotBlank() && destination.notificationId == lastHandledNotificationId) {
            onNotificationHandled()
            pendingNotificationDestination = null
            return@LaunchedEffect
        }

        val repo = FirebaseRepository()
        val currentUser = auth.currentUser
        val uid = currentUser?.uid
        if (uid == null) {
            Toast.makeText(context, context.getString(R.string.auth_notification_login_required), Toast.LENGTH_SHORT).show()
            return@LaunchedEffect
        }
        if (!currentUser.isEmailVerified) return@LaunchedEffect

        val resolvedRoute = runCatching { resolveNotificationRoute(destination, repo) }.getOrElse {
            Log.e("MainActivity", "Error resolving notification route", it)
            RouteResolution("notifications", context.getString(R.string.notification_open_failed))
        }

        if (destination.notificationId.isNotBlank()) {
            runCatching { repo.markNotificationAsRead(destination.notificationId) }
        }

        val target = resolvedRoute.route.ifBlank { "notifications" }
        if (target != currentRoute) {
            runCatching {
                navController.navigate(target) { launchSingleTop = true }
            }.onFailure {
                Log.e("MainActivity", "Notification navigation failed to $target", it)
                runCatching { navController.navigate("notifications") { launchSingleTop = true } }
            }
        }
        resolvedRoute.message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
        if (destination.notificationId.isNotBlank()) lastHandledNotificationId = destination.notificationId
        onNotificationHandled()
        pendingNotificationDestination = null
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = {
                Icon(
                    imageVector = MedIcons.Logout,
                    contentDescription = null,
                    tint = MedTheme.colors.danger
                )
            },
            title = {
                Text(stringResource(R.string.logout_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(stringResource(R.string.logout_confirm_message))
            },
            confirmButton = {
                MedDangerButton(
                    text = stringResource(R.string.action_exit),
                    icon = MedIcons.Logout,
                    onClick = {
                        showLogoutDialog = false
                        coroutineScope.launch {
                            PresenceManager.disconnectBeforeSignOut()
                            ChatMessageNotifier.stopAndClear(context)
                            FamilyMedicationNotifier.stopAndClear(context)
                            NotificationHelper.cancelAllRegisteredMedicationAlarms(context)
                            com.feliz.medfamilia.util.PeriodicReminderWorker.cancel(context)
                            com.feliz.medfamilia.util.ReminderRescheduleWorker.cancelPeriodic(context)
                            NotificationHistory.clearAll()
                            ChatBadgeStore.clear()
                            auth.signOut()
                            navController.navigate("login") {
                                popUpTo("home") { inclusive = true }
                            }
                        }
                    }
                )
            },
            dismissButton = {
                MedTextButton(
                    text = stringResource(R.string.action_cancel),
                    icon = MedIcons.Close,
                    onClick = { showLogoutDialog = false }
                )
            }
        )
    }

    if (showSplash) {
        SplashScreen(onSplashFinished = { showSplash = false })
    } else {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = isAuthenticated,
            drawerContent = {
                if (isAuthenticated) {
                    DrawerContent(
                        currentRoute = currentRoute,
                        onNavigate = { route ->
                            coroutineScope.launch {
                                drawerState.close()
                                navigateTopLevel(route)
                            }
                        },
                        onLogout = {
                            coroutineScope.launch {
                                drawerState.close()
                                showLogoutDialog = true
                            }
                        },
                        unreadNotificationsCount = unreadNotificationsCount
                    )
                }
            }
        ) {
            val currentUser = auth.currentUser
            LaunchedEffect(isAuthenticated, currentUser?.uid) {
                val uid = currentUser?.uid
                if (isAuthenticated && !uid.isNullOrBlank()) {
                    val repo = FirebaseRepository()
                    repo.recordUserAccessOnLogin(uid)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            val remoteNotifs = repo.getUserNotifications(uid)
                            NotificationHistory.setFromFirestore(remoteNotifs)
                        }
                        runCatching {
                            val chatRepo = ChatRepository(repo)
                            val fams = chatRepo.getAuthorizedFamilies()
                            val summaries = chatRepo.loadFamilyChatSummaries(fams)
                            ChatBadgeStore.updateFromSummaries(summaries)
                        }
                    }
                }
            }
            val startDestination = when {
                !isAuthenticated || currentUser == null -> "login"
                !currentUser.isEmailVerified -> "email_verification"
                else -> "home"
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.any { it.pressed }) {
                                    PresenceManager.recordUserInteraction()
                                }
                            }
                        }
                    }
            ) {
                MedFamilyResponsiveNavShell(
                    isAuthenticated = isAuthenticated,
                    isEmailVerified = currentUser?.isEmailVerified == true,
                    currentRoute = currentRoute,
                    inChatConversation = inChatConversation,
                    onPrimaryNavigate = navigateTopLevel,
                    onOpenDrawer = openDrawer,
                    unreadChatCount = unreadChatCount
                ) {
                NavHost(
                    navController = navController,
                    startDestination = startDestination
                ) {
                composable("login") {
                    LoginScreen(
                        onLoginSuccess = {
                            Log.d("MainActivity", "Login success, navigating to home")
                            navController.navigate("home") {
                                popUpTo("login") { inclusive = true }
                            }
                        },
                        onNavigateToRegister = {
                            navController.navigate("register")
                        },
                        onNeedsVerification = {
                            navController.navigate("email_verification") {
                                popUpTo("login") { inclusive = true }
                            }
                        }
                    )
                }

                composable("register") {
                    RegisterScreen(
                        onRegisterSuccess = {
                            Log.d("MainActivity", "Register success, navigating to email_verification")
                            navController.navigate("email_verification") {
                                popUpTo("login") { inclusive = true }
                            }
                        },
                        onNavigateToLogin = {
                            navController.popBackStack()
                        }
                    )
                }

                composable("email_verification") {
                    EmailVerificationScreen(
                        onVerified = {
                            navController.navigate("home") {
                                popUpTo("email_verification") { inclusive = true }
                            }
                        },
                        onSignOut = {
                            navController.navigate("login") {
                                popUpTo("email_verification") { inclusive = true }
                            }
                        }
                    )
                }

                composable("home") {
                    HomeScreen(
                        patientId = "paciente_principal",
                        viewModel = sharedViewModel,
                        treatmentViewModel = treatmentViewModel,
                        onLogout = {
                            Log.d("MainActivity", "User logged out")
                            ChatMessageNotifier.stopAndClear(context)
                            FamilyMedicationNotifier.stopAndClear(context)
                            NotificationHelper.cancelAllRegisteredMedicationAlarms(context)
                            com.feliz.medfamilia.util.PeriodicReminderWorker.cancel(context)
                            com.feliz.medfamilia.util.ReminderRescheduleWorker.cancelPeriodic(context)
                            NotificationHistory.clearAll()
                            ChatBadgeStore.clear()
                            auth.signOut()
                            navController.navigate("login") {
                                popUpTo("home") { inclusive = true }
                            }
                        },
                        onOpenDrawer = openDrawer,
                        onTreatmentClick = { treatmentId ->
                            navController.navigate("treatment_home/$treatmentId")
                        },
                        onOpenNotifications = {
                            navigateTopLevel("notifications")
                        }
                    )
                }

                composable("stock") {
                    StockScreen(
                        patientId = "paciente_principal",
                        viewModel = sharedViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer,
                        onCreateInventoryMedication = {
                            navController.navigate("add_medication")
                        },
                        onAddMedication = { treatmentId ->
                            navController.navigate("add_treatment_medication/$treatmentId")
                        },
                        onEditMedication = { medicationId ->
                            navController.navigate("edit_medication/$medicationId")
                        },
                        onEditTreatmentMedication = { treatmentId, medicationId ->
                            navController.navigate("edit_treatment_medication/$treatmentId/$medicationId")
                        }
                    )
                }

                composable("add_medication") {
                    AddMedicationScreen(
                        patientId = "paciente_principal",
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("edit_medication/{medicationId}") { backStackEntry ->
                    val medicationId = backStackEntry.arguments?.getString("medicationId") ?: return@composable
                    EditMedicationScreen(
                        medicationId = medicationId,
                        patientId = "paciente_principal",
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("settings") {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer,
                        onThemeChanged = onThemeChanged,
                        onOpenAboutInnovatech = { navController.navigate("about_innovatech") },
                        onOpenAboutMedFamily = { navController.navigate("about_medfamily") },
                        onOpenUserGuide = { navController.navigate("user_guide") },
                        onOpenMedFamilyFaq = { navController.navigate("faq_medfamily") },
                        onOpenInnovatechFaq = { navController.navigate("faq_innovatech") },
                        onOpenLegalCenter = { navController.navigate("legal_center") },
                        onOpenLegalDocument = { docId -> navController.navigate("legal_doc/$docId") },
                        onOpenCredits = { navController.navigate("credits") },
                        onOpenLicenses = { navController.navigate("licenses") },
                        onOpenChangePassword = { navController.navigate("change_password") },
                        onOpenChangeUsername = { navController.navigate("change_username") },
                        onOpenChangeEmail = { navController.navigate("change_email") },
                        onOpenForgotPassword = { navController.navigate("forgot_password") },
                        onOpenAvatarPicker = { navController.navigate("avatar_picker") },
                        onOpenProfile = { navController.navigate("profile") },
                        onOpenAuditLog = { navController.navigate("audit_log") },
                        onOpenFeedback = { cat -> navController.navigate("feedback/$cat") },
                        onOpenSupport = { navController.navigate("support_medfamily") },
                        onLogout = {
                            showLogoutDialog = true
                        }
                    )
                }

                composable("support_medfamily") {
                    SupportMedFamilyScreen(onBack = { navController.popBackStack() })
                }

                composable("feedback") {
                    FeedbackScreen(onBack = { navController.popBackStack() })
                }

                composable("feedback/{category}") { backStackEntry ->
                    val cat = backStackEntry.arguments?.getString("category")
                    FeedbackScreen(
                        initialCategoryRaw = cat,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("audit_log") {
                    AuditLogScreen(onBack = { navController.popBackStack() })
                }

                composable("change_password") {
                    ChangePasswordScreen(onBack = { navController.popBackStack() })
                }

                composable("change_username") {
                    ChangeUsernameScreen(onBack = { navController.popBackStack() })
                }

                composable("change_email") {
                    ChangeEmailScreen(onBack = { navController.popBackStack() })
                }

                composable("forgot_password") {
                    ForgotPasswordScreen(onBack = { navController.popBackStack() })
                }

                composable("avatar_picker") {
                    AvatarPickerScreen(onBack = { navController.popBackStack() })
                }

                composable("profile") {
                    ProfileScreen(
                        onBack = { navController.popBackStack() },
                        onOpenAvatarPicker = { navController.navigate("avatar_picker") },
                        onOpenChangePassword = { navController.navigate("change_password") },
                        onOpenChangeUsername = { navController.navigate("change_username") },
                        onOpenChangeEmail = { navController.navigate("change_email") },
                        onOpenForgotPassword = { navController.navigate("forgot_password") }
                    )
                }

                composable("dosing_plan/{treatmentId}/{medicationId}") { backStackEntry ->
                    val tId = backStackEntry.arguments?.getString("treatmentId").orEmpty()
                    val mId = backStackEntry.arguments?.getString("medicationId").orEmpty()
                    DosingPlanScreen(
                        treatmentId = tId,
                        medicationId = mId,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("shopping_list") {
                    ShoppingListScreen(
                        patientId = "paciente_principal",
                        onOpenDrawer = openDrawer,
                        onOpenHistory = { navController.navigate("shopping_history") }
                    )
                }

                composable("shopping_history") {
                    com.feliz.medfamilia.ui.screens.ShoppingHistoryScreen(
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("medical_directory") {
                    MedicalDirectoryScreen(
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("medical_directory/{doctorId}") { backStackEntry ->
                    val rawDocId = backStackEntry.arguments?.getString("doctorId").orEmpty()
                    val decodedDocId = android.net.Uri.decode(rawDocId)
                    MedicalDirectoryScreen(
                        initialDoctorId = decodedDocId,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("user_guide") {
                    UserGuideScreen(
                        onBack = { navController.popBackStack() },
                        onOpenSupport = { navController.navigate("about_innovatech") }
                    )
                }

                composable("faq_medfamily") {
                    MedFamilyFaqScreen(onBack = { navController.popBackStack() })
                }

                composable("faq_innovatech") {
                    InnovatechFaqScreen(
                        onBack = { navController.popBackStack() },
                        onNavigateRoute = { route -> navController.navigate(route) { launchSingleTop = true } }
                    )
                }

                composable("legal_center") {
                    LegalCenterScreen(
                        onBack = { navController.popBackStack() },
                        onNavigateRoute = { route -> navController.navigate(route) { launchSingleTop = true } }
                    )
                }

                composable("legal_doc/{docId}") { backStackEntry ->
                    val docId = backStackEntry.arguments?.getString("docId").orEmpty()
                    LegalDocumentScreen(
                        docIdRaw = docId,
                        onBack = { navController.popBackStack() },
                        onNavigateRoute = { route -> navController.navigate(route) { launchSingleTop = true } }
                    )
                }

                composable("credits") {
                    CreditsScreen(onBack = { navController.popBackStack() })
                }

                composable("licenses") {
                    LicensesScreen(onBack = { navController.popBackStack() })
                }

                composable("patients") {
                    PatientsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenMedicalHistory = { patientId ->
                            navController.navigate("medical_history/$patientId")
                        },
                        onOpenPatientTherapyAgenda = { patientId ->
                            navController.navigate("therapy_calendar?patientId=$patientId&tab=0")
                        }
                    )
                }

                composable("medical_history/{patientId}") { backStackEntry ->
                    val patientId = backStackEntry.arguments?.getString("patientId")
                    MedicalHistoryScreen(
                        initialPatientId = patientId,
                        onBack = { navController.popBackStack() },
                        onOpenTreatmentDetail = { tid -> navController.navigate("treatment_detail/$tid") },
                        onCreateTreatmentForPatient = { pid -> navController.navigate("add_treatment?patientId=$pid") },
                        onOpenTherapyDetail = { tid -> navController.navigate("therapy_detail/$tid") },
                        onCreateTherapyForPatient = { pid -> navController.navigate("add_therapy?patientId=$pid") },
                        onOpenPatientTherapyAgenda = { pid -> navController.navigate("therapy_calendar?patientId=$pid&tab=0") },
                        onOpenPatientTherapyReport = { pid ->
                            navController.navigate("reports?module=THERAPIES&patientId=$pid&scope=PATIENT")
                        }
                    )
                }

                composable("appointments") {
                    AppointmentsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenCalendar = { navController.navigate("therapy_calendar") }
                    )
                }

                composable("therapies") {
                    TherapyListScreen(
                        onOpenDrawer = openDrawer,
                        onBack = { navController.popBackStack() },
                        onCreateTherapy = { navController.navigate("add_therapy") },
                        onOpenTherapyDetail = { id -> navController.navigate("therapy_detail/$id") },
                        onEditTherapy = { id -> navController.navigate("edit_therapy/$id") },
                        onOpenCalendar = { navController.navigate("therapy_calendar") },
                        onOpenReports = { navController.navigate("reports?module=THERAPIES") }
                    )
                }

                composable(
                    route = "therapy_calendar?patientId={patientId}&tab={tab}",
                    arguments = listOf(
                        navArgument("patientId") { type = NavType.StringType; defaultValue = "" },
                        navArgument("tab") { type = NavType.IntType; defaultValue = 0 }
                    )
                ) { backStackEntry ->
                    val patId = backStackEntry.arguments?.getString("patientId").orEmpty()
                    val tabIdx = backStackEntry.arguments?.getInt("tab") ?: 0
                    TherapyCalendarScreen(
                        initialPatientId = patId,
                        initialTab = tabIdx,
                        onBack = { navController.popBackStack() },
                        onOpenTherapyDetail = { id -> navController.navigate("therapy_detail/$id") },
                        onOpenAppointments = { navController.navigate("appointments") }
                    )
                }

                composable(
                    route = "add_therapy?patientId={patientId}",
                    arguments = listOf(
                        navArgument("patientId") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { backStackEntry ->
                    val initPat = backStackEntry.arguments?.getString("patientId").orEmpty()
                    TherapyFormScreen(
                        therapyId = null,
                        initialPatientId = initPat,
                        onBack = { navController.popBackStack() },
                        onSaved = { id ->
                            navController.navigate("therapy_detail/$id") {
                                popUpTo("add_therapy?patientId={patientId}") { inclusive = true }
                            }
                        }
                    )
                }

                composable(
                    route = "edit_therapy/{therapyId}",
                    arguments = listOf(navArgument("therapyId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val tId = backStackEntry.arguments?.getString("therapyId")
                    TherapyFormScreen(
                        therapyId = tId,
                        onBack = { navController.popBackStack() },
                        onSaved = { _ -> navController.popBackStack() }
                    )
                }

                composable(
                    route = "therapy_detail/{therapyId}",
                    arguments = listOf(navArgument("therapyId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val tId = backStackEntry.arguments?.getString("therapyId").orEmpty()
                    TherapyDetailScreen(
                        therapyId = tId,
                        onBack = { navController.popBackStack() },
                        onEditTherapy = { id -> navController.navigate("edit_therapy/$id") },
                        onOpenFullReportCenter = { navController.navigate("reports?module=THERAPIES") }
                    )
                }

                composable("about_innovatech") {
                    AboutInnovatechScreen(
                        onBack = { navController.popBackStack() },
                        onNavigateRoute = { route -> navController.navigate(route) { launchSingleTop = true } }
                    )
                }

                composable("about_medfamily") {
                    AboutMedFamilyScreen(
                        onBack = { navController.popBackStack() },
                        onOpenInnovatech = { navController.navigate("about_innovatech") },
                        onNavigateRoute = { route -> navController.navigate(route) { launchSingleTop = true } }
                    )
                }

                composable("notifications") {
                    NotificationsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer,
                        onNavigate = { notification ->
                            val destination = NotificationDestination(
                                notificationId = notification.id,
                                route = NotificationNavigation.resolveRoute(notification),
                                type = notification.type,
                                treatmentId = notification.treatmentId,
                                medicationId = notification.medicationId,
                                patientId = notification.patientId,
                                logId = notification.logId,
                                appointmentId = notification.appointmentId,
                                familyId = notification.familyId
                            )
                            coroutineScope.launch {
                                val resolved = runCatching { resolveNotificationRoute(destination, FirebaseRepository()) }
                                    .getOrElse {
                                        Log.e("MainActivity", "In-app notification navigation failed", it)
                                        RouteResolution("notifications", context.getString(R.string.notification_in_app_open_failed))
                                    }
                                val target = resolved.route.ifBlank { "notifications" }
                                if (target != currentRoute) {
                                    runCatching { navController.navigate(target) { launchSingleTop = true } }
                                        .onFailure {
                                            Log.e("MainActivity", "Navigation failed to $target", it)
                                            runCatching { navController.navigate("notifications") { launchSingleTop = true } }
                                        }
                                }
                                resolved.message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                            }
                        }
                    )
                }

                composable(
                    route = "reports?module={module}&patientId={patientId}&scope={scope}&tab={tab}&entryId={entryId}",
                    arguments = listOf(
                        navArgument("module") {
                            type = NavType.StringType
                            defaultValue = com.feliz.medfamilia.data.model.ReportDataModule.TREATMENTS.name
                        },
                        navArgument("patientId") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("scope") {
                            type = NavType.StringType
                            defaultValue = com.feliz.medfamilia.data.model.ReportHistoryScope.ALL.name
                        },
                        navArgument("tab") {
                            type = NavType.IntType
                            defaultValue = 0
                        },
                        navArgument("entryId") {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    )
                ) { backStackEntry ->
                    val modArg = backStackEntry.arguments?.getString("module")
                    val patArg = backStackEntry.arguments?.getString("patientId").orEmpty()
                    val scopeArg = backStackEntry.arguments?.getString("scope")
                    val tabArg = backStackEntry.arguments?.getInt("tab") ?: 0
                    val entryIdArg = android.net.Uri.decode(backStackEntry.arguments?.getString("entryId").orEmpty())
                    val initMod = com.feliz.medfamilia.data.model.ReportDataModule.entries.firstOrNull {
                        it.name.equals(modArg, ignoreCase = true)
                    } ?: com.feliz.medfamilia.data.model.ReportDataModule.TREATMENTS
                    val initScope = com.feliz.medfamilia.data.model.ReportHistoryScope.entries.firstOrNull {
                        it.name.equals(scopeArg, ignoreCase = true)
                    } ?: com.feliz.medfamilia.data.model.ReportHistoryScope.ALL
                    ReportsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer,
                        initialModule = initMod,
                        initialPatientId = patArg,
                        initialScope = initScope,
                        initialTab = tabArg,
                        initialHistoryEntryId = entryIdArg
                    )
                }

                composable("family") {
                    FamilyScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer,
                        onJoinFamily = { navController.navigate("join_family") },
                        onJoinWithPending = { payload ->
                            navController.navigate("join_family?invite=${Uri.encode(payload)}")
                        },
                        onOpenPermissionsAdmin = { fid, memberUid ->
                            val suffix = if (memberUid.isNotBlank()) "?member=${Uri.encode(memberUid)}" else ""
                            navController.navigate("family_permissions/$fid$suffix")
                        },
                        onOpenChat = { fid -> navController.navigate("family_chat/$fid") }
                    )
                }

                composable(
                    route = "family_permissions/{familyId}?member={member}",
                    arguments = listOf(
                        navArgument("familyId") { type = NavType.StringType },
                        navArgument("member") {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    )
                ) { backStackEntry ->
                    val fid = backStackEntry.arguments?.getString("familyId").orEmpty()
                    val mUid = backStackEntry.arguments?.getString("member").orEmpty()
                    FamilyPermissionsAdminScreen(
                        familyId = fid,
                        initialMemberUid = mUid,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("family_permissions/{familyId}") { backStackEntry ->
                    val fid = backStackEntry.arguments?.getString("familyId").orEmpty()
                    FamilyPermissionsAdminScreen(
                        familyId = fid,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("family_chat") {
                    FamilyChatScreen(
                        onOpenDrawer = openDrawer,
                        onOpenFamilyModule = { navController.navigate("family") },
                        onOpenChatNotes = { fid -> navController.navigate("chat_notes/$fid") },
                        onConversationModeChanged = { inChatConversation = it }
                    )
                }

                composable("family_chat/{familyId}") { backStackEntry ->
                    val fid = backStackEntry.arguments?.getString("familyId").orEmpty()
                    FamilyChatScreen(
                        initialFamilyId = fid,
                        onOpenDrawer = openDrawer,
                        onOpenFamilyModule = { navController.navigate("family") },
                        onOpenChatNotes = { famId -> navController.navigate("chat_notes/$famId") },
                        onConversationModeChanged = { inChatConversation = it }
                    )
                }

                composable("family_chat/{familyId}/{messageId}") { backStackEntry ->
                    val fid = backStackEntry.arguments?.getString("familyId").orEmpty()
                    val mid = backStackEntry.arguments?.getString("messageId").orEmpty()
                    FamilyChatScreen(
                        initialFamilyId = fid,
                        initialMessageId = mid,
                        onOpenDrawer = openDrawer,
                        onOpenFamilyModule = { navController.navigate("family") },
                        onOpenChatNotes = { famId -> navController.navigate("chat_notes/$famId") },
                        onConversationModeChanged = { inChatConversation = it }
                    )
                }

                composable("chat_notes/{familyId}") { backStackEntry ->
                    val fid = backStackEntry.arguments?.getString("familyId") ?: return@composable
                    ChatNotesScreen(
                        familyId = fid,
                        onBack = { navController.popBackStack() },
                        onOpenTrash = { navController.navigate("trash") { launchSingleTop = true } }
                    )
                }

                composable("notes_general") {
                    GeneralNotesScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer,
                        onOpenMyNotes = { navigateTopLevel("my_notes") },
                        onOpenTrash = { navController.navigate("trash") { launchSingleTop = true } }
                    )
                }

                composable("my_notes") {
                    MyNotesScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer,
                        onOpenGeneralNotes = { navigateTopLevel("notes_general") },
                        onOpenTrash = { navController.navigate("trash") { launchSingleTop = true } }
                    )
                }

                composable("trash") {
                    TrashScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer
                    )
                }

                composable("join_family") {
                    JoinFamilyScreen(
                        initialInviteInput = "",
                        onBack = { navController.popBackStack() },
                        onJoined = {
                            SettingsManager.consumePendingFamilyInvite()
                            navController.navigate("family") {
                                popUpTo("home") { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(
                    route = "join_family?invite={invite}",
                    arguments = listOf(navArgument("invite") {
                        type = NavType.StringType
                        defaultValue = ""
                    })
                ) { backStackEntry ->
                    val inviteArg = backStackEntry.arguments?.getString("invite").orEmpty()
                    JoinFamilyScreen(
                        initialInviteInput = inviteArg,
                        onBack = { navController.popBackStack() },
                        onJoined = {
                            SettingsManager.consumePendingFamilyInvite()
                            navController.navigate("family") {
                                popUpTo("home") { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable("treatments") {
                    TreatmentListScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer,
                        onTreatmentClick = { treatmentId ->
                            navController.navigate("treatment_detail/$treatmentId")
                        },
                        onAddTreatment = {
                            navController.navigate("add_treatment")
                        },
                        onEditTreatment = { treatmentId ->
                            navController.navigate("edit_treatment/$treatmentId")
                        },
                        viewModel = treatmentViewModel
                    )
                }

                composable(
                    route = "add_treatment?patientId={patientId}",
                    arguments = listOf(
                        navArgument("patientId") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { backStackEntry ->
                    val initPatientId = backStackEntry.arguments?.getString("patientId").orEmpty()
                    AddTreatmentScreen(
                        initialPatientId = initPatientId,
                        onBack = { navController.popBackStack() },
                        onSave = { treatment ->
                            treatmentViewModel.saveTreatment(treatment) {
                                navController.popBackStack()
                            }
                        },
                        onSaveWithShare = { treatment, targetFamily, shareNote ->
                            treatmentViewModel.saveTreatmentWithOptionalShare(
                                treatment = treatment,
                                targetFamily = targetFamily,
                                shareNote = shareNote
                            ) { msg ->
                                if (!msg.isNullOrBlank()) {
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                                navController.popBackStack()
                            }
                        },
                        onOpenMedicalDirectory = {
                            navController.navigate("medical_directory")
                        }
                    )
                }

                composable("edit_treatment/{treatmentId}") { backStackEntry ->
                    val tid = backStackEntry.arguments?.getString("treatmentId") ?: return@composable
                    val uiState by treatmentViewModel.uiState.collectAsState()
                    val t = uiState.treatments.find { it.treatmentId == tid }
                        ?: uiState.currentTreatment?.takeIf { it.treatmentId == tid }
                    AddTreatmentScreen(
                        existingTreatment = t,
                        onBack = { navController.popBackStack() },
                        onSave = { treatment ->
                            treatmentViewModel.saveTreatment(treatment) {
                                navController.popBackStack()
                            }
                        },
                        onOpenMedicalDirectory = {
                            navController.navigate("medical_directory")
                        }
                    )
                }

                composable("treatment_detail/{treatmentId}") { backStackEntry ->
                    val tid = backStackEntry.arguments?.getString("treatmentId") ?: return@composable
                    val savedMsg by backStackEntry.savedStateHandle
                        .getStateFlow<String?>("treatment_snackbar_msg", null)
                        .collectAsState()
                    TreatmentDetailScreen(
                        treatmentId = tid,
                        externalMessage = savedMsg,
                        onExternalMessageShown = {
                            backStackEntry.savedStateHandle["treatment_snackbar_msg"] = null
                        },
                        onBack = { navController.popBackStack() },
                        onEdit = { id -> navController.navigate("edit_treatment/$id") },
                        onAddMedication = { id -> navController.navigate("add_treatment_medication/$id") },
                        onEditMedication = { medId ->
                            navController.navigate("edit_treatment_medication/$tid/$medId")
                        },
                        onTreatmentHome = { id -> navController.navigate("treatment_home/$id") },
                        onDeleteMedication = { medId, treatId ->
                            treatmentViewModel.deleteMedication(medId, treatId)
                        },
                        onConfigureDosingPlan = { medId ->
                            navController.navigate("dosing_plan/$tid/$medId")
                        },
                        onOpenNotes = { id ->
                            navController.navigate("treatment_notes/$id")
                        },
                        onOpenPatientHistory = { pid ->
                            navController.navigate("medical_history/$pid")
                        },
                        onOpenMedicalDirectory = { doctorId ->
                            if (doctorId.isNotBlank()) {
                                navController.navigate("medical_directory/${android.net.Uri.encode(doctorId)}")
                            } else {
                                navController.navigate("medical_directory")
                            }
                        },
                        viewModel = treatmentViewModel
                    )
                }

                composable("treatment_notes/{treatmentId}") { backStackEntry ->
                    val tid = backStackEntry.arguments?.getString("treatmentId") ?: return@composable
                    TreatmentNotesScreen(
                        treatmentId = tid,
                        onBack = { navController.popBackStack() },
                        onOpenTrash = { navController.navigate("trash") { launchSingleTop = true } }
                    )
                }

                composable("treatment_home/{treatmentId}") { backStackEntry ->
                    val tid = backStackEntry.arguments?.getString("treatmentId") ?: return@composable
                    TreatmentHomeScreen(
                        treatmentId = tid,
                        onBack = { navController.popBackStack() },
                        viewModel = treatmentViewModel
                    )
                }

                composable("add_treatment_medication/{treatmentId}") { backStackEntry ->
                    val tid = backStackEntry.arguments?.getString("treatmentId") ?: return@composable
                    AddTreatmentMedicationScreen(
                        treatmentId = tid,
                        onBack = { navController.popBackStack() },
                        onSaveMedicationStep = { med, isNew, sendNotifications ->
                            treatmentViewModel.saveMedicationResult(
                                medication = med,
                                isNew = isNew,
                                reloadAfter = false,
                                sendNotifications = sendNotifications
                            )
                        },
                        onFinalizeSave = { targetTid ->
                            treatmentViewModel.refreshTreatmentAfterMedicationSave(targetTid)
                        },
                        onSavedWithMessage = { msg ->
                            navController.previousBackStackEntry?.savedStateHandle?.set("treatment_snackbar_msg", msg)
                            navController.popBackStack()
                        },
                        onCreateInInventory = {
                            navController.navigate("add_medication")
                        }
                    )
                }

                composable("edit_treatment_medication/{treatmentId}/{medicationId}") { backStackEntry ->
                    val tid = backStackEntry.arguments?.getString("treatmentId") ?: return@composable
                    val medId = backStackEntry.arguments?.getString("medicationId") ?: return@composable
                    val uiState by treatmentViewModel.uiState.collectAsState()
                    var loadedMed by remember { mutableStateOf<com.feliz.medfamilia.data.model.TreatmentMedication?>(null) }
                    LaunchedEffect(tid) {
                        treatmentViewModel.loadTreatment(tid)
                    }
                    LaunchedEffect(uiState.medications) {
                        if (loadedMed == null && uiState.medications.isNotEmpty()) {
                            loadedMed = uiState.medications.find { it.medicationId == medId }
                        }
                    }
                    val existingMed = uiState.medications.find { it.medicationId == medId } ?: loadedMed
                    if (existingMed != null) {
                        AddTreatmentMedicationScreen(
                            treatmentId = tid,
                            existingMedication = existingMed,
                            onBack = { navController.popBackStack() },
                            onSaveMedicationStep = { med, isNew, sendNotifications ->
                                treatmentViewModel.saveMedicationResult(
                                    medication = med,
                                    isNew = isNew,
                                    reloadAfter = false,
                                    sendNotifications = sendNotifications
                                )
                            },
                            onFinalizeSave = { targetTid ->
                                treatmentViewModel.refreshTreatmentAfterMedicationSave(targetTid)
                            },
                            onSavedWithMessage = { msg ->
                                navController.previousBackStackEntry?.savedStateHandle?.set("treatment_snackbar_msg", msg)
                                navController.popBackStack()
                            },
                            onOpenInventoryEdit = { invId ->
                                navController.navigate("edit_medication/$invId")
                            }
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
            }
            }
        }
        }
    }
}

data class RouteResolution(val route: String, val message: String? = null)

private suspend fun resolveNotificationRoute(
    destination: NotificationDestination,
    repository: FirebaseRepository
): RouteResolution {
    val route = destination.route.ifBlank {
        NotificationNavigation.resolveRoute(
            com.feliz.medfamilia.data.model.AppNotification(
                id = destination.notificationId,
                familyId = destination.familyId,
                treatmentId = destination.treatmentId,
                medicationId = destination.medicationId,
                patientId = destination.patientId,
                logId = destination.logId,
                appointmentId = destination.appointmentId,
                type = destination.type
            )
        )
    }

    if (destination.therapyId.isNotBlank()) {
        val therapy = com.feliz.medfamilia.data.repository.TherapyRepository(repository).getTherapy(destination.therapyId)
        if (therapy == null) {
            return RouteResolution("notifications", "La terapia relacionada ya no está disponible.")
        }
        return RouteResolution("therapy_detail/${therapy.therapyId}")
    }

    if (destination.treatmentId.isNotBlank()) {
        val treatment = repository.getTreatment(destination.treatmentId)
        if (treatment == null) {
            return RouteResolution("notifications", "El tratamiento relacionado ya no está disponible.")
        }
        return RouteResolution(
            when {
                route.startsWith("treatment_home/") -> "treatment_home/${treatment.treatmentId}"
                route.startsWith("treatment_detail/") -> "treatment_detail/${treatment.treatmentId}"
                else -> route
            }
        )
    }

    if (destination.appointmentId.isNotBlank()) {
        val appointment = repository.getAppointments().firstOrNull { it.appointmentId == destination.appointmentId }
        if (appointment == null) {
            return RouteResolution("notifications", "La cita relacionada ya no está disponible.")
        }
        return RouteResolution("appointments")
    }

    return RouteResolution(route.ifBlank { "notifications" })
}

private fun extractFamilyInvitePayload(intent: Intent?): String? {
    val data = intent?.data ?: return null
    if (data.scheme == "medfamily" && data.host == "notification") return null
    val rawUrl = data.toString()
    return when (val parsed = FamilyGovernancePolicy.parseInviteInput(rawUrl)) {
        is ParsedInviteInput.ByToken -> rawUrl
        is ParsedInviteInput.ByCode -> parsed.normalizedCode
        ParsedInviteInput.EmptyOrInvalid -> null
    }
}

