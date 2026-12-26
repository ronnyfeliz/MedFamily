package com.feliz.medfamilia.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.PasswordStrengthIndicator
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedCard
import com.feliz.medfamilia.ui.components.designsystem.MedMessageBanner
import com.feliz.medfamilia.ui.components.designsystem.MedPasswordField
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedScaffold
import com.feliz.medfamilia.ui.components.designsystem.MedTextField
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedDimens
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.InputValidator
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.UsernameValidationResult
import com.feliz.medfamilia.util.UsernameValidator
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun ChangePasswordScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val scope = rememberCoroutineScope()
    val isPasswordProvider = auth.currentUser?.providerData?.any { it.providerId == "password" } == true

    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var visCurrent by remember { mutableStateOf(false) }
    var visNew by remember { mutableStateOf(false) }
    var visConfirm by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showSuccessDialog by remember { mutableStateOf(false) }

    if (showSuccessDialog) {
        AlertDialog(
            onDismissRequest = {
                showSuccessDialog = false
                onBack()
            },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = { Icon(MedIcons.CheckCircle, contentDescription = null, tint = MedTheme.colors.success) },
            title = { Text(stringResource(R.string.sec_pwd_updated_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.sec_pwd_updated_body)) },
            confirmButton = {
                MedPrimaryButton(
                    text = stringResource(R.string.action_accept),
                    icon = MedIcons.Confirm,
                    onClick = {
                        showSuccessDialog = false
                        onBack()
                    }
                )
            }
        )
    }

    MedScaffold(
        title = stringResource(R.string.profile_change_password),
        subtitle = stringResource(R.string.sec_pwd_subtitle),
        helpTopic = HelpTopic.ACCOUNT_SECURITY,
        onBack = {
            SoundManager.playClick(context)
            onBack()
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(MedDimens.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(MedDimens.spaceMd)
        ) {
            if (!isPasswordProvider) {
                MedMessageBanner(
                    message = stringResource(R.string.sec_pwd_google_note),
                    tone = MedBadgeTone.INFO,
                    icon = MedIcons.Info
                )
                return@Column
            }

            MedCard {
                MedPasswordField(
                    value = currentPassword,
                    onValueChange = { currentPassword = it },
                    label = stringResource(R.string.sec_pwd_current_label),
                    visible = visCurrent,
                    onToggleVisibility = { visCurrent = !visCurrent }
                )

                MedPasswordField(
                    value = newPassword,
                    onValueChange = { if (it.length <= InputValidator.PASSWORD_MAX) newPassword = it },
                    label = stringResource(R.string.sec_pwd_new_label),
                    visible = visNew,
                    onToggleVisibility = { visNew = !visNew },
                    supportingText = stringResource(R.string.register_password_supporting, newPassword.length, InputValidator.PASSWORD_MAX, InputValidator.PASSWORD_MIN)
                )

                val passwordContextInputs = remember(auth.currentUser) {
                    listOfNotNull(auth.currentUser?.displayName, auth.currentUser?.email)
                }
                PasswordStrengthIndicator(
                    password = newPassword,
                    userContextInputs = passwordContextInputs,
                    acceptanceValidator = InputValidator::validateNewPassword
                )

                MedPasswordField(
                    value = confirmPassword,
                    onValueChange = { if (it.length <= InputValidator.PASSWORD_MAX) confirmPassword = it },
                    label = stringResource(R.string.sec_pwd_confirm_label),
                    visible = visConfirm,
                    onToggleVisibility = { visConfirm = !visConfirm }
                )

                errorMessage?.let {
                    MedMessageBanner(message = it, tone = MedBadgeTone.DANGER)
                }

                MedPrimaryButton(
                    text = stringResource(R.string.sec_pwd_update_button),
                    icon = MedIcons.LockReset,
                    isLoading = isLoading,
                    onClick = {
                        val user = auth.currentUser
                        val email = user?.email
                        if (user == null || email.isNullOrBlank()) {
                            errorMessage = context.getString(R.string.sec_reauth_required)
                            return@MedPrimaryButton
                        }
                        if (currentPassword.isBlank()) {
                            errorMessage = context.getString(R.string.sec_pwd_current_required)
                            return@MedPrimaryButton
                        }
                        val pwdError = InputValidator.validateNewPassword(newPassword)
                        if (pwdError != null) {
                            errorMessage = pwdError
                            return@MedPrimaryButton
                        }
                        if (newPassword != confirmPassword) {
                            errorMessage = context.getString(R.string.sec_pwd_mismatch)
                            return@MedPrimaryButton
                        }
                        if (newPassword == currentPassword) {
                            errorMessage = context.getString(R.string.sec_pwd_same_error)
                            return@MedPrimaryButton
                        }
                        isLoading = true
                        errorMessage = null
                        scope.launch {
                            try {
                                val cred = EmailAuthProvider.getCredential(email, currentPassword)
                                user.reauthenticate(cred).await()
                                user.updatePassword(newPassword).await()
                                isLoading = false
                                showSuccessDialog = true
                            } catch (e: Exception) {
                                isLoading = false
                                errorMessage = context.getString(R.string.sec_pwd_update_error)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun ChangeUsernameScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()

    var currentUsername by remember { mutableStateOf("") }
    var currentUsernameLower by remember { mutableStateOf("") }
    var newUsername by remember { mutableStateOf("") }
    var isChecking by remember { mutableStateOf(false) }
    var isAvailable by remember { mutableStateOf<Boolean?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showSuccessDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val uid = repository.getCurrentUserId() ?: return@LaunchedEffect
        val user = repository.getUser(uid)
        currentUsername = user?.username.orEmpty()
        currentUsernameLower = user?.usernameLower.orEmpty()
    }

    LaunchedEffect(newUsername) {
        val trimmed = newUsername.trim()
        if (trimmed.isEmpty()) {
            isChecking = false
            isAvailable = null
            feedback = null
            return@LaunchedEffect
        }
        when (val validation = UsernameValidator.validate(trimmed)) {
            is UsernameValidationResult.Invalid -> {
                isChecking = false
                isAvailable = false
                feedback = validation.message
            }
            UsernameValidationResult.Valid -> {
                isChecking = true
                isAvailable = null
                feedback = context.getString(R.string.register_username_checking)
                delay(450)
                val res = repository.isUsernameAvailable(trimmed)
                isChecking = false
                res.onSuccess { avail ->
                    isAvailable = avail
                    feedback = if (avail) context.getString(R.string.sec_user_avail) else context.getString(R.string.sec_user_taken)
                }.onFailure {
                    isAvailable = null
                    feedback = context.getString(R.string.sec_user_check_error)
                }
            }
        }
    }

    if (showSuccessDialog) {
        AlertDialog(
            onDismissRequest = { showSuccessDialog = false; onBack() },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = { Icon(MedIcons.CheckCircle, contentDescription = null, tint = MedTheme.colors.success) },
            title = { Text(stringResource(R.string.sec_user_updated_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.sec_user_updated_body)) },
            confirmButton = {
                MedPrimaryButton(
                    text = stringResource(R.string.action_accept),
                    icon = MedIcons.Confirm,
                    onClick = { showSuccessDialog = false; onBack() }
                )
            }
        )
    }

    MedScaffold(
        title = stringResource(R.string.profile_change_username),
        subtitle = if (currentUsername.isNotBlank()) stringResource(R.string.profile_current_username, currentUsername) else null,
        helpTopic = HelpTopic.ACCOUNT_SECURITY,
        onBack = {
            SoundManager.playClick(context)
            onBack()
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(MedDimens.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(MedDimens.spaceMd)
        ) {
            MedCard {
                if (currentUsername.isNotBlank()) {
                    Text(
                        stringResource(R.string.sec_user_current_line, currentUsername),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = newUsername,
                    onValueChange = { if (it.length <= InputValidator.USERNAME_MAX) newUsername = it },
                    label = { Text(stringResource(R.string.sec_user_new_label)) },
                    leadingIcon = { Icon(MedIcons.Badge, contentDescription = null) },
                    singleLine = true,
                    supportingText = {
                        feedback?.let {
                            val color = when {
                                isChecking -> MaterialTheme.colorScheme.onSurfaceVariant
                                isAvailable == true -> MedTheme.colors.success
                                else -> MaterialTheme.colorScheme.error
                            }
                            Text(it, color = color)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                )
                MedPrimaryButton(
                    text = stringResource(R.string.action_save_changes),
                    icon = MedIcons.Save,
                    enabled = isAvailable == true,
                    isLoading = isSaving,
                    onClick = {
                        val uid = repository.getCurrentUserId() ?: return@MedPrimaryButton
                        isSaving = true
                        scope.launch {
                            val res = repository.changeUsername(uid, currentUsernameLower, newUsername)
                            isSaving = false
                            if (res.isSuccess) showSuccessDialog = true
                            else Toast.makeText(context, res.exceptionOrNull()?.message ?: context.getString(R.string.sec_user_update_error), Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun ChangeEmailScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val scope = rememberCoroutineScope()
    val isPasswordProvider = auth.currentUser?.providerData?.any { it.providerId == "password" } == true

    val currentEmail = auth.currentUser?.email.orEmpty()
    var newEmail by remember { mutableStateOf("") }
    var confirmEmail by remember { mutableStateOf("") }
    var currentPassword by remember { mutableStateOf("") }
    var visPassword by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showPendingDialog by remember { mutableStateOf(false) }

    if (showPendingDialog) {
        AlertDialog(
            onDismissRequest = { showPendingDialog = false; onBack() },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = { Icon(MedIcons.MarkRead, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.sec_email_pending_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.sec_email_pending_body)) },
            confirmButton = {
                MedPrimaryButton(
                    text = stringResource(R.string.action_understood),
                    icon = MedIcons.Confirm,
                    onClick = { showPendingDialog = false; onBack() }
                )
            }
        )
    }

    MedScaffold(
        title = stringResource(R.string.profile_change_email),
        subtitle = currentEmail.ifBlank { null },
        helpTopic = HelpTopic.ACCOUNT_SECURITY,
        onBack = {
            SoundManager.playClick(context)
            onBack()
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(MedDimens.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(MedDimens.spaceMd)
        ) {
            if (!isPasswordProvider) {
                MedMessageBanner(
                    message = stringResource(R.string.sec_email_google_note),
                    tone = MedBadgeTone.INFO,
                    icon = MedIcons.Info
                )
                return@Column
            }

            MedCard {
                Text(
                    stringResource(R.string.sec_email_current_line, currentEmail),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                MedTextField(
                    value = newEmail,
                    onValueChange = { newEmail = it },
                    label = stringResource(R.string.sec_email_new_label),
                    leadingIcon = MedIcons.Email,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                )
                MedTextField(
                    value = confirmEmail,
                    onValueChange = { confirmEmail = it },
                    label = stringResource(R.string.sec_email_confirm_label),
                    leadingIcon = MedIcons.Email,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                )
                MedPasswordField(
                    value = currentPassword,
                    onValueChange = { currentPassword = it },
                    label = stringResource(R.string.sec_pwd_current_label),
                    visible = visPassword,
                    onToggleVisibility = { visPassword = !visPassword }
                )
                errorMessage?.let {
                    MedMessageBanner(message = it, tone = MedBadgeTone.DANGER)
                }
                MedPrimaryButton(
                    text = stringResource(R.string.sec_email_request_button),
                    icon = MedIcons.MarkRead,
                    isLoading = isLoading,
                    onClick = {
                        val user = auth.currentUser
                        if (user == null || currentEmail.isBlank()) {
                            errorMessage = context.getString(R.string.sec_reauth_required)
                            return@MedPrimaryButton
                        }
                        val emailErr = InputValidator.validateEmail(newEmail)
                        if (emailErr != null) {
                            errorMessage = emailErr
                            return@MedPrimaryButton
                        }
                        if (newEmail.trim().lowercase() != confirmEmail.trim().lowercase()) {
                            errorMessage = context.getString(R.string.sec_email_mismatch)
                            return@MedPrimaryButton
                        }
                        if (currentPassword.isBlank()) {
                            errorMessage = context.getString(R.string.sec_email_current_pwd_required)
                            return@MedPrimaryButton
                        }
                        isLoading = true
                        errorMessage = null
                        scope.launch {
                            try {
                                val cred = EmailAuthProvider.getCredential(currentEmail, currentPassword)
                                user.reauthenticate(cred).await()
                                user.verifyBeforeUpdateEmail(newEmail.trim().lowercase()).await()
                                isLoading = false
                                showPendingDialog = true
                            } catch (e: Exception) {
                                isLoading = false
                                errorMessage = context.getString(R.string.sec_email_update_error)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun ForgotPasswordScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showProcessedDialog by remember { mutableStateOf(false) }

    if (showProcessedDialog) {
        AlertDialog(
            onDismissRequest = { showProcessedDialog = false; onBack() },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = { Icon(MedIcons.MarkRead, contentDescription = null, tint = MedTheme.colors.success) },
            title = { Text(stringResource(R.string.sec_forgot_done_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.sec_forgot_done_body)) },
            confirmButton = {
                MedPrimaryButton(
                    text = stringResource(R.string.action_understood),
                    icon = MedIcons.Confirm,
                    onClick = { showProcessedDialog = false; onBack() }
                )
            }
        )
    }

    MedScaffold(
        title = stringResource(R.string.login_forgot_password),
        subtitle = stringResource(R.string.sec_forgot_subtitle),
        helpTopic = HelpTopic.ACCOUNT_SECURITY,
        onBack = {
            SoundManager.playClick(context)
            onBack()
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(MedDimens.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(MedDimens.spaceMd)
        ) {
            MedCard {
                Text(
                    text = stringResource(R.string.sec_forgot_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                MedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = stringResource(R.string.login_email_label),
                    leadingIcon = MedIcons.Email,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                )
                errorMessage?.let {
                    MedMessageBanner(message = it, tone = MedBadgeTone.DANGER)
                }
                MedPrimaryButton(
                    text = stringResource(R.string.sec_forgot_send_button),
                    icon = MedIcons.Send,
                    isLoading = isLoading,
                    onClick = {
                        val err = InputValidator.validateEmail(email)
                        if (err != null) {
                            errorMessage = err
                            return@MedPrimaryButton
                        }
                        isLoading = true
                        errorMessage = null
                        scope.launch {
                            try {
                                auth.sendPasswordResetEmail(email.trim().lowercase()).await()
                            } catch (_: Exception) {
                                // No revelar si la dirección está registrada
                            } finally {
                                isLoading = false
                                showProcessedDialog = true
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
