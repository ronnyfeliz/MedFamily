package com.feliz.medfamilia.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.UserAvatar
import com.feliz.medfamilia.ui.components.UserAvatarZoomDialog
import com.feliz.medfamilia.ui.components.designsystem.MedCard
import com.feliz.medfamilia.ui.components.designsystem.MedInfoRow
import com.feliz.medfamilia.ui.components.designsystem.MedLoadingState
import com.feliz.medfamilia.ui.components.designsystem.MedNavRow
import com.feliz.medfamilia.ui.components.designsystem.MedOutlinedButton
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedScaffold
import com.feliz.medfamilia.ui.components.designsystem.MedSectionCard
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onOpenAvatarPicker: () -> Unit,
    onOpenChangePassword: () -> Unit,
    onOpenChangeUsername: () -> Unit,
    onOpenChangeEmail: () -> Unit,
    onOpenForgotPassword: () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val repository = remember { FirebaseRepository() }
    val auth = remember { FirebaseAuth.getInstance() }
    val scope = rememberCoroutineScope()

    var user by remember { mutableStateOf<com.feliz.medfamilia.data.model.User?>(null) }
    var name by remember { mutableStateOf("") }
    var birthDate by remember { mutableStateOf("") }
    var isPublicProfile by remember { mutableStateOf(false) }
    var bioText by remember { mutableStateOf("") }
    var isSavingPrivacy by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var showAvatarZoom by remember { mutableStateOf(false) }

    fun load() {
        scope.launch {
            loading = true
            val uid = repository.getCurrentUserId()
            if (uid != null) {
                repository.recordUserAccessOnLogin(uid)
                val authUser = auth.currentUser
                // Sync verified email from Auth to Firestore when changed
                val remote = repository.getUser(uid)
                val authEmail = authUser?.email.orEmpty()
                if (remote != null && authEmail.isNotBlank() && authEmail != remote.email && authUser?.isEmailVerified == true) {
                    val updated = remote.copy(email = authEmail, emailVerified = true)
                    runCatching { repository.saveUser(updated) }
                    user = updated
                } else {
                    val synced = remote?.copy(emailVerified = authUser?.isEmailVerified == remote?.emailVerified ?: (authUser?.isEmailVerified == true))
                    if (synced != null && synced != remote) runCatching { repository.saveUser(synced) }
                    user = synced ?: remote
                }
                name = user?.nombre.orEmpty()
                birthDate = user?.fechaNacimiento.orEmpty()
                isPublicProfile = user?.profilePublic ?: false
                bioText = user?.bio.orEmpty()
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    val authUser = auth.currentUser
    val isGoogleProvider = authUser?.providerData?.any { it.providerId == "google.com" } == true
    val isPasswordProvider = authUser?.providerData?.any { it.providerId == "password" } == true
    val emailVerified = authUser?.isEmailVerified == true
    val lastSignIn = authUser?.metadata?.lastSignInTimestamp?.let {
        SimpleDateFormat("dd/MM/yyyy HH:mm", AppLocaleManager.activeLocale()).format(Date(it))
    } ?: stringResource(R.string.common_unavailable)

    MedScaffold(
        title = stringResource(R.string.profile_title),
        subtitle = stringResource(R.string.profile_subtitle),
        onBack = { SoundManager.playClick(context); onBack() },
        helpTopic = HelpTopic.USER_PROFILE
    ) { padding ->
            if (loading) {
                MedLoadingState(
                    message = stringResource(R.string.profile_loading),
                    modifier = Modifier.fillMaxSize().padding(padding)
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    MedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            UserAvatar(
                                user = user,
                                size = 88.dp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        SoundManager.playClick(context)
                                        showAvatarZoom = true
                                    }
                            )
                            Text(user?.nombre?.ifBlank { stringResource(R.string.common_user) } ?: stringResource(R.string.common_user), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (!user?.username.isNullOrBlank()) Text("@${user?.username}", color = MaterialTheme.colorScheme.primary)
                            Text(authUser?.email ?: user?.email ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MedOutlinedButton(
                                text = stringResource(R.string.profile_change_avatar),
                                icon = MedIcons.Image,
                                onClick = onOpenAvatarPicker
                            )
                        }
                    }

                    MedSectionCard(title = stringResource(R.string.profile_section_personal), subtitle = stringResource(R.string.profile_section_personal_sub), leadingIcon = MedIcons.Person) {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.profile_name_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), shape = MaterialTheme.shapes.medium)
                        com.feliz.medfamilia.ui.components.MedDateSelectorField(
                            label = stringResource(R.string.profile_birthdate_optional),
                            isoDate = birthDate,
                            onDateSelected = { birthDate = it },
                            maxIsoDate = com.feliz.medfamilia.util.DateTimeUtils.getTodayString(),
                            allowClear = true,
                            placeholder = stringResource(R.string.action_select_date),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
                        )
                        MedPrimaryButton(
                            text = stringResource(R.string.action_save_changes),
                            icon = MedIcons.Save,
                            isLoading = isSaving,
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            onClick = {
                                repository.getCurrentUserId() ?: return@MedPrimaryButton
                                val current = user ?: return@MedPrimaryButton
                                if (name.trim().length < 2) { Toast.makeText(context, context.getString(R.string.profile_invalid_name), Toast.LENGTH_SHORT).show(); return@MedPrimaryButton }
                                val normalizedBirth = com.feliz.medfamilia.util.DateTimeUtils.parseFlexibleIsoDate(birthDate) ?: birthDate.trim()
                                isSaving = true
                                scope.launch {
                                    runCatching { repository.saveUser(current.copy(nombre = name.trim(), fechaNacimiento = normalizedBirth)) }
                                        .onSuccess { Toast.makeText(context, context.getString(R.string.profile_updated), Toast.LENGTH_SHORT).show(); load() }
                                        .onFailure { Toast.makeText(context, context.getString(R.string.profile_save_error), Toast.LENGTH_SHORT).show() }
                                    isSaving = false
                                }
                            }
                        )
                    }

                    MedSectionCard(title = stringResource(R.string.profile_section_security), subtitle = stringResource(R.string.profile_section_security_sub), leadingIcon = MedIcons.Security) {
                        MedNavRow(icon = MedIcons.Badge, title = stringResource(R.string.profile_change_username), subtitle = if (!user?.username.isNullOrBlank()) stringResource(R.string.profile_current_username, user?.username.orEmpty()) else stringResource(R.string.profile_define_username), showDivider = isPasswordProvider || isGoogleProvider, onClick = onOpenChangeUsername)
                        if (isPasswordProvider) {
                            MedNavRow(icon = MedIcons.Email, title = stringResource(R.string.profile_change_email), subtitle = stringResource(R.string.profile_change_email_sub), onClick = onOpenChangeEmail)
                            MedNavRow(icon = MedIcons.Lock, title = stringResource(R.string.profile_change_password), subtitle = stringResource(R.string.profile_change_password_sub), onClick = onOpenChangePassword)
                            MedNavRow(icon = MedIcons.LockReset, title = stringResource(R.string.login_recover_title), subtitle = stringResource(R.string.profile_recover_password_sub), showDivider = isGoogleProvider, onClick = onOpenForgotPassword)
                        } else {
                            MedInfoRow(icon = MedIcons.Info, label = stringResource(R.string.profile_google_managed_title), value = stringResource(R.string.profile_google_managed_body), showDivider = isGoogleProvider)
                        }
                        if (isGoogleProvider && isPasswordProvider) {
                            MedInfoRow(icon = MedIcons.Link, label = stringResource(R.string.profile_auth_method_label), value = stringResource(R.string.profile_auth_linked_both), showDivider = false)
                        }
                    }

                    MedSectionCard(title = stringResource(R.string.profile_section_account_info), subtitle = stringResource(R.string.profile_section_account_info_sub), leadingIcon = MedIcons.History) {
                        val fmt = remember { SimpleDateFormat("dd/MM/yyyy hh:mm a", AppLocaleManager.activeLocale()) }
                        val regStr = user?.createdAt?.takeIf { it > 0L }?.let { fmt.format(Date(it)) } ?: stringResource(R.string.common_not_registered)
                        val firstStr = user?.firstAccessAt?.takeIf { it > 0L }?.let { fmt.format(Date(it)) } ?: stringResource(R.string.common_not_registered)
                        val lastStr = user?.lastAccessAt?.takeIf { it > 0L }?.let { fmt.format(Date(it)) } ?: lastSignIn
                        MedInfoRow(MedIcons.Badge, stringResource(R.string.profile_username_label), user?.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: stringResource(R.string.common_undefined))
                        MedInfoRow(MedIcons.Person, stringResource(R.string.profile_fullname_label), user?.nombre?.ifBlank { stringResource(R.string.common_unspecified) } ?: stringResource(R.string.common_unspecified))
                        MedInfoRow(MedIcons.CalendarToday, stringResource(R.string.profile_registered_date), regStr)
                        MedInfoRow(MedIcons.Schedule, stringResource(R.string.profile_first_access_date), firstStr)
                        MedInfoRow(MedIcons.History, stringResource(R.string.profile_last_access), lastStr)
                        MedInfoRow(MedIcons.CheckCircle, stringResource(R.string.profile_account_status), if (emailVerified) stringResource(R.string.profile_status_verified) else stringResource(R.string.profile_status_pending_verify), showDivider = false)
                    }

                    MedSectionCard(
                        title = stringResource(R.string.profile_section_privacy),
                        subtitle = stringResource(R.string.profile_section_privacy_sub),
                        leadingIcon = MedIcons.PrivacyTip,
                        helpTopic = HelpTopic.USER_PROFILE
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.profile_visibility_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = isPublicProfile,
                                        onClick = { isPublicProfile = true },
                                        modifier = Modifier.weight(1f),
                                        label = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = MedIcons.Public,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                    tint = if (isPublicProfile) LocalContentColor.current else MaterialTheme.colorScheme.primary
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(text = stringResource(R.string.profile_visibility_public), maxLines = 1, softWrap = false)
                                            }
                                        }
                                    )
                                    FilterChip(
                                        selected = !isPublicProfile,
                                        onClick = { isPublicProfile = false },
                                        modifier = Modifier.weight(1f),
                                        label = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = MedIcons.Lock,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                    tint = if (!isPublicProfile) LocalContentColor.current else MaterialTheme.colorScheme.primary
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(text = stringResource(R.string.profile_visibility_private), maxLines = 1, softWrap = false)
                                            }
                                        }
                                    )
                                }
                            }
                            Text(
                                text = if (isPublicProfile) {
                                    stringResource(R.string.profile_visibility_public_desc)
                                } else {
                                    stringResource(R.string.profile_visibility_private_desc)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = bioText,
                                onValueChange = { if (it.length <= 300) bioText = it },
                                label = { Text(stringResource(R.string.profile_bio_label)) },
                                supportingText = { Text("${bioText.length}/300") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium
                            )
                            MedPrimaryButton(
                                text = stringResource(R.string.profile_save_privacy),
                                icon = MedIcons.Save,
                                isLoading = isSavingPrivacy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    isSavingPrivacy = true
                                    scope.launch {
                                        val res = repository.updateUserProfilePrivacy(isPublicProfile, bioText)
                                        isSavingPrivacy = false
                                        if (res.isSuccess) {
                                            Toast.makeText(context, context.getString(R.string.profile_privacy_updated), Toast.LENGTH_SHORT).show()
                                            load()
                                        } else {
                                            Toast.makeText(context, context.getString(R.string.profile_privacy_error), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                        }
                    }

                    MedSectionCard(title = stringResource(R.string.profile_section_security_status), subtitle = stringResource(R.string.profile_section_security_status_sub), leadingIcon = MedIcons.Verified) {
                        MedInfoRow(MedIcons.Email, stringResource(R.string.login_email_label), authUser?.email ?: user?.email ?: stringResource(R.string.common_unavailable))
                        MedInfoRow(MedIcons.Verified, stringResource(R.string.settings_security_email_verified), if (emailVerified) stringResource(R.string.profile_email_verified_yes) else stringResource(R.string.profile_status_pending_verify))
                        MedInfoRow(MedIcons.Login, stringResource(R.string.profile_auth_method_label), when { isGoogleProvider && isPasswordProvider -> stringResource(R.string.profile_provider_both); isGoogleProvider -> stringResource(R.string.settings_provider_google); else -> stringResource(R.string.settings_provider_email_password) })
                        MedInfoRow(MedIcons.CheckCircle, stringResource(R.string.profile_account_status), stringResource(R.string.common_active))
                        MedInfoRow(MedIcons.Schedule, stringResource(R.string.profile_last_access), lastSignIn, showDivider = !emailVerified && isPasswordProvider)
                        if (!emailVerified && isPasswordProvider) {
                            Text(stringResource(R.string.profile_email_change_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                        }
                    }
                }
            }
    }

    if (showAvatarZoom) {
        UserAvatarZoomDialog(
            user = user,
            onDismiss = { showAvatarZoom = false },
            onEditPhoto = {
                showAvatarZoom = false
                onOpenAvatarPicker()
            }
        )
    }
}
