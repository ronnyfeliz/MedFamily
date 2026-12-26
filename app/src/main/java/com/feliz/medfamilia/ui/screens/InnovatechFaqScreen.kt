package com.feliz.medfamilia.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.legal.InnovatechLegalContent
import com.feliz.medfamilia.ui.components.designsystem.MedIconButton
import com.feliz.medfamilia.ui.components.designsystem.MedOutlinedButton
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.util.SoundManager

private data class InnovatechFaqEntry(
    val category: String,
    val question: String,
    val answer: String,
    val actionLabel: String? = null,
    val actionRoute: String? = null
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InnovatechFaqScreen(
    onBack: () -> Unit,
    onNavigateRoute: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var expandedQuestion by remember { mutableStateOf<String?>(null) }

    val catAbout = stringResource(R.string.ifaq_cat_about)
    val catPrivacy = stringResource(R.string.ifaq_cat_privacy)
    val catSupport = stringResource(R.string.ifaq_cat_support)
    val catRefunds = stringResource(R.string.ifaq_cat_refunds)
    val faqs = listOf(
        InnovatechFaqEntry(
            category = catAbout,
            question = stringResource(R.string.ifaq_q1),
            answer = stringResource(R.string.ifaq_a1)
        ),
        InnovatechFaqEntry(
            category = catAbout,
            question = stringResource(R.string.ifaq_q2),
            answer = stringResource(R.string.ifaq_a2)
        ),
        InnovatechFaqEntry(
            category = catAbout,
            question = stringResource(R.string.ifaq_q3),
            answer = stringResource(R.string.ifaq_a3)
        ),
        InnovatechFaqEntry(
            category = catPrivacy,
            question = stringResource(R.string.ifaq_q4),
            answer = stringResource(R.string.ifaq_a4),
            actionLabel = stringResource(R.string.ifaq_btn4),
            actionRoute = "legal_doc/privacidad"
        ),
        InnovatechFaqEntry(
            category = catPrivacy,
            question = stringResource(R.string.ifaq_q5),
            answer = stringResource(R.string.ifaq_a5),
            actionLabel = stringResource(R.string.ifaq_btn5),
            actionRoute = "legal_center"
        ),
        InnovatechFaqEntry(
            category = catPrivacy,
            question = stringResource(R.string.ifaq_q6),
            answer = stringResource(R.string.ifaq_a6, InnovatechLegalContent.CONTACT_EMAIL),
            actionLabel = stringResource(R.string.ifaq_btn6),
            actionRoute = "legal_doc/privacidad"
        ),
        InnovatechFaqEntry(
            category = catSupport,
            question = stringResource(R.string.ifaq_q7),
            answer = stringResource(R.string.ifaq_a7, InnovatechLegalContent.CONTACT_EMAIL, InnovatechLegalContent.CONTACT_WHATSAPP),
            actionLabel = stringResource(R.string.ifaq_btn7),
            actionRoute = "about_innovatech"
        ),
        InnovatechFaqEntry(
            category = catRefunds,
            question = stringResource(R.string.ifaq_q8),
            answer = stringResource(R.string.ifaq_a8),
            actionLabel = stringResource(R.string.ifaq_btn8),
            actionRoute = "legal_doc/reembolsos"
        ),
        InnovatechFaqEntry(
            category = catRefunds,
            question = stringResource(R.string.ifaq_q9),
            answer = stringResource(R.string.ifaq_a9),
            actionLabel = stringResource(R.string.ifaq_btn9),
            actionRoute = "legal_doc/propiedad_intelectual"
        ),
        InnovatechFaqEntry(
            category = catRefunds,
            question = stringResource(R.string.ifaq_q10),
            answer = stringResource(R.string.ifaq_a10, InnovatechLegalContent.CONTACT_EMAIL),
            actionLabel = stringResource(R.string.ifaq_btn10),
            actionRoute = "legal_doc/seguridad"
        )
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
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.ifaq_title), fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        MedIconButton(
                            icon = MedIcons.Back,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.onSurface,
                            onClick = {
                                SoundManager.playClick(context)
                                onBack()
                            }
                        )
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
                    text = stringResource(R.string.ifaq_updated_fmt, InnovatechLegalContent.LAST_UPDATED),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.ifaq_search_ph),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            MedIconButton(
                                icon = MedIcons.Close,
                                contentDescription = stringResource(R.string.action_clear_search),
                                onClick = { searchQuery = "" }
                            )
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    singleLine = true,
                    maxLines = 1,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .let { base ->
                            if (fontScale <= 1.2f) base.heightIn(min = 48.dp, max = 56.dp)
                            else base.heightIn(min = 52.dp)
                        }
                )

                if (filtered.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.ifaq_empty_msg),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            MedOutlinedButton(
                                text = stringResource(R.string.ifaq_empty_btn),
                                icon = MedIcons.Person,
                                onClick = {
                                    SoundManager.playClick(context)
                                    onNavigateRoute("about_innovatech")
                                }
                            )
                        }
                    }
                } else {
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
                                        Column(
                                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = item.answer,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (!item.actionLabel.isNullOrBlank() && !item.actionRoute.isNullOrBlank()) {
                                                FlowRow {
                                                    MedOutlinedButton(
                                                        text = item.actionLabel,
                                                        icon = MedIcons.Document,
                                                        onClick = {
                                                            SoundManager.playClick(context)
                                                            onNavigateRoute(item.actionRoute)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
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
