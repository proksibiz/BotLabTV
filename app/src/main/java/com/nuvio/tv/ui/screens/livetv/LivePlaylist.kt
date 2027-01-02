package com.nuvio.tv.ui.screens.livetv

import java.io.IOException
import java.io.InputStream
import java.net.URLDecoder
import java.net.URI
import java.util.UUID

data class LiveChannel(
    val id: String,
    val name: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val logo: String? = null,
    val group: String = "",
    val tvgId: String = "",
    val tvgName: String = ""
) {
    override fun toString() = "LiveChannel(id=$id)"
}

internal data class LiveSource(
    val playlist: String,
    val guide: String,
    val document: Boolean = false,
    /** Derived from the installed BotLab addon. Never persisted, so a personal source always wins. */
    val managed: Boolean = false
) {
    fun valid(): Boolean {
        val validSource = if (document) playlist.startsWith("content://") else webUrl(playlist) != null
        return validSource && (guide.isBlank() || webUrl(guide) != null)
    }

    fun guideFor(embedded: String?): String? = guide.takeIf { it.isNotBlank() } ?: embedded
    override fun toString() = "LiveSource(document=$document, managed=$managed)"
}

private val botlabAddonUrl = Regex("""^https://tv\.botlab\.my/tv/([A-Za-z0-9_-]{8,120})(?:/manifest\.json)?/?$""", RegexOption.IGNORE_CASE)

/** First enabled BotLab account addon gives the account's Live TV playlist; its header carries the EPG URL. */
internal fun botlabLivePlaylist(enabledAddonUrls: List<String>): String? =
    enabledAddonUrls.firstNotNullOfOrNull { botlabAddonUrl.matchEntire(it.trim())?.groupValues?.get(1) }
        ?.let { "https://tv.botlab.my/tv-live/$it.m3u" }

internal class LivePlaylist(val channels: List<LiveChannel>, val guideUrl: String?)

private fun guideUrl(value: String?, base: URI?): String? = value?.splitToSequence(',', ' ')?.map(String::trim)?.firstNotNullOfOrNull { webUrl(it, base) }

private val attribute = Regex("""(?:^|\s)([\w-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s,]+))""")

private fun attributes(line: String): Map<String, String> = attribute.findAll(line).associate {
    it.groupValues[1].lowercase() to (it.groups[2] ?: it.groups[3] ?: it.groups[4])!!.value.trim()
}

internal fun webUrl(value: String?, base: URI? = null): String? {
    if (value.isNullOrBlank()) return null
    val uri = runCatching { base?.resolve(value) ?: URI(value) }.getOrNull() ?: return null
    return uri.toString().takeIf {
        !uri.host.isNullOrEmpty() && (uri.scheme.equals("https", true) || uri.scheme.equals("http", true))
    }
}

private fun MutableMap<String, String>.addHeader(key: String, value: String) {
    val name = when (key.trim().lowercase()) {
        "user-agent", "http-user-agent" -> "User-Agent"
        "referer", "referrer", "http-referer", "http-referrer" -> "Referer"
        "origin", "http-origin" -> "Origin"
        "cookie", "http-cookie" -> "Cookie"
        "authorization", "http-authorization" -> "Authorization"
        else -> return
    }
    if (value.isNotBlank() && value.length <= 8192 && value.all { it in ' '..'~' }) put(name, value.trim())
}

private fun MutableMap<String, String>.addHeaders(encoded: String) {
    for (pair in encoded.splitToSequence('&')) {
        if ('=' !in pair) continue
        val value = runCatching { URLDecoder.decode(pair.substringAfter('='), "UTF-8") }.getOrNull() ?: continue
        addHeader(pair.substringBefore('='), value)
    }
}

// Limit individual lines before allocating a String, including for non-playlist responses.
private inline fun InputStream.playlistLines(consume: (String) -> Unit) {
    reader().use { reader ->
        val buffer = CharArray(8192)
        val line = StringBuilder()
        var total = 0
        while (true) {
            val count = reader.read(buffer)
            if (count < 0) break
            total += count
            if (total > 16 * 1024 * 1024) throw IOException()
            for (i in 0 until count) {
                when (val c = buffer[i]) {
                    '\r', '\n' -> if (line.isNotEmpty()) {
                        consume(line.toString())
                        line.setLength(0)
                    }
                    else -> {
                        if (line.length >= 65536) throw IOException()
                        line.append(c)
                    }
                }
            }
        }
        if (line.isNotEmpty()) consume(line.toString())
    }
}

internal fun parsePlaylist(input: InputStream, source: String?): LivePlaylist {
    val base = source?.let { URI(it) }
    val channels = mutableListOf<LiveChannel>()
    var guide: String? = null
    var info = emptyMap<String, String>()
    var title = ""
    var group = ""
    val headers = mutableMapOf<String, String>()
    var extended = false
    input.playlistLines { raw ->
        val line = raw.removePrefix("\uFEFF").trim()
        when {
            line.startsWith("#EXTM3U", true) -> {
                val attrs = attributes(line)
                guide = guideUrl(attrs["url-tvg"] ?: attrs["x-tvg-url"], base)
            }
            line.startsWith("#EXTINF:", true) -> {
                headers.clear()
                extended = true
                var quote: Char? = null
                val split = line.indexOfFirst {
                    if (it == quote) quote = null
                    else if (quote == null && (it == '"' || it == '\'')) quote = it
                    it == ',' && quote == null
                }
                info = attributes(if (split < 0) line else line.take(split))
                title = if (split < 0) "" else line.substring(split + 1).trim()
                group = info["group-title"].orEmpty()
            }
            line.startsWith("#EXTGRP:", true) -> group = line.substringAfter(':').trim()
            line.startsWith("#EXT-X-", true) -> return LivePlaylist(emptyList(), null)
            line.startsWith("#EXTVLCOPT:", true) -> {
                val opt = line.substringAfter(':')
                headers.addHeader(opt.substringBefore('='), opt.substringAfter('=', ""))
            }
            line.startsWith("#KODIPROP:", true) && line.substringBefore('=').endsWith("stream_headers", true) ->
                headers.addHeaders(line.substringAfter('=', ""))
            line.isNotBlank() && !line.startsWith('#') -> {
                val url = webUrl(line.substringBefore('|').trim(), base.takeIf { extended })
                if ('|' in line) headers.addHeaders(line.substringAfter('|'))
                if (url != null) {
                    val tvgName = info["tvg-name"].orEmpty()
                    val name = title.ifBlank { tvgName.ifBlank { URI(url).host } }
                    val id = UUID.nameUUIDFromBytes("${channels.size}:$url".toByteArray()).toString()
                    if (channels.size >= 25000) throw IOException()
                    channels += LiveChannel(id, name, url, headers.toMap(), logo = webUrl(info["tvg-logo"], base),
                        group = group, tvgId = info["tvg-id"].orEmpty(), tvgName = tvgName)
                }
                headers.clear()
                extended = false
                info = emptyMap()
                title = ""
                group = ""
            }
        }
    }
    return LivePlaylist(channels, guide)
}
