package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import coil.request.ImageRequest
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.ChatMediaService
import com.feliz.medfamilia.util.UserAvatarIdentity
import com.feliz.medfamilia.util.UserAvatarMode
import com.google.firebase.auth.FirebaseAuth

@Composable
fun UserAvatar(
    user: User?,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier,
    overrideAvatarType: String? = null,
    overrideAvatarId: String? = null,
    overrideUseDefault: Boolean? = null,
    fallbackUid: String = "",
    fallbackName: String = ""
) {
    val context = LocalContext.current
    val authUser = FirebaseAuth.getInstance().currentUser
    val authUid = authUser?.uid.orEmpty()
    val authDisplayName = authUser?.displayName.orEmpty()
    val authPhotoUrl = authUser?.photoUrl?.toString().orEmpty()

    val identity = remember(
        user?.userId,
        user?.nombre,
        user?.username,
        user?.avatarType,
        user?.avatarId,
        user?.useDefaultAvatar,
        user?.profileImageUrl,
        fallbackUid,
        fallbackName,
        authUid,
        authDisplayName,
        authPhotoUrl,
        overrideAvatarType,
        overrideAvatarId,
        overrideUseDefault
    ) {
        UserAvatarIdentity.resolveAvatarIdentity(
            user = user,
            fallbackUid = fallbackUid,
            fallbackName = fallbackName,
            authUid = authUid,
            authDisplayName = authDisplayName,
            authPhotoUrl = authPhotoUrl,
            overrideAvatarType = overrideAvatarType,
            overrideAvatarId = overrideAvatarId,
            overrideUseDefault = overrideUseDefault
        )
    }

    val presetResId = remember(identity.presetAvatarId) {
        if (identity.presetAvatarId.isNotBlank()) {
            context.resources.getIdentifier(identity.presetAvatarId, "drawable", context.packageName)
        } else 0
    }

    val initialsContent: @Composable () -> Unit = {
        Text(
            text = identity.initials,
            fontSize = (size.value * 0.38f).sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        key(identity.uid, identity.mode, identity.photoUrl, identity.presetAvatarId, identity.initials) {
            when {
                identity.mode == UserAvatarMode.PRESET && presetResId != 0 -> {
                    Image(
                        painter = painterResource(id = presetResId),
                        contentDescription = stringResource(R.string.uav_avatar_cd_fmt, identity.displayName),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                identity.mode == UserAvatarMode.PHOTO && identity.photoUrl.isNotBlank() -> {
                    val loader = remember(context) { ChatMediaService.getImageLoader(context) }
                    val request = remember(identity.uid, identity.photoUrl, identity.cacheKey) {
                        ImageRequest.Builder(context)
                            .data(identity.photoUrl)
                            .apply {
                                if (identity.cacheKey.isNotBlank()) {
                                    memoryCacheKey(identity.cacheKey)
                                    diskCacheKey(identity.cacheKey)
                                }
                            }
                            .crossfade(false)
                            .build()
                    }
                    SubcomposeAsyncImage(
                        model = request,
                        imageLoader = loader,
                        contentDescription = stringResource(R.string.uav_photo_cd_fmt, identity.displayName),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { initialsContent() },
                        error = { initialsContent() }
                    )
                }
                else -> {
                    initialsContent()
                }
            }
        }
    }
}

internal fun extractInitials(fullName: String, username: String): String =
    UserAvatarIdentity.extractInitials(fullName = fullName, username = username)

@Composable
private fun rememberResolvedAvatarIdentity(
    user: User?,
    fallbackUid: String,
    fallbackName: String,
    overrideAvatarType: String?,
    overrideAvatarId: String?,
    overrideUseDefault: Boolean?
): com.feliz.medfamilia.util.ResolvedAvatarIdentity {
    val authUser = FirebaseAuth.getInstance().currentUser
    val authUid = authUser?.uid.orEmpty()
    val authDisplayName = authUser?.displayName.orEmpty()
    val authPhotoUrl = authUser?.photoUrl?.toString().orEmpty()

    return remember(
        user?.userId,
        user?.nombre,
        user?.username,
        user?.avatarType,
        user?.avatarId,
        user?.useDefaultAvatar,
        user?.profileImageUrl,
        fallbackUid,
        fallbackName,
        authUid,
        authDisplayName,
        authPhotoUrl,
        overrideAvatarType,
        overrideAvatarId,
        overrideUseDefault
    ) {
        UserAvatarIdentity.resolveAvatarIdentity(
            user = user,
            fallbackUid = fallbackUid,
            fallbackName = fallbackName,
            authUid = authUid,
            authDisplayName = authDisplayName,
            authPhotoUrl = authPhotoUrl,
            overrideAvatarType = overrideAvatarType,
            overrideAvatarId = overrideAvatarId,
            overrideUseDefault = overrideUseDefault
        )
    }
}

@Composable
private fun UserAvatarZoomMedia(
    identity: com.feliz.medfamilia.util.ResolvedAvatarIdentity,
    presetResId: Int,
    initialsFallback: @Composable () -> Unit
) {
    val context = LocalContext.current
    when {
        identity.mode == UserAvatarMode.PRESET && presetResId != 0 -> {
            Image(
                painter = painterResource(id = presetResId),
                contentDescription = stringResource(R.string.uav_photo_cd_fmt, identity.displayName),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
        identity.mode == UserAvatarMode.PHOTO && identity.photoUrl.isNotBlank() -> {
            val loader = remember(context) { ChatMediaService.getImageLoader(context) }
            val request = remember(identity.uid, identity.photoUrl, identity.cacheKey) {
                ImageRequest.Builder(context)
                    .data(identity.photoUrl)
                    .apply {
                        if (identity.cacheKey.isNotBlank()) {
                            memoryCacheKey(identity.cacheKey)
                            diskCacheKey(identity.cacheKey)
                        }
                    }
                    .crossfade(false)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                imageLoader = loader,
                contentDescription = stringResource(R.string.uav_photo_cd_fmt, identity.displayName),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                loading = { initialsFallback() },
                error = { initialsFallback() }
            )
        }
        else -> {
            initialsFallback()
        }
    }
}

/**
 * Visor a pantalla completa de la foto de perfil del usuario con soporte de
 * pinch-to-zoom (1x–5x), desplazamiento, doble toque, restablecimiento y edición opcional.
 * Reutiliza la misma resolución de identidad y caché de [UserAvatar].
 */
@Composable
fun UserAvatarZoomDialog(
    user: User?,
    onDismiss: () -> Unit,
    onEditPhoto: (() -> Unit)? = null,
    overrideAvatarType: String? = null,
    overrideAvatarId: String? = null,
    overrideUseDefault: Boolean? = null,
    fallbackUid: String = "",
    fallbackName: String = ""
) {
    val context = LocalContext.current
    val identity = rememberResolvedAvatarIdentity(
        user = user,
        fallbackUid = fallbackUid,
        fallbackName = fallbackName,
        overrideAvatarType = overrideAvatarType,
        overrideAvatarId = overrideAvatarId,
        overrideUseDefault = overrideUseDefault
    )

    val presetResId = remember(identity.presetAvatarId) {
        if (identity.presetAvatarId.isNotBlank()) {
            context.resources.getIdentifier(identity.presetAvatarId, "drawable", context.packageName)
        } else 0
    }

    val zoomKey = "${identity.uid}_${identity.mode}_${identity.photoUrl}_${identity.presetAvatarId}"
    var scale by remember(zoomKey) { mutableFloatStateOf(1f) }
    var offsetX by remember(zoomKey) { mutableFloatStateOf(0f) }
    var offsetY by remember(zoomKey) { mutableFloatStateOf(0f) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    val initialsFallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(240.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = identity.initials,
                fontSize = 84.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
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
                .background(Color.Black.copy(alpha = 0.96f))
                .onSizeChanged { viewportSize = it }
                .pointerInput(zoomKey) {
                    detectTapGestures(
                        onTap = {
                            if (scale <= 1.05f) onDismiss()
                        },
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
                .pointerInput(zoomKey) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 5f)
                        scale = nextScale
                        if (nextScale <= 1.01f) {
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            val maxX = (viewportSize.width * (nextScale - 1f)) / 2f
                            val maxY = (viewportSize.height * (nextScale - 1f)) / 2f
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
                    .padding(horizontal = 16.dp, vertical = 72.dp)
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY
                    ),
                contentAlignment = Alignment.Center
            ) {
                UserAvatarZoomMedia(
                    identity = identity,
                    presetResId = presetResId,
                    initialsFallback = initialsFallback
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = identity.displayName.ifBlank { stringResource(R.string.uav_my_profile) },
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (scale > 1.05f) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.65f),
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
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (onEditPhoto != null) {
                        FilledTonalIconButton(
                            onClick = onEditPhoto,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.65f),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.uav_change_cd))
                        }
                    }
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.65f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }
            }

            if (scale <= 1.05f) {
                Text(
                    text = stringResource(R.string.uav_zoom_hint),
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 18.dp)
                )
            }
        }
    }
}

/**
 * Visor centralizado de solo lectura para ampliar la foto, avatar predeterminado
 * o iniciales desde «Perfil público», respetando temas claro y oscuro.
 */
@Composable
fun UserAvatarCenteredZoomDialog(
    user: User?,
    onDismiss: () -> Unit,
    fallbackUid: String = "",
    fallbackName: String = ""
) {
    val context = LocalContext.current
    val identity = rememberResolvedAvatarIdentity(
        user = user,
        fallbackUid = fallbackUid,
        fallbackName = fallbackName,
        overrideAvatarType = null,
        overrideAvatarId = null,
        overrideUseDefault = null
    )

    val presetResId = remember(identity.presetAvatarId) {
        if (identity.presetAvatarId.isNotBlank()) {
            context.resources.getIdentifier(identity.presetAvatarId, "drawable", context.packageName)
        } else 0
    }

    val zoomKey = "${identity.uid}_${identity.mode}_${identity.photoUrl}_${identity.presetAvatarId}"
    var scale by remember(zoomKey) { mutableFloatStateOf(1f) }
    var offsetX by remember(zoomKey) { mutableFloatStateOf(0f) }
    var offsetY by remember(zoomKey) { mutableFloatStateOf(0f) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    val initialsFallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(216.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = identity.initials,
                fontSize = 78.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = identity.displayName.ifBlank { stringResource(R.string.fmp_role_member) },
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
                        FilledTonalIconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_close)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .onSizeChanged { boxSize = it }
                            .pointerInput(zoomKey) {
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
                            .pointerInput(zoomKey) {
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
                            UserAvatarZoomMedia(
                                identity = identity,
                                presetResId = presetResId,
                                initialsFallback = initialsFallback
                            )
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
