package com.nuvio.tv.ui.screens.livetv

/** In-memory only. CH+/− follows the currently selected group, not the entire source. */
object LiveChannelSession {
    private var channels = emptyList<LiveChannel>()
    private var index = -1
    private var active: (() -> Boolean)? = null

    @Synchronized
    internal fun select(available: List<LiveChannel>, channel: LiveChannel, valid: () -> Boolean) {
        channels = available
        active = valid
        open(channel)
    }

    @Synchronized
    fun open(channel: LiveChannel) {
        index = channels.indexOf(channel)
        if (index < 0 || active?.invoke() != true) clear()
    }

    @Synchronized
    fun step(delta: Int): LiveChannel? {
        if (index < 0 || active?.invoke() != true) {
            clear()
            return null
        }
        val size = channels.size
        index = ((index.toLong() + delta) % size + size).toInt() % size
        return channels[index]
    }

    @Synchronized
    internal fun clear() {
        index = -1
        channels = emptyList()
        active = null
    }
}
