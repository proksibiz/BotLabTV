package com.nuvio.tv.ui.screens.livetv

import java.io.FilterReader
import java.io.IOException
import java.io.InputStream
import java.io.Reader
import java.util.zip.GZIPInputStream
import java.io.StringReader
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler

internal data class Programme(val start: Long, val end: Long, val title: String)
internal typealias LiveGuide = Map<String, List<Programme>>

internal fun List<Programme>.nowNext(now: Long): Pair<Programme?, Programme?> =
    lastOrNull { it.start <= now && it.end > now } to firstOrNull { it.start > now }

private val timestamp = DateTimeFormatter.ofPattern("uuuuMMddHHmmss", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)

private fun time(value: String?): Long? {
    if (value == null) return null
    val digits = value.takeWhile(Char::isDigit)
    val zone = value.drop(digits.length).trim().ifBlank { "Z" }
    return try {
        LocalDateTime.parse(if (digits.length == 12) digits + "00" else digits, timestamp).toInstant(ZoneOffset.of(zone)).toEpochMilli()
    } catch (_: java.time.DateTimeException) {
        null
    }
}

internal fun parseGuide(input: InputStream, channels: List<LiveChannel>, now: Long): LiveGuide {
    val handler = GuideHandler(channels, now)
    val parser = SAXParserFactory.newInstance().newSAXParser().xmlReader
    parser.setFeature("http://xml.org/sax/features/external-general-entities", false)
    parser.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
    parser.entityResolver = handler
    parser.contentHandler = handler
    parser.errorHandler = handler
    val buffered = input.buffered()
    buffered.mark(2)
    val gzip = buffered.read() == 0x1f && buffered.read() == 0x8b
    buffered.reset()
    val decoded = if (gzip) GZIPInputStream(buffered) else buffered
    GuideReader(decoded.reader()).use { parser.parse(InputSource(it)) }
    return handler.result()
}

// Android's Expat does not support Xerces' disallow-doctype-decl. Permit the
// standard XMLTV SYSTEM doctype but reject entity declarations before parsing.
private class GuideReader(reader: Reader) : FilterReader(reader) {
    private val forbidden = "<!ENTITY"
    private var matched = 0
    private var remaining = 128 * 1024 * 1024

    private fun checkChar(c: Char) {
        if (--remaining < 0) throw IOException()
        matched = when (c) {
            forbidden[matched] -> matched + 1
            '<' -> 1
            else -> 0
        }
        if (matched == forbidden.length) throw IOException()
    }

    override fun read(): Int = super.read().also { if (it >= 0) checkChar(it.toChar()) }

    override fun read(buffer: CharArray, offset: Int, count: Int): Int {
        val size = super.read(buffer, offset, count)
        for (i in offset until offset + size) checkChar(buffer[i])
        return size
    }
}

private class GuideHandler(private val channels: List<LiveChannel>, private val now: Long) : DefaultHandler() {
    private val explicitIds = channels.mapTo(mutableSetOf()) { it.tvgId.lowercase() }
    private val wanted = channels.mapTo(mutableSetOf()) { it.tvgId.lowercase() }
    private val names = channels.flatMap { listOf(it.tvgName.lowercase(), it.name.lowercase()) }.toSet()
    private val earlyProgrammes = mutableListOf<Pair<String, Programme>>()
    private val aliases = mutableMapOf<String, MutableList<String>>()
    private val byId = mutableMapOf<String, MutableList<Programme>>()
    private var station = ""
    private var depth = 0
    private var id = ""
    private var start = 0L
    private var end = 0L
    private var reading = false
    private val text = StringBuilder()
    private var total = 0

    override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))


    override fun startElement(uri: String, localName: String, name: String, attrs: Attributes) {
        depth++
        if (depth > 64 || (depth == 1 && name != "tv")) throw SAXException()
        if (depth == 2 && name == "channel") {
            station = attrs.getValue("id")?.trim()?.lowercase().orEmpty()
        }
        if (depth == 3 && name == "display-name" && station.isNotEmpty()) {
            text.setLength(0)
            reading = true
            return
        }
        if (depth == 2 && name == "programme") {
            text.setLength(0)
            id = ""
            val key = attrs.getValue("channel")?.trim()?.lowercase() ?: return
            if (key.isEmpty()) return
            start = time(attrs.getValue("start")) ?: return
            if (start >= now + 86_400_000L) return
            end = time(attrs.getValue("stop")) ?: return
            if (end > now && end > start) id = key
        }
        reading = depth == 3 && name == "title" && id.isNotEmpty() && text.isEmpty()
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        if (reading) text.append(ch, start, minOf(length, 256 - text.length))
    }

    override fun endElement(uri: String, localName: String, name: String) {
        reading = false
        if (depth == 2 && name == "channel") station = ""
        if (depth == 3 && name == "display-name" && station.isNotEmpty()) {
            val alias = text.toString().trim().lowercase()
            if (alias.isNotEmpty()) {
                val seen = aliases.getOrPut(alias) { mutableListOf() }
                if (station !in seen) seen += station
            }
        }
        if (depth == 2 && name == "programme" && id.isNotEmpty() && text.isNotBlank()) {
            val entries = byId.getOrPut(id) { mutableListOf() }
            if (total < 120_000 && entries.size < 120) {
                entries += Programme(start, end, text.toString().trim())
                total++
            }
        }
        depth--
    }

    fun result(): LiveGuide {
        byId.values.forEach { entries ->
            val seen = mutableSetOf<Pair<Long, Long>>()
            entries.retainAll { seen.add(it.start to it.end) }
            entries.sortBy(Programme::start)
        }
        return buildMap {
            for (channel in channels) {
                val exact = byId[channel.tvgId.lowercase()]
                val matches = exact ?: listOf(channel.tvgName, channel.name)
                    .filter(String::isNotBlank)
                    .mapNotNull { name ->
                        val key = name.lowercase()
                        if (key in byId && key !in explicitIds - setOf(channel.tvgId.lowercase())) return@mapNotNull key
                        aliases[key]?.takeIf { ids -> ids.none { it in (explicitIds - setOf(channel.tvgId.lowercase())) } }?.singleOrNull()
                    }.filterNotNull().distinct().singleOrNull()?.let(byId::get)
                if (matches != null) put(channel.id, matches)
            }
        }
    }
}
