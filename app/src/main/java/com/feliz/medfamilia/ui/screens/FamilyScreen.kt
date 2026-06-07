package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyScreen(
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onJoinFamily: () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = SettingsManager.isDarkMode()
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()

    var family by remember { mutableStateOf<Family?>(null) }
    var members by remember { mutableStateOf<List<FamilyMember>>(emptyList()) }
    var memberNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var currentUserRole by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var showRemoveDialog by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newFamilyName by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var showDeleteFamilyDialog by remember { mutableStateOf(false) }
    var deletingFamily by remember { mutableStateOf(false) }
    var showLeaveFamilyDialog by remember { mutableStateOf(false) }
    var leavingFamily by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    fun loadFamily() {
        scope.launch {
            try {
                val uid = repository.getCurrentUserId() ?: return@launch
                val fid = repository.getUserFamilyId()
                if (fid.isNotBlank()) {
                    val f = repository.getFamily(fid)
                    if (f != null) {
                        family = f
                        members = repository.getFamilyMembers(fid)
                        currentUserRole = repository.getMemberRole(fid, uid)
                        val names = mutableMapOf<String, String>()
                        for (member in members) {
                            val displayName = repository.getUserName(member.uid)
                            names[member.uid] = displayName
                        }
                        memberNames = names
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("FamilyScreen", "loadFamily failed", e)
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { loadFamily() }

    if (showRemoveDialog != null) {
        AlertDialog(
            onDismissRequest = { showRemoveDialog = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Eliminar miembro", fontWeight = FontWeight.SemiBold) },
            text = { Text("¿Eliminar este miembro de la familia?") },
            confirmButton = {
                Button(
                    onClick = {
                        family?.let { f ->
                            scope.launch {
                                try {
                                    repository.removeFamilyMember(f.familyId, showRemoveDialog!!)
                                    members = repository.getFamilyMembers(f.familyId)
                                    snackbarHostState.showSnackbar("Miembro eliminado")
                                } catch (e: Exception) {
                                    snackbarHostState.showSnackbar("Error: ${e.message}")
                                }
                            }
                        }
                        showRemoveDialog = null
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveDialog = null }) { Text("Cancelar") }
            }
        )
    }

    if (showDeleteFamilyDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteFamilyDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Eliminar familia", fontWeight = FontWeight.SemiBold) },
            text = { Text("¿Estas seguro de eliminar esta familia? Todos los miembros seran removidos y no se podra recuperar.") },
            confirmButton = {
                Button(
                    onClick = {
                        deletingFamily = true
                        scope.launch {
                            try {
                                family?.let { repository.deleteFamily(it.familyId) }
                                snackbarHostState.showSnackbar("Familia eliminada")
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar("Error: ${e.message}")
                            }
                            family = null
                            members = emptyList()
                            currentUserRole = ""
                            showDeleteFamilyDialog = false
                            deletingFamily = false
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    enabled = !deletingFamily
                ) {
                    if (deletingFamily) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onError)
                    else Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteFamilyDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showLeaveFamilyDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveFamilyDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Salir de la familia", fontWeight = FontWeight.SemiBold) },
            text = { Text("¿Estas seguro de salir de esta familia? Perderas acceso a todos los datos compartidos.") },
            confirmButton = {
                Button(
                    onClick = {
                        leavingFamily = true
                        scope.launch {
                            try {
                                family?.let { repository.leaveFamily(it.familyId) }
                                snackbarHostState.showSnackbar("Has salido de la familia")
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar("Error: ${e.message}")
                            }
                            family = null
                            members = emptyList()
                            currentUserRole = ""
                            showLeaveFamilyDialog = false
                            leavingFamily = false
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    enabled = !leavingFamily
                ) {
                    if (leavingFamily) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onError)
                    else Text("Salir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveFamilyDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Crear familia", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = newFamilyName,
                    onValueChange = { newFamilyName = it },
                    label = { Text("Nombre de la familia") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newFamilyName.isBlank()) return@Button
                        creating = true
                        scope.launch {
                            try {
                                val created = repository.createFamily(newFamilyName.trim())
                                family = created
                                members = listOf(FamilyMember(uid = created.createdBy, role = "admin"))
                                currentUserRole = "admin"
                                showCreateDialog = false
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar("Error: ${e.message}")
                            }
                            creating = false
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    enabled = newFamilyName.isNotBlank() && !creating
                ) {
                    if (creating) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary)
                    else Text("Crear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancelar") }
            }
        )
    }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onOpenDrawer() }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menu")
                        }
                    },
                    title = { Text("Mi Familia", fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            when {
                isLoading -> {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                family == null -> {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(16.dp))
                            Text("Sin familia", style = MaterialTheme.typography.titleMedium)
                            Text("Crea una familia o unete a una existente",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = { SoundManager.playClick(context); showCreateDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(0.7f)
                            ) { Text("Crear una familia") }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { SoundManager.playClick(context); onJoinFamily() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(0.7f)
                            ) { Text("Unirse a una familia") }
                        }
                    }
                }
                else -> {
                    val f = family!!
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(f.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Codigo de invitacion: ", style = MaterialTheme.typography.bodyMedium)
                                        Text(f.inviteCode, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(8.dp))
                                        IconButton(onClick = {
                                            SoundManager.playClick(context)
                                            scope.launch {
                                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("invite", f.inviteCode))
                                                snackbarHostState.showSnackbar("Codigo copiado")
                                            }
                                        }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copiar", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    if (currentUserRole == "admin") {
                                        Spacer(Modifier.height(4.dp))
                                        TextButton(onClick = {
                                            scope.launch {
                                                val newCode = UUID.randomUUID().toString().take(6).uppercase()
                                                repository.updateInviteCode(f.familyId, newCode)
                                                family = repository.getFamily(f.familyId)
                                                snackbarHostState.showSnackbar("Codigo regenerado: ${family?.inviteCode}")
                                            }
                                        }) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Regenerar codigo", style = MaterialTheme.typography.labelMedium)
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        TextButton(
                                            onClick = { showDeleteFamilyDialog = true },
                                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Eliminar familia", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    TextButton(
                                        onClick = { showLeaveFamilyDialog = true },
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Salir de la familia", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        item {
                            Text("Miembros (${members.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }

                        items(members, key = { it.uid }) { member ->
                            val roleLabel = when (member.role) {
                                "admin" -> "Administrador"
                                "cuidador" -> "Cuidador"
                                "readonly" -> "Solo lectura"
                                else -> member.role
                            }
                            val roleColor = when (member.role) {
                                "admin" -> MaterialTheme.colorScheme.primary
                                "cuidador" -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.outline
                            }

                            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                                Row(
                                    Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(memberNames[member.uid] ?: "Miembro", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Spacer(Modifier.height(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = roleColor.copy(alpha = 0.15f)
                                        ) {
                                            Text(roleLabel, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall, color = roleColor)
                                        }
                                    }
                                    if (currentUserRole == "admin" && member.role != "admin") {
                                        IconButton(onClick = { showRemoveDialog = member.uid }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
