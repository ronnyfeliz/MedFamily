package com.feliz.medfamilia.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager

data class OpenSourceLibrary(
    val name: String,
    val author: String,
    val license: String,
    val description: String,
    val url: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark

    val libraries = listOf(
        OpenSourceLibrary(
            name = "Jetpack Compose & Material 3",
            author = "Google / Android Open Source Project",
            license = "Apache License 2.0",
            description = stringResource(R.string.lic_compose_desc),
            url = "https://developer.android.com/jetpack/compose"
        ),
        OpenSourceLibrary(
            name = "Material Icons Extended",
            author = "Google / AndroidX Jetpack",
            license = "Apache License 2.0",
            description = stringResource(R.string.lic_icons_desc),
            url = "https://fonts.google.com/icons"
        ),
        OpenSourceLibrary(
            name = "Navigation Compose",
            author = "Google / Android Open Source Project",
            license = "Apache License 2.0",
            description = stringResource(R.string.lic_nav_desc),
            url = "https://developer.android.com/jetpack/compose/navigation"
        ),
        OpenSourceLibrary(
            name = "Lifecycle ViewModel Compose",
            author = "Google / Android Open Source Project",
            license = "Apache License 2.0",
            description = stringResource(R.string.lic_lifecycle_desc),
            url = "https://developer.android.com/topic/libraries/architecture/viewmodel"
        ),
        OpenSourceLibrary(
            name = "AndroidX WorkManager",
            author = "Google / Android Open Source Project",
            license = "Apache License 2.0",
            description = stringResource(R.string.lic_work_desc),
            url = "https://developer.android.com/topic/libraries/architecture/workmanager"
        ),
        OpenSourceLibrary(
            name = "Coil (coil-compose & coil-gif 2.7.0)",
            author = "Coil Contributors",
            license = "Apache License 2.0",
            description = stringResource(R.string.lic_coil_desc),
            url = "https://github.com/coil-kt/coil"
        ),
        OpenSourceLibrary(
            name = "Firebase Android SDK (Auth, Firestore, FCM, Crashlytics)",
            author = "Google LLC",
            license = "Apache License 2.0",
            description = stringResource(R.string.lic_firebase_desc),
            url = "https://firebase.google.com/"
        ),
        OpenSourceLibrary(
            name = "Google Play Services Auth",
            author = "Google LLC",
            license = "Android Software Development Kit License / Apache 2.0",
            description = stringResource(R.string.lic_gms_desc),
            url = "https://developers.google.com/identity"
        ),
        OpenSourceLibrary(
            name = "Kotlinx Coroutines Android",
            author = "JetBrains s.r.o.",
            license = "Apache License 2.0",
            description = stringResource(R.string.lic_coroutines_desc),
            url = "https://github.com/Kotlin/kotlinx.coroutines"
        ),
        OpenSourceLibrary(
            name = stringResource(R.string.lic_healthicons_name),
            author = stringResource(R.string.lic_healthicons_author),
            license = stringResource(R.string.lic_healthicons_license),
            description = stringResource(R.string.lic_healthicons_desc),
            url = "https://github.com/resolvetosavelives/healthicons"
        ),
        OpenSourceLibrary(
            name = stringResource(R.string.lic_alohe_name),
            author = "Alohe (alohe/avatars, Copyright 2022)",
            license = "MIT License",
            description = stringResource(R.string.lic_alohe_desc),
            url = "https://github.com/alohe/avatars"
        ),
        OpenSourceLibrary(
            name = "JUnit 4",
            author = "JUnit Team",
            license = "Eclipse Public License 1.0",
            description = stringResource(R.string.lic_junit_desc),
            url = "https://junit.org/junit4/"
        )
    )

    AppBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.lic_title), fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            containerColor = Color.Transparent
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LabelWithCounterBadge(
                    label = stringResource(R.string.lic_header_label),
                    count = libraries.size,
                    tone = CounterBadgeTone.PRIMARY,
                    size = CounterBadgeSize.COMPACT,
                    textStyle = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    fillTextWeight = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.lic_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                libraries.forEach { lib ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Code, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(lib.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(lib.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(lib.author, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)) {
                                    Text(
                                        lib.license,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (lib.url.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                TextButton(
                                    onClick = {
                                        SoundManager.playClick(context)
                                        val ok = runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lib.url)))
                                        }.isSuccess
                                        if (!ok) {
                                            Toast.makeText(context, context.getString(R.string.lic_open_err), Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.lic_open_ref), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
