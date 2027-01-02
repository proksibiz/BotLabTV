package com.nuvio.tv.ui.screens.livetv

import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.GZIPOutputStream
import org.junit.Assert.*
import org.junit.Test

class LiveTvTest {
    private val base = "https://example.invalid/list/main.m3u"

    @Test fun readsExtendedPlaylistWithRelativeResourcesAndDuplicateStationIds() {
        val list = parsePlaylist(("\uFEFF" + """
            #EXTM3U x-tvg-url="../guide.xml.gz"
            #EXTINF:-1 tvg-id="a" tvg-logo="/logo.png" group-title="Local, HD",News, East
            ./east.m3u8
            #EXTINF:-1 tvg-id="a" tvg-name="West"
            #EXTGRP:Regional
            https://example.invalid/west
        """.trimIndent()).byteInputStream(), base)
        assertEquals("https://example.invalid/guide.xml.gz", list.guideUrl)
        assertEquals(listOf("News, East", "West"), list.channels.map { it.name })
        assertEquals(listOf("Local, HD", "Regional"), list.channels.map { it.group })
        val first = list.channels.first()
        assertEquals("a", first.tvgId)
        assertEquals("https://example.invalid/logo.png", first.logo)
        assertEquals("https://example.invalid/list/east.m3u8", first.url)
        assertNotEquals(first.id, list.channels.last().id)
    }

    @Test fun scopesAndSanitizesPlaybackHeaders() {
        val list = parsePlaylist("""
            #EXTM3U url-tvg="https://example.invalid/x.xml"
            #EXTINF:-1,One
            #EXTVLCOPT:http-user-agent=TV Box
            #KODIPROP:inputstream.adaptive.stream_headers=Referer=https%3A%2F%2Fexample.invalid%2F&Origin=test
            https://example.invalid/one|Origin=override&X-Invalid=x%0d%0abad&Host=spoof
            https://example.invalid/two
        """.trimIndent().byteInputStream(), null)
        assertEquals("https://example.invalid/x.xml", list.guideUrl)
        assertEquals(mapOf("User-Agent" to "TV Box", "Referer" to "https://example.invalid/", "Origin" to "override"), list.channels.first().headers)
        assertTrue(list.channels.last().headers.isEmpty())
    }

    @Test fun ignoresUnsupportedSchemesAndDoesNotTurnErrorPagesOrHlsSegmentsIntoChannels() {
        for (bad in listOf("<html>error</html>", "file:///private", "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6,\n1.ts")) {
            assertTrue(parsePlaylist(bad.byteInputStream(), base).channels.isEmpty())
        }
    }

    @Test(expected = java.io.IOException::class)
    fun rejectsOversizedPlaylistLines() {
        parsePlaylist("a".repeat(70_000).byteInputStream(), null)
    }

    private val now = Instant.parse("2026-04-01T00:30:00Z").toEpochMilli()
    private val station = LiveChannel("1", "North", base, tvgId = "TV1", tvgName = "Channel One")

    @Test fun readsXmltvInTimeOrderAndRollsOverExactlyAtStop() {
        val xml = """<tv>
            <programme channel="tv1" start="20260401010000" stop="20260401020000"><title>B</title></programme>
            <programme channel="tv1" start="20260401080000 +0800" stop="20260401090000 +0800"><title>News &amp; Sport</title><title>Alt</title></programme>
            <programme channel="tv1" start="oops" stop="20260401130000"><title>Malformed</title></programme>
            <programme channel="tv1" start="20260331000000" stop="20260331010000"><title>Past</title></programme>
            <programme channel="tv1" start="20260403000000" stop="20260403010000"><title>Too far</title></programme>
        </tv>"""
        val schedule = parseGuide(xml.byteInputStream(), listOf(station), now).getValue(station.id)
        assertEquals(listOf("News & Sport", "B"), schedule.map { it.title })
        assertEquals(schedule.first(), schedule.nowNext(now).first)
        assertEquals(schedule.last(), schedule.nowNext(now).second)
        assertEquals(schedule.last(), schedule.nowNext(schedule.first().end).first)
        assertNull(schedule.nowNext(schedule.last().end).first)
    }

    @Test fun matchesUniqueAliasesInGzipButNeverGuessesBetweenNames() {
        val xml = """<tv>
            <channel id="x"><display-name>Channel One</display-name><display-name>Other</display-name></channel>
            <channel id="y"><display-name>Other</display-name></channel>
            <programme channel="x" start="202604010000" stop="202604010100"><title>X</title></programme>
            <programme channel="y" start="202604010000" stop="202604010100"><title>Y</title></programme>
        </tv>"""
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(xml.toByteArray()) }
        val channels = listOf(station, LiveChannel("2", "Other", base), station.copy(id = "3", tvgId = "y"))
        val matches = parseGuide(bytes.toByteArray().inputStream(), channels, now)
        assertEquals("X", matches.getValue("1").single().title)
        assertFalse("2" in matches)
        assertEquals("Y", matches.getValue("3").single().title)
    }

    @Test fun ignoresAmbiguousAliasesButMatchesExactId() {
        val xml = """<tv>
            <channel id="x"><display-name>Shared</display-name></channel>
            <channel id="y"><display-name>Shared</display-name></channel>
            <programme channel="x" start="202604010000" stop="202604010100"><title>X</title></programme>
            <programme channel="y" start="202604010000" stop="202604010100"><title>Y</title></programme>
            <programme channel="tv1" start="202604010000" stop="202604010100"><title>Exact</title></programme>
        </tv>"""
        val schedule = parseGuide(xml.byteInputStream(), listOf(station.copy(name = "Shared", tvgId = "tv1"), LiveChannel("other", "Shared", base)), now)
        assertEquals("Exact", schedule.getValue("1").single().title)
        assertFalse("other" in schedule)
    }

    @Test(expected = Exception::class)
    fun rejectsXmlEntityDeclarations() {
        parseGuide("""<!DOCTYPE tv [<!ENTITY x "no">]><tv/>""".byteInputStream(), listOf(station), now)
    }

    @Test fun stepsWithinSelectionAndDropsExpiredProfile() {
        val other = station.copy(id = "2")
        var active = true
        LiveChannelSession.select(listOf(station, other), station) { active }
        LiveChannelSession.open(station)
        assertEquals(other, LiveChannelSession.step(-1))
        assertEquals(station, LiveChannelSession.step(1))
        LiveChannelSession.open(other)
        assertEquals(station, LiveChannelSession.step(1))
        active = false
        assertNull(LiveChannelSession.step(1))
        active = true
        assertNull(LiveChannelSession.step(1))
    }

    @Test fun distinguishesPickedDocumentsFromHttpInputAndOverridesEmbeddedGuide() {
        val local = LiveSource("content://documents/item", "", document = true)
        assertTrue(local.valid())
        assertFalse(local.copy(document = false).valid())
        assertFalse(local.copy(guide = "file:///invalid").valid())
        assertEquals(base, local.guideFor(base))
        assertEquals(base, LiveSource(base, base).guideFor("https://example.invalid/from-playlist"))
        assertFalse(base in LiveSource(base, base).toString())
    }
}
