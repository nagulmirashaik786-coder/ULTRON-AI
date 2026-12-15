package com.ultron.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MediaUrlRulesTest {
    @Test
    fun extractsUrlFromSharedText() {
        assertEquals("https://cdn.example.com/clip.mp4", MediaUrlRules.extractFirstUrl("Watch this: https://cdn.example.com/clip.mp4"))
    }

    @Test
    fun trimsTrailingPunctuationFromSharedUrl() {
        assertEquals("https://cdn.example.com/clip.mp4", MediaUrlRules.extractFirstUrl("https://cdn.example.com/clip.mp4."))
    }

    @Test
    fun returnsNullWhenSharedTextHasNoUrl() {
        assertEquals(null, MediaUrlRules.extractFirstUrl("just some text"))
    }

    @Test
    fun acceptsHttpsMediaUrl() {
        assertEquals("cdn.example.com", MediaUrlRules.validate("https://cdn.example.com/clip.mp4").host)
    }

    @Test
    fun acceptsHttpDirectLink() {
        assertEquals("media.example.com", MediaUrlRules.validate("http://media.example.com/audio.mp3").host)
    }

    @Test
    fun rejectsNonWebSchemes() {
        assertThrows(IllegalArgumentException::class.java) {
            MediaUrlRules.validate("file:///sdcard/video.mp4")
        }
    }

    @Test
    fun rejectsMissingHost() {
        assertThrows(IllegalArgumentException::class.java) {
            MediaUrlRules.validate("https:///video.mp4")
        }
    }

    @Test
    fun rejectsEmbeddedCredentials() {
        assertThrows(IllegalArgumentException::class.java) {
            MediaUrlRules.validate("https://user:pass@cdn.example.com/video.mp4")
        }
    }

    @Test
    fun rejectsBlankUrl() {
        assertThrows(IllegalArgumentException::class.java) {
            MediaUrlRules.validate("  ")
        }
    }

    @Test
    fun rejectsOutOfRangeNetworkPort() {
        assertThrows(IllegalArgumentException::class.java) {
            MediaUrlRules.validate("https://cdn.example.com:70000/video.mp4")
        }
    }

    @Test
    fun rejectsZeroNetworkPort() {
        assertThrows(IllegalArgumentException::class.java) {
            MediaUrlRules.validate("https://cdn.example.com:0/video.mp4")
        }
    }

    @Test
    fun rejectsOversizedUrl() {
        assertThrows(IllegalArgumentException::class.java) {
            MediaUrlRules.validate("https://cdn.example.com/" + "a".repeat(8200))
        }
    }
}
