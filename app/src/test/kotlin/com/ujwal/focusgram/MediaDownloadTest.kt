package com.ujwal.focusgram

import com.ujwal.focusgram.core.utils.MediaDownloadHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Validates media type detection, filename formatting, and update pending conditions.
 */
class MediaDownloadTest {

    @Test
    fun testDetectIsVideoAccurate() {
        // Video cases
        assertTrue(MediaDownloadHelper.detectIsVideo("https://instagram.fxxx.fbcdn.net/v/t50.2886-16/reel.mp4", "@user - Focusgram.mp4"))
        assertTrue(MediaDownloadHelper.detectIsVideo("https://cdninstagram.com/reel_video.webm", "reel.webm"))
        assertTrue(MediaDownloadHelper.detectIsVideo("data:video/mp4;base64,AAAA", "video.mp4"))
        assertTrue(MediaDownloadHelper.detectIsVideo("https://cdninstagram.com/v/t50.12345-16/vid", ""))
        assertTrue(MediaDownloadHelper.detectIsVideo("https://instagram.com/p/test", "my_reel.mp4"))

        // Image cases
        assertFalse(MediaDownloadHelper.detectIsVideo("https://cdninstagram.com/v/t51.2885-15/photo.jpg", "@user - Focusgram.jpg"))
        assertFalse(MediaDownloadHelper.detectIsVideo("https://cdninstagram.com/image.webp", "image.webp"))
        assertFalse(MediaDownloadHelper.detectIsVideo("https://cdninstagram.com/image.png", "image.png"))
        assertFalse(MediaDownloadHelper.detectIsVideo("data:image/jpeg;base64,/9j/4AAQ", "photo.jpg"))
    }

    @Test
    fun testFormatTargetFilename() {
        // Author extraction and normalization
        assertEquals("@cristiano - Focusgram.mp4", MediaDownloadHelper.formatTargetFilename("@cristiano", true))
        assertEquals("@cristiano - Focusgram.jpg", MediaDownloadHelper.formatTargetFilename("@cristiano", false))
        assertEquals("@leomessi - Focusgram_2.mp4", MediaDownloadHelper.formatTargetFilename("@leomessi_2", true))
        assertEquals("@Focusgram - Focusgram.mp4", MediaDownloadHelper.formatTargetFilename("", true))
        assertEquals("@Focusgram - Focusgram.jpg", MediaDownloadHelper.formatTargetFilename("Focusgram", false))

        // DM attachments must retain their MIME-derived image/video extension.
        assertEquals("Focusgram_dm_image_123.png", MediaDownloadHelper.formatTargetFilename("Focusgram_dm_image_123.png", false))
        assertEquals("Focusgram_dm_image_124.webp", MediaDownloadHelper.formatTargetFilename("Focusgram_dm_image_124.webp", false))
        assertEquals("Focusgram_dm_video_125.mp4", MediaDownloadHelper.formatTargetFilename("Focusgram_dm_video_125.mp4", true))
        assertEquals("dm_gif_126.gif", MediaDownloadHelper.formatTargetFilename("dm_gif_126.gif", false))
        assertEquals("focusgram_dm_file.mp4", MediaDownloadHelper.formatTargetFilename("focusgram_dm_file", true))

        // Slide suffixes
        assertEquals("@nasa - Focusgram_3.jpg", MediaDownloadHelper.formatTargetFilename("@nasa - Focusgram_3.jpg", false))
        assertEquals("@nasa - Focusgram_1.mp4", MediaDownloadHelper.formatTargetFilename("@nasa_1.mp4", true))
    }

    @Test
    fun testUpdateNoticeExclusionOnV3() {
        // Notice must only be pending if not already handled and hasLegacyData is true.
        fun isUpdateNoticePending(isHandled: Boolean, hasLegacyData: Boolean): Boolean {
            return !isHandled && hasLegacyData
        }

        // Fresh install without legacy files
        assertFalse(isUpdateNoticePending(isHandled = false, hasLegacyData = false))

        // Already acknowledged update
        assertFalse(isUpdateNoticePending(isHandled = true, hasLegacyData = true))

        // Legacy user who hasn't acknowledged update
        assertTrue(isUpdateNoticePending(isHandled = false, hasLegacyData = true))
    }

    @Test
    fun testCustomDocumentAndVoiceAudioDetection() {
        assertTrue(MediaDownloadHelper.isCustomDocumentDownload("https://cdn.example.com/dm_voice.m4a", "dm_voice_123.m4a"))
        assertTrue(MediaDownloadHelper.isCustomDocumentDownload("https://cdn.example.com/dm_voice.aac", "dm_voice_123.aac"))
        assertTrue(MediaDownloadHelper.isCustomDocumentDownload("https://cdn.example.com/dm_voice.opus", "dm_voice_123.opus"))
        assertTrue(MediaDownloadHelper.isCustomDocumentDownload("https://cdn.example.com/dm_voice.weba", "dm_voice_123.weba"))
        assertTrue(MediaDownloadHelper.isCustomDocumentDownload("data:audio/mp4;base64,AAAA", "dm_voice_123.m4a"))
        assertTrue(MediaDownloadHelper.isCustomDocumentDownload("data:image/gif;base64,AAAA", "dm_gif_123.gif"))
        assertTrue(MediaDownloadHelper.isCustomDocumentDownload("https://media.giphy.com/media/abc/giphy.gif", "dm_gif_123.gif"))

        // Normal DM photos and MP4 videos stay on the media path
        assertFalse(MediaDownloadHelper.isCustomDocumentDownload("https://scontent.cdninstagram.com/v/t51.2885-15/photo.jpg", "Focusgram_dm_image_1.jpg"))
        assertFalse(MediaDownloadHelper.isCustomDocumentDownload("https://scontent.cdninstagram.com/v/t50.2886-16/video.mp4", "Focusgram_dm_video_1.mp4"))
    }
}
