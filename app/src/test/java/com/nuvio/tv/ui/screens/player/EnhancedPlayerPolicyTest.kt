package com.nuvio.tv.ui.screens.player

import org.junit.Assert.*
import org.junit.Test

class EnhancedPlayerPolicyTest {
    @Test fun channelShortcutsDoNotHijackMoviesOrOtherAddonPlayers() {
        assertEquals(0, EnhancedPlayerPolicy.channelStep(false, true, 0))
        assertEquals(1, EnhancedPlayerPolicy.channelStep(true, true, 0))
        assertEquals(-1, EnhancedPlayerPolicy.channelStep(true, false, 0))
        assertEquals(0, EnhancedPlayerPolicy.channelStep(true, true, 2))
    }

    @Test fun aNewTuneInvalidatesThePreviousHandleAndDoesNotRevealSource() {
        val store = TuneStore<String>()
        val id = store.replace("https://example.org/stream?account=private")
        assertFalse(id.contains("example.org"))
        assertEquals("https://example.org/stream?account=private", store.resolve(id))
        val next = store.replace("new")
        assertNull(store.resolve(id))
        store.clear(id)
        assertEquals("new", store.resolve(next))
        store.clear(next)
        assertNull(store.resolve(next))
    }

    @Test fun controlFocusReachesTheDockWithOrWithoutSeekBar() {
        assertEquals(GlassZone.SEEK, EnhancedPlayerPolicy.belowPrimary(live = false))
        assertEquals(GlassZone.DOCK, EnhancedPlayerPolicy.belowPrimary(live = true))
    }
}
