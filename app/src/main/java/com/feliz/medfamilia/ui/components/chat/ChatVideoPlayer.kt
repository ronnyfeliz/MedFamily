package com.feliz.medfamilia.ui.components.chat

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.OnlineVideoPlatform
import com.feliz.medfamilia.data.model.OnlineVideoPreview
import com.feliz.medfamilia.data.model.VideoPlaybackMechanism
import com.feliz.medfamilia.util.ChatOnlineLinkParser
import com.feliz.medfamilia.util.ChatVideoLinkParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Coordinador global de reproducción para garantizar que nunca suenen dos videos al mismo tiempo
 * dentro del chat familiar o entre la vista inline y la ventana ampliada.
 */
object ChatVideoPlaybackCoordinator {
    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    fun claimSession(sessionId: String) {
        _activeSessionId.value = sessionId
    }

    fun releaseSession(sessionId: String) {
        if (_activeSessionId.value == sessionId) {
            _activeSessionId.value = null
        }
    }

    fun stopAll() {
        _activeSessionId.value = null
    }
}

fun openVideoExternalUrl(context: Context, preview: OnlineVideoPreview) {
    val target = preview.canonicalUrl.ifBlank { preview.originalUrl }.trim()
    if (!ChatOnlineLinkParser.isSafeWebUrl(target)) {
        Toast.makeText(context, context.getString(R.string.chat_vid_invalid_https), Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.chat_vid_no_app_found), Toast.LENGTH_SHORT).show()
    }
}

fun formatVideoDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

@OptIn(UnstableApi::class)
private fun createMedFamilyExoPlayer(context: Context): ExoPlayer {
    val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent("MedFamilyApp/1.0.1 (Android)")
        .setConnectTimeoutMs(10_000)
        .setReadTimeoutMs(12_000)
        .setAllowCrossProtocolRedirects(true)
    val mediaSourceFactory = DefaultMediaSourceFactory(context.applicationContext)
        .setDataSourceFactory(httpFactory)
    val audioAttributes = androidx.media3.common.AudioAttributes.Builder()
        .setUsage(androidx.media3.common.C.USAGE_MEDIA)
        .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()
    return ExoPlayer.Builder(context.applicationContext)
        .setMediaSourceFactory(mediaSourceFactory)
        .setAudioAttributes(audioAttributes, true)
        .setHandleAudioBecomingNoisy(true)
        .build()
}

@Composable
fun NativeMedia3VideoPlayer(
    videoUrl: String,
    initialPositionMs: Long = 0L,
    isCompactInline: Boolean,
    isFullscreen: Boolean = false,
    onExpand: ((currentPositionMs: Long) -> Unit)? = null,
    onToggleFullscreen: (() -> Unit)? = null,
    onCloseInline: (() -> Unit)? = null,
    onOpenExternal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isPlaying by remember(videoUrl) { mutableStateOf(false) }
    var isBuffering by remember(videoUrl) { mutableStateOf(true) }
    var isMuted by remember(videoUrl) { mutableStateOf(false) }
    var speedIndex by remember(videoUrl) { mutableIntStateOf(0) }
    val speedOptions = remember { listOf(1.0f, 1.25f, 1.5f, 2.0f) }
    var durationMs by remember(videoUrl) { mutableLongStateOf(0L) }
    var positionMs by remember(videoUrl) { mutableLongStateOf(initialPositionMs.coerceAtLeast(0L)) }
    var isScrubbing by remember(videoUrl) { mutableStateOf(false) }
    var scrubPositionMs by remember(videoUrl) { mutableLongStateOf(0L) }
    var controlsVisible by remember(videoUrl) { mutableStateOf(true) }
    var errorMessage by remember(videoUrl) { mutableStateOf<String?>(null) }
    var retryKey by remember(videoUrl) { mutableIntStateOf(0) }
    var resumePositionOnRetryMs by remember(videoUrl) { mutableLongStateOf(initialPositionMs.coerceAtLeast(0L)) }

    val exoPlayer = remember(videoUrl) { createMedFamilyExoPlayer(context) }

    LaunchedEffect(exoPlayer, videoUrl, retryKey) {
        val validUrl = ChatVideoLinkParser.isSafeDirectVideoUrl(videoUrl) || ChatOnlineLinkParser.isSafeWebUrl(videoUrl)
        if (!validUrl) {
            isBuffering = false
            isPlaying = false
            errorMessage = context.getString(R.string.chat_vid_unsafe_internal)
            return@LaunchedEffect
        }
        isBuffering = true
        errorMessage = null
        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(videoUrl)))
        if (resumePositionOnRetryMs > 0L) exoPlayer.seekTo(resumePositionOnRetryMs)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    errorMessage = null
                } else if (playbackState == Player.STATE_ENDED) {
                    if (durationMs > 0L) positionMs = durationMs
                    controlsVisible = true
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                isPlaying = false
                errorMessage = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                        context.getString(R.string.chat_vid_err_network)
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                        context.getString(R.string.chat_vid_err_not_found)
                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FAILED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
                        context.getString(R.string.chat_vid_err_format)
                    else -> context.getString(R.string.chat_vid_err_generic)
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isPlaying, exoPlayer) {
        while (isPlaying) {
            if (!isScrubbing) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
            }
            delay(400L)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying) {
        if (controlsVisible && isPlaying && !isScrubbing && errorMessage == null) {
            delay(3500L)
            controlsVisible = false
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                controlsVisible = !controlsVisible
            }
    ) {
        if (errorMessage != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = Color(0xFFFCA5A5),
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = errorMessage!!,
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            resumePositionOnRetryMs = positionMs.coerceAtLeast(0L)
                            errorMessage = null
                            isBuffering = true
                            retryKey++
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_retry), style = MaterialTheme.typography.labelSmall)
                    }
                    Button(onClick = onOpenExternal) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.chat_vid_open_external), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    val view = LayoutInflater.from(ctx).inflate(R.layout.view_media3_texture_player, null, false)
                    (view as PlayerView).apply {
                        player = exoPlayer
                        useController = false
                        keepScreenOn = true
                    }
                },
                update = { playerView ->
                    if (playerView.player !== exoPlayer) {
                        playerView.player = exoPlayer
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (isBuffering) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center).size(32.dp),
                    strokeWidth = 2.8.dp
                )
            }

            if (controlsVisible) {
                // Barra superior rápida (cerrar inline / ampliar)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isCompactInline) {
                        TextButton(
                            onClick = {
                                speedIndex = (speedIndex + 1) % speedOptions.size
                                exoPlayer.setPlaybackSpeed(speedOptions[speedIndex])
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            ActionButtonLabel(
                                text = "${speedOptions[speedIndex]}x",
                                icon = Icons.Default.Speed,
                                iconSize = 14.dp,
                                spacing = 3.dp,
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (onExpand != null) {
                        IconButton(
                            onClick = {
                                val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                                exoPlayer.pause()
                                onExpand(resumePos)
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Default.Fullscreen, contentDescription = stringResource(R.string.chat_vid_expand_cd), tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (onToggleFullscreen != null) {
                        IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(30.dp)) {
                            Icon(
                                if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                contentDescription = stringResource(if (isFullscreen) R.string.chat_vid_exit_fullscreen_cd else R.string.chat_vid_fullscreen_cd),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (onCloseInline != null) {
                        IconButton(
                            onClick = {
                                exoPlayer.pause()
                                onCloseInline()
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.chat_vid_stop_cd), tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Controles centrales de reproducción / salto +/-10s
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!isCompactInline && durationMs > 0L) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.58f),
                            modifier = Modifier.size(40.dp).clickable {
                                val nextPos = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                exoPlayer.seekTo(nextPos)
                                positionMs = nextPos
                            }
                        ) {
                            Icon(Icons.Default.Replay10, contentDescription = stringResource(R.string.chat_vid_rewind_10_cd), tint = Color.White, modifier = Modifier.padding(8.dp))
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier.size(if (isCompactInline) 44.dp else 52.dp).clickable {
                            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                exoPlayer.seekTo(0L)
                                exoPlayer.play()
                            } else if (isPlaying) {
                                exoPlayer.pause()
                            } else {
                                exoPlayer.play()
                            }
                        }
                    ) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = stringResource(if (isPlaying) R.string.chat_vid_pause_cd else R.string.action_play),
                            tint = Color.White,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    if (!isCompactInline && durationMs > 0L) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.58f),
                            modifier = Modifier.size(40.dp).clickable {
                                val maxDur = durationMs.coerceAtLeast(0L)
                                val nextPos = (exoPlayer.currentPosition + 10_000L).coerceAtMost(maxDur)
                                exoPlayer.seekTo(nextPos)
                                positionMs = nextPos
                            }
                        ) {
                            Icon(Icons.Default.Forward10, contentDescription = stringResource(R.string.chat_vid_forward_10_cd), tint = Color.White, modifier = Modifier.padding(8.dp))
                        }
                    }
                }

                // Barra inferior de progreso, tiempo y volumen
                val shownPos = if (isScrubbing) scrubPositionMs else positionMs
                val sliderMax = durationMs.coerceAtLeast(1L).toFloat()
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (durationMs > 0L) "${formatVideoDurationMs(shownPos)} / ${formatVideoDurationMs(durationMs)}" else formatVideoDurationMs(shownPos),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = shownPos.toFloat().coerceIn(0f, sliderMax),
                        valueRange = 0f..sliderMax,
                        enabled = durationMs > 0L,
                        onValueChange = { next ->
                            isScrubbing = true
                            scrubPositionMs = next.toLong()
                        },
                        onValueChangeFinished = {
                            exoPlayer.seekTo(scrubPositionMs)
                            positionMs = scrubPositionMs
                            isScrubbing = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.weight(1f).height(28.dp)
                    )
                    IconButton(
                        onClick = {
                            isMuted = !isMuted
                            exoPlayer.volume = if (isMuted) 0f else 1f
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = stringResource(if (isMuted) R.string.chat_vid_unmute_cd else R.string.chat_vid_mute_cd),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

private class MedFamilyEmbedBridge(
    private val onReady: () -> Unit,
    private val onErrorCode: (Int) -> Unit
) {
    @JavascriptInterface
    fun onPlayerReady() {
        onReady()
    }

    @JavascriptInterface
    fun onStateChange(@Suppress("UNUSED_PARAMETER") state: Int) = Unit

    @JavascriptInterface
    fun onPlayerError(code: Int) {
        onErrorCode(code)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OfficialEmbedVideoPlayer(
    preview: OnlineVideoPreview,
    autoplay: Boolean = false,
    onEnterNativeFullscreen: ((View, WebChromeClient.CustomViewCallback?) -> Unit)? = null,
    onExitNativeFullscreen: (() -> Unit)? = null,
    onOpenExternal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val safeEmbed = remember(preview.embedUrl) { ChatVideoLinkParser.isSafeEmbedUrl(preview.embedUrl) }

    var isLoading by remember(preview) { mutableStateOf(true) }
    var embedErrorText by remember(preview) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val htmlPayload = remember(preview.platform, preview.videoId, preview.embedUrl, autoplay, reloadNonce) {
        if (preview.platform == OnlineVideoPlatform.YOUTUBE && preview.videoId.isNotBlank()) {
            ChatVideoLinkParser.buildYoutubeIFrameHtml(preview.videoId, autoplay = autoplay)
        } else {
            ChatVideoLinkParser.buildOfficialEmbedHtml(preview.embedUrl, preview.title)
        }
    }

    LaunchedEffect(isLoading, preview.platform, reloadNonce, safeEmbed) {
        if (isLoading && safeEmbed && preview.platform == OnlineVideoPlatform.YOUTUBE) {
            delay(12_000L)
            if (isLoading && embedErrorText == null) {
                isLoading = false
                embedErrorText = context.getString(R.string.chat_vid_yt_timeout)
            }
        }
    }

    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    wv.evaluateJavascript("if (typeof mfPauseVideo === 'function') mfPauseVideo();", null)
                    wv.onPause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    wv.onResume()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(preview.platform, preview.videoId, preview.embedUrl, reloadNonce) {
        onDispose {
            webViewRef?.apply {
                evaluateJavascript("if (typeof mfPauseVideo === 'function') mfPauseVideo();", null)
                stopLoading()
                loadUrl("about:blank")
                onPause()
                removeJavascriptInterface("MedFamilyBridge")
                destroy()
            }
            webViewRef = null
        }
    }

    Box(modifier = modifier.background(Color.Black)) {
        if (!safeEmbed || embedErrorText != null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = Color(0xFFFCA5A5),
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = embedErrorText
                        ?: stringResource(R.string.chat_vid_external_only),
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (safeEmbed) {
                        OutlinedButton(
                            onClick = {
                                embedErrorText = null
                                isLoading = true
                                reloadNonce++
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_retry), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Button(onClick = onOpenExternal) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.chat_vid_open_in_fmt, preview.platform.displayName), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        } else {
            key(reloadNonce) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = !autoplay
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

                            addJavascriptInterface(
                                MedFamilyEmbedBridge(
                                    onReady = {
                                        post { isLoading = false }
                                    },
                                    onErrorCode = { code ->
                                        post {
                                            isLoading = false
                                            embedErrorText = when (code) {
                                                100 -> context.getString(R.string.chat_vid_yt_unavailable)
                                                101, 150 -> context.getString(R.string.chat_vid_yt_embed_disabled, preview.platform.displayName)
                                                153 -> context.getString(R.string.chat_vid_yt_embed_rejected)
                                                else -> context.getString(R.string.chat_vid_embed_err_code, code)
                                            }
                                        }
                                    }
                                ),
                                "MedFamilyBridge"
                            )

                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (preview.platform != OnlineVideoPlatform.YOUTUBE) {
                                        isLoading = false
                                    }
                                }

                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val reqUrl = request?.url?.toString().orEmpty()
                                    if (request?.isForMainFrame == true) {
                                        if (reqUrl.startsWith(ChatVideoLinkParser.EMBED_ORIGIN) ||
                                            ChatVideoLinkParser.isSafeEmbedUrl(reqUrl)
                                        ) {
                                            return false
                                        }
                                        // Evita convertir el WebView en un navegador completo: abre enlaces externos fuera
                                        if (ChatOnlineLinkParser.isSafeWebUrl(reqUrl)) {
                                            runCatching {
                                                ctx.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(reqUrl))
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }
                                        }
                                        return true
                                    }
                                    return !ChatOnlineLinkParser.isSafeWebUrl(reqUrl)
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        isLoading = false
                                        embedErrorText = context.getString(R.string.chat_vid_embed_load_failed)
                                    }
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    if (view != null && onEnterNativeFullscreen != null) {
                                        onEnterNativeFullscreen(view, callback)
                                    } else {
                                        callback?.onCustomViewHidden()
                                    }
                                }

                                override fun onHideCustomView() {
                                    onExitNativeFullscreen?.invoke()
                                }
                            }

                            webViewRef = this
                            loadDataWithBaseURL(
                                ChatVideoLinkParser.EMBED_ORIGIN,
                                htmlPayload,
                                "text/html",
                                "utf-8",
                                null
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (isLoading) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center).size(30.dp),
                    strokeWidth = 2.6.dp
                )
            }
        }
    }
}

@Composable
fun OnlineVideoPlayerDialog(
    preview: OnlineVideoPreview,
    initialPositionMs: Long = 0L,
    onJumpToMessage: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val mechanism = remember(preview) { ChatVideoLinkParser.resolvePlaybackMechanism(preview) }
    val sessionId = remember(preview) { "modal_${preview.canonicalUrl.ifBlank { preview.originalUrl }}" }
    var isFullscreen by remember { mutableStateOf(false) }
    var nativeWebFullscreenView by remember { mutableStateOf<View?>(null) }
    var nativeWebFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    DisposableEffect(sessionId) {
        ChatVideoPlaybackCoordinator.claimSession(sessionId)
        onDispose {
            nativeWebFullscreenCallback?.onCustomViewHidden()
            nativeWebFullscreenView = null
            ChatVideoPlaybackCoordinator.releaseSession(sessionId)
        }
    }

    // Control de barras del sistema en modo pantalla completa
    val view = LocalView.current
    DisposableEffect(isFullscreen || nativeWebFullscreenView != null, view) {
        val activeFull = isFullscreen || nativeWebFullscreenView != null
        val activity = context.findActivityOrNull()
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            if (activeFull) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (window != null) {
                WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val closeAll = {
        nativeWebFullscreenCallback?.onCustomViewHidden()
        nativeWebFullscreenView = null
        ChatVideoPlaybackCoordinator.releaseSession(sessionId)
        onDismiss()
    }

    if (nativeWebFullscreenView != null) {
        Dialog(
            onDismissRequest = {
                nativeWebFullscreenCallback?.onCustomViewHidden()
                nativeWebFullscreenView = null
            },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    factory = {
                        FrameLayout(it).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            (nativeWebFullscreenView?.parent as? ViewGroup)?.removeView(nativeWebFullscreenView)
                            addView(nativeWebFullscreenView)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = {
                        nativeWebFullscreenCallback?.onCustomViewHidden()
                        nativeWebFullscreenView = null
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(Icons.Default.FullscreenExit, contentDescription = stringResource(R.string.chat_vid_exit_fullscreen_cd), tint = Color.White)
                }
            }
        }
    }

    val currentActivity = remember(context) { context.findActivityOrNull() }
    val originalOrientation = remember(currentActivity) {
        currentActivity?.requestedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    LaunchedEffect(isFullscreen, currentActivity) {
        currentActivity?.requestedOrientation = if (isFullscreen) {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            originalOrientation
        }
    }
    DisposableEffect(currentActivity) {
        onDispose {
            currentActivity?.requestedOrientation = originalOrientation
        }
    }

    val sharedPlayerContent = remember(preview.platform, preview.videoId, preview.canonicalUrl, preview.embedUrl, mechanism) {
        movableContentOf<Boolean> { fs ->
            when (mechanism) {
                VideoPlaybackMechanism.NATIVE_EXOPLAYER -> {
                    NativeMedia3VideoPlayer(
                        videoUrl = preview.canonicalUrl.ifBlank { preview.originalUrl },
                        initialPositionMs = initialPositionMs,
                        isCompactInline = false,
                        isFullscreen = fs,
                        onToggleFullscreen = { isFullscreen = !isFullscreen },
                        onOpenExternal = { openVideoExternalUrl(context, preview) },
                        modifier = if (fs) Modifier.fillMaxSize()
                        else Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))
                    )
                }
                VideoPlaybackMechanism.OFFICIAL_IFRAME_EMBED -> {
                    OfficialEmbedVideoPlayer(
                        preview = preview,
                        autoplay = true,
                        onEnterNativeFullscreen = { fsView, cb ->
                            nativeWebFullscreenView = fsView
                            nativeWebFullscreenCallback = cb
                        },
                        onExitNativeFullscreen = {
                            nativeWebFullscreenView = null
                            nativeWebFullscreenCallback = null
                        },
                        onOpenExternal = { openVideoExternalUrl(context, preview) },
                        modifier = if (fs) Modifier.fillMaxSize()
                        else Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))
                    )
                }
                VideoPlaybackMechanism.EXTERNAL_ONLY -> Unit
            }
        }
    }

    Dialog(
        onDismissRequest = closeAll,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = !isFullscreen
        )
    ) {
        if (isFullscreen) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                sharedPlayerContent(true)
                if (mechanism == VideoPlaybackMechanism.OFFICIAL_IFRAME_EMBED) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.65f)) {
                            IconButton(onClick = { isFullscreen = false }) {
                                Icon(Icons.Default.FullscreenExit, contentDescription = stringResource(R.string.chat_vid_exit_fullscreen_cd), tint = Color.White)
                            }
                        }
                        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.65f)) {
                            IconButton(onClick = closeAll) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = Color.White)
                            }
                        }
                    }
                }
            }
        } else {
            Card(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().padding(14.dp)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.PlayCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                val badge = buildString {
                                    append(preview.platform.displayName)
                                    if (preview.formatLabel.isNotBlank()) append(" · ${preview.formatLabel}")
                                }
                                Text(
                                    badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    preview.title.ifBlank { stringResource(R.string.chat_vid_shared_fallback) },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (mechanism != VideoPlaybackMechanism.EXTERNAL_ONLY) {
                            IconButton(onClick = { isFullscreen = true }) {
                                Icon(Icons.Default.Fullscreen, contentDescription = stringResource(R.string.chat_vid_fullscreen_cd))
                            }
                        }
                        IconButton(onClick = closeAll) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.chat_vid_close_player_cd))
                        }
                    }

                    if (mechanism != VideoPlaybackMechanism.EXTERNAL_ONLY) {
                        sharedPlayerContent(false)
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                                Column(
                                    Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        stringResource(R.string.chat_vid_platform_restricted_fmt, preview.platform.displayName),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onJumpToMessage != null) {
                            OutlinedButton(
                                onClick = {
                                    closeAll()
                                    onJumpToMessage()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                ActionButtonLabel(stringResource(R.string.chat_star_jump_btn), Icons.AutoMirrored.Filled.Chat)
                            }
                        }
                        Button(
                            onClick = { openVideoExternalUrl(context, preview) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.chat_vid_open_in_fmt, preview.platform.displayName),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}
