package com.feliz.medfamilia.ui.screens

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.NotificationHistory
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = SettingsManager.isDarkMode()
    val sourceNotifications by NotificationHistory.notifications.collectAsState()
    var dismissedIds by remember { mutableStateOf(setOf<String>()) }
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()

    val notifications = sourceNotifications.filter { it.id !in dismissedIds }

    LaunchedEffect(Unit) {
        val userId = repository.getCurrentUserId() ?: return@LaunchedEffect
        val familyId = repository.getUserFamilyId()
        val firestoreNotifs = repository.getUserNotifications(userId, familyId)
        NotificationHistory.setFromFirestore(firestoreNotifs)
    }

    LaunchedEffect(sourceNotifications) {
        dismissedIds = dismissedIds.filter { it in sourceNotifications.map { n -> n.id } }.toSet()
    }

    var showClearDialog by remember { mutableStateOf(false) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Limpiar todo", fontWeight = FontWeight.SemiBold) },
            text = { Text("¿Eliminar todas las notificaciones?") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            sourceNotifications.forEach { repository.deleteNotification(it.id) }
                        } catch (e: Exception) {
                            android.util.Log.e("NotificationsScreen", "clearAll failed", e)
                        }
                    }
                    NotificationHistory.clearAll()
                    dismissedIds = emptySet()
                    showClearDialog = false
                }) { Text("Limpiar") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancelar") }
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
                    title = { Text("Notificaciones", fontWeight = FontWeight.SemiBold) },
                    actions = {
                        if (notifications.isNotEmpty()) {
                            IconButton(onClick = {
                                SoundManager.playClick(context)
                                scope.launch {
                                    try {
                                        sourceNotifications.forEach { repository.markNotificationAsRead(it.id) }
                                    } catch (e: Exception) {
                                        android.util.Log.e("NotificationsScreen", "markAllAsRead failed", e)
                                    }
                                }
                                NotificationHistory.markAllAsRead()
                            }) {
                                Icon(Icons.Default.DoneAll, contentDescription = "Leer todo")
                            }
                            IconButton(onClick = {
                                SoundManager.playClick(context)
                                showClearDialog = true
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Limpiar")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            if (notifications.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Sin notificaciones",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Las notificaciones apareceran aqui",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = notifications,
                        key = { it.id }
                    ) { notification ->
                        SwipeToDismissItem(
                            notification = notification,
                            onDismiss = {
                                dismissedIds = dismissedIds + notification.id
                            },
                            onDismissed = {
                                scope.launch {
                                    try { repository.deleteNotification(notification.id) } catch (e: Exception) {
                                        android.util.Log.e("NotificationsScreen", "deleteNotification onDismissed failed for ${notification.id}", e)
                                    }
                                }
                                NotificationHistory.remove(notification.id)
                            },
                            onDelete = {
                                scope.launch {
                                    try { repository.deleteNotification(notification.id) } catch (e: Exception) {
                                        android.util.Log.e("NotificationsScreen", "deleteNotification onDelete failed for ${notification.id}", e)
                                    }
                                }
                                dismissedIds = dismissedIds + notification.id
                                NotificationHistory.remove(notification.id)
                            },
                            onMarkRead = {
                                scope.launch {
                                    try { repository.markNotificationAsRead(notification.id) } catch (e: Exception) {
                                        android.util.Log.e("NotificationsScreen", "markNotificationAsRead failed for ${notification.id}", e)
                                    }
                                }
                                NotificationHistory.markAsRead(notification.id)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDismissItem(
    notification: AppNotification,
    onDismiss: () -> Unit,
    onDismissed: () -> Unit,
    onDelete: () -> Unit,
    onMarkRead: () -> Unit
) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = {
            if (it == SwipeToDismissBoxValue.EndToStart) {
                onDismiss()
                true
            } else false
        }
    )

    LaunchedEffect(state.currentValue) {
        if (state.currentValue == SwipeToDismissBoxValue.EndToStart) {
            delay(300)
            onDismissed()
        }
    }

    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        MaterialTheme.colorScheme.error,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Eliminar",
                    tint = MaterialTheme.colorScheme.onError
                )
            }
        },
        content = {
            NotificationCard(notification = notification, onDelete = onDelete, onMarkRead = onMarkRead)
        }
    )
}

@Composable
private fun NotificationCard(notification: AppNotification, onDelete: () -> Unit, onMarkRead: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (notification.leido)
                MaterialTheme.colorScheme.surface
            else
                MaterialTheme.colorScheme.primaryContainer
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (notification.leido) 0.dp else 1.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(
                        if (notification.leido)
                            MaterialTheme.colorScheme.outline
                        else
                            MaterialTheme.colorScheme.primary
                    )
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = notification.mensaje,
                    fontSize = 14.sp,
                    fontWeight = if (notification.leido) FontWeight.Normal else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${notification.fecha} · ${notification.hora}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!notification.leido) {
                        Spacer(Modifier.width(12.dp))
                        TextButton(
                            onClick = onMarkRead,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(24.dp)
                        ) {
                            Text(
                                "Marcar como leída",
                                fontSize = 10.sp,
                                textDecoration = TextDecoration.Underline,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Eliminar",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
