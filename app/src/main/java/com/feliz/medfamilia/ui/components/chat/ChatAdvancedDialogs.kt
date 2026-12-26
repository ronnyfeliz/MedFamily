package com.feliz.medfamilia.ui.components.chat

import android.annotation.SuppressLint
import com.feliz.medfamilia.ui.components.FamilyAvatar
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Wallpaper
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.rememberChatUnsavedChangesGuard
import com.feliz.medfamilia.util.ChatWallpaperSelection
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatUserPrefs
import com.feliz.medfamilia.data.model.ChatWallpaperType
import com.feliz.medfamilia.data.model.FamilyChatThreadSummary
import com.feliz.medfamilia.data.model.OnlineVideoPreview
import com.feliz.medfamilia.util.ChatMediaService
import com.feliz.medfamilia.util.ChatOnlineLinkParser
import com.feliz.medfamilia.util.ChatPolicies
import com.feliz.medfamilia.util.ChatVideoLinkParser
import com.feliz.medfamilia.util.ChatWallpaperCatalog
import com.feliz.medfamilia.util.ChatWallpaperOption
import com.feliz.medfamilia.util.ChatWallpaperRemoteService
import com.feliz.medfamilia.util.GradientDirection
import com.feliz.medfamilia.util.LocalWallpaperSection
import com.feliz.medfamilia.util.WallpaperStyleCategory
import kotlinx.coroutines.launch

@Composable
fun ChatWallpaperCanvasLayer(
    option: ChatWallpaperOption?,
    modifier: Modifier = Modifier,
    isThumbnail: Boolean = false
) {
    if (option == null) return

    Box(modifier = modifier) {
        when (option.type) {
            ChatWallpaperType.SOLID_COLOR -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(option.colors.firstOrNull() ?: 0xFFFFFFFF))
                )
            }

            ChatWallpaperType.GRADIENT -> {
                val colorList = option.colors.map { Color(it) }.let {
                    if (it.size >= 2) it else it + it
                }
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val brush = when (option.gradientDirection) {
                                GradientDirection.VERTICAL -> Brush.verticalGradient(colorList)
                                GradientDirection.HORIZONTAL -> Brush.horizontalGradient(colorList)
                                GradientDirection.DIAGONAL -> Brush.linearGradient(
                                    colors = colorList,
                                    start = Offset.Zero,
                                    end = Offset(size.width, size.height)
                                )
                            }
                            onDrawBehind { drawRect(brush = brush) }
                        }
                )
            }

            ChatWallpaperType.PRESET_IMAGE -> {
                val bgColors = option.colors.map { Color(it) }.let {
                    if (it.size >= 2) it else it + it
                }
                val accent = Color(option.accentPatternColor)
                val stepScale = if (isThumbnail) 0.55f else 1f
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val bgBrush = Brush.verticalGradient(bgColors)
                            onDrawBehind {
                                drawRect(brush = bgBrush)
                                when (option.patternKind) {
                                    "medical" -> {
                                        val step = (76.dp * stepScale).toPx().coerceAtLeast(18f)
                                        val barW = (14.dp * stepScale).toPx()
                                        val barT = (4.dp * stepScale).toPx()
                                        var y = step / 2f
                                        var row = 0
                                        while (y < size.height + step) {
                                            var x = if (row % 2 == 0) step / 2f else step
                                            while (x < size.width + step) {
                                                drawRect(
                                                    color = accent.copy(alpha = 0.085f),
                                                    topLeft = Offset(x - barW / 2f, y - barT / 2f),
                                                    size = Size(barW, barT)
                                                )
                                                drawRect(
                                                    color = accent.copy(alpha = 0.085f),
                                                    topLeft = Offset(x - barT / 2f, y - barW / 2f),
                                                    size = Size(barT, barW)
                                                )
                                                x += step
                                            }
                                            y += step
                                            row++
                                        }
                                    }

                                    "nature", "cherry_blossom" -> {
                                        val step = (88.dp * stepScale).toPx().coerceAtLeast(20f)
                                        val rx = (18.dp * stepScale).toPx()
                                        val ry = (9.dp * stepScale).toPx()
                                        var y = step / 2f
                                        var row = 0
                                        while (y < size.height + step) {
                                            var x = if (row % 2 == 0) step / 2f else step * 0.9f
                                            while (x < size.width + step) {
                                                drawOval(
                                                    color = accent.copy(alpha = 0.09f),
                                                    topLeft = Offset(x - rx / 2f, y - ry / 2f),
                                                    size = Size(rx, ry)
                                                )
                                                x += step
                                            }
                                            y += step * 0.85f
                                            row++
                                        }
                                    }

                                    "forest_mist" -> {
                                        val ridge1 = Path().apply {
                                            moveTo(0f, size.height * 0.56f)
                                            cubicTo(size.width * 0.3f, size.height * 0.48f, size.width * 0.65f, size.height * 0.62f, size.width, size.height * 0.52f)
                                            lineTo(size.width, size.height)
                                            lineTo(0f, size.height)
                                            close()
                                        }
                                        val ridge2 = Path().apply {
                                            moveTo(0f, size.height * 0.72f)
                                            cubicTo(size.width * 0.35f, size.height * 0.80f, size.width * 0.72f, size.height * 0.66f, size.width, size.height * 0.75f)
                                            lineTo(size.width, size.height)
                                            lineTo(0f, size.height)
                                            close()
                                        }
                                        drawPath(ridge1, color = accent.copy(alpha = 0.09f))
                                        drawPath(ridge2, color = accent.copy(alpha = 0.14f))
                                    }

                                    "bamboo" -> {
                                        val spacing = (56.dp * stepScale).toPx().coerceAtLeast(14f)
                                        val strokeW = (4.dp * stepScale).toPx()
                                        var x = spacing * 0.6f
                                        var col = 0
                                        while (x < size.width) {
                                            drawLine(
                                                color = accent.copy(alpha = if (col % 2 == 0) 0.09f else 0.055f),
                                                start = Offset(x, 0f),
                                                end = Offset(x, size.height),
                                                strokeWidth = strokeW
                                            )
                                            x += spacing
                                            col++
                                        }
                                    }

                                    "landscape" -> {
                                        drawCircle(
                                            color = accent.copy(alpha = 0.09f),
                                            radius = (52.dp * stepScale).toPx(),
                                            center = Offset(size.width * 0.78f, size.height * 0.24f)
                                        )
                                        val mountain1 = Path().apply {
                                            moveTo(0f, size.height * 0.78f)
                                            lineTo(size.width * 0.28f, size.height * 0.54f)
                                            lineTo(size.width * 0.58f, size.height * 0.75f)
                                            lineTo(size.width * 0.84f, size.height * 0.57f)
                                            lineTo(size.width, size.height * 0.72f)
                                            lineTo(size.width, size.height)
                                            lineTo(0f, size.height)
                                            close()
                                        }
                                        drawPath(mountain1, color = accent.copy(alpha = 0.12f))
                                    }

                                    "aurora" -> {
                                        val ribbon = Path().apply {
                                            moveTo(0f, size.height * 0.28f)
                                            cubicTo(size.width * 0.3f, size.height * 0.14f, size.width * 0.7f, size.height * 0.42f, size.width, size.height * 0.22f)
                                            lineTo(size.width, size.height * 0.50f)
                                            cubicTo(size.width * 0.65f, size.height * 0.62f, size.width * 0.35f, size.height * 0.38f, 0f, size.height * 0.54f)
                                            close()
                                        }
                                        drawPath(ribbon, color = accent.copy(alpha = 0.14f))
                                        val hill = Path().apply {
                                            moveTo(0f, size.height * 0.82f)
                                            lineTo(size.width * 0.4f, size.height * 0.69f)
                                            lineTo(size.width, size.height * 0.85f)
                                            lineTo(size.width, size.height)
                                            lineTo(0f, size.height)
                                            close()
                                        }
                                        drawPath(hill, color = Color.Black.copy(alpha = 0.25f))
                                    }

                                    "dunes", "ocean_horizon" -> {
                                        drawCircle(
                                            color = accent.copy(alpha = 0.12f),
                                            radius = (34.dp * stepScale).toPx(),
                                            center = Offset(size.width * 0.28f, size.height * 0.26f)
                                        )
                                        val wave1 = Path().apply {
                                            moveTo(0f, size.height * 0.62f)
                                            cubicTo(size.width * 0.35f, size.height * 0.52f, size.width * 0.7f, size.height * 0.72f, size.width, size.height * 0.60f)
                                            lineTo(size.width, size.height)
                                            lineTo(0f, size.height)
                                            close()
                                        }
                                        val wave2 = Path().apply {
                                            moveTo(0f, size.height * 0.78f)
                                            cubicTo(size.width * 0.4f, size.height * 0.86f, size.width * 0.75f, size.height * 0.70f, size.width, size.height * 0.80f)
                                            lineTo(size.width, size.height)
                                            lineTo(0f, size.height)
                                            close()
                                        }
                                        drawPath(wave1, color = accent.copy(alpha = 0.085f))
                                        drawPath(wave2, color = accent.copy(alpha = 0.13f))
                                    }

                                    "starry_valley" -> {
                                        val step = (46.dp * stepScale).toPx().coerceAtLeast(14f)
                                        var y = step * 0.4f
                                        var row = 0
                                        while (y < size.height * 0.7f) {
                                            var x = if (row % 2 == 0) step * 0.4f else step * 0.9f
                                            while (x < size.width) {
                                                drawCircle(accent.copy(alpha = 0.22f), radius = (1.6.dp * stepScale).toPx(), center = Offset(x, y))
                                                x += step
                                            }
                                            y += step
                                            row++
                                        }
                                        val valley = Path().apply {
                                            moveTo(0f, size.height * 0.74f)
                                            lineTo(size.width * 0.45f, size.height * 0.86f)
                                            lineTo(size.width, size.height * 0.70f)
                                            lineTo(size.width, size.height)
                                            lineTo(0f, size.height)
                                            close()
                                        }
                                        drawPath(valley, color = Color.Black.copy(alpha = 0.28f))
                                    }

                                    "waves" -> {
                                        val ribbon1 = Path().apply {
                                            moveTo(0f, size.height * 0.3f)
                                            cubicTo(size.width * 0.35f, size.height * 0.22f, size.width * 0.65f, size.height * 0.40f, size.width, size.height * 0.32f)
                                            lineTo(size.width, size.height * 0.58f)
                                            lineTo(0f, size.height * 0.52f)
                                            close()
                                        }
                                        drawPath(ribbon1, color = accent.copy(alpha = 0.08f))
                                        val ribbon2 = Path().apply {
                                            moveTo(0f, size.height * 0.72f)
                                            cubicTo(size.width * 0.4f, size.height * 0.64f, size.width * 0.7f, size.height * 0.84f, size.width, size.height * 0.74f)
                                            lineTo(size.width, size.height)
                                            lineTo(0f, size.height)
                                            close()
                                        }
                                        drawPath(ribbon2, color = accent.copy(alpha = 0.10f))
                                    }

                                    "blobs", "bokeh" -> {
                                        drawCircle(accent.copy(alpha = 0.09f), radius = size.minDimension * 0.28f, center = Offset(size.width * 0.22f, size.height * 0.25f))
                                        drawCircle(accent.copy(alpha = 0.07f), radius = size.minDimension * 0.34f, center = Offset(size.width * 0.82f, size.height * 0.48f))
                                        drawCircle(accent.copy(alpha = 0.10f), radius = size.minDimension * 0.24f, center = Offset(size.width * 0.35f, size.height * 0.80f))
                                    }

                                    "bauhaus", "prism" -> {
                                        drawRect(accent.copy(alpha = 0.08f), topLeft = Offset(0f, 0f), size = Size(size.width * 0.45f, size.height * 0.35f))
                                        drawCircle(accent.copy(alpha = 0.11f), radius = size.minDimension * 0.25f, center = Offset(size.width * 0.72f, size.height * 0.32f))
                                        val tri = Path().apply {
                                            moveTo(size.width * 0.15f, size.height)
                                            lineTo(size.width * 0.65f, size.height * 0.55f)
                                            lineTo(size.width, size.height)
                                            close()
                                        }
                                        drawPath(tri, color = accent.copy(alpha = 0.09f))
                                    }

                                    "arcs", "zen_ripples" -> {
                                        val cx = size.width * 0.5f
                                        val cy = size.height * 0.52f
                                        val strokeW = (1.5.dp * stepScale).toPx().coerceAtLeast(1f)
                                        listOf(0.18f, 0.32f, 0.46f, 0.62f).forEach { factor ->
                                            drawCircle(
                                                color = accent.copy(alpha = 0.12f),
                                                radius = size.minDimension * factor,
                                                center = Offset(cx, cy),
                                                style = Stroke(width = strokeW)
                                            )
                                        }
                                    }

                                    "nordic_lines" -> {
                                        val step = (36.dp * stepScale).toPx().coerceAtLeast(12f)
                                        val strokeW = (1.dp * stepScale).toPx().coerceAtLeast(1f)
                                        var x = -size.height
                                        while (x < size.width + size.height) {
                                            drawLine(accent.copy(alpha = 0.09f), Offset(x, 0f), Offset(x + size.height, size.height), strokeWidth = strokeW)
                                            x += step
                                        }
                                    }

                                    "fine_grid" -> {
                                        val step = (30.dp * stepScale).toPx().coerceAtLeast(10f)
                                        val strokeW = 1.dp.toPx().coerceAtLeast(0.8f)
                                        var x = step
                                        while (x < size.width) {
                                            drawLine(accent.copy(alpha = 0.10f), Offset(x, 0f), Offset(x, size.height), strokeWidth = strokeW)
                                            x += step
                                        }
                                        var y = step
                                        while (y < size.height) {
                                            drawLine(accent.copy(alpha = 0.10f), Offset(0f, y), Offset(size.width, y), strokeWidth = strokeW)
                                            y += step
                                        }
                                    }

                                    "terrazzo" -> {
                                        val step = (64.dp * stepScale).toPx().coerceAtLeast(16f)
                                        var y = step * 0.35f
                                        var row = 0
                                        while (y < size.height) {
                                            var x = if (row % 2 == 0) step * 0.3f else step * 0.7f
                                            while (x < size.width) {
                                                drawCircle(accent.copy(alpha = 0.11f), radius = (4.5.dp * stepScale).toPx(), center = Offset(x, y))
                                                drawRect(
                                                    color = accent.copy(alpha = 0.08f),
                                                    topLeft = Offset(x + (14.dp * stepScale).toPx(), y + (8.dp * stepScale).toPx()),
                                                    size = Size((7.dp * stepScale).toPx(), (5.dp * stepScale).toPx())
                                                )
                                                x += step
                                            }
                                            y += step * 0.8f
                                            row++
                                        }
                                    }

                                    "honeycomb", "origami", "diamonds" -> {
                                        val step = (44.dp * stepScale).toPx().coerceAtLeast(14f)
                                        val strokeW = (1.2.dp * stepScale).toPx().coerceAtLeast(0.9f)
                                        var y = 0f
                                        var row = 0
                                        while (y < size.height + step) {
                                            var x = if (row % 2 == 0) 0f else step / 2f
                                            while (x < size.width + step) {
                                                val p = Path().apply {
                                                    moveTo(x + step / 2f, y)
                                                    lineTo(x + step, y + step / 2f)
                                                    lineTo(x + step / 2f, y + step)
                                                    lineTo(x, y + step / 2f)
                                                    close()
                                                }
                                                drawPath(p, color = accent.copy(alpha = 0.11f), style = Stroke(width = strokeW))
                                                x += step
                                            }
                                            y += step * 0.75f
                                            row++
                                        }
                                    }

                                    "circuit" -> {
                                        val step = (52.dp * stepScale).toPx().coerceAtLeast(16f)
                                        val strokeW = (1.3.dp * stepScale).toPx().coerceAtLeast(1f)
                                        var y = step / 2f
                                        var row = 0
                                        while (y < size.height) {
                                            val startX = if (row % 2 == 0) 0f else step * 0.4f
                                            val endX = size.width * if (row % 2 == 0) 0.78f else 1f
                                            drawLine(accent.copy(alpha = 0.14f), Offset(startX, y), Offset(endX, y), strokeWidth = strokeW)
                                            drawCircle(accent.copy(alpha = 0.22f), radius = (3.dp * stepScale).toPx(), center = Offset(endX.coerceAtMost(size.width - 8f), y))
                                            y += step
                                            row++
                                        }
                                    }

                                    "neural_mesh" -> {
                                        val pts = listOf(
                                            Offset(0.15f * size.width, 0.20f * size.height),
                                            Offset(0.55f * size.width, 0.15f * size.height),
                                            Offset(0.85f * size.width, 0.35f * size.height),
                                            Offset(0.30f * size.width, 0.50f * size.height),
                                            Offset(0.72f * size.width, 0.65f * size.height),
                                            Offset(0.20f * size.width, 0.82f * size.height),
                                            Offset(0.82f * size.width, 0.88f * size.height)
                                        )
                                        val strokeW = (1.dp * stepScale).toPx().coerceAtLeast(0.8f)
                                        for (i in 0 until pts.size - 1) {
                                            drawLine(accent.copy(alpha = 0.14f), pts[i], pts[i + 1], strokeWidth = strokeW)
                                        }
                                        drawLine(accent.copy(alpha = 0.12f), pts[0], pts[3], strokeWidth = strokeW)
                                        drawLine(accent.copy(alpha = 0.12f), pts[1], pts[4], strokeWidth = strokeW)
                                        pts.forEach { p ->
                                            drawCircle(accent.copy(alpha = 0.22f), radius = (3.5.dp * stepScale).toPx(), center = p)
                                        }
                                    }

                                    "minimal" -> {
                                        val step = (36.dp * stepScale).toPx().coerceAtLeast(12f)
                                        var y = step / 2f
                                        while (y < size.height) {
                                            var x = step / 2f
                                            while (x < size.width) {
                                                drawCircle(
                                                    color = accent.copy(alpha = 0.14f),
                                                    radius = (1.6.dp * stepScale).toPx(),
                                                    center = Offset(x, y)
                                                )
                                                x += step
                                            }
                                            y += step
                                        }
                                    }

                                    "family" -> {
                                        val step = (88.dp * stepScale).toPx().coerceAtLeast(22f)
                                        var y = step / 2f
                                        var r = 0
                                        while (y < size.height + step) {
                                            var x = if (r % 2 == 0) step / 2f else step
                                            while (x < size.width + step) {
                                                drawCircle(accent.copy(alpha = 0.08f), radius = (12.dp * stepScale).toPx(), center = Offset(x, y))
                                                drawCircle(accent.copy(alpha = 0.10f), radius = (4.dp * stepScale).toPx(), center = Offset(x, y))
                                                x += step
                                            }
                                            y += step
                                            r++
                                        }
                                    }
                                }
                            }
                        }
                )
            }

            ChatWallpaperType.REMOTE_IMAGE -> {
                val context = LocalContext.current
                val targetUrl = remember(option.remoteImageUrl, option.remoteThumbnailUrl, isThumbnail) {
                    val candidate = if (isThumbnail) {
                        option.remoteThumbnailUrl.ifBlank { option.remoteImageUrl }
                    } else {
                        option.remoteImageUrl
                    }
                    candidate.takeIf { ChatOnlineLinkParser.isSafeWebUrl(it) }.orEmpty()
                }
                if (targetUrl.isNotBlank()) {
                    val loader = remember(context) { ChatMediaService.getImageLoader(context) }
                    val request = remember(targetUrl, isThumbnail) {
                        ImageRequest.Builder(context)
                            .data(targetUrl)
                            .addHeader("User-Agent", "MedFamilyApp/1.1 (Android; Contact: innovatech.1801@gmail.com)")
                            .allowRgb565(true)
                            .size(if (isThumbnail) 360 else 1080, if (isThumbnail) 480 else 1920)
                            .precision(Precision.INEXACT)
                            .crossfade(true)
                            .build()
                    }
                    SubcomposeAsyncImage(
                        model = request,
                        imageLoader = loader,
                        contentDescription = option.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = {
                            Box(
                                Modifier.fillMaxSize().background(Color(0xFF1E293B)),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(if (isThumbnail) 16.dp else 26.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF93C5FD)
                                )
                            }
                        },
                        error = {
                            Box(
                                Modifier.fillMaxSize().background(Color(0xFF0F172A)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isThumbnail) {
                                    Icon(
                                        Icons.Default.CloudOff,
                                        contentDescription = stringResource(R.string.chat_wp_offline_cd),
                                        tint = Color.White.copy(alpha = 0.55f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    )
                    // Velo sutil de contraste para garantizar lectura clara de burbujas de chat
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = if (isThumbnail) 0.14f else 0.24f))
                    )
                } else {
                    Box(Modifier.fillMaxSize().background(Color(0xFF0F172A)))
                }
            }

            ChatWallpaperType.DEFAULT -> Unit
        }
    }
}

@Composable
fun ChatWallpaperPickerDialog(
    currentPrefs: ChatUserPrefs,
    onApplyWallpaper: (ChatWallpaperType, String, ChatWallpaperOption?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initialSelected = remember(currentPrefs) {
        ChatWallpaperCatalog.resolveForPrefs(currentPrefs)
    }
    var sourceTab by remember {
        mutableIntStateOf(if (initialSelected?.type == ChatWallpaperType.REMOTE_IMAGE) 1 else 0)
    } // 0 = Locales (Colores sólidos, Degradados, Imágenes predeterminadas), 1 = En línea (API)
    var localSection by remember {
        mutableStateOf(
            when (initialSelected?.type) {
                ChatWallpaperType.SOLID_COLOR -> LocalWallpaperSection.SOLID_COLORS
                ChatWallpaperType.GRADIENT -> LocalWallpaperSection.GRADIENTS
                ChatWallpaperType.PRESET_IMAGE -> LocalWallpaperSection.PRESET_IMAGES
                else -> LocalWallpaperSection.ALL
            }
        )
    }
    var selectedImageStyle by remember {
        mutableStateOf<WallpaperStyleCategory?>(null)
    }
    var localSearchQuery by remember { mutableStateOf("") }
    var onlineSearchQuery by remember { mutableStateOf("") }
    var onlineActiveCategory by remember { mutableStateOf(WallpaperStyleCategory.NATURE) }
    var selectedOption by remember { mutableStateOf(initialSelected) }
    val initialWallpaperKey = remember { ChatWallpaperSelection.keyFor(initialSelected) }
    val hasWallpaperChanges = ChatWallpaperSelection.keyFor(selectedOption) != initialWallpaperKey
    val wallpaperGuard = rememberChatUnsavedChangesGuard(
        hasUnsavedChanges = hasWallpaperChanges,
        onConfirmExit = onDismiss
    )

    var remoteItems by remember { mutableStateOf<List<ChatWallpaperOption>>(emptyList()) }
    var remotePage by remember { mutableIntStateOf(1) }
    var remoteHasMore by remember { mutableStateOf(false) }
    var isLoadingRemote by remember { mutableStateOf(false) }
    var isLoadingMoreRemote by remember { mutableStateOf(false) }
    var remoteError by remember { mutableStateOf<String?>(null) }
    var remoteNotice by remember { mutableStateOf<String?>(null) }
    var remoteProvider by remember { mutableStateOf("") }
    val remoteGridState = rememberLazyGridState()

    val localFilteredItems = remember(localSection, selectedImageStyle, localSearchQuery) {
        ChatWallpaperCatalog.searchLocalBySection(
            section = localSection,
            imageStyle = if (localSection == LocalWallpaperSection.PRESET_IMAGES) selectedImageStyle else null,
            query = localSearchQuery
        )
    }
    val localSolidGrouped = remember(localFilteredItems, localSection) {
        if (localSection == LocalWallpaperSection.ALL) {
            localFilteredItems.filter { it.type == ChatWallpaperType.SOLID_COLOR }
        } else emptyList()
    }
    val localGradientGrouped = remember(localFilteredItems, localSection) {
        if (localSection == LocalWallpaperSection.ALL) {
            localFilteredItems.filter { it.type == ChatWallpaperType.GRADIENT }
        } else emptyList()
    }
    val localPresetGrouped = remember(localFilteredItems, localSection) {
        if (localSection == LocalWallpaperSection.ALL) {
            localFilteredItems.filter { it.type == ChatWallpaperType.PRESET_IMAGE }
        } else emptyList()
    }

    fun loadOnlinePage(pageToLoad: Int, reset: Boolean, forceRefresh: Boolean = false) {
        scope.launch {
            if (reset) {
                isLoadingRemote = true
                remoteError = null
                remoteNotice = null
            } else {
                if (isLoadingMoreRemote || isLoadingRemote || !remoteHasMore) return@launch
                isLoadingMoreRemote = true
            }

            val res = ChatWallpaperRemoteService.fetchWallpapersPage(
                context = context,
                category = onlineActiveCategory,
                query = onlineSearchQuery,
                page = pageToLoad,
                forceRefresh = forceRefresh
            )
            res.onSuccess { pageRes ->
                remoteItems = if (reset) pageRes.items else (remoteItems + pageRes.items).distinctBy { it.remoteImageUrl }
                remotePage = pageRes.page
                remoteHasMore = pageRes.hasMore
                remoteProvider = pageRes.providerName
                remoteNotice = when {
                    pageRes.warningMessage.isNotBlank() -> pageRes.warningMessage
                    pageRes.fromCache -> context.getString(R.string.chat_wp_from_cache_fmt, pageRes.providerName)
                    else -> context.getString(R.string.chat_wp_open_licenses_fmt, pageRes.providerName)
                }
                remoteError = if (remoteItems.isEmpty()) context.getString(R.string.chat_wp_none_cat) else null
            }.onFailure { err ->
                if (reset) {
                    remoteError = err.message ?: context.getString(R.string.chat_wp_api_offline)
                }
            }

            isLoadingRemote = false
            isLoadingMoreRemote = false
        }
    }

    LaunchedEffect(sourceTab, onlineActiveCategory) {
        if (sourceTab == 1) {
            loadOnlinePage(pageToLoad = 1, reset = true)
        }
    }

    // Carga progresiva automática al acercarse al final de la cuadrícula
    val shouldLoadNextPage by remember {
        derivedStateOf {
            if (sourceTab != 1 || !remoteHasMore || isLoadingRemote || isLoadingMoreRemote) return@derivedStateOf false
            val lastVisible = remoteGridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            val total = remoteGridState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldLoadNextPage) {
        if (shouldLoadNextPage) {
            loadOnlinePage(pageToLoad = remotePage + 1, reset = false)
        }
    }

    Dialog(onDismissRequest = { wallpaperGuard.requestExit() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().padding(14.dp)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Wallpaper, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.chat_wp_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { wallpaperGuard.requestExit() }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                // Vista previa interactiva antes de aplicar el fondo
                val chipColors = ChatWallpaperCatalog.readableChipColors(selectedOption, false)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().height(132.dp)
                ) {
                    Box(Modifier.fillMaxSize()) {
                        if (selectedOption != null) {
                            ChatWallpaperCanvasLayer(selectedOption, Modifier.fillMaxSize(), isThumbnail = false)
                        } else {
                            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)))
                        }
                        Column(
                            modifier = Modifier.fillMaxSize().padding(10.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Surface(shape = RoundedCornerShape(999.dp), color = chipColors.first) {
                                    Text(
                                        text = selectedOption?.title ?: stringResource(R.string.chat_wp_system_default),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = chipColors.second,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 2.dp
                            ) {
                                Text(
                                    stringResource(R.string.chat_wp_preview_msg1),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shadowElevation = 2.dp
                                ) {
                                    Text(
                                        stringResource(R.string.chat_wp_preview_msg2),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Atribución explícita cuando se previsualiza un fondo en línea
                selectedOption?.takeIf { it.type == ChatWallpaperType.REMOTE_IMAGE }?.let { remotePreview ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = remotePreview.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (ChatOnlineLinkParser.isSafeWebUrl(remotePreview.sourceLandingUrl)) {
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(remotePreview.sourceLandingUrl))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }.onFailure {
                                            Toast.makeText(context, context.getString(R.string.chat_wp_open_source_err), Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    ActionButtonLabel(
                                        text = stringResource(R.string.chat_wp_license_btn),
                                        icon = Icons.Default.OpenInNew,
                                        iconSize = 13.dp,
                                        spacing = 3.dp,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }

                TabRow(selectedTabIndex = sourceTab) {
                    Tab(selected = sourceTab == 0, onClick = { sourceTab = 0 }) {
                        LabelWithCounterBadge(
                            label = stringResource(R.string.chat_wp_tab_local),
                            count = ChatWallpaperCatalog.allOptions.size,
                            tone = if (sourceTab == 0) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                            size = CounterBadgeSize.COMPACT,
                            showZero = true,
                            textStyle = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                    Tab(selected = sourceTab == 1, onClick = { sourceTab = 1 }) {
                        Text(
                            stringResource(R.string.chat_wp_tab_online),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                }

                if (sourceTab == 0) {
                    OutlinedTextField(
                        value = localSearchQuery,
                        onValueChange = { localSearchQuery = it },
                        placeholder = { Text(stringResource(R.string.chat_wp_search_local_ph)) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (localSearchQuery.isNotBlank()) {
                                IconButton(onClick = { localSearchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.chat_wp_clear_cd), modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(LocalWallpaperSection.entries) { section ->
                            val count = when (section) {
                                LocalWallpaperSection.ALL -> ChatWallpaperCatalog.allOptions.size
                                LocalWallpaperSection.SOLID_COLORS -> ChatWallpaperCatalog.solidColors.size
                                LocalWallpaperSection.GRADIENTS -> ChatWallpaperCatalog.gradients.size
                                LocalWallpaperSection.PRESET_IMAGES -> ChatWallpaperCatalog.presetImages.size
                            }
                            FilterChip(
                                selected = localSection == section,
                                onClick = {
                                    localSection = section
                                    if (section != LocalWallpaperSection.PRESET_IMAGES) {
                                        selectedImageStyle = null
                                    }
                                },
                                label = {
                                    LabelWithCounterBadge(
                                        label = stringResource(section.labelRes()),
                                        count = count,
                                        tone = if (localSection == section) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                                        size = CounterBadgeSize.COMPACT,
                                        showZero = true,
                                        textStyle = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }

                    if (localSection == LocalWallpaperSection.PRESET_IMAGES) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedImageStyle == null,
                                    onClick = { selectedImageStyle = null },
                                    label = {
                                        LabelWithCounterBadge(
                                            label = stringResource(R.string.chat_wp_all_f),
                                            count = ChatWallpaperCatalog.presetImages.size,
                                            tone = if (selectedImageStyle == null) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                                            size = CounterBadgeSize.COMPACT,
                                            showZero = true,
                                            textStyle = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )
                            }
                            items(ChatWallpaperCatalog.imageStyleCategories) { cat ->
                                FilterChip(
                                    selected = selectedImageStyle == cat,
                                    onClick = { selectedImageStyle = cat },
                                    label = { Text(stringResource(cat.labelRes()), style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    if (localFilteredItems.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(175.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                stringResource(R.string.chat_wp_no_local_match),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.height(175.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (localSection == LocalWallpaperSection.ALL) {
                                if (localSolidGrouped.isNotEmpty()) {
                                    item(span = { GridItemSpan(3) }, key = "hdr_solids") {
                                        LocalWallpaperGroupHeader(stringResource(R.string.chat_wp_grp_solids), localSolidGrouped.size)
                                    }
                                    items(localSolidGrouped, key = { it.id }) { opt ->
                                        WallpaperOptionGridTile(
                                            option = opt,
                                            isSelected = selectedOption?.id == opt.id,
                                            onSelect = { selectedOption = opt }
                                        )
                                    }
                                }
                                if (localGradientGrouped.isNotEmpty()) {
                                    item(span = { GridItemSpan(3) }, key = "hdr_gradients") {
                                        LocalWallpaperGroupHeader(stringResource(R.string.chat_wp_grp_gradients), localGradientGrouped.size)
                                    }
                                    items(localGradientGrouped, key = { it.id }) { opt ->
                                        WallpaperOptionGridTile(
                                            option = opt,
                                            isSelected = selectedOption?.id == opt.id,
                                            onSelect = { selectedOption = opt }
                                        )
                                    }
                                }
                                if (localPresetGrouped.isNotEmpty()) {
                                    item(span = { GridItemSpan(3) }, key = "hdr_presets") {
                                        LocalWallpaperGroupHeader(stringResource(R.string.chat_wp_grp_presets), localPresetGrouped.size)
                                    }
                                    items(localPresetGrouped, key = { it.id }) { opt ->
                                        WallpaperOptionGridTile(
                                            option = opt,
                                            isSelected = selectedOption?.id == opt.id,
                                            onSelect = { selectedOption = opt }
                                        )
                                    }
                                }
                            } else {
                                items(localFilteredItems, key = { it.id }) { opt ->
                                    WallpaperOptionGridTile(
                                        option = opt,
                                        isSelected = selectedOption?.id == opt.id,
                                        onSelect = { selectedOption = opt }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = onlineSearchQuery,
                            onValueChange = { onlineSearchQuery = it },
                            placeholder = { Text(stringResource(R.string.chat_wp_search_online_ph)) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { loadOnlinePage(pageToLoad = 1, reset = true) }
                            ),
                            trailingIcon = {
                                if (onlineSearchQuery.isNotBlank()) {
                                    IconButton(onClick = {
                                        onlineSearchQuery = ""
                                        loadOnlinePage(pageToLoad = 1, reset = true)
                                    }) {
                                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.chat_wp_clear_cd), modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalIconButton(onClick = { loadOnlinePage(pageToLoad = 1, reset = true) }) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.chat_wp_search_online_cd))
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ChatWallpaperCatalog.onlineCategories) { cat ->
                            FilterChip(
                                selected = onlineActiveCategory == cat,
                                onClick = {
                                    if (onlineActiveCategory != cat) {
                                        onlineActiveCategory = cat
                                    }
                                },
                                label = { Text(stringResource(cat.labelRes()), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    if (!remoteNotice.isNullOrBlank()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                remoteNotice!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { loadOnlinePage(pageToLoad = 1, reset = true, forceRefresh = true) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(stringResource(R.string.chat_wp_refresh_btn), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    when {
                        isLoadingRemote && remoteItems.isEmpty() -> {
                            Box(Modifier.fillMaxWidth().height(175.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                                    Text(stringResource(R.string.chat_wp_loading), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        remoteError != null && remoteItems.isEmpty() -> {
                            Column(
                                modifier = Modifier.fillMaxWidth().height(175.dp).padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    Icons.Default.CloudOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    remoteError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { loadOnlinePage(pageToLoad = 1, reset = true, forceRefresh = true) }) {
                                        ActionButtonLabel(stringResource(R.string.action_retry), Icons.Default.Refresh, iconSize = 15.dp, style = MaterialTheme.typography.labelSmall)
                                    }
                                    FilledTonalButton(onClick = { sourceTab = 0 }) {
                                        ActionButtonLabel(stringResource(R.string.chat_wp_use_local_btn), Icons.Default.Collections, iconSize = 15.dp, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        else -> {
                            LazyVerticalGrid(
                                state = remoteGridState,
                                columns = GridCells.Fixed(3),
                                modifier = Modifier.height(175.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(remoteItems, key = { it.remoteImageUrl }) { opt ->
                                    WallpaperOptionGridTile(
                                        option = opt,
                                        isSelected = selectedOption?.id == opt.id,
                                        onSelect = { selectedOption = opt }
                                    )
                                }
                                if (remoteHasMore || isLoadingMoreRemote) {
                                    item(span = { GridItemSpan(3) }) {
                                        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                                            if (isLoadingMoreRemote) {
                                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                            } else {
                                                TextButton(onClick = { loadOnlinePage(pageToLoad = remotePage + 1, reset = false) }) {
                                                    ActionButtonLabel(stringResource(R.string.chat_wp_load_more_fmt, remoteProvider), Icons.Default.ExpandMore, iconSize = 16.dp, style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        selectedOption = null
                    },
                    enabled = selectedOption != null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ActionButtonLabel(stringResource(R.string.chat_wp_restore_default), Icons.Default.RestartAlt)
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { wallpaperGuard.requestExit() }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = hasWallpaperChanges,
                        onClick = {
                            val chosen = selectedOption
                            wallpaperGuard.markSaved()
                            if (chosen == null) {
                                onApplyWallpaper(ChatWallpaperType.DEFAULT, "", null)
                            } else {
                                onApplyWallpaper(chosen.type, chosen.id, chosen)
                            }
                            onDismiss()
                        }
                    ) {
                        ActionButtonLabel(stringResource(R.string.chat_wp_apply_btn), Icons.Default.Check)
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalWallpaperGroupHeader(title: String, count: Int) {
    LabelWithCounterBadge(
        label = title,
        count = count,
        tone = CounterBadgeTone.PRIMARY,
        size = CounterBadgeSize.COMPACT,
        showZero = true,
        textStyle = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        textColor = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun WallpaperOptionGridTile(
    option: ChatWallpaperOption,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .padding(2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(
                    width = if (isSelected) 2.5.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(12.dp)
                )
        ) {
            ChatWallpaperCanvasLayer(option, Modifier.fillMaxSize(), isThumbnail = true)
            if (isSelected) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.Center).size(22.dp)
                ) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = stringResource(R.string.chat_wp_selected_cd),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(3.dp)
                    )
                }
            }
        }
        Text(
            option.title,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp)
        )
    }
}

@Composable
fun ForwardMessageDialog(
    sourceMessage: ChatMessage,
    summaries: List<FamilyChatThreadSummary>,
    isForwarding: Boolean,
    onConfirmForward: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    ForwardMessagesDialog(
        sourceMessages = listOf(sourceMessage),
        summaries = summaries,
        isForwarding = isForwarding,
        onConfirmForward = onConfirmForward,
        onDismiss = onDismiss
    )
}

@Composable
fun ForwardMessagesDialog(
    sourceMessages: List<ChatMessage>,
    summaries: List<FamilyChatThreadSummary>,
    isForwarding: Boolean,
    onConfirmForward: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val orderedMessages = remember(sourceMessages) {
        sourceMessages
            .distinctBy { it.messageId }
            .sortedWith(
                compareBy<ChatMessage> { ChatPolicies.effectiveMessageOriginMillis(it) }
                    .thenBy { it.messageId }
            )
    }
    val primarySource = orderedMessages.firstOrNull() ?: return
    val isBatch = orderedMessages.size > 1
    var search by remember { mutableStateOf("") }
    var selectedFamilyIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmStep by remember { mutableStateOf(false) }

    val filtered = remember(summaries, search) {
        val q = search.trim().lowercase()
        summaries.filter { s ->
            q.isBlank() || s.family.name.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isForwarding) onDismiss() },
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                if (confirmStep) {
                    Text(stringResource(R.string.chat_fwd_confirm_title), fontWeight = FontWeight.Bold)
                } else if (isBatch) {
                    LabelWithCounterBadge(
                        label = stringResource(R.string.chat_fwd_batch_title),
                        count = orderedMessages.size,
                        tone = CounterBadgeTone.PRIMARY,
                        size = CounterBadgeSize.COMPACT,
                        showZero = false,
                        textStyle = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(stringResource(R.string.chat_fwd_single_title), fontWeight = FontWeight.Bold)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            if (isBatch) pluralStringResource(R.plurals.chat_fwd_selected_count, orderedMessages.size, orderedMessages.size)
                            else stringResource(R.string.chat_fwd_preview_single),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = primarySource.text.ifBlank {
                                ChatPolicies.formatTypePreview(LocalContext.current, primarySource.type, primarySource.mediaTitle)
                                    .ifBlank { primarySource.mediaTitle.ifBlank { primarySource.type } }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            stringResource(if (isBatch) R.string.chat_fwd_batch_note else R.string.chat_fwd_single_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!confirmStep) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text(stringResource(R.string.chat_fwd_search_ph)) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.chat_fwd_selected_fmt, selectedFamilyIds.size, ChatPolicies.MAX_FORWARD_RECIPIENTS),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        val eligibleIds = filtered.filter { it.canParticipate }.map { it.family.familyId }.take(ChatPolicies.MAX_FORWARD_RECIPIENTS)
                        if (eligibleIds.isNotEmpty()) {
                            val clearing = selectedFamilyIds.containsAll(eligibleIds)
                            TextButton(onClick = {
                                selectedFamilyIds = if (clearing) emptySet() else eligibleIds.toSet()
                            }) {
                                ActionButtonLabel(
                                    text = stringResource(if (clearing) R.string.chat_fwd_clear_btn else R.string.chat_wp_all_f),
                                    icon = if (clearing) Icons.Default.FilterAltOff else Icons.Default.DoneAll,
                                    iconSize = 16.dp
                                )
                            }
                        }
                    }

                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { it.family.familyId }) { summary ->
                            val fid = summary.family.familyId
                            val isSelected = fid in selectedFamilyIds
                            val canTarget = summary.canParticipate
                            val atMaxLimit = selectedFamilyIds.size >= ChatPolicies.MAX_FORWARD_RECIPIENTS && !isSelected

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = canTarget && !atMaxLimit && !isForwarding) {
                                        selectedFamilyIds = if (isSelected) selectedFamilyIds - fid else selectedFamilyIds + fid
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        enabled = canTarget && !atMaxLimit && !isForwarding,
                                        onCheckedChange = { checked ->
                                            selectedFamilyIds = if (checked) selectedFamilyIds + fid else selectedFamilyIds - fid
                                        }
                                    )
                                    ChatMediaPreview(
                                        url = summary.config.photoUrl.ifBlank { "preset://ic_logo" },
                                        contentDescription = stringResource(R.string.chat_photo_cd),
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(summary.family.name.ifBlank { stringResource(R.string.chat_fwd_family_fallback) }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            when {
                                                !canTarget -> stringResource(R.string.chat_fwd_no_permission)
                                                summary.family.familyId == primarySource.familyId -> stringResource(R.string.chat_fwd_current_chat)
                                                else -> pluralStringResource(R.plurals.chat_fwd_members_count, summary.membersCount, summary.membersCount)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (!canTarget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!canTarget) {
                                        Icon(Icons.Default.Lock, contentDescription = stringResource(R.string.chat_fwd_restricted_cd), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val chosenNames = summaries.filter { it.family.familyId in selectedFamilyIds }.map { it.family.name }
                    Text(
                        stringResource(R.string.chat_fwd_confirm_groups_fmt, chosenNames.size),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    chosenNames.forEach { famName ->
                        Text("• $famName", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (isForwarding) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(stringResource(R.string.chat_fwd_sending), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!confirmStep) {
                Button(
                    onClick = { confirmStep = true },
                    enabled = selectedFamilyIds.isNotEmpty() && !isForwarding
                ) {
                    LabelWithCounterBadge(
                        label = stringResource(R.string.action_continue),
                        count = if (selectedFamilyIds.size > 1) selectedFamilyIds.size else 0,
                        leadingIcon = Icons.AutoMirrored.Filled.ArrowForward,
                        tone = CounterBadgeTone.WARNING,
                        size = CounterBadgeSize.COMPACT,
                        showZero = false
                    )
                }
            } else {
                Button(
                    onClick = { onConfirmForward(selectedFamilyIds.toList()) },
                    enabled = !isForwarding && selectedFamilyIds.isNotEmpty()
                ) {
                    ActionButtonLabel(stringResource(R.string.chat_fwd_send_now), Icons.AutoMirrored.Filled.Send)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    if (confirmStep && !isForwarding) confirmStep = false else onDismiss()
                },
                enabled = !isForwarding
            ) {
                ActionButtonLabel(
                    text = stringResource(if (confirmStep) R.string.action_back else R.string.action_cancel),
                    icon = if (confirmStep) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Close
                )
            }
        }
    )
}
