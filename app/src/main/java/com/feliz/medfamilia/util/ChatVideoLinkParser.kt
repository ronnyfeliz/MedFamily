package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.OnlineVideoPlatform
import com.feliz.medfamilia.data.model.OnlineVideoPreview
import com.feliz.medfamilia.data.model.VideoPlaybackMechanism
import java.net.URI

/**
 * Analizador JVM puro y validador de seguridad para enlaces de video compartidos en el chat familiar.
 * - Soporta reproducción nativa Media3 ExoPlayer para MP4, WebM, MOV, M4V, MKV, 3GP, OGV, HLS (.m3u8) y DASH (.mpd).
 * - Soporta reproductores web oficiales integrados para YouTube (IFrame Player API), Vimeo, Dailymotion y Twitch.
 * - Mantiene respaldo externo seguro para proveedores con restricciones de inicio de sesión/anti-embed (TikTok, Facebook, Instagram)
 *   o ante errores de licencia/disponibilidad.
 */
object ChatVideoLinkParser {

    const val EMBED_ORIGIN = "https://medfamily-app.netlify.app"

    private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{6,20}$")
    private val VIMEO_ID_REGEX = Regex("^[0-9]{4,15}$")
    private val DAILYMOTION_ID_REGEX = Regex("^[A-Za-z0-9]{4,16}$")
    private val TWITCH_ID_OR_SLUG_REGEX = Regex("^[A-Za-z0-9_-]{2,80}$")

    private val DIRECT_VIDEO_EXTENSIONS = listOf(
        ".mp4", ".webm", ".mov", ".m4v", ".mkv", ".3gp", ".ogv", ".m3u8", ".mpd"
    )

    private val TRUSTED_EMBED_HOSTS = setOf(
        "www.youtube-nocookie.com",
        "youtube-nocookie.com",
        "www.youtube.com",
        "player.vimeo.com",
        "www.dailymotion.com",
        "geo.dailymotion.com",
        "player.twitch.tv",
        "clips.twitch.tv"
    )

    fun detectFirstVideoInText(text: String): OnlineVideoPreview? {
        if (text.isBlank()) return null
        val urls = ChatPolicies.extractUrlsFromText(text)
        for (candidate in urls) {
            val parsed = parseVideoUrl(candidate)
            if (parsed != null) return parsed
        }
        return null
    }

    fun parseVideoUrl(rawUrl: String): OnlineVideoPreview? {
        val url = rawUrl.trim()
        if (url.isBlank() || url.any { it.isWhitespace() || it.isISOControl() }) return null
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank() || !host.contains('.') || isPrivateOrLocal(host)) return null

        val path = uri.path.orEmpty().trim('/')
        val segments = if (path.isEmpty()) emptyList() else path.split('/').filter { it.isNotBlank() }

        // 1. YouTube (IFrame Player API oficial)
        if (host in setOf("youtube.com", "www.youtube.com", "m.youtube.com", "youtube-nocookie.com", "www.youtube-nocookie.com", "youtu.be")) {
            val videoId = extractYouTubeId(host, segments, uri.query.orEmpty())
            if (videoId != null) {
                return OnlineVideoPreview(
                    originalUrl = url,
                    canonicalUrl = "https://www.youtube.com/watch?v=$videoId",
                    embedUrl = "https://www.youtube-nocookie.com/embed/$videoId?playsinline=1&rel=0",
                    platform = OnlineVideoPlatform.YOUTUBE,
                    videoId = videoId,
                    title = "Video de YouTube",
                    thumbnailUrl = "https://img.youtube.com/vi/$videoId/hqdefault.jpg",
                    supportsInlineEmbed = true,
                    formatLabel = "IFrame API"
                )
            }
        }

        // 2. Vimeo (Player IFrame oficial)
        if (host in setOf("vimeo.com", "www.vimeo.com", "player.vimeo.com")) {
            val videoId = extractVimeoId(host, segments)
            if (videoId != null) {
                return OnlineVideoPreview(
                    originalUrl = url,
                    canonicalUrl = "https://vimeo.com/$videoId",
                    embedUrl = "https://player.vimeo.com/video/$videoId",
                    platform = OnlineVideoPlatform.VIMEO,
                    videoId = videoId,
                    title = "Video de Vimeo",
                    thumbnailUrl = "",
                    supportsInlineEmbed = true,
                    formatLabel = "Player Oficial"
                )
            }
        }

        // 3. Dailymotion (Embed oficial)
        if (host in setOf("dailymotion.com", "www.dailymotion.com", "geo.dailymotion.com", "dai.ly")) {
            val videoId = extractDailymotionId(host, segments)
            if (videoId != null) {
                return OnlineVideoPreview(
                    originalUrl = url,
                    canonicalUrl = "https://www.dailymotion.com/video/$videoId",
                    embedUrl = "https://www.dailymotion.com/embed/video/$videoId",
                    platform = OnlineVideoPlatform.DAILYMOTION,
                    videoId = videoId,
                    title = "Video de Dailymotion",
                    thumbnailUrl = "https://www.dailymotion.com/thumbnail/video/$videoId",
                    supportsInlineEmbed = true,
                    formatLabel = "Embed Oficial"
                )
            }
        }

        // 4. Twitch (VODs, clips y canales con parámetro parent oficial)
        if (host in setOf("twitch.tv", "www.twitch.tv", "clips.twitch.tv", "m.twitch.tv", "player.twitch.tv")) {
            val twitchParsed = extractTwitchEmbed(host, segments, uri.query.orEmpty())
            if (twitchParsed != null) {
                val (id, embed, canEmbed) = twitchParsed
                return OnlineVideoPreview(
                    originalUrl = url,
                    canonicalUrl = url,
                    embedUrl = embed,
                    platform = OnlineVideoPlatform.TWITCH,
                    videoId = id,
                    title = "Video o clip en Twitch",
                    thumbnailUrl = "",
                    supportsInlineEmbed = canEmbed,
                    formatLabel = if (canEmbed) "Embed Oficial" else "Twitch"
                )
            }
        }

        // 5. TikTok (restricciones de cookies de terceros / anti-bot -> respaldo externo seguro)
        if (host in setOf("tiktok.com", "www.tiktok.com", "vm.tiktok.com", "vt.tiktok.com")) {
            return OnlineVideoPreview(
                originalUrl = url,
                canonicalUrl = url,
                embedUrl = "",
                platform = OnlineVideoPlatform.TIKTOK,
                videoId = segments.lastOrNull().orEmpty(),
                title = "Video en TikTok",
                thumbnailUrl = "",
                supportsInlineEmbed = false,
                formatLabel = "App externa"
            )
        }

        // 6. Facebook Watch / Videos (requiere sesión/SDK Meta -> respaldo externo)
        if (host in setOf("facebook.com", "www.facebook.com", "m.facebook.com", "fb.watch")) {
            val isVideoPath = host == "fb.watch" ||
                path.contains("/videos/") ||
                path.contains("/reel/") ||
                uri.query.orEmpty().contains("v=")
            if (isVideoPath) {
                return OnlineVideoPreview(
                    originalUrl = url,
                    canonicalUrl = url,
                    embedUrl = "",
                    platform = OnlineVideoPlatform.FACEBOOK,
                    videoId = segments.lastOrNull().orEmpty(),
                    title = "Video en Facebook",
                    thumbnailUrl = "",
                    supportsInlineEmbed = false,
                    formatLabel = "App externa"
                )
            }
        }

        // 7. Instagram Reels / Video (requiere sesión -> respaldo externo)
        if (host in setOf("instagram.com", "www.instagram.com")) {
            if (segments.firstOrNull() in setOf("reel", "reels", "tv")) {
                return OnlineVideoPreview(
                    originalUrl = url,
                    canonicalUrl = url,
                    embedUrl = "",
                    platform = OnlineVideoPlatform.INSTAGRAM,
                    videoId = segments.getOrNull(1).orEmpty(),
                    title = "Reel / Video en Instagram",
                    thumbnailUrl = "",
                    supportsInlineEmbed = false,
                    formatLabel = "App externa"
                )
            }
        }

        // 8. Flujos y archivos directos HTTPS reproducibles nativamente con Media3 ExoPlayer
        val pathLower = uri.path.orEmpty().lowercase()
        if (DIRECT_VIDEO_EXTENSIONS.any { pathLower.endsWith(it) }) {
            val fileName = segments.lastOrNull()?.ifBlank { "Video HTTPS" } ?: "Video HTTPS"
            val fmt = detectDirectVideoFormat(pathLower)
            return OnlineVideoPreview(
                originalUrl = url,
                canonicalUrl = url,
                embedUrl = "",
                platform = OnlineVideoPlatform.DIRECT_VIDEO,
                videoId = fileName,
                title = fileName,
                thumbnailUrl = "",
                supportsInlineEmbed = true,
                formatLabel = fmt
            )
        }

        return null
    }

    fun detectDirectVideoFormat(rawUrl: String): String {
        val clean = rawUrl.substringBefore('?').substringBefore('#').lowercase()
        return when {
            clean.endsWith(".m3u8") -> "HLS"
            clean.endsWith(".mpd") -> "DASH"
            clean.endsWith(".mp4") -> "MP4"
            clean.endsWith(".webm") -> "WebM"
            clean.endsWith(".mov") -> "MOV"
            clean.endsWith(".m4v") -> "M4V"
            clean.endsWith(".mkv") -> "MKV"
            clean.endsWith(".3gp") -> "3GP"
            clean.endsWith(".ogv") -> "OGV"
            else -> "Video HTTPS"
        }
    }

    fun isSafeDirectVideoUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim()
        if (clean.isBlank() || clean.any { it.isWhitespace() || it.isISOControl() }) return false
        val uri = runCatching { URI(clean) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank() || !host.contains('.') || isPrivateOrLocal(host)) return false
        val pathLower = uri.path.orEmpty().lowercase()
        return DIRECT_VIDEO_EXTENSIONS.any { pathLower.endsWith(it) }
    }

    fun isSafeEmbedUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase().orEmpty()
        return host in TRUSTED_EMBED_HOSTS && !isPrivateOrLocal(host)
    }

    fun resolvePlaybackMechanism(preview: OnlineVideoPreview): VideoPlaybackMechanism {
        val targetDirect = preview.canonicalUrl.ifBlank { preview.originalUrl }
        if (preview.platform == OnlineVideoPlatform.DIRECT_VIDEO && isSafeDirectVideoUrl(targetDirect)) {
            return VideoPlaybackMechanism.NATIVE_EXOPLAYER
        }
        if (preview.supportsInlineEmbed && isSafeEmbedUrl(preview.embedUrl)) {
            return VideoPlaybackMechanism.OFFICIAL_IFRAME_EMBED
        }
        return VideoPlaybackMechanism.EXTERNAL_ONLY
    }

    fun canPlayInternally(preview: OnlineVideoPreview): Boolean =
        resolvePlaybackMechanism(preview) != VideoPlaybackMechanism.EXTERNAL_ONLY

    fun buildYoutubeIFrameHtml(videoId: String, autoplay: Boolean = false): String {
        val safeId = videoId.trim().takeIf { YOUTUBE_ID_REGEX.matches(it) } ?: ""
        val autoFlag = if (autoplay) 1 else 0
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0" />
              <meta name="referrer" content="strict-origin-when-cross-origin" />
              <style>
                html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000000; overflow: hidden; }
                #player { width: 100%; height: 100%; }
              </style>
            </head>
            <body>
              <div id="player"></div>
              <script src="https://www.youtube.com/iframe_api"></script>
              <script>
                var player;
                function onYouTubeIframeAPIReady() {
                  if (!"$safeId") {
                    if (window.MedFamilyBridge) MedFamilyBridge.onPlayerError(2);
                    return;
                  }
                  player = new YT.Player('player', {
                    width: '100%',
                    height: '100%',
                    videoId: '$safeId',
                    host: 'https://www.youtube-nocookie.com',
                    playerVars: {
                      playsinline: 1,
                      autoplay: $autoFlag,
                      controls: 1,
                      rel: 0,
                      modestbranding: 1,
                      fs: 1,
                      enablejsapi: 1,
                      origin: '$EMBED_ORIGIN'
                    },
                    events: {
                      'onReady': function() {
                        if (window.MedFamilyBridge) MedFamilyBridge.onPlayerReady();
                      },
                      'onStateChange': function(e) {
                        if (window.MedFamilyBridge) MedFamilyBridge.onStateChange(e.data);
                      },
                      'onError': function(e) {
                        if (window.MedFamilyBridge) MedFamilyBridge.onPlayerError(e.data);
                      }
                    }
                  });
                }
                function mfPauseVideo() {
                  try { if (player && player.pauseVideo) player.pauseVideo(); } catch (err) {}
                }
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    fun buildOfficialEmbedHtml(embedUrl: String, title: String = "Video"): String {
        val safeSrc = embedUrl.trim().takeIf { isSafeEmbedUrl(it) } ?: ""
        val escapedSrc = safeSrc.replace("\"", "&quot;").replace("<", "").replace(">", "")
        val escapedTitle = title.replace("\"", "&quot;").replace("<", "").replace(">", "")
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0" />
              <meta name="referrer" content="strict-origin-when-cross-origin" />
              <style>
                html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000000; overflow: hidden; }
                iframe { border: 0; width: 100%; height: 100%; display: block; }
              </style>
            </head>
            <body>
              <iframe
                src="$escapedSrc"
                title="$escapedTitle"
                allow="autoplay; fullscreen; picture-in-picture; encrypted-media"
                allowfullscreen
                referrerpolicy="strict-origin-when-cross-origin">
              </iframe>
            </body>
            </html>
        """.trimIndent()
    }

    private fun extractYouTubeId(host: String, segments: List<String>, query: String): String? {
        val candidate = when {
            host == "youtu.be" -> segments.firstOrNull()
            segments.firstOrNull() in setOf("shorts", "embed", "live") -> segments.getOrNull(1)
            segments.firstOrNull() == "watch" || segments.isEmpty() -> parseQueryParam(query, "v")
            else -> parseQueryParam(query, "v")
        }
        return candidate?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
    }

    private fun extractVimeoId(host: String, segments: List<String>): String? {
        val raw = when {
            host == "player.vimeo.com" && segments.firstOrNull() == "video" -> segments.getOrNull(1)
            else -> segments.lastOrNull()
        }
        return raw?.takeIf { VIMEO_ID_REGEX.matches(it) }
    }

    private fun extractDailymotionId(host: String, segments: List<String>): String? {
        val raw = when {
            host == "dai.ly" -> segments.firstOrNull()
            segments.firstOrNull() == "video" -> segments.getOrNull(1)
            segments.firstOrNull() == "embed" && segments.getOrNull(1) == "video" -> segments.getOrNull(2)
            else -> null
        }
        return raw?.substringBefore('_')?.takeIf { DAILYMOTION_ID_REGEX.matches(it) }
    }

    private fun extractTwitchEmbed(host: String, segments: List<String>, query: String): Triple<String, String, Boolean>? {
        val domainParent = "medfamily-app.netlify.app"
        if (host == "clips.twitch.tv" && segments.isNotEmpty()) {
            val slug = segments.first().takeIf { TWITCH_ID_OR_SLUG_REGEX.matches(it) } ?: return null
            return Triple(slug, "https://clips.twitch.tv/embed?clip=$slug&parent=$domainParent&autoplay=false", true)
        }
        if (segments.size >= 2 && segments[0] == "videos") {
            val vidId = segments[1].takeIf { TWITCH_ID_OR_SLUG_REGEX.matches(it) } ?: return null
            return Triple(vidId, "https://player.twitch.tv/?video=v$vidId&parent=$domainParent&autoplay=false", true)
        }
        if (segments.size >= 3 && segments[1] == "clip") {
            val slug = segments[2].takeIf { TWITCH_ID_OR_SLUG_REGEX.matches(it) } ?: return null
            return Triple(slug, "https://clips.twitch.tv/embed?clip=$slug&parent=$domainParent&autoplay=false", true)
        }
        val queryVideo = parseQueryParam(query, "video")
        if (!queryVideo.isNullOrBlank() && TWITCH_ID_OR_SLUG_REGEX.matches(queryVideo)) {
            val normalized = if (queryVideo.startsWith("v")) queryVideo else "v$queryVideo"
            return Triple(normalized, "https://player.twitch.tv/?video=$normalized&parent=$domainParent&autoplay=false", true)
        }
        val channel = segments.firstOrNull()?.takeIf {
            it !in setOf("directory", "downloads", "settings", "subscriptions", "inventory") &&
                TWITCH_ID_OR_SLUG_REGEX.matches(it)
        } ?: return null
        return Triple(channel, "https://player.twitch.tv/?channel=$channel&parent=$domainParent&autoplay=false", true)
    }

    private fun parseQueryParam(query: String, key: String): String? {
        if (query.isBlank()) return null
        return query.split('&')
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) null else pair.substring(0, idx) to pair.substring(idx + 1)
            }
            .firstOrNull { it.first == key }
            ?.second
    }

    private fun isPrivateOrLocal(host: String): Boolean {
        return host == "localhost" ||
            host.startsWith("127.") ||
            host.startsWith("10.") ||
            host.startsWith("192.168.") ||
            host.startsWith("169.254.") ||
            host.matches(Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*")) ||
            host.contains("::1")
    }
}
