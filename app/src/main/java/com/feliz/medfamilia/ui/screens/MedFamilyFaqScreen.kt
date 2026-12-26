package com.feliz.medfamilia.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager

internal data class FaqItem(
    val category: String,
    val question: String,
    val answer: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedFamilyFaqScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    var searchQuery by remember { mutableStateOf("") }
    var expandedQuestion by remember { mutableStateOf<String?>(null) }

    val faqs = listOf(
        FaqItem(stringResource(R.string.mfaq_cat_start), stringResource(R.string.mfaq_q1), stringResource(R.string.mfaq_a1)),
        FaqItem(stringResource(R.string.mfaq_cat_start), stringResource(R.string.mfaq_q2), stringResource(R.string.mfaq_a2)),
        FaqItem(stringResource(R.string.mfaq_cat_account), stringResource(R.string.mfaq_q3), stringResource(R.string.mfaq_a3)),
        FaqItem(stringResource(R.string.mfaq_cat_meds), stringResource(R.string.mfaq_q4), stringResource(R.string.mfaq_a4)),
        FaqItem(stringResource(R.string.mfaq_cat_treatments), stringResource(R.string.mfaq_q5), stringResource(R.string.mfaq_a5)),
        FaqItem(stringResource(R.string.mfaq_cat_schedules), stringResource(R.string.mfaq_q6), stringResource(R.string.mfaq_a6)),
        FaqItem(stringResource(R.string.mfaq_cat_notifs), stringResource(R.string.mfaq_q7), stringResource(R.string.mfaq_a7)),
        FaqItem(stringResource(R.string.mfaq_cat_family), stringResource(R.string.mfaq_q8), stringResource(R.string.mfaq_a8)),
        FaqItem(stringResource(R.string.mfaq_cat_privacy), stringResource(R.string.mfaq_q9), stringResource(R.string.mfaq_a9)),
        FaqItem(stringResource(R.string.mfaq_cat_tech), stringResource(R.string.mfaq_q10), stringResource(R.string.mfaq_a10))
    )

    val filtered = remember(searchQuery, faqs) {
        if (searchQuery.isBlank()) faqs
        else faqs.filter {
            it.question.contains(searchQuery, ignoreCase = true) ||
                it.answer.contains(searchQuery, ignoreCase = true) ||
                it.category.contains(searchQuery, ignoreCase = true)
        }
    }

    AppBackground {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.mfaq_title), fontWeight = FontWeight.SemiBold) },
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
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.mfaq_search_ph)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                filtered.groupBy { it.category }.forEach { (category, items) ->
                    Text(
                        text = category,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    items.forEach { item ->
                        val isExpanded = expandedQuestion == item.question
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            SoundManager.playClick(context)
                                            expandedQuestion = if (isExpanded) null else item.question
                                        }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.question,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null
                                    )
                                }
                                AnimatedVisibility(visible = isExpanded) {
                                    Text(
                                        text = item.answer,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
