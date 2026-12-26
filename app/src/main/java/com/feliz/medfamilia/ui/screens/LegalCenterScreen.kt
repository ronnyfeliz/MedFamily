package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.Copyright
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.legal.InnovatechLegalContent
import com.feliz.medfamilia.ui.components.designsystem.MedIconButton
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.util.SoundManager

private data class LegalEntry(
    val title: String,
    val description: String,
    val route: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalCenterScreen(
    onBack: () -> Unit,
    onNavigateRoute: (String) -> Unit = {}
) {
    val context = LocalContext.current

    val medFamilyDocs = listOf(
        LegalEntry(
            title = stringResource(R.string.leg_entry_mfaq_title),
            description = stringResource(R.string.leg_entry_mfaq_desc),
            route = "faq_medfamily",
            icon = MedIcons.Help
        ),
        LegalEntry(
            title = stringResource(R.string.leg_entry_about_title),
            description = stringResource(R.string.leg_entry_about_desc),
            route = "about_medfamily",
            icon = MedIcons.Info
        ),
        LegalEntry(
            title = stringResource(R.string.leg_entry_lic_title),
            description = stringResource(R.string.leg_entry_lic_desc),
            route = "licenses",
            icon = MedIcons.Document
        )
    )

    val innovatechDocs = listOf(
        LegalEntry(
            title = stringResource(R.string.leg_entry_priv_title),
            description = stringResource(R.string.leg_entry_priv_desc),
            route = "legal_doc/privacidad",
            icon = Icons.Default.PrivacyTip
        ),
        LegalEntry(
            title = stringResource(R.string.leg_entry_terms_title),
            description = stringResource(R.string.leg_entry_terms_desc),
            route = "legal_doc/terminos",
            icon = Icons.Default.Description
        ),
        LegalEntry(
            title = stringResource(R.string.leg_entry_notice_title),
            description = stringResource(R.string.leg_entry_notice_desc),
            route = "legal_doc/aviso_legal",
            icon = Icons.Default.Info
        ),
        LegalEntry(
            title = stringResource(R.string.leg_entry_ifaq_title),
            description = stringResource(R.string.leg_entry_ifaq_desc),
            route = "faq_innovatech",
            icon = MedIcons.Help
        ),
        LegalEntry(
            title = stringResource(R.string.leg_entry_cookies_title),
            description = stringResource(R.string.leg_entry_cookies_desc),
            route = "legal_doc/cookies",
            icon = Icons.Default.Cookie
        ),
        LegalEntry(
            title = stringResource(R.string.leg_entry_refunds_title),
            description = stringResource(R.string.leg_entry_refunds_desc),
            route = "legal_doc/reembolsos",
            icon = MedIcons.Receipt
        ),
        LegalEntry(
            title = stringResource(R.string.leg_entry_ip_title),
            description = stringResource(R.string.leg_entry_ip_desc),
            route = "legal_doc/propiedad_intelectual",
            icon = Icons.Default.Copyright
        ),
        LegalEntry(
            title = stringResource(R.string.leg_entry_sec_title),
            description = stringResource(R.string.leg_entry_sec_desc),
            route = "legal_doc/seguridad",
            icon = Icons.Default.Security
        ),
        LegalEntry(
            title = stringResource(R.string.leg_entry_biz_title),
            description = stringResource(R.string.leg_entry_biz_desc),
            route = "legal_doc/business_license",
            icon = Icons.Default.VerifiedUser
        ),
        LegalEntry(
            title = stringResource(R.string.leg_entry_contact_title),
            description = stringResource(R.string.leg_entry_contact_desc),
            route = "about_innovatech",
            icon = MedIcons.Person
        )
    )

    AppBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.leg_title), fontWeight = FontWeight.SemiBold) },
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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Identidad del responsable (portal central oficial de INNOVATECH)
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.leg_identity_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.leg_identity_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        IdentityMetaLine(stringResource(R.string.leg_meta_commercial), InnovatechLegalContent.COMMERCIAL_NAME)
                        IdentityMetaLine(stringResource(R.string.leg_meta_entity), InnovatechLegalContent.LEGAL_ENTITY)
                        IdentityMetaLine(stringResource(R.string.leg_meta_registry), InnovatechLegalContent.REGISTRY)
                        IdentityMetaLine(stringResource(R.string.leg_meta_location), InnovatechLegalContent.LOCATION)
                        IdentityMetaLine(stringResource(R.string.leg_meta_email), InnovatechLegalContent.CONTACT_EMAIL)
                        Text(
                            text = stringResource(R.string.leg_updated_fmt, InnovatechLegalContent.LAST_UPDATED),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Aviso médico obligatorio
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.88f),
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.leg_med_warn_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.leg_med_warn_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.leg_sec_innovatech),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        innovatechDocs.forEachIndexed { index, doc ->
                            LegalRow(doc) {
                                SoundManager.playClick(context)
                                onNavigateRoute(doc.route)
                            }
                            if (index < innovatechDocs.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.leg_sec_medfamily),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        medFamilyDocs.forEachIndexed { index, doc ->
                            LegalRow(doc) {
                                SoundManager.playClick(context)
                                onNavigateRoute(doc.route)
                            }
                            if (index < medFamilyDocs.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.leg_footer_fmt, InnovatechLegalContent.COPYRIGHT),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun IdentityMetaLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun LegalRow(doc: LegalEntry, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(doc.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(doc.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(doc.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
