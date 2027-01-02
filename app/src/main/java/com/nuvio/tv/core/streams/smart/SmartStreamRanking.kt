package com.nuvio.tv.core.streams.smart

/** Snapshot for one source search. An unknown capability is not a negative result. */
data class SmartStreamProfile(
    val displayHeight: Int = 1080,
    val ramMb: Int? = null,
    val decoderHeights: Map<String, Int>? = null,
    val hdr10: Boolean? = null,
    val dolbyVision: Boolean? = null,
    val hlg: Boolean? = null,
    val downstreamKbps: Int? = null,
    val runtimeMinutes: Int = 100,
    val languageTags: Set<String> = emptySet()
)

internal data class SmartStreamHints(
    val text: String,
    val sizeBytes: Long? = null,
    val playable: Boolean = true,
    val immediate: Boolean = true,
    val sameGroup: Boolean = false
)

internal object SmartStreamRanking {
    private val resolution = Regex("""(?<![a-z0-9])(4320p?|8k|2160p?|4k|uhd|1440p?|1080[pi]?|fhd|720p?|576p?|480p?|360p?)(?![a-z0-9])""")

    private val codec = Regex("""\b(av1|av01|hevc|[hx]\.?265|avc|[hx]\.?264|vp9)\b""")
    private val hdr = Regex("""\bhdr(?:10)?\b""")
    private val dv = Regex("""\b(?:dv|dovi|dolby[ .-]?vision)\b""")
    private val hlg = Regex("""\bhlg\b""")

    fun <T> best(items: List<T>, profile: SmartStreamProfile, hints: (T) -> SmartStreamHints): T? =
        items.asSequence().mapNotNull { item -> score(hints(item), profile)?.let { item to it } }
            .maxByOrNull { it.second }?.first

    /** Score once per item. Stable order preserves source priority, including Usenet, on ties. */
    fun <T> rank(items: List<T>, profile: SmartStreamProfile, hints: (T) -> SmartStreamHints): List<T> =
        items.map { it to score(hints(it), profile) }.sortedByDescending { it.second }.map { it.first }

    private val word = Regex("""[a-z]+""")

    private fun score(hints: SmartStreamHints, profile: SmartStreamProfile): Int? {
        if (!hints.playable) return null
        val text = hints.text.lowercase().replace('_', ' ')
        val height = when (val tag = resolution.find(text)?.value) {
            "8k" -> 4320
            "4k", "uhd" -> 2160
            "fhd" -> 1080
            else -> tag?.takeWhile(Char::isDigit)?.toIntOrNull() ?: 0
        }
        val format = when (val tag = codec.find(text)?.value) {
            null -> null
            "av1", "av01" -> "av1"
            "vp9" -> "vp9"
            else -> if (tag.endsWith("265") || tag == "hevc") "hevc" else "avc"
        }
        val decoders = profile.decoderHeights
        if (decoders != null) {
            val limit = if (format != null) decoders[format] ?: return null else decoders.values.maxOrNull()
            if (limit != null && height > limit) return null
        }
        // A hybrid DV/HDR10 release can use its base layer on an HDR10 display.
        val hasDv = dv.containsMatchIn(text)
        val hasHdr = hdr.containsMatchIn(text)
        val hasHlg = hlg.containsMatchIn(text)
        if (hasDv || hasHdr || hasHlg) {
            if (!(hasDv && profile.dolbyVision != false || hasHdr && profile.hdr10 != false ||
                    hasHlg && profile.hlg != false)) return null
        }
        var score = when {
            height > profile.displayHeight -> 5
            height >= 2160 -> 90
            height >= 1080 -> 60
            height >= 720 -> 35
            height > 0 -> 15
            else -> 20
        }
        // Link speed is an estimate, not a speed test. Leave headroom for bitrate peaks.
        val kbps = hints.sizeBytes?.takeIf { it > 0 }?.let {
            it * 8.0 / (profile.runtimeMinutes.coerceAtLeast(1) * 60_000.0)
        } ?: when {
            "remux" in text -> 50_000.0
            height >= 2160 -> 20_000.0
            height >= 1080 -> 6_000.0
            else -> 2_000.0
        }
        profile.downstreamKbps?.takeIf { it > 0 }?.let { speed ->
            score -= when {
                kbps > speed -> 65
                kbps > speed * 0.75 -> 35
                else -> 0
            }
        }
        if (profile.ramMb != null && profile.ramMb in 1..2048 && kbps >= 20_000) score -= 40
        if (hints.sameGroup) score += 12
        if (!hints.immediate) score -= 45
        if (hasDv && profile.dolbyVision == true || hasHdr && profile.hdr10 == true ||
            hasHlg && profile.hlg == true) score += 6
        if (profile.languageTags.isNotEmpty() && word.findAll(text).any { it.value in profile.languageTags }) {
            score += 10
        }
        return score
    }
}
