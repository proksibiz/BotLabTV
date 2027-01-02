package com.nuvio.tv.core.streams.smart

import com.nuvio.tv.core.player.StreamAutoPlaySelector
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import com.nuvio.tv.domain.model.StreamDebridCacheState
import com.nuvio.tv.domain.model.StreamDebridCacheStatus
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SmartSelectionTest {
    private val first = Stream(
        name = "720p", title = null, description = null, url = "https://example.org/a", ytId = null,
        infoHash = null, fileIdx = null, externalUrl = null, addonName = "A", addonLogo = null,
        behaviorHints = StreamBehaviorHints(null, "last", null, null)
    )
    private val second = first.copy(name = null, addonName = "B", url = "https://example.org/b",
        behaviorHints = first.behaviorHints?.copy(bingeGroup = "other", filename = "Film.1080p.HEVC.mkv"))

    private fun pick(items: List<Stream>, allowed: Set<String> = emptySet()) =
        StreamAutoPlaySelector.selectAutoPlayStream(
            streams = items, mode = StreamAutoPlayMode.SMART, regexPattern = "",
            source = StreamAutoPlaySource.INSTALLED_ADDONS_ONLY, installedAddonNames = setOf("A", "B"),
            selectedAddons = allowed, selectedPlugins = emptySet(), preferredBingeGroup = "last",
            preferBingeGroupInSelection = true, smartProfile = SmartStreamProfile(hdr10 = false)
        )

    @Test fun smartPreservesIdentityAndAppliesSourceScopeBeforeContinuity() {
        val streams = listOf(first, second)
        assertSame(second, pick(streams))
        assertSame(first, pick(streams, setOf("A")))
        assertNull(pick(streams, setOf("C")))
        assertSame(second, StreamAutoPlaySelector.rankSmartStreams(streams, SmartStreamProfile()).first())
    }

    @Test fun noEligibleCandidateLeavesSelectionManual() {
        val checking = first.copy(url = null, infoHash = "a".repeat(40),
            debridCacheStatus = StreamDebridCacheStatus("torbox", "Torbox", StreamDebridCacheState.CHECKING))
        assertNull(pick(listOf(checking, first.copy(url = ""), first.copy(url = null, externalUrl = "nuvio://page"),
            first.copy(name = "1080p HDR10"))))
    }
}
