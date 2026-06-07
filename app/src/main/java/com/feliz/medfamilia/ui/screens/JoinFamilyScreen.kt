package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinFamilyScreen(
    onBack: () -> Unit,
    onJoined: () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = SettingsManager.isDarkMode()
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var code by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var foundFamily by remember { mutableStateOf<com.feliz.medfamilia.data.model.Family?>(null) }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                        }
                    },
                    title = { Text("Unirse a una familia", fontWeight = FontWeight.SemiBold) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    "Ingresa el codigo de invitacion de 6 caracteres",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = code,
                    onValueChange = { if (it.length <= 6) code = it.uppercase() },
                    label = { Text("Codigo de invitacion") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    placeholder = { Text("6856O4") }
                )

                Button(
                    onClick = {
                        SoundManager.playClick(context)
                        if (code.length < 4) return@Button
                        searching = true
                        scope.launch {
                            try {
                                val family = repository.lookupFamilyByInviteCode(code)
                                if (family != null) {
                                    val uid = repository.getCurrentUserId()
                                    if (uid != null) {
                                        repository.addFamilyMember(family.familyId, FamilyMember(uid = uid, role = "cuidador"))
                                        repository.updateUserFamilyId(uid, family.familyId)
                                        foundFamily = family
                                        snackbarHostState.showSnackbar("Te has unido a ${family.name}!")
                                        onJoined()
                                    }
                                } else {
                                    snackbarHostState.showSnackbar("Codigo invalido. Verifica e intenta de nuevo.")
                                }
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar("Error: ${e.message}")
                            }
                            searching = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = code.length >= 4 && !searching
                ) {
                    if (searching) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text("Buscar y unirse")
                    }
                }
            }
        }
    }
}
