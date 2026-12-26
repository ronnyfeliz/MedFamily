package com.feliz.medfamilia.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.feliz.medfamilia.util.AppLocaleManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.MedicationTypeIcon
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.AttributionCategory
import com.feliz.medfamilia.util.AttributionItem
import com.feliz.medfamilia.util.AttributionOrigin
import com.feliz.medfamilia.util.AttributionRegistry
import com.feliz.medfamilia.util.MedicationIconCatalog
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    var expandedItemId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<AttributionCategory?>(null) }
    var showMedicationIconsGallery by remember { mutableStateOf(false) }

    val localizedItems = remember(configuration) {
        val localizedCtx = AppLocaleManager.localizedContext(context)
        AttributionRegistry.items.map { localizeAttributionItem(localizedCtx, it) }
    }

    val filteredBySearch = remember(searchQuery, localizedItems) {
        if (searchQuery.isBlank()) localizedItems
        else {
            val q = searchQuery.trim().lowercase(AppLocaleManager.activeLocale())
            localizedItems.filterIndexed { idx, item ->
                item.matchesQuery(searchQuery) ||
                    AttributionRegistry.items[idx].matchesQuery(searchQuery) ||
                    localizedCtxContains(context, item.origin, q)
            }
        }
    }

    val openUrlSafely: (String) -> Unit = { url ->
        SoundManager.playClick(context)
        val launched = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.isSuccess
        if (!launched) {
            Toast.makeText(context, context.getString(R.string.cred_open_err), Toast.LENGTH_SHORT).show()
        }
    }

    AppBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.cred_title), fontWeight = FontWeight.SemiBold) },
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.cred_intro_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.cred_intro_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.cred_verified_label),
                                count = AttributionRegistry.verifiedCount(),
                                tone = CounterBadgeTone.TEAL,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            LabelWithCounterBadge(
                                label = stringResource(R.string.cred_pending_label),
                                count = AttributionRegistry.pendingCount(),
                                tone = CounterBadgeTone.WARNING,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.cred_search_ph)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear_search))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { SoundManager.playClick(context); selectedCategory = null },
                        label = {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.cred_filter_all),
                                count = filteredBySearch.size,
                                tone = CounterBadgeTone.PRIMARY,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                    AttributionCategory.entries.forEach { category ->
                        val catCount = filteredBySearch.count { it.category == category }
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { SoundManager.playClick(context); selectedCategory = category },
                            label = {
                                LabelWithCounterBadge(
                                    label = stringResource(shortCategoryLabelRes(category)),
                                    count = catCount,
                                    tone = CounterBadgeTone.NEUTRAL,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = true,
                                    textStyle = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }

                val categoriesToShow = if (selectedCategory != null) listOf(selectedCategory!!) else AttributionCategory.entries
                var renderedAny = false

                categoriesToShow.forEach { category ->
                    val categoryItems = filteredBySearch.filter { it.category == category }
                    if (categoryItems.isNotEmpty()) {
                        renderedAny = true
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = categoryIcon(category),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            LabelWithCounterBadge(
                                label = stringResource(categoryTitleRes(category)),
                                count = categoryItems.size,
                                tone = CounterBadgeTone.PRIMARY,
                                size = CounterBadgeSize.COMPACT,
                                textStyle = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                textColor = MaterialTheme.colorScheme.primary,
                                fillTextWeight = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (category == AttributionCategory.MEDICATION_ILLUSTRATIONS) {
                            MedicationIconsPreviewCard(
                                expanded = showMedicationIconsGallery,
                                onToggle = { SoundManager.playClick(context); showMedicationIconsGallery = !showMedicationIconsGallery }
                            )
                        }

                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column {
                                categoryItems.forEachIndexed { index, item ->
                                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                    AttributionRow(
                                        item = item,
                                        expanded = expandedItemId == item.id,
                                        onToggle = {
                                            SoundManager.playClick(context)
                                            expandedItemId = if (expandedItemId == item.id) null else item.id
                                        },
                                        onOpenUrl = openUrlSafely
                                    )
                                }
                            }
                        }
                    }
                }

                if (!renderedAny) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                stringResource(R.string.cred_no_match_title, searchQuery),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                stringResource(R.string.cred_no_match_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.cred_ack_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.cred_ack_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun MedicationIconsPreviewCard(
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LabelWithCounterBadge(
                    label = stringResource(R.string.cred_gallery_label),
                    count = MedicationIconCatalog.specs.size,
                    tone = CounterBadgeTone.PRIMARY,
                    size = CounterBadgeSize.COMPACT,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    fillTextWeight = true,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = stringResource(if (expanded) R.string.cred_gallery_collapse_cd else R.string.cred_gallery_expand_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MedicationIconCatalog.specs.chunked(3).forEach { rowSpecs ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowSpecs.forEach { spec ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        MedicationTypeIcon(
                                            tipo = spec.categoryKey,
                                            size = 26.dp,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = MedicationIconCatalog.formDisplayName(spec.categoryKey),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowSpecs.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttributionRow(
    item: AttributionItem,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(item.usage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OriginStatusChip(origin = item.origin)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Text(
                            item.licenseType,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = stringResource(if (expanded) R.string.cred_hide_details_cd else R.string.cred_show_details_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HorizontalDivider(modifier = Modifier.padding(bottom = 8.dp))
                AttributionDetailRow(stringResource(R.string.cred_lbl_origin), stringResource(originLabelRes(item.origin)))
                AttributionDetailRow(stringResource(R.string.cred_lbl_location), item.fileOrLocation)
                AttributionDetailRow(stringResource(R.string.cred_lbl_author), item.author)
                AttributionDetailRow(stringResource(R.string.cred_lbl_source), item.sourcePlatform)
                AttributionDetailRow(stringResource(R.string.cred_lbl_license), item.licenseType)
                AttributionDetailRow(stringResource(R.string.cred_lbl_usage), item.usage)

                if (item.sourceUrl.isNotBlank() || item.licenseUrl.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (item.sourceUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onOpenUrl(item.sourceUrl) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.cred_btn_source), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (item.licenseUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onOpenUrl(item.licenseUrl) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.cred_btn_license), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OriginStatusChip(origin: AttributionOrigin) {
    val containerColor = when (origin) {
        AttributionOrigin.THIRD_PARTY_PENDING -> MaterialTheme.colorScheme.errorContainer
        AttributionOrigin.THIRD_PARTY_VERIFIED -> MaterialTheme.colorScheme.secondaryContainer
        AttributionOrigin.FIRST_PARTY -> MaterialTheme.colorScheme.primaryContainer
        AttributionOrigin.ANDROID_SYSTEM -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val contentColor = when (origin) {
        AttributionOrigin.THIRD_PARTY_PENDING -> MaterialTheme.colorScheme.onErrorContainer
        AttributionOrigin.THIRD_PARTY_VERIFIED -> MaterialTheme.colorScheme.onSecondaryContainer
        AttributionOrigin.FIRST_PARTY -> MaterialTheme.colorScheme.onPrimaryContainer
        AttributionOrigin.ANDROID_SYSTEM -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    val shortLabelRes = when (origin) {
        AttributionOrigin.FIRST_PARTY -> R.string.cred_chip_first
        AttributionOrigin.ANDROID_SYSTEM -> R.string.cred_chip_aosp
        AttributionOrigin.THIRD_PARTY_VERIFIED -> R.string.cred_chip_verified
        AttributionOrigin.THIRD_PARTY_PENDING -> R.string.cred_chip_pending
    }
    Surface(shape = RoundedCornerShape(6.dp), color = containerColor) {
        Text(
            text = stringResource(shortLabelRes),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun AttributionDetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            "$label: ",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
    }
}

@StringRes
private fun categoryTitleRes(category: AttributionCategory): Int = when (category) {
    AttributionCategory.SYSTEM_SOUNDS -> R.string.cred_cat_sys_sounds
    AttributionCategory.SOUND_EFFECTS -> R.string.cred_cat_fx
    AttributionCategory.MEDICATION_ILLUSTRATIONS -> R.string.cred_cat_med_icons
    AttributionCategory.GRAPHIC_RESOURCES -> R.string.cred_cat_graphics
    AttributionCategory.LIBRARIES_AND_TOOLS -> R.string.cred_cat_libs
}

@StringRes
private fun shortCategoryLabelRes(category: AttributionCategory): Int = when (category) {
    AttributionCategory.SYSTEM_SOUNDS -> R.string.cred_cat_short_sys
    AttributionCategory.SOUND_EFFECTS -> R.string.cred_cat_short_fx
    AttributionCategory.MEDICATION_ILLUSTRATIONS -> R.string.cred_cat_short_med
    AttributionCategory.GRAPHIC_RESOURCES -> R.string.cred_cat_short_gfx
    AttributionCategory.LIBRARIES_AND_TOOLS -> R.string.cred_cat_short_lib
}

@StringRes
private fun originLabelRes(origin: AttributionOrigin): Int = when (origin) {
    AttributionOrigin.FIRST_PARTY -> R.string.cred_origin_first
    AttributionOrigin.ANDROID_SYSTEM -> R.string.cred_origin_aosp
    AttributionOrigin.THIRD_PARTY_VERIFIED -> R.string.cred_origin_verified
    AttributionOrigin.THIRD_PARTY_PENDING -> R.string.cred_origin_pending
}

private fun categoryIcon(category: AttributionCategory): ImageVector = when (category) {
    AttributionCategory.SYSTEM_SOUNDS -> Icons.Default.NotificationsActive
    AttributionCategory.SOUND_EFFECTS -> Icons.Default.MusicNote
    AttributionCategory.MEDICATION_ILLUSTRATIONS -> Icons.Default.MedicalServices
    AttributionCategory.GRAPHIC_RESOURCES -> Icons.Default.Image
    AttributionCategory.LIBRARIES_AND_TOOLS -> Icons.Default.Code
}

private fun localizedCtxContains(context: Context, origin: AttributionOrigin, queryLower: String): Boolean {
    if (queryLower.isEmpty()) return true
    return AppLocaleManager.localizedContext(context)
        .getString(originLabelRes(origin))
        .lowercase(AppLocaleManager.activeLocale())
        .contains(queryLower)
}

private fun localizeAttributionItem(context: Context, item: AttributionItem): AttributionItem {
    fun s(@StringRes id: Int) = context.getString(id)
    val pendingAuthor = if (item.isPendingSpecification) s(R.string.attr_pending_author) else item.author
    val pendingSource = if (item.isPendingSpecification) s(R.string.attr_pending_source) else item.sourcePlatform
    val pendingLicense = if (item.isPendingSpecification) s(R.string.attr_pending_license) else item.licenseType
    return when (item.id) {
        "snd_chat_message" -> item.copy(
            name = s(R.string.attr_snd_chat_message_name),
            usage = s(R.string.attr_snd_chat_message_usage),
            licenseType = s(R.string.attr_snd_chat_message_license)
        )
        "snd_notification_med" -> item.copy(
            name = s(R.string.attr_snd_notification_med_name),
            usage = s(R.string.attr_snd_notification_med_usage),
            author = pendingAuthor,
            sourcePlatform = s(R.string.attr_snd_notification_med_source),
            licenseType = pendingLicense
        )
        "snd_taken" -> item.copy(
            name = s(R.string.attr_snd_taken_name),
            usage = s(R.string.attr_snd_taken_usage),
            author = pendingAuthor,
            sourcePlatform = pendingSource,
            licenseType = pendingLicense
        )
        "snd_not_taken" -> item.copy(
            name = s(R.string.attr_snd_not_taken_name),
            usage = s(R.string.attr_snd_not_taken_usage),
            author = pendingAuthor,
            sourcePlatform = pendingSource,
            licenseType = pendingLicense
        )
        "snd_android_system_defaults" -> item.copy(
            name = s(R.string.attr_snd_android_system_defaults_name),
            usage = s(R.string.attr_snd_android_system_defaults_usage),
            sourcePlatform = s(R.string.attr_snd_android_system_defaults_source),
            licenseType = s(R.string.attr_snd_android_system_defaults_license)
        )
        "fx_stock_out" -> item.copy(
            name = s(R.string.attr_fx_stock_out_name),
            usage = s(R.string.attr_fx_stock_out_usage),
            author = pendingAuthor,
            sourcePlatform = pendingSource,
            licenseType = pendingLicense
        )
        "fx_stock_restock" -> item.copy(
            name = s(R.string.attr_fx_stock_restock_name),
            usage = s(R.string.attr_fx_stock_restock_usage),
            author = pendingAuthor,
            sourcePlatform = pendingSource,
            licenseType = pendingLicense
        )
        "fx_ui_click" -> item.copy(
            name = s(R.string.attr_fx_ui_click_name),
            usage = s(R.string.attr_fx_ui_click_usage),
            author = pendingAuthor,
            sourcePlatform = pendingSource,
            licenseType = pendingLicense
        )
        "fx_ui_undo" -> item.copy(
            name = s(R.string.attr_fx_ui_undo_name),
            usage = s(R.string.attr_fx_ui_undo_usage),
            author = pendingAuthor,
            sourcePlatform = pendingSource,
            licenseType = pendingLicense
        )
        "illus_fluent_emoji_3d" -> item.copy(
            name = s(R.string.attr_illus_fluent_emoji_3d_name),
            usage = s(R.string.attr_illus_fluent_emoji_3d_usage),
            licenseType = s(R.string.attr_lic_mit)
        )
        "illus_health_icons_offline" -> item.copy(
            name = s(R.string.attr_illus_health_icons_offline_name),
            usage = s(R.string.attr_illus_health_icons_offline_usage),
            author = s(R.string.attr_illus_health_icons_offline_author),
            licenseType = s(R.string.attr_illus_health_icons_offline_license)
        )
        "gfx_avatars_alohe" -> item.copy(
            name = s(R.string.attr_gfx_avatars_alohe_name),
            usage = s(R.string.attr_gfx_avatars_alohe_usage),
            licenseType = s(R.string.attr_gfx_avatars_alohe_license)
        )
        "gfx_avatars_jpg_pending" -> item.copy(
            name = s(R.string.attr_gfx_avatars_jpg_pending_name),
            usage = s(R.string.attr_gfx_avatars_jpg_pending_usage),
            author = pendingAuthor,
            sourcePlatform = pendingSource,
            licenseType = pendingLicense
        )
        "gfx_brand_medfamily" -> item.copy(
            name = s(R.string.attr_gfx_brand_medfamily_name),
            usage = s(R.string.attr_gfx_brand_medfamily_usage),
            sourcePlatform = s(R.string.attr_gfx_brand_medfamily_source),
            licenseType = s(R.string.attr_lic_all_rights)
        )
        "gfx_material_icons" -> item.copy(
            name = s(R.string.attr_gfx_material_icons_name),
            usage = s(R.string.attr_gfx_material_icons_usage),
            licenseType = s(R.string.attr_lic_apache2)
        )
        "gfx_google_logo" -> item.copy(
            name = s(R.string.attr_gfx_google_logo_name),
            usage = s(R.string.attr_gfx_google_logo_usage),
            licenseType = s(R.string.attr_gfx_google_logo_license)
        )
        "gfx_wallpapers_local" -> item.copy(
            name = s(R.string.attr_gfx_wallpapers_local_name),
            usage = s(R.string.attr_gfx_wallpapers_local_usage),
            sourcePlatform = s(R.string.attr_gfx_wallpapers_local_source),
            licenseType = s(R.string.attr_lic_all_rights)
        )
        "gfx_openverse_api" -> item.copy(
            name = s(R.string.attr_gfx_openverse_api_name),
            usage = s(R.string.attr_gfx_openverse_api_usage),
            author = s(R.string.attr_gfx_openverse_api_author),
            licenseType = s(R.string.attr_gfx_openverse_api_license)
        )
        "gfx_wikimedia_commons_api" -> item.copy(
            usage = s(R.string.attr_gfx_wikimedia_commons_api_usage),
            author = s(R.string.attr_gfx_wikimedia_commons_api_author),
            licenseType = s(R.string.attr_gfx_wikimedia_commons_api_license)
        )
        "gfx_openmoji_stickers" -> item.copy(
            usage = s(R.string.attr_gfx_openmoji_stickers_usage)
        )
        "gfx_dailymotion_api" -> item.copy(
            usage = s(R.string.attr_gfx_dailymotion_api_usage),
            author = s(R.string.attr_gfx_dailymotion_api_author),
            licenseType = s(R.string.attr_gfx_dailymotion_api_license)
        )
        "lib_jetpack_compose" -> item.copy(
            usage = s(R.string.attr_lib_jetpack_compose_usage),
            licenseType = s(R.string.attr_lic_apache2)
        )
        "lib_media3_exoplayer" -> item.copy(
            usage = s(R.string.attr_lib_media3_exoplayer_usage),
            licenseType = s(R.string.attr_lic_apache2)
        )
        "lib_coil" -> item.copy(
            usage = s(R.string.attr_lib_coil_usage),
            licenseType = s(R.string.attr_lic_apache2)
        )
        "lib_firebase" -> item.copy(
            usage = s(R.string.attr_lib_firebase_usage),
            licenseType = s(R.string.attr_lic_apache2)
        )
        "lib_zxcvbn" -> item.copy(
            usage = s(R.string.attr_lib_zxcvbn_usage),
            licenseType = s(R.string.attr_lic_mit)
        )
        "lib_coroutines_junit" -> item.copy(
            usage = s(R.string.attr_lib_coroutines_junit_usage)
        )
        else -> item.copy(
            author = pendingAuthor,
            sourcePlatform = pendingSource,
            licenseType = pendingLicense
        )
    }
}
