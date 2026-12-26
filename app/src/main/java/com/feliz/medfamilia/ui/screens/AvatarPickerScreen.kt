package com.feliz.medfamilia.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.UserAvatar
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AvatarPickerScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()
    val hasGooglePhoto = remember { FirebaseAuth.getInstance().currentUser?.photoUrl != null }

    var currentUser by remember { mutableStateOf<User?>(null) }
    var selectedType by remember { mutableStateOf("DEFAULT") }
    var selectedId by remember { mutableStateOf("") }
    var useDefault by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    val availableAvatars = remember {
        R.drawable::class.java.fields
            .filter { it.name.startsWith("avatar_") }
            .sortedBy { it.name }
            .map { it.name to it.getInt(null) }
    }

    LaunchedEffect(Unit) {
        val uid = repository.getCurrentUserId() ?: return@LaunchedEffect
        val user = repository.getUser(uid)
        currentUser = user
        if (user != null) {
            selectedType = user.avatarType
            selectedId = user.avatarId
            useDefault = user.useDefaultAvatar
        }
    }

    AppBackground {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.avatar_title), fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                UserAvatar(
                    user = currentUser,
                    size = 96.dp,
                    overrideAvatarType = selectedType,
                    overrideAvatarId = selectedId,
                    overrideUseDefault = useDefault
                )
                Text(
                    text = stringResource(R.string.avatar_preview),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedType == "INITIALS" && !useDefault,
                        onClick = {
                            selectedType = "INITIALS"
                            selectedId = ""
                            useDefault = false
                        },
                        label = { Text(stringResource(R.string.avatar_initials)) }
                    )
                    if (hasGooglePhoto) {
                        FilterChip(
                            selected = selectedType == "GOOGLE" && !useDefault,
                            onClick = {
                                selectedType = "GOOGLE"
                                selectedId = ""
                                useDefault = false
                            },
                            label = { Text(stringResource(R.string.avatar_google_photo)) }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            selectedType = "DEFAULT"
                            selectedId = ""
                            useDefault = true
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        ActionButtonLabel(
                            text = stringResource(R.string.avatar_reset_default),
                            icon = Icons.Default.RestartAlt,
                            iconSize = 16.dp,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 64.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(availableAvatars, key = { it.first }) { (name, resId) ->
                        val isSelected = !useDefault && selectedType == "PRESET" && selectedId == name
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape
                                )
                                .clickable {
                                    SoundManager.playClick(context)
                                    selectedType = "PRESET"
                                    selectedId = name
                                    useDefault = false
                                }
                        ) {
                            Image(
                                painter = painterResource(id = resId),
                                contentDescription = name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        isSaving = true
                        scope.launch {
                            val res = repository.updateUserAvatar(selectedType, selectedId, useDefault)
                            isSaving = false
                            if (res.isSuccess) {
                                Toast.makeText(context, context.getString(R.string.avatar_updated), Toast.LENGTH_SHORT).show()
                                onBack()
                            } else {
                                Toast.makeText(context, context.getString(R.string.avatar_save_error), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isSaving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else ActionButtonLabel(stringResource(R.string.avatar_save), Icons.Default.Check)
                }
            }
        }
    }
}
