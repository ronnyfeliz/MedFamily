package com.feliz.medfamilia.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.InputValidator
import com.feliz.medfamilia.util.PasswordStrength
import com.feliz.medfamilia.util.PasswordStrengthEvaluator
import com.feliz.medfamilia.util.PasswordStrengthReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PasswordStrengthIndicator(
    password: String,
    userContextInputs: List<String> = emptyList(),
    acceptanceValidator: (String) -> String? = InputValidator::validateNewPassword
) {
    if (password.isEmpty()) return

    val context = LocalContext.current
    var report by remember { mutableStateOf<PasswordStrengthReport?>(null) }
    LaunchedEffect(password, userContextInputs) {
        val evaluated = withContext(Dispatchers.Default) {
            PasswordStrengthEvaluator.evaluate(
                context = context,
                password = password,
                userContextInputs = userContextInputs,
                acceptanceValidator = acceptanceValidator
            )
        }
        report = evaluated
    }

    val currentReport = report ?: return
    val strength = currentReport.strength
    val semantic = MedTheme.colors
    val isDark = MedTheme.isDark

    val (targetBarColor, targetLabelColor, targetFraction) = when (strength) {
        PasswordStrength.VERY_WEAK -> Triple(semantic.danger, semantic.danger, 0.20f)
        PasswordStrength.WEAK -> Triple(
            if (isDark) Color(0xFFFB923C) else Color(0xFFEA580C),
            if (isDark) Color(0xFFFDBA74) else Color(0xFFC2410C),
            0.40f
        )
        PasswordStrength.MEDIUM -> Triple(semantic.warning, semantic.warning, 0.60f)
        PasswordStrength.STRONG -> Triple(semantic.brandGreen, semantic.success, 0.80f)
        PasswordStrength.VERY_STRONG -> Triple(semantic.success, semantic.success, 1.0f)
    }

    val strengthIcon = when (strength) {
        PasswordStrength.VERY_WEAK, PasswordStrength.WEAK -> MedIcons.Error
        PasswordStrength.MEDIUM -> MedIcons.Warning
        PasswordStrength.STRONG, PasswordStrength.VERY_STRONG -> MedIcons.CheckCircle
    }

    val barColor by animateColorAsState(
        targetValue = targetBarColor,
        animationSpec = tween(durationMillis = 180),
        label = "passwordStrengthBarColor"
    )
    val labelColor by animateColorAsState(
        targetValue = targetLabelColor,
        animationSpec = tween(durationMillis = 180),
        label = "passwordStrengthLabelColor"
    )
    val fraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 180),
        label = "passwordStrengthFraction"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(9.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(barColor)
                )
            }
            Icon(
                imageVector = strengthIcon,
                contentDescription = null,
                tint = labelColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = PasswordStrengthEvaluator.localizedStrengthLabel(context, strength),
                color = labelColor,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        currentReport.warning?.let { warningText ->
            Text(
                text = warningText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = if (strength == PasswordStrength.VERY_WEAK || strength == PasswordStrength.WEAK) {
                    labelColor
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }

        currentReport.recommendations.forEach { rec ->
            Text(
                text = "• $rec",
                style = MaterialTheme.typography.labelSmall,
                color = if (strength >= PasswordStrength.STRONG) labelColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Text(
            text = currentReport.acceptanceStatusText,
            style = MaterialTheme.typography.labelSmall,
            color = if (currentReport.meetsAcceptancePolicy) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.error
            }
        )
    }
}
