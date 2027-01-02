package com.nuvio.tv.ui.screens.livetv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class BotlabLivePlaylistTest {
    private val token = "AbC_def-123456789"

    @Test fun firstBotlabAddonGivesAccountPlaylist() {
        assertEquals(
            "https://tv.botlab.my/tv-live/$token.m3u",
            botlabLivePlaylist(listOf("https://v3-cinemeta.strem.io", "https://tv.botlab.my/tv/$token", "https://tv.botlab.my/tv/other12345"))
        )
    }

    @Test fun acceptsManifestSuffixAndTrailingSlash() {
        assertEquals("https://tv.botlab.my/tv-live/$token.m3u", botlabLivePlaylist(listOf("https://tv.botlab.my/tv/$token/manifest.json")))
        assertEquals("https://tv.botlab.my/tv-live/$token.m3u", botlabLivePlaylist(listOf("https://tv.botlab.my/tv/$token/")))
    }

    @Test fun ignoresLookalikesAndPlainHttp() {
        assertNull(botlabLivePlaylist(listOf(
            "http://tv.botlab.my/tv/$token",
            "https://tv.botlab.my.evil.example/tv/$token",
            "https://tv.botlab.my/tv/short",
            "https://tv.botlab.my/tv/$token/extra"
        )))
        assertNull(botlabLivePlaylist(emptyList()))
    }

    @Test fun managedSourceIsValidAndRedacted() {
        val source = LiveSource("https://tv.botlab.my/tv-live/$token.m3u", "", managed = true)
        assert(source.valid())
        assertFalse(source.toString().contains(token))
    }
}
