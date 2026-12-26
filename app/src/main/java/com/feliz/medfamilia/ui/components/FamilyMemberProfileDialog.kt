package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.FamilyMemberProfileView
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.FamilyGovernancePolicy
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatProfileRoleChipLabel(role: String): String {
    val clean = role.trim().lowercase(Locale.ROOT)
    return when {
        clean == FamilyGovernancePolicy.ROLE_ADMIN ||
            clean == "administrador" ||
            clean == "owner" ||
            clean == "propietario" -> "Admin"
        clean == FamilyGovernancePolicy.ROLE_MEMBER_READONLY ||
            clean == "solo_lectura" ||
            clean == "lectura" -> "Solo lectura"
        clean == FamilyGovernancePolicy.ROLE_MEMBER_CAREGIVER -> "Cuidador"
        clean.isBlank() -> "Integrante"
        else -> role.trim().replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }
    }
}

private fun isAdminProfileRole(role: String): Boolean {
    val clean = role.trim().lowercase(Locale.ROOT)
    return clean == FamilyGovernancePolicy.ROLE_ADMIN ||
        clean == "administrador" ||
        clean == "owner" ||
        clean == "propietario"
}

/**
 * Ventana modal compartida para consultar el perfil público o privado de un integrante.
 * Respeta temas claro y oscuro, permite desplazamiento en biografías largas y coloca el cierre (X) en el encabezado.
 */
@Composable
private fun resolveProfileRoleChipLabel(role: String): String {
    val clean = role.trim().lowercase(Locale.ROOT)
    return when {
        clean == FamilyGovernancePolicy.ROLE_ADMIN ||
            clean == "administrador" ||
            clean == "owner" ||
            clean == "propietario" -> stringResource(R.string.fmp_role_admin_short)
        clean == FamilyGovernancePolicy.ROLE_MEMBER_READONLY ||
            clean == "solo_lectura" ||
            clean == "lectura" -> stringResource(R.string.fg_prof_readonly)
        clean == FamilyGovernancePolicy.ROLE_MEMBER_CAREGIVER -> stringResource(R.string.fmp_role_caregiver)
        clean.isBlank() -> stringResource(R.string.fmp_role_member)
        else -> role.trim().replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(AppLocaleManager.activeLocale()) else it.toString()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilyMemberProfileDialog(
    profile: FamilyMemberProfileView,
    onDismiss: () -> Unit
) {
    val semantic = MedTheme.colors
    val isAdmin = isAdminProfileRole(profile.role)
    val roleChipLabel = resolveProfileRoleChipLabel(profile.role)
    var showAvatarZoom by remember(profile.uid) { mutableStateOf(false) }

    if (showAvatarZoom && profile.isPublic && profile.userForAvatar != null) {
        UserAvatarCenteredZoomDialog(
            user = profile.userForAvatar,
            fallbackUid = profile.uid,
            fallbackName = profile.displayName,
            onDismiss = { showAvatarZoom = false }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                border = BorderStroke(1.dp, semantic.cardBorder),
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
            ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Encabezado con título y botón X arriba a la derecha
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (profile.isPublic) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (profile.isPublic) Icons.Default.Public else Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (profile.isPublic) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = stringResource(if (profile.isPublic) R.string.fmp_title_public else R.string.fmp_title_private),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

                // Contenido desplazable
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (profile.isPublic && profile.userForAvatar != null) {
                        Surface(
                            onClick = { showAvatarZoom = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                        ) {
                            Box(modifier = Modifier.padding(3.dp)) {
                                UserAvatar(
                                    user = profile.userForAvatar,
                                    fallbackUid = profile.uid,
                                    fallbackName = profile.displayName,
                                    size = 96.dp
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.size(96.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = profile.displayName.ifBlank { stringResource(R.string.fmp_role_member) },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (profile.isPublic && profile.username.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "@${profile.username.trimStart('@')}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Biografía centrada en bloque suave (oculta si está vacía)
                    val trimmedBio = profile.bio.trim()
                    if (profile.isPublic && trimmedBio.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = trimmedBio,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                    } else if (!profile.isPublic) {
                        Spacer(Modifier.height(14.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.fmp_private_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                    }

                    // Grupo y rol como chips separados
                    if (profile.familyName.isNotBlank() || profile.role.isNotBlank()) {
                        Spacer(Modifier.height(16.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (profile.familyName.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Group,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = profile.familyName.trim(),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (profile.role.isNotBlank()) {
                                val chipBg = if (isAdmin) {
                                    semantic.successContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                }
                                val chipFg = if (isAdmin) {
                                    semantic.onSuccessContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
                                val chipBorder = if (isAdmin) {
                                    semantic.success.copy(alpha = 0.3f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = chipBg,
                                    border = BorderStroke(0.8.dp, chipBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isAdmin) Icons.Default.AdminPanelSettings else Icons.Default.Person,
                                            contentDescription = null,
                                            tint = chipFg,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = roleChipLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = chipFg,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (profile.isPublic && profile.joinedAt > 0L) {
                        val joinedStr = SimpleDateFormat("dd/MM/yyyy", AppLocaleManager.activeLocale()).format(Date(profile.joinedAt))
                        Spacer(Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = stringResource(R.string.fmp_joined_fmt, joinedStr),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
