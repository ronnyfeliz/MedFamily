package com.feliz.medfamilia

import android.util.Log
import com.feliz.medfamilia.util.NetworkUtils
import com.feliz.medfamilia.service.MedicationForegroundService
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.feliz.medfamilia.ui.components.DrawerContent
import com.feliz.medfamilia.ui.screens.AddMedicationScreen
import com.feliz.medfamilia.ui.screens.AddTreatmentMedicationScreen
import com.feliz.medfamilia.ui.screens.AddTreatmentScreen
import com.feliz.medfamilia.ui.screens.EditMedicationScreen
import com.feliz.medfamilia.ui.screens.FamilyScreen
import com.feliz.medfamilia.ui.screens.HomeScreen
import com.feliz.medfamilia.ui.screens.JoinFamilyScreen
import com.feliz.medfamilia.ui.screens.LoginScreen
import com.feliz.medfamilia.ui.screens.NotificationsScreen
import com.feliz.medfamilia.ui.screens.RegisterScreen
import com.feliz.medfamilia.ui.screens.ReportsScreen
import com.feliz.medfamilia.ui.screens.SettingsScreen
import com.feliz.medfamilia.ui.screens.SplashScreen
import com.feliz.medfamilia.ui.screens.StockScreen
import com.feliz.medfamilia.ui.screens.TreatmentDetailScreen
import com.feliz.medfamilia.ui.screens.TreatmentHomeScreen
import com.feliz.medfamilia.ui.screens.TreatmentListScreen
import com.feliz.medfamilia.ui.viewmodel.HomeViewModel
import com.feliz.medfamilia.ui.viewmodel.HomeViewModelFactory
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModel
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModelFactory
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.ui.theme.MedFamilyTheme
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d("MainActivity", "App starting...")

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
            val darkMode = remember { mutableStateOf(SettingsManager.isDarkMode()) }
            MedFamilyTheme(darkTheme = darkMode.value) {
                MedFamilyApp(onThemeChanged = { darkMode.value = it })
            }
        }
    }
}

@Composable
fun MedFamilyApp(
    onThemeChanged: (Boolean) -> Unit = {}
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

    val openDrawer: () -> Unit = {
        coroutineScope.launch { drawerState.open() }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = {
                Text("Cerrar sesión", fontWeight = FontWeight.SemiBold)
            },
            text = {
                Text("¿Estás seguro de que deseas cerrar sesión?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        auth.signOut()
                        navController.navigate("login") {
                            popUpTo("home") { inclusive = true }
                        }
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Salir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Cancelar")
                }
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
                                Log.d("MainActivity", "Drawer closed, navigating to: $route from $currentRoute")
                                if (route != currentRoute) {
                                    try {
                                        navController.navigate(route) {
                                            popUpTo("home") { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                        Log.d("MainActivity", "Navigation to $route complete")
                                    } catch (e: Exception) {
                                        Log.e("MainActivity", "Navigation failed to $route", e)
                                    }
                                }
                            }
                        },
                        onLogout = {
                            coroutineScope.launch {
                                drawerState.close()
                                showLogoutDialog = true
                            }
                        }
                    )
                }
            }
        ) {
            val startDestination = if (isAuthenticated) "home" else "login"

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
                        }
                    )
                }

                composable("register") {
                    RegisterScreen(
                        onRegisterSuccess = {
                            Log.d("MainActivity", "Register success, navigating to home")
                            navController.navigate("home") {
                                popUpTo("login") { inclusive = true }
                            }
                        },
                        onNavigateToLogin = {
                            navController.popBackStack()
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
                            auth.signOut()
                            navController.navigate("login") {
                                popUpTo("home") { inclusive = true }
                            }
                        },
                        onOpenDrawer = openDrawer,
                        onTreatmentClick = { treatmentId ->
                            navController.navigate("treatment_home/$treatmentId")
                        }
                    )
                }

                composable("stock") {
                    StockScreen(
                        patientId = "paciente_principal",
                        viewModel = sharedViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer,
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
                        onThemeChanged = onThemeChanged
                    )
                }

                composable("notifications") {
                    NotificationsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer
                    )
                }

                composable("reports") {
                    ReportsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer
                    )
                }

                composable("family") {
                    FamilyScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer,
                        onJoinFamily = { navController.navigate("join_family") }
                    )
                }

                composable("join_family") {
                    JoinFamilyScreen(
                        onBack = { navController.popBackStack() },
                        onJoined = {
                            navController.navigate("home") {
                                popUpTo("home") { inclusive = true }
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
                        viewModel = treatmentViewModel
                    )
                }

                composable("add_treatment") {
                    AddTreatmentScreen(
                        onBack = { navController.popBackStack() },
                        onSave = { treatment ->
                            treatmentViewModel.saveTreatment(treatment) {
                                navController.popBackStack()
                            }
                        }
                    )
                }

                composable("edit_treatment/{treatmentId}") { backStackEntry ->
                    val tid = backStackEntry.arguments?.getString("treatmentId") ?: return@composable
                    val uiState by treatmentViewModel.uiState.collectAsState()
                    val t = uiState.treatments.find { it.treatmentId == tid }
                    AddTreatmentScreen(
                        existingTreatment = t,
                        onBack = { navController.popBackStack() },
                        onSave = { treatment ->
                            treatmentViewModel.saveTreatment(treatment) {
                                navController.popBackStack()
                            }
                        }
                    )
                }

                composable("treatment_detail/{treatmentId}") { backStackEntry ->
                    val tid = backStackEntry.arguments?.getString("treatmentId") ?: return@composable
                    TreatmentDetailScreen(
                        treatmentId = tid,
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
                        viewModel = treatmentViewModel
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
                        onSave = { med ->
                            treatmentViewModel.saveMedication(med) {
                                navController.popBackStack()
                            }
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
                            onSave = { med ->
                                treatmentViewModel.saveMedication(med) {
                                    navController.popBackStack()
                                }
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