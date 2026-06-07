package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.google.firebase.auth.FirebaseAuth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit = {},
    onThemeChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val darkTheme = SettingsManager.isDarkMode()
    var notificaciones by remember { mutableStateOf(SettingsManager.areNotificationsEnabled()) }
    var sonidos by remember { mutableStateOf(SettingsManager.areSoundsEnabled()) }
    var clicks by remember { mutableStateOf(SettingsManager.areClicksEnabled()) }
    var modoOscuro by remember { mutableStateOf(darkTheme) }
    var popupMode by remember { mutableStateOf(SettingsManager.getPopupMode()) }
    var showPopupDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var userEmail by remember { mutableStateOf("") }
    var userName by remember { mutableStateOf("") }
    var selectedLanguage by remember { mutableStateOf(SettingsManager.getLanguage()) }
    val repository = remember { FirebaseRepository() }

    LaunchedEffect(Unit) {
        val auth = FirebaseAuth.getInstance()
        userEmail = auth.currentUser?.email ?: ""
        val uid = repository.getCurrentUserId()
        if (uid != null) {
            val user = repository.getUser(uid)
            userName = user?.nombre ?: ""
        }
    }

    if (showPopupDialog) {
        val options = listOf("both", "panel", "popup")
        val labels = listOf("Ambos modos", "Solo notificacion en panel", "Solo pop-up")
        AlertDialog(
            onDismissRequest = { showPopupDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Notificaciones emergentes", fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    options.forEachIndexed { index, mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (popupMode == mode)
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    else Color.Transparent
                                )
                                .padding(4.dp)
                        ) {
                            RadioButton(
                                selected = popupMode == mode,
                                onClick = {
                                    popupMode = mode
                                    SettingsManager.setPopupMode(mode)
                                    NotificationHelper.recreateChannelsForPopupMode(context)
                                    showPopupDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(labels[index], style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPopupDialog = false }) { Text("Cerrar") }
            }
        )
    }

    if (showLanguageDialog) {
        val languages = listOf(
            "es" to "Español",
            "pt" to "Português",
            "it" to "Italiano",
            "fr" to "Français",
            "en" to "English",
            "ja" to "日本語",
            "zh" to "中文",
            "ko" to "한국어",
            "ru" to "Русский",
            "nl" to "Nederlands"
        )
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Idioma", fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    languages.forEach { (code, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selectedLanguage == code)
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    else Color.Transparent
                                )
                                .padding(4.dp)
                        ) {
                            RadioButton(
                                selected = selectedLanguage == code,
                                onClick = {
                                    selectedLanguage = code
                                    SettingsManager.setLanguage(code)
                                    showLanguageDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text("Cerrar") }
            }
        )
    }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = {
                            SoundManager.playClick(context)
                            onOpenDrawer()
                        }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menú")
                        }
                    },
                    title = { Text("Ajustes", fontWeight = FontWeight.SemiBold) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = userName.ifBlank { "Usuario" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = userEmail.ifBlank { "Sin correo" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Preferencias",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 4.dp)
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Modo oscuro", fontWeight = FontWeight.Medium)
                                Text(
                                    text = "Tema oscuro de la aplicación",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = modoOscuro,
                                onCheckedChange = {
                                    modoOscuro = it
                                    SettingsManager.setDarkMode(it)
                                    onThemeChanged(it)
                                }
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Notificaciones", fontWeight = FontWeight.Medium)
                                Text(
                                    text = "Recordatorios de medicación",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = notificaciones,
                                onCheckedChange = {
                                    notificaciones = it
                                    SettingsManager.setNotificationsEnabled(it)
                                }
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Sonidos", fontWeight = FontWeight.Medium)
                                Text(
                                    text = "Sonidos de confirmación",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = sonidos,
                                onCheckedChange = {
                                    sonidos = it
                                    SettingsManager.setSoundsEnabled(it)
                                    NotificationHelper.updateChannelSounds(context, it)
                                }
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Sonido de clics", fontWeight = FontWeight.Medium)
                                Text(
                                    text = "Sonidos al tocar botones",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = clicks,
                                onCheckedChange = {
                                    clicks = it
                                    SettingsManager.setClicksEnabled(it)
                                }
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Notificaciones emergentes", fontWeight = FontWeight.Medium)
                                Text(
                                    text = "Modo: ${popupMode.replaceFirstChar { it.uppercase() }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { showPopupDialog = true }) {
                                Text("Cambiar")
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Idioma", fontWeight = FontWeight.Medium)
                                val langLabels = mapOf(
                                    "es" to "Español", "pt" to "Português", "it" to "Italiano",
                                    "fr" to "Français", "en" to "English", "ja" to "日本語",
                                    "zh" to "中文", "ko" to "한국어", "ru" to "Русский", "nl" to "Nederlands"
                                )
                                Text(
                                    text = langLabels[selectedLanguage] ?: "Español",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { showLanguageDialog = true }) {
                                Text("Cambiar")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Acerca de",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 4.dp)
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InfoRow("Versión", "1.0")
                        HorizontalDivider()
                        InfoRow("Autor", "Ronny Feliz")
                        HorizontalDivider()
                        InfoRow("Fecha", "31 de mayo de 2026")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Acerca de MedFamily",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 4.dp)
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Finalidad",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "MedFamily es una aplicación familiar para llevar el control y seguimiento diario de un tratamiento médico mediante recordatorios, registro de tomas e historial de medicación.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider()
                        Text(
                            text = "Aviso",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "MedFamily es una herramienta de organización y apoyo para el seguimiento de tratamientos médicos. No sustituye la atención ni las indicaciones de profesionales de la salud.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider()
                        Text(
                            text = "Sobre la aplicación",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "MedFamily es un proyecto personal y familiar. No es una aplicación comercial ni un producto sanitario.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = value,
            fontWeight = FontWeight.Medium,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
