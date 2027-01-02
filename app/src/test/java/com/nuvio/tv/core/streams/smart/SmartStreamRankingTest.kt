package com.nuvio.tv.core.streams.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmartStreamRankingTest {
    private val tv = SmartStreamProfile(displayHeight = 2160, ramMb = 4096)

    @Test fun fourGbBoxPrefersNativeOutputNotFirstAddon() {
        val results = listOf("Addon A · 1080p", "Addon B · 4K HEVC")
        assertEquals(results[1], SmartStreamRanking.best(results, tv) { SmartStreamHints(it) })
        assertEquals(results[0], SmartStreamRanking.best(results, tv.copy(displayHeight = 1080)) { SmartStreamHints(it) })
    }
    @Test fun decoderLimitAndHdrAreNotInferredFromScreenSize() {
        val sdr = tv.copy(decoderHeights = mapOf("hevc" to 2160, "avc" to 1080), hdr10 = false, dolbyVision = false)
        val results = listOf("2160p AV1", "2160p x264", "2160p DV", "4k HDR10+", "1080p H.264")
        assertEquals(results.last(), SmartStreamRanking.best(results, sdr) { SmartStreamHints(it) })
        assertNull(SmartStreamRanking.best(results.dropLast(1), sdr) { SmartStreamHints(it) })
        assertEquals("4k HDR10+", SmartStreamRanking.best(results, sdr.copy(hdr10 = true)) { SmartStreamHints(it) })
    }

    @Test fun lowBandwidthAndLimitedMemoryPenalizeHeavySources() {
        val big = SmartStreamHints("4k remux", sizeBytes = 32_000_000_000)
        val hd = SmartStreamHints("1080p", sizeBytes = 3_000_000_000)
        val options = listOf(big, hd)
        assertEquals(big, SmartStreamRanking.best(options, tv.copy(downstreamKbps = 100_000)) { it })
        assertEquals(hd, SmartStreamRanking.best(options, tv.copy(downstreamKbps = 10_000)) { it })
        assertEquals(hd, SmartStreamRanking.best(options, tv.copy(ramMb = 1536)) { it })
    }

    @Test fun languageAndContinuityBreakTiesButDoNotBeatCompatibility() {
        val candidates = listOf(
            SmartStreamHints("1080p ENG"), SmartStreamHints("1080p Malay"),
            SmartStreamHints("1080p Malay", sameGroup = true), SmartStreamHints("4k DV Malay", sameGroup = true)
        )
        val profile = tv.copy(dolbyVision = false, languageTags = setOf("ms", "malay"))
        assertEquals(candidates[2], SmartStreamRanking.best(candidates, profile) { it })
        assertEquals(candidates[1], SmartStreamRanking.best(candidates.take(2), profile) { it })
    }

    @Test fun manualRankingRetainsRejectedRowsAndStableTies() {
        val items = listOf("4k DV", "1080p A", "1080p B", "4k HEVC", "link")
        val profile = tv.copy(dolbyVision = false)
        val ranked = SmartStreamRanking.rank(items, profile) { SmartStreamHints(it, playable = it != "link") }
        assertEquals(listOf(items[3], items[1], items[2], items[0], items[4]), ranked)
        assertNull(SmartStreamRanking.best(items, profile) { SmartStreamHints(it, playable = false) })
        assertNull(SmartStreamRanking.best(emptyList<String>(), tv) { SmartStreamHints(it) })
    }

    @Test fun directSourceBeatsAnUnresolvedAlternative() {
        val options = listOf(SmartStreamHints("4K", immediate = false), SmartStreamHints("1080p"))
        assertEquals(options.last(), SmartStreamRanking.best(options, tv) { it })
    }
}
