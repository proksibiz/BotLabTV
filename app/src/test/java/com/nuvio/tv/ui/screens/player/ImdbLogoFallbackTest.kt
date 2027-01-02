package com.nuvio.tv.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImdbLogoFallbackTest {
    @Test fun imdbIdsMapToTitleLogo() {
        assertEquals("https://images.metahub.space/logo/medium/tt21357150/img", imdbLogoFallback("tt21357150"))
        assertEquals("https://images.metahub.space/logo/medium/tt0944947/img", imdbLogoFallback("tt0944947:1:2"))
    }

    @Test fun otherIdsHaveNoFallback() {
        assertNull(imdbLogoFallback("tmdb:1003596"))
        assertNull(imdbLogoFallback("live-123"))
        assertNull(imdbLogoFallback(null))
    }
}
