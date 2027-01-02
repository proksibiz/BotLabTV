package com.nuvio.tv.ui.screens.player

import java.util.UUID

internal enum class GlassZone { SEEK, DOCK }

internal object EnhancedPlayerPolicy {
    fun belowPrimary(live: Boolean) = if (live) GlassZone.DOCK else GlassZone.SEEK

    fun channelStep(inGuideSession: Boolean, forward: Boolean, repeats: Int): Int = when {
        !inGuideSession || repeats != 0 -> 0
        forward -> 1
        else -> -1
    }
}

/** Only an opaque handle enters NavController and saved state. URLs/headers stay in RAM. */
internal class TuneStore<T : Any> {
    private var current: Pair<String, T>? = null

    @Synchronized fun replace(item: T): String {
        val id = "live-" + UUID.randomUUID().toString()
        current = id to item
        return id
    }

    @Synchronized fun resolve(id: String?): T? = current?.takeIf { it.first == id }?.second

    @Synchronized fun clear(id: String?) {
        if (current?.first == id) current = null
    }
}
