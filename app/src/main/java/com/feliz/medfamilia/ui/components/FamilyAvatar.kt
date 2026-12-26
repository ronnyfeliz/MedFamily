package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import com.feliz.medfamilia.ui.theme.MedInk
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.FamilyAvatarPolicy

/**
 * Componente reutilizable de avatar familiar.
 * - Modo IMAGE: carga el avatar HTTPS (DiceBear v9 PNG u otra URL validada) con Coil,
 *   mostrando indicador de carga y cayendo automáticamente a iniciales si falla la red.
 * - Modo INITIALS: genera un avatar degradado consistente con las iniciales del nombre.
 */
@Composable
fun FamilyAvatar(
    familyName: String,
    familyId: String = "",
    avatarMode: String = FamilyAvatarPolicy.MODE_INITIALS,
    avatarUrl: String = "",
    avatarColorHex: String = "",
    size: Dp = 48.dp,
    shape: Shape = CircleShape,
    border: BorderStroke? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mode = FamilyAvatarPolicy.normalizeMode(avatarMode)
    val cleanUrl = avatarUrl.trim()
    val initials = remember(familyName) { FamilyAvatarPolicy.resolveInitials(familyName) }
    val resolvedHex = remember(familyName, familyId, avatarColorHex) {
        FamilyAvatarPolicy.resolveInitialsColorHex(familyName, familyId, avatarColorHex)
    }
    val baseColor = remember(resolvedHex) { parseHexColorSafe(resolvedHex) }
    val darkerColor = remember(baseColor) {
        darkenAvatarColor(baseColor)
    }
    val initialsColor = remember(baseColor, darkerColor) {
        pickAccessibleAvatarForeground(baseColor, darkerColor)
    }
    val fontSize = remember(size) {
        val raw = (size.value * 0.38f).coerceIn(9f, 38f)
        raw.sp
    }

    val initialsFallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(colors = listOf(baseColor, darkerColor))
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = initialsColor,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
        }
    }

    val borderModifier = if (border != null) {
        Modifier.border(border = border, shape = shape)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .then(borderModifier),
        contentAlignment = Alignment.Center
    ) {
        if (mode == FamilyAvatarPolicy.MODE_IMAGE && cleanUrl.isNotBlank()) {
            val request = remember(cleanUrl) {
                ImageRequest.Builder(context)
                    .data(cleanUrl)
                    .crossfade(true)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = familyName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                loading = {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        initialsFallback()
                        CircularProgressIndicator(
                            modifier = Modifier.size((size * 0.42f).coerceIn(14.dp, 28.dp)),
                            strokeWidth = 2.dp,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                },
                error = { initialsFallback() }
            )
        } else {
            initialsFallback()
        }
    }
}

@Composable
fun FamilyAvatar(
    family: Family,
    size: Dp = 48.dp,
    shape: Shape = RoundedCornerShape(16.dp),
    border: BorderStroke? = null,
    modifier: Modifier = Modifier
) {
    val effectiveUrl = FamilyAvatarPolicy.effectivePhotoUrl(family)
    val effectiveMode = if (effectiveUrl.isNotBlank()) {
        FamilyAvatarPolicy.MODE_IMAGE
    } else {
        FamilyAvatarPolicy.MODE_INITIALS
    }
    FamilyAvatar(
        familyName = family.name,
        familyId = family.familyId,
        avatarMode = effectiveMode,
        avatarUrl = effectiveUrl,
        avatarColorHex = family.avatarColorHex,
        size = size,
        shape = shape,
        border = border,
        modifier = modifier
    )
}

/**
 * Ventana centralizada con zoom para visualizar la foto/avatar de la familia.
 * Muestra el icono de lápiz arriba únicamente cuando el usuario tiene permisos de edición.
 */
@Composable
fun FamilyAvatarZoomDialog(
    family: Family,
    onDismiss: () -> Unit,
    onEdit: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val effectiveUrl = FamilyAvatarPolicy.effectivePhotoUrl(family).trim()
    val hasImage = effectiveUrl.isNotBlank()
    val initials = remember(family.name) { FamilyAvatarPolicy.resolveInitials(family.name) }
    val resolvedHex = remember(family.name, family.familyId, family.avatarColorHex) {
        FamilyAvatarPolicy.resolveInitialsColorHex(family.name, family.familyId, family.avatarColorHex)
    }
    val baseColor = remember(resolvedHex) { parseHexColorSafe(resolvedHex) }
    val darkerColor = remember(baseColor) {
        darkenAvatarColor(baseColor)
    }
    val initialsColor = remember(baseColor, darkerColor) {
        pickAccessibleAvatarForeground(baseColor, darkerColor)
    }

    var scale by remember(family.familyId, effectiveUrl) { mutableFloatStateOf(1f) }
    var offsetX by remember(family.familyId, effectiveUrl) { mutableFloatStateOf(0f) }
    var offsetY by remember(family.familyId, effectiveUrl) { mutableFloatStateOf(0f) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    val initialsFallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(colors = listOf(baseColor, darkerColor))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = initialsColor,
                fontSize = 84.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Barra superior con nombre de la familia, reinicio de zoom, lápiz de edición y cerrar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = family.name.ifBlank { stringResource(R.string.fss_family_fallback) },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (scale > 1.05f) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.clickable {
                                    scale = 1f
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.uav_zoom_reset_fmt,
                                        String.format(AppLocaleManager.activeLocale(), "%.1f", scale)
                                    ),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        if (onEdit != null) {
                            FilledTonalIconButton(
                                onClick = onEdit,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = stringResource(R.string.fam_edit_title)
                                )
                            }
                        }
                        FilledTonalIconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_close)
                            )
                        }
                    }

                    // Área cuadrada con zoom táctil y doble toque
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .onSizeChanged { boxSize = it }
                            .pointerInput(family.familyId, effectiveUrl) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (scale > 1.05f) {
                                            scale = 1f
                                            offsetX = 0f
                                            offsetY = 0f
                                        } else {
                                            scale = 2.5f
                                        }
                                    }
                                )
                            }
                            .pointerInput(family.familyId, effectiveUrl) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                    scale = nextScale
                                    if (nextScale <= 1.01f) {
                                        offsetX = 0f
                                        offsetY = 0f
                                    } else {
                                        val maxX = (boxSize.width * (nextScale - 1f)) / 2f
                                        val maxY = (boxSize.height * (nextScale - 1f)) / 2f
                                        offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
                                        offsetY = (offsetY + pan.y).coerceIn(-maxY, maxY)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offsetX,
                                    translationY = offsetY
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (hasImage) {
                                val request = remember(effectiveUrl) {
                                    ImageRequest.Builder(context)
                                        .data(effectiveUrl)
                                        .crossfade(true)
                                        .memoryCachePolicy(CachePolicy.ENABLED)
                                        .diskCachePolicy(CachePolicy.ENABLED)
                                        .build()
                                }
                                SubcomposeAsyncImage(
                                    model = request,
                                    contentDescription = family.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                    loading = {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            initialsFallback()
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(32.dp),
                                                strokeWidth = 2.5.dp,
                                                color = Color.White.copy(alpha = 0.9f)
                                            )
                                        }
                                    },
                                    error = { initialsFallback() }
                                )
                            } else {
                                initialsFallback()
                            }
                        }
                    }

                    if (scale <= 1.05f) {
                        Text(
                            text = stringResource(R.string.uav_zoom_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

internal fun parseHexColorSafe(hex: String, fallback: Color = Color(0xFF1565C0)): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex.trim()))
    }.getOrDefault(fallback)
}

private fun darkenAvatarColor(baseColor: Color): Color = Color(
    red = (baseColor.red * 0.90f).coerceIn(0f, 1f),
    green = (baseColor.green * 0.90f).coerceIn(0f, 1f),
    blue = (baseColor.blue * 0.90f).coerceIn(0f, 1f),
    alpha = 1f
)

private fun avatarContrastRatio(fg: Color, bg: Color): Float {
    val l1 = fg.luminance()
    val l2 = bg.luminance()
    return (maxOf(l1, l2) + 0.05f) / (minOf(l1, l2) + 0.05f)
}

private fun pickAccessibleAvatarForeground(c1: Color, c2: Color): Color {
    val whiteMin = minOf(avatarContrastRatio(Color.White, c1), avatarContrastRatio(Color.White, c2))
    val darkMin = minOf(avatarContrastRatio(MedInk, c1), avatarContrastRatio(MedInk, c2))
    return if (whiteMin >= darkMin) Color.White else MedInk
}
