package com.feliz.medfamilia.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.os.SystemClock
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedMessageBanner
import com.feliz.medfamilia.ui.components.designsystem.MedPasswordField
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.components.designsystem.MedTextField
import com.feliz.medfamilia.ui.components.help.ContextualHelpHeaderRow
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedDimens
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.LoginAttemptGuard
import com.feliz.medfamilia.util.LoginAttemptStore
import com.feliz.medfamilia.util.LoginRemoteGate
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onNavigateToRegister: () -> Unit,
    onNeedsVerification: () -> Unit = {}
) {
    val auth = FirebaseAuth.getInstance()
    val db = FirebaseFirestore.getInstance()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val attemptStore = remember(context) { LoginAttemptStore(context) }

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showForgotDialog by remember { mutableStateOf(false) }
    var forgotEmail by remember { mutableStateOf("") }
    var forgotMessage by remember { mutableStateOf<String?>(null) }
    var isResetSent by remember { mutableStateOf(false) }

    var attemptState by remember { mutableStateOf(LoginAttemptGuard.AttemptState()) }
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var nowElapsedMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    // Restaurar bloqueo persistente tras reiniciar/cerrar app
    LaunchedEffect(Unit) {
        val nowE = System.currentTimeMillis()
        val nowM = SystemClock.elapsedRealtime()
        attemptStore.loadMostRecentActiveLock(nowE, nowM)?.let { (lockedEmail, lockedState) ->
            if (email.isBlank()) {
                email = lockedEmail
            }
            attemptState = lockedState
            nowEpochMs = nowE
            nowElapsedMs = nowM
            errorMessage = context.getString(R.string.login_locked_banner, LoginAttemptGuard.MAX_FAILED_ATTEMPTS)
        }
    }

    // Sincronizar estado local al cambiar el correo
    LaunchedEffect(email) {
        val clean = email.trim().lowercase()
        val nowE = System.currentTimeMillis()
        val nowM = SystemClock.elapsedRealtime()
        attemptState = if (clean.isNotBlank()) {
            attemptStore.load(clean, nowE, nowM)
        } else {
            LoginAttemptGuard.AttemptState()
        }
        nowEpochMs = nowE
        nowElapsedMs = nowM
    }

    // Contador regresivo en vivo (cada segundo) mientras el inicio de sesión esté bloqueado
    val isLoginLocked = attemptState.isLocked(nowEpochMs, nowElapsedMs)
    val lockRemainingSeconds = attemptState.remainingSeconds(nowEpochMs, nowElapsedMs)

    LaunchedEffect(attemptState.lockedUntilEpochMs, attemptState.lockedUntilElapsedMs) {
        if (attemptState.lockedUntilEpochMs > 0L) {
            while (true) {
                val e = System.currentTimeMillis()
                val m = SystemClock.elapsedRealtime()
                nowEpochMs = e
                nowElapsedMs = m
                if (!attemptState.isLocked(e, m)) {
                    val clean = email.trim().lowercase()
                    attemptState = LoginAttemptGuard.reset()
                    if (clean.isNotBlank()) {
                        attemptStore.clear(clean)
                    }
                    if (errorMessage?.contains("límite", ignoreCase = true) == true ||
                        errorMessage?.contains("bloque", ignoreCase = true) == true
                    ) {
                        errorMessage = null
                    }
                    break
                }
                delay(500L)
            }
        }
    }

    // ── Google Sign-In config ──────────────────────────────────────────────
    val googleSignInClient = remember {
        GoogleSignIn.getClient(
            context,
            GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(context.getString(R.string.default_web_client_id))
                .requestEmail()
                .requestProfile()
                .build()
        )
    }

    val googleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        try {
            val account = GoogleSignIn
                .getSignedInAccountFromIntent(result.data)
                .getResult(ApiException::class.java)

            val credential = GoogleAuthProvider.getCredential(account.idToken, null)
            isLoading = true
            errorMessage = null

            auth.signInWithCredential(credential)
                .addOnSuccessListener { authResult ->
                    val uid = authResult.user?.uid ?: return@addOnSuccessListener
                    val nombre = authResult.user?.displayName ?: "Usuario"
                    val emailUser = authResult.user?.email ?: ""

                    // Verificar si el usuario ya existe en Firestore
                    db.collection("users").document(uid).get()
                        .addOnSuccessListener { doc ->
                            isLoading = false
                            if (!doc.exists()) {
                                // Usuario nuevo — crear documento
                                val nuevoUsuario = mapOf(
                                    "userId" to uid,
                                    "nombre" to nombre,
                                    "email" to emailUser,
                                    "rol" to "cuidador",
                                    "familyId" to ""
                                )
                                db.collection("users").document(uid).set(nuevoUsuario)
                            }
                            attemptStore.clear(emailUser)
                            if (email.trim().lowercase() == emailUser.trim().lowercase()) {
                                attemptState = LoginAttemptGuard.reset()
                            }
                            scope.launch {
                                val idToken = try {
                                    authResult.user?.getIdToken(false)?.await()?.token
                                } catch (_: Exception) {
                                    null
                                }
                                LoginRemoteGate.reportSuccess(emailUser, idToken)
                            }
                            onLoginSuccess()
                        }
                        .addOnFailureListener {
                            isLoading = false
                            errorMessage = context.getString(R.string.login_error_verify_user)
                        }
                }
                .addOnFailureListener {
                    isLoading = false
                    errorMessage = context.getString(R.string.login_error_google)
                }
        } catch (e: ApiException) {
            isLoading = false
            errorMessage = context.getString(R.string.login_google_cancelled)
        }
    }

    // ── Diálogo recuperar contraseña ───────────────────────────────────────
    if (showForgotDialog) {
        val closeForgotDialog = {
            showForgotDialog = false
            forgotEmail = ""
            forgotMessage = null
            isResetSent = false
        }
        AlertDialog(
            onDismissRequest = closeForgotDialog,
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = {
                Icon(
                    imageVector = MedIcons.LockReset,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.login_recover_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.login_recover_desc),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    MedTextField(
                        value = forgotEmail,
                        onValueChange = { forgotEmail = it },
                        label = stringResource(R.string.login_email_label),
                        leadingIcon = MedIcons.Email,
                        enabled = !isResetSent,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done
                        )
                    )
                    forgotMessage?.let { msg ->
                        MedMessageBanner(
                            message = msg,
                            tone = if (isResetSent) MedBadgeTone.SUCCESS else MedBadgeTone.DANGER
                        )
                    }
                }
            },
            confirmButton = {
                if (isResetSent) {
                    MedPrimaryButton(
                        text = stringResource(R.string.action_accept),
                        icon = MedIcons.Confirm,
                        onClick = closeForgotDialog
                    )
                } else {
                    MedPrimaryButton(
                        text = stringResource(R.string.action_send),
                        icon = MedIcons.Send,
                        onClick = {
                            if (forgotEmail.isBlank()) {
                                isResetSent = false
                                forgotMessage = context.getString(R.string.login_recover_empty_email)
                                return@MedPrimaryButton
                            }
                            auth.sendPasswordResetEmail(forgotEmail.trim())
                                .addOnSuccessListener {
                                    isResetSent = true
                                    forgotMessage = context.getString(R.string.login_recover_sent)
                                }
                                .addOnFailureListener {
                                    isResetSent = false
                                    forgotMessage = context.getString(R.string.login_recover_not_found)
                                }
                        }
                    )
                }
            },
            dismissButton = if (isResetSent) {
                null
            } else {
                {
                    MedTextButton(
                        text = stringResource(R.string.action_cancel),
                        icon = MedIcons.Close,
                        onClick = closeForgotDialog
                    )
                }
            }
        )
    }

    // ── UI principal ───────────────────────────────────────────────────────
    var showUnverifiedDialog by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
    var unverifiedEmail by remember { mutableStateOf("") }

    if (showUnverifiedDialog) {
        AlertDialog(
            onDismissRequest = {},
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = {
                Icon(
                    imageVector = MedIcons.MarkUnread,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.login_unverified_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(stringResource(R.string.login_unverified_body, maskEmail(unverifiedEmail)))
            },
            confirmButton = {
                MedTextButton(
                    text = stringResource(R.string.login_verify_now),
                    icon = MedIcons.Verified,
                    onClick = {
                        showUnverifiedDialog = false
                        onNeedsVerification()
                    }
                )
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MedTextButton(
                        text = stringResource(R.string.login_resend),
                        icon = MedIcons.Refresh,
                        onClick = {
                            auth.currentUser?.sendEmailVerification()
                            android.widget.Toast.makeText(context, context.getString(R.string.verify_resend_ok), android.widget.Toast.LENGTH_SHORT).show()
                        }
                    )
                    MedTextButton(
                        text = stringResource(R.string.action_logout),
                        icon = MedIcons.Logout,
                        contentColor = MedTheme.colors.danger,
                        onClick = {
                            auth.signOut()
                            showUnverifiedDialog = false
                        }
                    )
                }
            }
        )
    }

    AppBackground {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_logo),
            contentDescription = stringResource(R.string.nav_logo_desc),
            modifier = Modifier.size(96.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "MedFamily",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stringResource(R.string.login_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(28.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 2.dp,
            shadowElevation = 3.dp,
            border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
        ContextualHelpHeaderRow(
            title = stringResource(R.string.login_title),
            topic = HelpTopic.LOGIN,
            modifier = Modifier.padding(bottom = 8.dp)
        )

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

        Spacer(modifier = Modifier.height(14.dp))

        MedPasswordField(
            value = password,
            onValueChange = { password = it },
            label = stringResource(R.string.login_password_label),
            visible = passwordVisible,
            onToggleVisibility = { passwordVisible = !passwordVisible },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            )
        )

        Spacer(modifier = Modifier.height(4.dp))

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            MedTextButton(
                text = stringResource(R.string.login_forgot_password),
                icon = MedIcons.LockReset,
                onClick = {
                    SoundManager.playClick(context)
                    forgotEmail = email
                    isResetSent = false
                    forgotMessage = null
                    showForgotDialog = true
                }
            )
        }

        if (isLoginLocked) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LockClock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.login_locked_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = stringResource(
                                R.string.login_locked_body,
                                LoginAttemptGuard.MAX_FAILED_ATTEMPTS,
                                LoginAttemptGuard.formatCountdown(lockRemainingSeconds),
                                lockRemainingSeconds
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        } else {
            errorMessage?.let {
                MedMessageBanner(
                    message = it,
                    tone = MedBadgeTone.DANGER
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
            if (attemptState.failedCount in 1 until LoginAttemptGuard.MAX_FAILED_ATTEMPTS) {
                Text(
                    text = stringResource(
                        R.string.login_attempts_remaining,
                        attemptState.failedCount,
                        LoginAttemptGuard.MAX_FAILED_ATTEMPTS,
                        attemptState.remainingAttempts
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Botón iniciar sesión
        Button(
            onClick = {
                SoundManager.playClick(context)
                val cleanEmail = email.trim()
                val cleanPassword = password.trim()
                if (cleanEmail.isBlank() || cleanPassword.isBlank()) {
                    errorMessage = context.getString(R.string.login_fill_all_fields)
                    return@Button
                }
                val checkEpoch = System.currentTimeMillis()
                val checkElapsed = SystemClock.elapsedRealtime()
                val currentLocal = attemptStore.load(cleanEmail, checkEpoch, checkElapsed)
                attemptState = currentLocal
                nowEpochMs = checkEpoch
                nowElapsedMs = checkElapsed
                if (currentLocal.isLocked(checkEpoch, checkElapsed)) {
                    errorMessage = LoginAttemptGuard.buildUserErrorMessage(null, currentLocal, checkEpoch, checkElapsed)
                    return@Button
                }

                isLoading = true
                errorMessage = null
                scope.launch {
                    val remoteStatus = LoginRemoteGate.checkStatus(cleanEmail)
                    val preEpoch = System.currentTimeMillis()
                    val preElapsed = SystemClock.elapsedRealtime()
                    if (remoteStatus != null && remoteStatus.locked) {
                        val mergedLocked = LoginAttemptGuard.mergeRemoteState(
                            local = attemptStore.load(cleanEmail, preEpoch, preElapsed),
                            remoteFailedCount = remoteStatus.failedCount,
                            remoteLocked = true,
                            remoteRemainingSeconds = remoteStatus.remainingSeconds,
                            nowEpochMs = preEpoch,
                            nowElapsedMs = preElapsed
                        )
                        attemptStore.save(cleanEmail, mergedLocked)
                        attemptState = mergedLocked
                        nowEpochMs = preEpoch
                        nowElapsedMs = preElapsed
                        errorMessage = LoginAttemptGuard.buildUserErrorMessage(null, mergedLocked, preEpoch, preElapsed)
                        isLoading = false
                        return@launch
                    }

                    auth.signInWithEmailAndPassword(cleanEmail, cleanPassword)
                        .addOnSuccessListener { result ->
                            val user = result.user
                            attemptStore.clear(cleanEmail)
                            attemptState = LoginAttemptGuard.reset()
                            scope.launch {
                                val idToken = try {
                                    user?.getIdToken(false)?.await()?.token
                                } catch (_: Exception) {
                                    null
                                }
                                LoginRemoteGate.reportSuccess(cleanEmail, idToken)
                            }
                            isLoading = false
                            if (user != null && !user.isEmailVerified) {
                                unverifiedEmail = user.email ?: cleanEmail
                                showUnverifiedDialog = true
                            } else {
                                onLoginSuccess()
                            }
                        }
                        .addOnFailureListener { exc ->
                            val failEpoch = System.currentTimeMillis()
                            val failElapsed = SystemClock.elapsedRealtime()
                            if (LoginAttemptGuard.isCredentialFailure(exc)) {
                                val updatedLocal = LoginAttemptGuard.recordCredentialFailure(
                                    previous = attemptStore.load(cleanEmail, failEpoch, failElapsed),
                                    nowEpochMs = failEpoch,
                                    nowElapsedMs = failElapsed
                                )
                                attemptStore.save(cleanEmail, updatedLocal)
                                attemptState = updatedLocal
                                nowEpochMs = failEpoch
                                nowElapsedMs = failElapsed
                                errorMessage = LoginAttemptGuard.buildUserErrorMessage(exc, updatedLocal, failEpoch, failElapsed)
                                isLoading = false

                                scope.launch {
                                    val remoteAfter = LoginRemoteGate.reportCredentialFailure(cleanEmail)
                                    if (remoteAfter != null) {
                                        val syncEpoch = System.currentTimeMillis()
                                        val syncElapsed = SystemClock.elapsedRealtime()
                                        val synced = LoginAttemptGuard.mergeRemoteState(
                                            local = attemptStore.load(cleanEmail, syncEpoch, syncElapsed),
                                            remoteFailedCount = remoteAfter.failedCount,
                                            remoteLocked = remoteAfter.locked,
                                            remoteRemainingSeconds = remoteAfter.remainingSeconds,
                                            nowEpochMs = syncEpoch,
                                            nowElapsedMs = syncElapsed
                                        )
                                        attemptStore.save(cleanEmail, synced)
                                        attemptState = synced
                                        nowEpochMs = syncEpoch
                                        nowElapsedMs = syncElapsed
                                        if (synced.isLocked(syncEpoch, syncElapsed)) {
                                            errorMessage = LoginAttemptGuard.buildUserErrorMessage(exc, synced, syncEpoch, syncElapsed)
                                        }
                                    }
                                }
                            } else {
                                // Error de red / conexión: NUNCA descuenta intentos ni bloquea el acceso
                                isLoading = false
                                errorMessage = LoginAttemptGuard.buildUserErrorMessage(
                                    exc,
                                    attemptState,
                                    failEpoch,
                                    failElapsed
                                )
                            }
                        }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = MaterialTheme.shapes.medium,
            enabled = !isLoading && !isLoginLocked
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MedDimens.spaceSm)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(stringResource(R.string.login_signing_in), style = MaterialTheme.typography.labelLarge)
                } else if (isLoginLocked) {
                    Icon(Icons.Rounded.LockClock, contentDescription = null, modifier = Modifier.size(MedDimens.iconSm))
                    Text(
                        stringResource(R.string.login_locked_button, LoginAttemptGuard.formatCountdown(lockRemainingSeconds)),
                        style = MaterialTheme.typography.labelLarge
                    )
                } else {
                    Icon(MedIcons.Login, contentDescription = null, modifier = Modifier.size(MedDimens.iconSm))
                    Text(stringResource(R.string.login_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HorizontalDivider(modifier = Modifier.weight(1f), color = MedTheme.colors.subtleDivider)
            Text(
                text = "  ${stringResource(R.string.common_or)}  ",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(modifier = Modifier.weight(1f), color = MedTheme.colors.subtleDivider)
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedButton(
            onClick = {
                SoundManager.playClick(context)
                googleSignInClient.signOut().addOnCompleteListener {
                    googleLauncher.launch(googleSignInClient.signInIntent)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            enabled = !isLoading
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_google),
                contentDescription = "Google",
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.login_continue_google), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }

        Spacer(modifier = Modifier.height(12.dp))

        MedTextButton(
            text = stringResource(R.string.login_no_account_register),
            icon = MedIcons.PersonAdd,
            onClick = {
                SoundManager.playClick(context)
                onNavigateToRegister()
            }
        )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
    }
}
