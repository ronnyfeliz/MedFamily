package com.feliz.medfamilia.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.FamilyAvatarApiResult
import com.feliz.medfamilia.util.FamilyAvatarCandidate
import com.feliz.medfamilia.util.FamilyAvatarPolicy
import com.feliz.medfamilia.util.FamilyAvatarService
import com.feliz.medfamilia.util.FamilyAvatarStyleOption
import com.feliz.medfamilia.util.FamilyGovernancePolicy

data class FamilyProfileDraft(
    val name: String,
    val description: String,
    val avatarMode: String,
    val avatarUrl: String,
    val avatarStyle: String,
    val avatarSeed: String,
    val avatarColorHex: String
)

/**
 * Modal dedicado y responsive para editar nombre, descripción y avatar de una familia.
 * Ofrece dos modos:
 * - Avatar externo (API DiceBear v9 PNG con caché, estados de carga, error y reintento).
 * - Iniciales generadas automáticamente desde el nombre con selector de color.
 *
 * Incluye confirmación al intentar descartar cambios sin guardar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditFamilyProfileDialog(
    family: Family,
    saving: Boolean,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onSave: (FamilyProfileDraft) -> Unit
) {
    val context = LocalContext.current
    val initialMode = remember(family.familyId, family.avatarMode, family.avatarUrl) {
        if (FamilyAvatarPolicy.normalizeMode(family.avatarMode) == FamilyAvatarPolicy.MODE_IMAGE && family.avatarUrl.isNotBlank()) {
            FamilyAvatarPolicy.MODE_IMAGE
        } else {
            FamilyAvatarPolicy.MODE_INITIALS
        }
    }
    val initialColor = remember(family.familyId, family.name, family.avatarColorHex) {
        FamilyAvatarPolicy.resolveInitialsColorHex(family.name, family.familyId, family.avatarColorHex)
    }
    val initialStyle = remember(family.familyId, family.avatarStyle) {
        family.avatarStyle.ifBlank { FamilyAvatarPolicy.AVAILABLE_STYLES.first().id }
    }

    var name by remember(family.familyId) { mutableStateOf(family.name) }
    var description by remember(family.familyId) { mutableStateOf(family.description) }
    var avatarMode by remember(family.familyId) { mutableStateOf(initialMode) }
    var avatarUrl by remember(family.familyId) { mutableStateOf(if (initialMode == FamilyAvatarPolicy.MODE_IMAGE) family.avatarUrl.trim() else "") }
    var selectedStyle by remember(family.familyId) { mutableStateOf(initialStyle) }
    var avatarSeed by remember(family.familyId) { mutableStateOf(family.avatarSeed.ifBlank { family.name }) }
    var selectedColorHex by remember(family.familyId) { mutableStateOf(initialColor) }

    var searchSeed by remember(family.familyId) { mutableStateOf(family.name.ifBlank { "Familia" }) }
    var batchIndex by remember { mutableIntStateOf(0) }
    var retryToken by remember { mutableIntStateOf(0) }
    var apiLoading by remember { mutableStateOf(false) }
    var apiError by remember { mutableStateOf<FamilyAvatarApiResult.Error?>(null) }
    var candidates by remember { mutableStateOf<List<FamilyAvatarCandidate>>(emptyList()) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val activeLang = remember { AppLocaleManager.activeLocale().language }
    val nameError = FamilyGovernancePolicy.validateFamilyName(name)
    val descError = FamilyGovernancePolicy.validateFamilyDescription(description)

    val hasChanges = name.trim() != family.name.trim() ||
        description.trim() != family.description.trim() ||
        avatarMode != initialMode ||
        (avatarMode == FamilyAvatarPolicy.MODE_IMAGE && avatarUrl.trim() != family.avatarUrl.trim()) ||
        (avatarMode == FamilyAvatarPolicy.MODE_INITIALS && selectedColorHex != initialColor)

    LaunchedEffect(avatarMode, selectedStyle, searchSeed, batchIndex, retryToken) {
        if (avatarMode != FamilyAvatarPolicy.MODE_IMAGE) return@LaunchedEffect
        apiLoading = true
        apiError = null
        val seedToUse = searchSeed.trim().ifBlank { name.trim().ifBlank { "Familia" } }
        when (val result = FamilyAvatarService.fetchAvatars(selectedStyle, seedToUse, batchIndex, count = 12)) {
            is FamilyAvatarApiResult.Success -> {
                candidates = result.data
                apiError = null
            }
            is FamilyAvatarApiResult.Error -> {
                candidates = emptyList()
                apiError = result
            }
        }
        apiLoading = false
    }

    fun requestClose() {
        if (saving) return
        if (hasChanges) showDiscardConfirm = true else onDismiss()
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.fam_edit_discard_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.fam_edit_discard_msg)) },
            confirmButton = {
                Button(onClick = {
                    showDiscardConfirm = false
                    onDismiss()
                }) {
                    Text(stringResource(R.string.fam_edit_discard_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text(stringResource(R.string.fam_edit_keep_editing))
                }
            }
        )
    }

    Dialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val fontScale = LocalDensity.current.fontScale
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            val dialogMaxWidth = if (maxWidth >= 620.dp) 560.dp else maxWidth
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .widthIn(max = dialogMaxWidth)
                    .fillMaxWidth()
                    .heightIn(max = 760.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header fijo
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 10.dp, top = 16.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.fam_edit_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.fam_edit_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }
                        IconButton(enabled = !saving, onClick = { requestClose() }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }

                    HorizontalDivider(color = MedTheme.colors.subtleDivider)

                    // Cuerpo desplazable
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Vista previa del avatar
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp, horizontal = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FamilyAvatar(
                                    familyName = name.ifBlank { family.name },
                                    familyId = family.familyId,
                                    avatarMode = avatarMode,
                                    avatarUrl = if (avatarMode == FamilyAvatarPolicy.MODE_IMAGE) avatarUrl else "",
                                    avatarColorHex = selectedColorHex,
                                    size = 84.dp,
                                    shape = RoundedCornerShape(24.dp),
                                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                                )
                                Text(
                                    text = name.trim().ifBlank { family.name },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(
                                        if (avatarMode == FamilyAvatarPolicy.MODE_IMAGE && avatarUrl.isNotBlank()) {
                                            R.string.fam_edit_preview_image
                                        } else {
                                            R.string.fam_edit_preview_initials
                                        }
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (avatarMode == FamilyAvatarPolicy.MODE_IMAGE && avatarUrl.isNotBlank()) {
                                    TextButton(
                                        enabled = !saving,
                                        onClick = {
                                            avatarMode = FamilyAvatarPolicy.MODE_INITIALS
                                            avatarUrl = ""
                                            localError = null
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.fam_edit_remove_avatar), style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        // Campos de texto
                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                if (it.length <= FamilyGovernancePolicy.FAMILY_NAME_MAX) {
                                    name = it
                                    localError = null
                                }
                            },
                            label = { Text(stringResource(R.string.fg_set_name_label)) },
                            singleLine = true,
                            enabled = !saving,
                            isError = nameError != null,
                            supportingText = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        nameError ?: stringResource(
                                            R.string.fg_name_support,
                                            FamilyGovernancePolicy.FAMILY_NAME_MIN,
                                            FamilyGovernancePolicy.FAMILY_NAME_MAX
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text("${name.trim().length}/${FamilyGovernancePolicy.FAMILY_NAME_MAX}")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = description,
                            onValueChange = {
                                if (it.length <= FamilyGovernancePolicy.FAMILY_DESCRIPTION_MAX) {
                                    description = it
                                    localError = null
                                }
                            },
                            label = { Text(stringResource(R.string.fg_set_desc_label)) },
                            placeholder = { Text(stringResource(R.string.fg_desc_ph)) },
                            minLines = 2,
                            maxLines = 4,
                            enabled = !saving,
                            isError = descError != null,
                            supportingText = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        descError ?: stringResource(R.string.fg_optional),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text("${description.trim().length}/${FamilyGovernancePolicy.FAMILY_DESCRIPTION_MAX}")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Selector de modo de avatar
                        Text(
                            text = stringResource(R.string.fam_edit_avatar_section),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = avatarMode == FamilyAvatarPolicy.MODE_INITIALS,
                                enabled = !saving,
                                onClick = {
                                    avatarMode = FamilyAvatarPolicy.MODE_INITIALS
                                    avatarUrl = ""
                                    localError = null
                                },
                                label = {
                                    Text(
                                        stringResource(R.string.fam_edit_mode_initials),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = avatarMode == FamilyAvatarPolicy.MODE_IMAGE,
                                enabled = !saving,
                                onClick = {
                                    avatarMode = FamilyAvatarPolicy.MODE_IMAGE
                                    if (searchSeed.isBlank()) {
                                        searchSeed = name.trim().ifBlank { "Familia" }
                                    }
                                    localError = null
                                },
                                label = {
                                    Text(
                                        stringResource(R.string.fam_edit_mode_api),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (avatarMode == FamilyAvatarPolicy.MODE_INITIALS) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.fam_edit_initials_color_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FamilyAvatarPolicy.INITIALS_PALETTE.forEach { hex ->
                                        val isSelected = selectedColorHex.equals(hex, ignoreCase = true)
                                        val swatch = remember(hex) { parseHexColorSafe(hex) }
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(swatch)
                                                .border(
                                                    width = if (isSelected) 3.dp else 1.dp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface
                                                    else Color.White.copy(alpha = 0.4f),
                                                    shape = CircleShape
                                                )
                                                .clickable(enabled = !saving) {
                                                    selectedColorHex = hex
                                                    localError = null
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = stringResource(R.string.fam_edit_selected_cd),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Modo API externa DiceBear v9
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FamilyAvatarPolicy.AVAILABLE_STYLES.forEach { style: FamilyAvatarStyleOption ->
                                        FilterChip(
                                            selected = selectedStyle == style.id,
                                            enabled = !saving,
                                            onClick = {
                                                if (selectedStyle != style.id) {
                                                    selectedStyle = style.id
                                                    batchIndex = 0
                                                }
                                            },
                                            label = {
                                                Text(
                                                    if (activeLang == "es") style.labelEs else style.labelEn,
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                        )
                                    }
                                }

                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val stackSeed = maxWidth < 340.dp || fontScale >= 1.15f
                                    if (stackSeed) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = searchSeed,
                                                onValueChange = { if (it.length <= 40) searchSeed = it },
                                                label = { Text(stringResource(R.string.fam_edit_seed_label)) },
                                                singleLine = true,
                                                enabled = !saving,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            OutlinedButton(
                                                enabled = !saving && !apiLoading,
                                                onClick = { batchIndex += 1 },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(stringResource(R.string.fam_edit_more_avatars))
                                            }
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = searchSeed,
                                                onValueChange = { if (it.length <= 40) searchSeed = it },
                                                label = { Text(stringResource(R.string.fam_edit_seed_label)) },
                                                singleLine = true,
                                                enabled = !saving,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedButton(
                                                enabled = !saving && !apiLoading,
                                                onClick = { batchIndex += 1 },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.heightIn(min = 52.dp)
                                            ) {
                                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(stringResource(R.string.fam_edit_more_avatars), maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                }

                                when {
                                    apiLoading -> {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(140.dp)
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                                                Spacer(Modifier.height(10.dp))
                                                Text(
                                                    stringResource(R.string.fam_edit_api_loading),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }

                                    apiError != null -> {
                                        val err = apiError!!
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (err.isNetworkError) Icons.Default.WifiOff else Icons.Default.ErrorOutline,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                                Text(
                                                    text = stringResource(
                                                        if (err.isNetworkError) R.string.fam_edit_api_offline
                                                        else R.string.fam_edit_api_error
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    textAlign = TextAlign.Center
                                                )
                                                OutlinedButton(
                                                    onClick = {
                                                        FamilyAvatarService.clearCache()
                                                        retryToken += 1
                                                    },
                                                    shape = RoundedCornerShape(10.dp)
                                                ) {
                                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(stringResource(R.string.fam_edit_retry))
                                                }
                                            }
                                        }
                                    }

                                    else -> {
                                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                            val cols = if (maxWidth >= 420.dp) 4 else 3
                                            val rows = candidates.chunked(cols)
                                            Column(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                rows.forEach { rowItems ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        rowItems.forEach { item ->
                                                            val isSelected = avatarUrl == item.url
                                                            Box(
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .aspectRatio(1f)
                                                                    .clip(RoundedCornerShape(16.dp))
                                                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                                                    .border(
                                                                        width = if (isSelected) 3.dp else 1.dp,
                                                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                                                        shape = RoundedCornerShape(16.dp)
                                                                    )
                                                                    .clickable(enabled = !saving) {
                                                                        avatarUrl = item.url
                                                                        avatarSeed = item.seed
                                                                        selectedStyle = item.styleId
                                                                        localError = null
                                                                    }
                                                            ) {
                                                                val req = remember(item.url) {
                                                                    ImageRequest.Builder(context)
                                                                        .data(item.url)
                                                                        .crossfade(true)
                                                                        .build()
                                                                }
                                                                SubcomposeAsyncImage(
                                                                    model = req,
                                                                    contentDescription = item.seed,
                                                                    contentScale = ContentScale.Crop,
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    loading = {
                                                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                                            CircularProgressIndicator(
                                                                                modifier = Modifier.size(20.dp),
                                                                                strokeWidth = 2.dp
                                                                            )
                                                                        }
                                                                    },
                                                                    error = {
                                                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                                            Icon(
                                                                                Icons.Default.ErrorOutline,
                                                                                contentDescription = null,
                                                                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                                                                                modifier = Modifier.size(22.dp)
                                                                            )
                                                                        }
                                                                    }
                                                                )
                                                                if (isSelected) {
                                                                    Surface(
                                                                        shape = CircleShape,
                                                                        color = MaterialTheme.colorScheme.primary,
                                                                        modifier = Modifier
                                                                            .align(Alignment.TopEnd)
                                                                            .padding(6.dp)
                                                                            .size(22.dp)
                                                                    ) {
                                                                        Box(contentAlignment = Alignment.Center) {
                                                                            Icon(
                                                                                imageVector = Icons.Default.Check,
                                                                                contentDescription = stringResource(R.string.fam_edit_selected_cd),
                                                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                                                modifier = Modifier.size(14.dp)
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                        repeat(cols - rowItems.size) {
                                                            Spacer(modifier = Modifier.weight(1f))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        Text(
                                            text = stringResource(R.string.fam_edit_api_attribution),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        val bannerError = localError ?: errorMessage
                        AnimatedVisibility(visible = !bannerError.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = bannerError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MedTheme.colors.subtleDivider)

                    // Pie fijo
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        val stackFooter = maxWidth < 330.dp || fontScale >= 1.2f
                        val canSave = !saving && nameError == null && descError == null && hasChanges &&
                            (avatarMode == FamilyAvatarPolicy.MODE_INITIALS || avatarUrl.isNotBlank())
                        val triggerSave = {
                            val cleanUrl = if (avatarMode == FamilyAvatarPolicy.MODE_IMAGE) avatarUrl.trim() else ""
                            val cleanStyle = if (avatarMode == FamilyAvatarPolicy.MODE_IMAGE) selectedStyle else ""
                            val cleanSeed = if (avatarMode == FamilyAvatarPolicy.MODE_IMAGE) avatarSeed.trim() else ""
                            val valRes = FamilyAvatarPolicy.validateSelection(
                                avatarMode = avatarMode,
                                avatarUrl = cleanUrl,
                                avatarStyle = cleanStyle,
                                avatarSeed = cleanSeed,
                                avatarColorHex = selectedColorHex
                            )
                            if (valRes.isFailure) {
                                localError = valRes.exceptionOrNull()?.message
                            } else {
                                localError = null
                                onSave(
                                    FamilyProfileDraft(
                                        name = name.trim(),
                                        description = description.trim(),
                                        avatarMode = avatarMode,
                                        avatarUrl = cleanUrl,
                                        avatarStyle = cleanStyle,
                                        avatarSeed = cleanSeed,
                                        avatarColorHex = selectedColorHex
                                    )
                                )
                            }
                        }

                        if (stackFooter) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = canSave,
                                    onClick = triggerSave,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    if (saving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.fam_edit_saving))
                                    } else {
                                        ActionButtonLabel(stringResource(R.string.fam_edit_save), Icons.Default.Save)
                                    }
                                }
                                TextButton(
                                    enabled = !saving,
                                    onClick = { requestClose() },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                ) {
                                    ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close)
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    enabled = !saving,
                                    onClick = { requestClose() },
                                    modifier = Modifier.heightIn(min = 44.dp)
                                ) {
                                    ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close)
                                }
                                Button(
                                    enabled = canSave,
                                    onClick = triggerSave,
                                    modifier = Modifier.heightIn(min = 46.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    if (saving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.fam_edit_saving))
                                    } else {
                                        ActionButtonLabel(stringResource(R.string.fam_edit_save), Icons.Default.Save)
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
