package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.feliz.medfamilia.ui.components.PasswordStrengthIndicator
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedIconButton
import com.feliz.medfamilia.ui.components.designsystem.MedMessageBanner
import com.feliz.medfamilia.ui.components.designsystem.MedPasswordField
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextField
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.ContextualHelpSize
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.util.InputValidator
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AgeValidationResult
import com.feliz.medfamilia.util.AgeValidator
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.UsernameValidationResult
import com.feliz.medfamilia.util.UsernameValidator
import kotlinx.coroutines.delay
import com.feliz.medfamilia.util.SoundManager
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
    onRegisterSuccess: () -> Unit,
    onNavigateToLogin: () -> Unit
) {
    val auth = FirebaseAuth.getInstance()
    val repository = FirebaseRepository()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var nombre by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var birthDateMillis by remember { mutableStateOf<Long?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var termsAccepted by remember { mutableStateOf(false) }
    var showVerificationDialog by remember { mutableStateOf(false) }
    var ageBlockDialog by remember { mutableStateOf<AgeValidationResult.Invalid?>(null) }
    var isCheckingUsername by remember { mutableStateOf(false) }
    var isUsernameAvailable by remember { mutableStateOf<Boolean?>(null) }
    var usernameFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(username) {
        val trimmed = username.trim()
        if (trimmed.isEmpty()) {
            isCheckingUsername = false
            isUsernameAvailable = null
            usernameFeedback = null
            return@LaunchedEffect
        }
        when (val validation = UsernameValidator.validate(trimmed)) {
            is UsernameValidationResult.Invalid -> {
                isCheckingUsername = false
                isUsernameAvailable = false
                usernameFeedback = validation.message
                return@LaunchedEffect
            }
            UsernameValidationResult.Valid -> {
                isCheckingUsername = true
                isUsernameAvailable = null
                usernameFeedback = context.getString(R.string.register_username_checking)
                delay(450)
                val result = repository.isUsernameAvailable(trimmed)
                isCheckingUsername = false
                result.onSuccess { available ->
                    isUsernameAvailable = available
                    usernameFeedback = if (available) {
                        context.getString(R.string.register_username_available)
                    } else {
                        context.getString(R.string.register_username_taken)
                    }
                }.onFailure {
                    isUsernameAvailable = null
                    usernameFeedback = context.getString(R.string.register_username_error)
                }
            }
        }
    }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        val currentIso = birthDateMillis?.let { ms ->
            java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
        }
        com.feliz.medfamilia.ui.components.MedDatePickerDialog(
            initialIsoDate = currentIso,
            maxIsoDate = com.feliz.medfamilia.util.DateTimeUtils.getTodayString(),
            onConfirmIso = { iso ->
                birthDateMillis = java.time.LocalDate.parse(iso)
                    .atStartOfDay(java.time.ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli()
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }

    if (ageBlockDialog != null) {
        val info = ageBlockDialog!!
        AlertDialog(
            onDismissRequest = { ageBlockDialog = null },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = { Icon(MedIcons.Warning, contentDescription = null, tint = MedTheme.colors.danger) },
            title = { Text(info.title, fontWeight = FontWeight.Bold) },
            text = { Text(info.message) },
            confirmButton = {
                MedPrimaryButton(text = stringResource(R.string.action_understood), icon = MedIcons.Confirm, onClick = { ageBlockDialog = null })
            }
        )
    }

    if (showVerificationDialog) {
        AlertDialog(
            onDismissRequest = {},
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = { Icon(MedIcons.MarkUnread, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.register_verify_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(stringResource(R.string.register_verify_dialog_body, email.trim().lowercase()))
            },
            confirmButton = {
                MedPrimaryButton(
                    text = stringResource(R.string.action_continue),
                    icon = MedIcons.Forward,
                    onClick = {
                        showVerificationDialog = false
                        onRegisterSuccess()
                    }
                )
            }
        )
    }

    AppBackground {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Image(
            painter = painterResource(id = R.drawable.img_banner_official),
            contentDescription = stringResource(R.string.register_banner_desc),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2.2f)
                .clip(MaterialTheme.shapes.large),
            contentScale = ContentScale.Fit
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.register_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            ContextualHelpIcon(
                topic = HelpTopic.REGISTER,
                size = ContextualHelpSize.INLINE
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text(stringResource(R.string.register_username_label)) },
            leadingIcon = { Icon(MedIcons.Badge, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            supportingText = {
                usernameFeedback?.let { msg ->
                    val color = when {
                        isCheckingUsername -> MaterialTheme.colorScheme.onSurfaceVariant
                        isUsernameAvailable == true -> MedTheme.colors.success
                        else -> MaterialTheme.colorScheme.error
                    }
                    Text(msg, color = color)
                }
            }
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = birthDateMillis?.let {
                java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.of("UTC")).toLocalDate().toString()
            } ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.register_birthdate_label)) },
            placeholder = { Text(stringResource(R.string.register_birthdate_placeholder)) },
            leadingIcon = { Icon(MedIcons.CalendarToday, contentDescription = null) },
            trailingIcon = {
                MedIconButton(
                    icon = MedIcons.CalendarToday,
                    contentDescription = stringResource(R.string.action_select_date),
                    onClick = { showDatePicker = true }
                )
            },
            supportingText = {
                Text(stringResource(R.string.register_birthdate_helper))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium
        )

        Spacer(modifier = Modifier.height(10.dp))

        MedTextField(
            value = nombre,
            onValueChange = { nombre = it },
            label = stringResource(R.string.register_fullname_label),
            leadingIcon = MedIcons.Person,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
        )

        Spacer(modifier = Modifier.height(12.dp))

        MedTextField(
            value = email,
            onValueChange = { email = it },
            label = stringResource(R.string.login_email_label),
            leadingIcon = MedIcons.Email,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            )
        )

        Spacer(modifier = Modifier.height(12.dp))

        MedPasswordField(
            value = password,
            onValueChange = { if (it.length <= InputValidator.PASSWORD_MAX) password = it },
            label = stringResource(R.string.login_password_label),
            visible = passwordVisible,
            onToggleVisibility = { passwordVisible = !passwordVisible },
            supportingText = stringResource(R.string.register_password_supporting, password.length, InputValidator.PASSWORD_MAX, InputValidator.PASSWORD_MIN),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Next
            )
        )

        val contextInputs = remember(nombre, username, email) {
            listOf(nombre, username, email)
        }
        PasswordStrengthIndicator(
            password = password,
            userContextInputs = contextInputs,
            acceptanceValidator = { pwd ->
                when {
                    pwd.length < 6 -> context.getString(R.string.register_password_min_error)
                    pwd.length > InputValidator.PASSWORD_MAX -> context.getString(R.string.register_password_max_error, InputValidator.PASSWORD_MAX)
                    else -> null
                }
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        MedPasswordField(
            value = confirmPassword,
            onValueChange = { if (it.length <= InputValidator.PASSWORD_MAX) confirmPassword = it },
            label = stringResource(R.string.register_confirm_password_label),
            visible = confirmPasswordVisible,
            onToggleVisibility = { confirmPasswordVisible = !confirmPasswordVisible },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        errorMessage?.let {
            MedMessageBanner(message = it, tone = MedBadgeTone.DANGER)
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Checkbox(
                checked = termsAccepted,
                onCheckedChange = { termsAccepted = it }
            )
            Text(
                text = stringResource(R.string.register_accept_terms),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                SoundManager.playClick(context)
                val ageResult = AgeValidator.validateBirthDateMillis(birthDateMillis)
                if (ageResult is AgeValidationResult.Invalid) {
                    ageBlockDialog = ageResult
                    return@Button
                }
                val validAge = ageResult as AgeValidationResult.Valid

                when {
                    isUsernameAvailable != true -> {
                        errorMessage = usernameFeedback ?: context.getString(R.string.register_error_username_required)
                        return@Button
                    }
                    !termsAccepted -> {
                        errorMessage = context.getString(R.string.register_error_terms_required)
                        return@Button
                    }
                    nombre.isBlank() || email.isBlank() || password.isBlank() -> {
                        errorMessage = context.getString(R.string.login_fill_all_fields)
                        return@Button
                    }
                    password != confirmPassword -> {
                        errorMessage = context.getString(R.string.register_error_password_mismatch)
                        return@Button
                    }
                    password.length < 6 -> {
                        errorMessage = context.getString(R.string.register_error_password_short)
                        return@Button
                    }
                }
                isLoading = true
                errorMessage = null
                auth.createUserWithEmailAndPassword(email.trim(), password.trim())
                    .addOnSuccessListener { result ->
                        val userId = result.user?.uid ?: return@addOnSuccessListener
                        val normalizedEmail = email.trim().lowercase()
                        val user = User(
                            userId = userId,
                            nombre = nombre.trim(),
                            rol = "cuidador",
                            familyId = "",
                            email = normalizedEmail,
                            username = username.trim(),
                            usernameLower = UsernameValidator.normalize(username),
                            fechaNacimiento = validAge.birthDateIso,
                            emailVerified = false,
                            termsAcceptedVersion = "1.0",
                            termsAcceptedAt = System.currentTimeMillis()
                        )
                        scope.launch {
                            try {
                                repository.saveUser(user)
                                val reserveResult = repository.reserveUsername(userId, username)
                                if (reserveResult.isFailure) {
                                    isLoading = false
                                    errorMessage = reserveResult.exceptionOrNull()?.message
                                        ?: context.getString(R.string.register_error_reserve_username)
                                    return@launch
                                }
                                result.user?.sendEmailVerification()
                                isLoading = false
                                showVerificationDialog = true
                            } catch (e: Exception) {
                                isLoading = false
                                errorMessage = context.getString(R.string.register_error_save_user)
                            }
                        }
                    }
                    .addOnFailureListener {
                        isLoading = false
                        errorMessage = it.message ?: context.getString(R.string.register_error_generic)
                    }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = MaterialTheme.shapes.medium,
            enabled = !isLoading
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(stringResource(R.string.register_creating), style = MaterialTheme.typography.labelLarge)
                } else {
                    Icon(MedIcons.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.register_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        MedTextButton(
            text = stringResource(R.string.register_have_account),
            icon = MedIcons.Login,
            onClick = {
                SoundManager.playClick(context)
                onNavigateToLogin()
            }
        )

        Spacer(modifier = Modifier.height(32.dp))
    }
    }
}
