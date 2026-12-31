package com.nuvio.app.features.livetv

import com.nuvio.app.features.addons.AddonRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Syncs an installed BotLab TV `/bt/<token>/manifest.json` Nuvio addon into the native Live TV tab.
 * Adding/enabling the addon automatically adds our token-gated Astro live M3U to LiveTvRepository,
 * which makes the bottom Live TV menu appear (`hasPlaylist && isNavigationEnabled`) and populates EPG.
 * Removing/disabling removes only playlists managed by us (`/bt-live/` in source), leaving user playlists alone.
 */
internal object BotLabLiveAutoSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val syncMutex = Mutex()
    private var lastSig: String? = null
    private val addonRegex = Regex("""^(https?://[^/]+)/bt/([A-Za-z0-9_-]+)/manifest\.json$""", RegexOption.IGNORE_CASE)
    private const val PLAYLIST_NAME = "BotLab Live TV"
    private const val EPG_URL = "https://astro.210.187.49.120.sslip.io/epg/epg.xml"

    fun scheduleSync() {
        scope.launch {
            withContext(Dispatchers.Main) {
                syncMutex.withLock {
                    runCatching { syncLocked() }
                }
            }
        }
    }

    private fun syncLocked() {
        val match = try {
            AddonRepository.uiState.value.addons.asSequence()
                .filter { it.enabled }
                .mapNotNull { addon ->
                    val u = addon.manifestUrl.trim().substringBefore('?')
                    val m = addonRegex.find(u) ?: return@mapNotNull null
                    Pair(m.groupValues[1].trimEnd('/'), m.groupValues[2])
                }
                .firstOrNull()
        } catch (_: Throwable) { null }

        LiveTvRepository.ensureLoaded()
        val state = LiveTvRepository.uiState.value
        val currentManaged = state.playlists.filter {
            it.type == LiveTvPlaylistType.Url && it.source.contains("/bt-live/")
        }
        val sig = "${match?.second}|${state.playlists.size}|" +
            currentManaged.joinToString(",") { "${it.source}:${it.isEnabled}" }

        if (match == null) {
            if (currentManaged.isNotEmpty()) {
                currentManaged.forEach { LiveTvRepository.removePlaylist(it.id) }
                lastSig = sig
            }
            return
        }

        val (origin, token) = match
        val targetUrl = "$origin/bt-live/$token.m3u"
        val exactExisting = LiveTvRepository.uiState.value.playlists.firstOrNull {
            it.type == LiveTvPlaylistType.Url && it.source.equals(targetUrl, ignoreCase = true)
        }
        val needsChange = exactExisting == null || !exactExisting.isEnabled || currentManaged.size != 1

        if (!needsChange && lastSig == sig) {
            LiveTvRepository.addEpgSource("Astro EPG", EPG_URL)
            LiveTvRepository.ensureChannelsLoaded()
            return
        }

        if (exactExisting != null && exactExisting.isEnabled) {
            currentManaged.filter { it.id != exactExisting.id }.forEach { LiveTvRepository.removePlaylist(it.id) }
        } else {
            currentManaged.forEach { LiveTvRepository.removePlaylist(it.id) }
            LiveTvRepository.addPlaylistUrl(PLAYLIST_NAME, targetUrl)
        }
        LiveTvRepository.addEpgSource("Astro EPG", EPG_URL)
        LiveTvRepository.refreshEpg(force = false)
        LiveTvRepository.ensureChannelsLoaded()
        lastSig = sig
    }
}
