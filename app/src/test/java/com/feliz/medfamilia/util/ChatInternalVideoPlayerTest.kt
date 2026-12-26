package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.OnlineVideoPlatform
import com.feliz.medfamilia.data.model.OnlineVideoPreview
import com.feliz.medfamilia.data.model.VideoPlaybackMechanism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatInternalVideoPlayerTest {

    @Test
    fun parseVideoUrl_detectsAllDirectNativeFormatsForMedia3() {
        val cases = listOf(
            "https://cdn.example.com/clips/terapia.mp4" to "MP4",
            "https://cdn.example.com/clips/terapia.webm" to "WebM",
            "https://cdn.example.com/clips/terapia.mov" to "MOV",
            "https://cdn.example.com/clips/terapia.m4v" to "M4V",
            "https://cdn.example.com/clips/terapia.mkv" to "MKV",
            "https://cdn.example.com/clips/terapia.3gp" to "3GP",
            "https://cdn.example.com/clips/terapia.ogv" to "OGV",
            "https://stream.example.com/live/master.m3u8?token=abc123" to "HLS",
            "https://stream.example.com/vod/manifest.mpd" to "DASH"
        )
        for ((url, expectedFormat) in cases) {
            val parsed = ChatVideoLinkParser.parseVideoUrl(url)
            assertNotNull("Expected parsed result for $url", parsed)
            parsed!!
            assertEquals(OnlineVideoPlatform.DIRECT_VIDEO, parsed.platform)
            assertEquals(expectedFormat, parsed.formatLabel)
            assertTrue(parsed.supportsInlineEmbed)
            assertEquals(VideoPlaybackMechanism.NATIVE_EXOPLAYER, ChatVideoLinkParser.resolvePlaybackMechanism(parsed))
            assertTrue(ChatVideoLinkParser.canPlayInternally(parsed))
        }
    }

    @Test
    fun parseVideoUrl_routesOfficialEmbedPlatformsWithoutLeavingApp() {
        val youtube = ChatVideoLinkParser.parseVideoUrl("https://youtu.be/dQw4w9WgXcQ?t=12")
        assertNotNull(youtube)
        assertEquals(OnlineVideoPlatform.YOUTUBE, youtube!!.platform)
        assertEquals("dQw4w9WgXcQ", youtube.videoId)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", youtube.canonicalUrl)
        assertEquals(VideoPlaybackMechanism.OFFICIAL_IFRAME_EMBED, ChatVideoLinkParser.resolvePlaybackMechanism(youtube))
        assertTrue(ChatVideoLinkParser.canPlayInternally(youtube))

        val vimeo = ChatVideoLinkParser.parseVideoUrl("https://vimeo.com/76979871")
        assertNotNull(vimeo)
        assertEquals(OnlineVideoPlatform.VIMEO, vimeo!!.platform)
        assertEquals("https://player.vimeo.com/video/76979871", vimeo.embedUrl)
        assertEquals(VideoPlaybackMechanism.OFFICIAL_IFRAME_EMBED, ChatVideoLinkParser.resolvePlaybackMechanism(vimeo))
        assertTrue(ChatVideoLinkParser.canPlayInternally(vimeo))

        val dailymotion = ChatVideoLinkParser.parseVideoUrl("https://dai.ly/x8abcd")
        assertNotNull(dailymotion)
        assertEquals(OnlineVideoPlatform.DAILYMOTION, dailymotion!!.platform)
        assertEquals(VideoPlaybackMechanism.OFFICIAL_IFRAME_EMBED, ChatVideoLinkParser.resolvePlaybackMechanism(dailymotion))

        val twitchClip = ChatVideoLinkParser.parseVideoUrl("https://clips.twitch.tv/HealthyHeartySlug")
        assertNotNull(twitchClip)
        assertEquals(OnlineVideoPlatform.TWITCH, twitchClip!!.platform)
        assertTrue(twitchClip.embedUrl.contains("parent=${ChatVideoLinkParser.EMBED_ORIGIN.removePrefix("https://")}"))
        assertTrue(twitchClip.embedUrl.contains("autoplay=false"))
        assertEquals(VideoPlaybackMechanism.OFFICIAL_IFRAME_EMBED, ChatVideoLinkParser.resolvePlaybackMechanism(twitchClip))

        val twitchVod = ChatVideoLinkParser.parseVideoUrl("https://www.twitch.tv/videos/22334455")
        assertNotNull(twitchVod)
        assertEquals(VideoPlaybackMechanism.OFFICIAL_IFRAME_EMBED, ChatVideoLinkParser.resolvePlaybackMechanism(twitchVod!!))
    }

    @Test
    fun parseVideoUrl_marksRestrictedSocialPlatformsAsExternalFallback() {
        val tiktok = ChatVideoLinkParser.parseVideoUrl("https://www.tiktok.com/@salud/video/7344556677")
        val facebook = ChatVideoLinkParser.parseVideoUrl("https://www.facebook.com/clinica/videos/99887766")
        val instagram = ChatVideoLinkParser.parseVideoUrl("https://www.instagram.com/reel/CxYz123Abc/")

        listOf(tiktok, facebook, instagram).forEach { preview ->
            assertNotNull(preview)
            assertFalse(preview!!.supportsInlineEmbed)
            assertEquals(VideoPlaybackMechanism.EXTERNAL_ONLY, ChatVideoLinkParser.resolvePlaybackMechanism(preview))
            assertFalse(ChatVideoLinkParser.canPlayInternally(preview))
        }
    }

    @Test
    fun securityChecks_rejectCleartextPrivateHostsAndUntrustedEmbeds() {
        assertNull(ChatVideoLinkParser.parseVideoUrl("http://cdn.example.com/video.mp4"))
        assertNull(ChatVideoLinkParser.parseVideoUrl("https://127.0.0.1/video.mp4"))
        assertNull(ChatVideoLinkParser.parseVideoUrl("https://192.168.0.10/video.mp4"))
        assertNull(ChatVideoLinkParser.parseVideoUrl("https://www.twitch.tv/directory"))

        assertFalse(ChatVideoLinkParser.isSafeEmbedUrl("https://evil.example.com/embed/123"))
        assertFalse(ChatVideoLinkParser.isSafeEmbedUrl("http://player.vimeo.com/video/76979871"))
        assertTrue(ChatVideoLinkParser.isSafeEmbedUrl("https://player.vimeo.com/video/76979871"))

        val tampered = OnlineVideoPreview(
            originalUrl = "https://vimeo.com/76979871",
            canonicalUrl = "https://vimeo.com/76979871",
            embedUrl = "https://evil.example.com/embed/76979871",
            platform = OnlineVideoPlatform.VIMEO,
            supportsInlineEmbed = true
        )
        assertEquals(VideoPlaybackMechanism.EXTERNAL_ONLY, ChatVideoLinkParser.resolvePlaybackMechanism(tampered))

        val ytHtml = ChatVideoLinkParser.buildYoutubeIFrameHtml("dQw4w9WgXcQ", autoplay = false)
        assertTrue(ytHtml.contains("https://www.youtube-nocookie.com"))
        assertTrue(ytHtml.contains("strict-origin-when-cross-origin"))
        assertTrue(ytHtml.contains(ChatVideoLinkParser.EMBED_ORIGIN))
        assertTrue(ytHtml.contains("autoplay: 0"))

        val xssYtHtml = ChatVideoLinkParser.buildYoutubeIFrameHtml("bad<script>id")
        assertTrue(xssYtHtml.contains("videoId: ''"))

        val blockedIframeHtml = ChatVideoLinkParser.buildOfficialEmbedHtml("https://evil.example.com/x", "Title\"><")
        assertTrue(blockedIframeHtml.contains("src=\"\""))
    }

    @Test
    fun extractChatItemsForCategory_videosDeduplicatesCanonicalUrlsAndKeepsMessageRelations() {
        val now = 2_000_000L
        val messages = listOf(
            ChatMessage(
                messageId = "m_yt_short",
                type = ChatMessageType.TEXT.name,
                text = "Mira este ejercicio https://youtu.be/dQw4w9WgXcQ",
                senderName = "Ana",
                createdAt = now - 500
            ),
            ChatMessage(
                messageId = "m_yt_long_dup",
                type = ChatMessageType.TEXT.name,
                text = "Reenvío https://www.youtube.com/watch?v=dQw4w9WgXcQ&feature=share",
                senderName = "Luis",
                createdAt = now - 1000
            ),
            ChatMessage(
                messageId = "m_hls",
                type = ChatMessageType.FILE.name,
                mediaUrl = "https://cdn.example.com/rehab/sesion.m3u8",
                mediaTitle = "Sesión de rehabilitación",
                senderName = "Dra. Sofía",
                createdAt = now - 200
            ),
            ChatMessage(
                messageId = "m_deleted",
                type = ChatMessageType.VIDEO.name,
                mediaUrl = "https://cdn.example.com/deleted.mp4",
                deletedForAll = true,
                createdAt = now - 100
            )
        )

        val videos = ChatMediaLibraryPolicy.extractChatItemsForCategory(
            messages = messages,
            category = MediaPickerCategory.VIDEOS,
            nowMillis = now
        )
        assertEquals(2, videos.size)
        assertEquals("m_hls", videos[0].sourceMessageId)
        assertEquals("https://cdn.example.com/rehab/sesion.m3u8", videos[0].url)
        assertEquals("m_yt_short", videos[1].sourceMessageId)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", videos[1].url)
    }

    @Test
    fun urlValidator_acceptsAdaptiveHlsAndDashVideoUrls() {
        assertTrue(ChatUrlValidator.validateAttachmentUrl("https://stream.example.com/hls/playlist.m3u8", isFile = true).isSuccess)
        assertTrue(ChatUrlValidator.validateAttachmentUrl("https://stream.example.com/dash/video.mpd", isFile = true).isSuccess)
        assertTrue(ChatUrlValidator.validateAttachmentUrl("https://cdn.example.com/video/sample.m4v", isFile = true).isSuccess)
        assertTrue(ChatUrlValidator.validateAttachmentUrl("https://cdn.example.com/video/sample.ogv", isFile = true).isSuccess)
        assertFalse(ChatUrlValidator.validateAttachmentUrl("https://clips.twitch.tv/HealthyHeartySlug", isFile = false).isSuccess)
    }
}
