package com.feliz.medfamilia.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.theme.MedTheme

/**
 * Controlador reutilizable para advertir al usuario antes de abandonar un formulario
 * con cambios sin guardar (Flecha Atrás, botón Atrás de Android, Cancelar o Cerrar).
 */
class UnsavedChangesController(
    private val hasUnsavedChangesProvider: () -> Boolean,
    private val onConfirmExitProvider: () -> Unit
) {
    var showDialog by mutableStateOf(false)
        private set

    var saved by mutableStateOf(false)
        private set

    private var pendingAction: (() -> Unit)? = null

    fun requestExit() {
        requestAction(onConfirmExitProvider)
    }

    fun requestAction(action: () -> Unit) {
        if (saved || !hasUnsavedChangesProvider()) {
            showDialog = false
            pendingAction = null
            action()
        } else if (!showDialog) {
            pendingAction = action
            showDialog = true
        }
    }

    fun dismissDialog() {
        showDialog = false
        pendingAction = null
    }

    fun confirmDiscard() {
        val action = pendingAction ?: onConfirmExitProvider
        showDialog = false
        pendingAction = null
        action()
    }

    fun markSaved() {
        saved = true
        showDialog = false
        pendingAction = null
    }

    fun resetSaved() {
        saved = false
    }
}

@Composable
fun rememberUnsavedChangesGuard(
    hasUnsavedChanges: Boolean,
    onConfirmExit: () -> Unit,
    title: String = "",
    message: String = "",
    continueLabel: String = "",
    discardLabel: String = ""
): UnsavedChangesController {
    val currentDirty by rememberUpdatedState(hasUnsavedChanges)
    val currentExit by rememberUpdatedState(onConfirmExit)
    val controller = remember {
        UnsavedChangesController(
            hasUnsavedChangesProvider = { currentDirty },
            onConfirmExitProvider = { currentExit() }
        )
    }

    BackHandler(enabled = hasUnsavedChanges && !controller.saved) {
        controller.requestExit()
    }

    if (controller.showDialog) {
        DiscardChangesDialog(
            title = title,
            message = message,
            continueLabel = continueLabel,
            discardLabel = discardLabel,
            onContinueEditing = { controller.dismissDialog() },
            onDiscard = { controller.confirmDiscard() }
        )
    }

    return controller
}

@Composable
fun rememberChatUnsavedChangesGuard(
    hasUnsavedChanges: Boolean,
    onConfirmExit: () -> Unit
): UnsavedChangesController = rememberUnsavedChangesGuard(
    hasUnsavedChanges = hasUnsavedChanges,
    onConfirmExit = onConfirmExit,
    title = stringResource(R.string.ucg_title),
    message = stringResource(R.string.ucg_chat_message),
    continueLabel = stringResource(R.string.ucg_continue),
    discardLabel = stringResource(R.string.ucg_discard)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscardChangesDialog(
    onContinueEditing: () -> Unit,
    onDiscard: () -> Unit,
    title: String = "",
    message: String = "",
    continueLabel: String = "",
    discardLabel: String = ""
) {
    val resolvedTitle = title.ifBlank { stringResource(R.string.ucg_title) }
    val resolvedMessage = message.ifBlank { stringResource(R.string.ucg_message) }
    val resolvedContinue = continueLabel.ifBlank { stringResource(R.string.ucg_continue) }
    val resolvedDiscard = discardLabel.ifBlank { stringResource(R.string.ucg_discard) }
    Dialog(
        onDismissRequest = onContinueEditing,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 400.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MedTheme.colors.warningContainer,
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = MedTheme.colors.warning,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Text(
                    text = resolvedTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = resolvedMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onContinueEditing,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        ActionButtonLabel(resolvedContinue, Icons.Default.Edit, iconSize = 16.dp)
                    }
                    Button(
                        onClick = onDiscard,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MedTheme.colors.danger,
                            contentColor = MedTheme.colors.onDanger
                        )
                    ) {
                        ActionButtonLabel(resolvedDiscard, Icons.Default.Close, iconSize = 16.dp)
                    }
                }
            }
        }
    }
}
