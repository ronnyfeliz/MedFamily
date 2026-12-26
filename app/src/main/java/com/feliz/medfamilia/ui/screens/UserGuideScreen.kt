package com.feliz.medfamilia.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager

private data class GuideChapter(
    val title: String,
    val icon: ImageVector,
    val purpose: String,
    val howToAccess: String,
    val howToUse: String,
    val expectedResult: String,
    val tips: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserGuideScreen(
    onBack: () -> Unit,
    onOpenSupport: () -> Unit = {}
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    var expandedIndex by remember { mutableStateOf<Int?>(0) }

    val chapters = listOf(
        GuideChapter(
            title = stringResource(R.string.guide_c1_title),
            icon = Icons.Default.Home,
            purpose = stringResource(R.string.guide_c1_purpose),
            howToAccess = stringResource(R.string.guide_c1_access),
            howToUse = stringResource(R.string.guide_c1_use),
            expectedResult = stringResource(R.string.guide_c1_result),
            tips = stringResource(R.string.guide_c1_tips)
        ),
        GuideChapter(
            title = stringResource(R.string.guide_c2_title),
            icon = Icons.Default.Medication,
            purpose = stringResource(R.string.guide_c2_purpose),
            howToAccess = stringResource(R.string.guide_c2_access),
            howToUse = stringResource(R.string.guide_c2_use),
            expectedResult = stringResource(R.string.guide_c2_result),
            tips = stringResource(R.string.guide_c2_tips)
        ),
        GuideChapter(
            title = stringResource(R.string.guide_c3_title),
            icon = Icons.Default.CalendarMonth,
            purpose = stringResource(R.string.guide_c3_purpose),
            howToAccess = stringResource(R.string.guide_c3_access),
            howToUse = stringResource(R.string.guide_c3_use),
            expectedResult = stringResource(R.string.guide_c3_result),
            tips = stringResource(R.string.guide_c3_tips)
        ),
        GuideChapter(
            title = stringResource(R.string.guide_c4_title),
            icon = Icons.Default.CheckCircle,
            purpose = stringResource(R.string.guide_c4_purpose),
            howToAccess = stringResource(R.string.guide_c4_access),
            howToUse = stringResource(R.string.guide_c4_use),
            expectedResult = stringResource(R.string.guide_c4_result),
            tips = stringResource(R.string.guide_c4_tips)
        ),
        GuideChapter(
            title = stringResource(R.string.guide_c5_title),
            icon = Icons.Default.Group,
            purpose = stringResource(R.string.guide_c5_purpose),
            howToAccess = stringResource(R.string.guide_c5_access),
            howToUse = stringResource(R.string.guide_c5_use),
            expectedResult = stringResource(R.string.guide_c5_result),
            tips = stringResource(R.string.guide_c5_tips)
        ),
        GuideChapter(
            title = stringResource(R.string.guide_c6_title),
            icon = Icons.Default.Notifications,
            purpose = stringResource(R.string.guide_c6_purpose),
            howToAccess = stringResource(R.string.guide_c6_access),
            howToUse = stringResource(R.string.guide_c6_use),
            expectedResult = stringResource(R.string.guide_c6_result),
            tips = stringResource(R.string.guide_c6_tips)
        ),
        GuideChapter(
            title = stringResource(R.string.guide_c7_title),
            icon = Icons.Default.Assessment,
            purpose = stringResource(R.string.guide_c7_purpose),
            howToAccess = stringResource(R.string.guide_c7_access),
            howToUse = stringResource(R.string.guide_c7_use),
            expectedResult = stringResource(R.string.guide_c7_result),
            tips = stringResource(R.string.guide_c7_tips)
        ),
        GuideChapter(
            title = stringResource(R.string.guide_c8_title),
            icon = Icons.Default.SupportAgent,
            purpose = stringResource(R.string.guide_c8_purpose),
            howToAccess = stringResource(R.string.guide_c8_access),
            howToUse = stringResource(R.string.guide_c8_use),
            expectedResult = stringResource(R.string.guide_c8_result),
            tips = stringResource(R.string.guide_c8_tips)
        )
    )

    AppBackground {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.guide_title), fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        IconButton(onClick = {
                            SoundManager.playClick(context)
                            onBack()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.guide_subtitle),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.guide_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                chapters.forEachIndexed { index, chapter ->
                    val isExpanded = expandedIndex == index
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        SoundManager.playClick(context)
                                        expandedIndex = if (isExpanded) null else index
                                    }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = chapter.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = chapter.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = stringResource(if (isExpanded) R.string.guide_collapse_cd else R.string.guide_expand_cd)
                                )
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    HorizontalDivider()
                                    GuideField(stringResource(R.string.guide_lbl_purpose), chapter.purpose)
                                    GuideField(stringResource(R.string.guide_lbl_access), chapter.howToAccess)
                                    GuideField(stringResource(R.string.guide_lbl_use), chapter.howToUse)
                                    GuideField(stringResource(R.string.guide_lbl_result), chapter.expectedResult)
                                    GuideField(stringResource(R.string.guide_lbl_tips), chapter.tips)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        SoundManager.playClick(context)
                        onOpenSupport()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.SupportAgent, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.guide_contact_support))
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun GuideField(label: String, text: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
