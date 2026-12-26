package com.feliz.medfamilia.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedMessageBanner
import com.feliz.medfamilia.ui.components.designsystem.MedOutlinedButton
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.ContextualHelpSize
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.SoundManager
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun EmailVerificationScreen(
    onVerified: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val scope = rememberCoroutineScope()

    val rawEmail = auth.currentUser?.email.orEmpty()
    val maskedEmail = remember(rawEmail) { maskEmail(rawEmail) }

    var isChecking by remember { mutableStateOf(false) }
    var isVerified by remember { mutableStateOf(auth.currentUser?.isEmailVerified == true) }
    var resendCooldown by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(resendCooldown) {
        if (resendCooldown > 0) {
            delay(1000)
            resendCooldown -= 1
        }
    }

    AppBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                ),
                border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        ContextualHelpIcon(
                            topic = HelpTopic.EMAIL_VERIFICATION,
                            size = ContextualHelpSize.INLINE
                        )
                    }
                    if (isVerified) {
                        Icon(
                            imageVector = MedIcons.CheckCircle,
                            contentDescription = stringResource(R.string.verify_checked_desc),
                            tint = MedTheme.colors.success,
                            modifier = Modifier.size(64.dp)
                        )
                        Text(
                            text = stringResource(R.string.verify_done_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.verify_done_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        MedPrimaryButton(
                            text = stringResource(R.string.verify_continue),
                            icon = MedIcons.Forward,
                            onClick = {
                                SoundManager.playClick(context)
                                onVerified()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Icon(
                            imageVector = MedIcons.MarkUnread,
                            contentDescription = stringResource(R.string.verify_pending_desc),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(64.dp)
                        )
                        Text(
                            text = stringResource(R.string.verify_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.verify_body, maskedEmail),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        statusMessage?.let { msg ->
                            MedMessageBanner(
                                message = msg,
                                tone = MedBadgeTone.DANGER
                            )
                        }

                        MedPrimaryButton(
                            text = stringResource(R.string.verify_button),
                            icon = MedIcons.Verified,
                            isLoading = isChecking,
                            onClick = {
                                SoundManager.playClick(context)
                                val user = auth.currentUser
                                if (user == null) {
                                    onSignOut()
                                    return@MedPrimaryButton
                                }
                                isChecking = true
                                statusMessage = null
                                scope.launch {
                                    try {
                                        user.reload().await()
                                        if (user.isEmailVerified) {
                                            isVerified = true
                                        } else {
                                            statusMessage = context.getString(R.string.verify_not_yet)
                                        }
                                    } catch (e: Exception) {
                                        statusMessage = context.getString(R.string.verify_error_connection)
                                    } finally {
                                        isChecking = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        MedOutlinedButton(
                            text = if (resendCooldown > 0) stringResource(R.string.verify_resend_cooldown, resendCooldown)
                            else stringResource(R.string.verify_resend),
                            icon = MedIcons.Refresh,
                            enabled = resendCooldown == 0,
                            onClick = {
                                SoundManager.playClick(context)
                                val user = auth.currentUser ?: return@MedOutlinedButton
                                scope.launch {
                                    try {
                                        user.sendEmailVerification().await()
                                        resendCooldown = 60
                                        Toast.makeText(context, context.getString(R.string.verify_resend_ok), Toast.LENGTH_SHORT).show()
                                    } catch (e: Exception) {
                                        Toast.makeText(context, context.getString(R.string.verify_resend_error, e.message.orEmpty()), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        MedTextButton(
                            text = stringResource(R.string.action_logout),
                            icon = MedIcons.Logout,
                            onClick = {
                                SoundManager.playClick(context)
                                auth.signOut()
                                onSignOut()
                            }
                        )
                    }
                }
            }
        }
    }
}

internal fun maskEmail(email: String): String {
    val parts = email.split("@")
    if (parts.size != 2) return email
    val local = parts[0]
    val domain = parts[1]
    val visible = local.take(2)
    return "$visible***@$domain"
}
