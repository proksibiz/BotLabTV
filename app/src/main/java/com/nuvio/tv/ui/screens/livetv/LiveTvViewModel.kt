package com.nuvio.tv.ui.screens.livetv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.domain.model.AuthState
import com.nuvio.tv.domain.model.ServerConfiguration
import com.nuvio.tv.domain.model.enabledAddons
import com.nuvio.tv.domain.repository.AddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class LiveOwner(val profile: Int, val account: UUID)
internal enum class LoadStatus { LOADING, UNSET, EMPTY, ERROR, READY }
internal enum class GuideStatus { ABSENT, LOADING, ERROR, EMPTY, READY }

internal data class LiveState(
    val owner: LiveOwner? = null,
    val status: LoadStatus = LoadStatus.LOADING,
    val source: LiveSource? = null,
    val channels: List<LiveChannel> = emptyList(),
    val groups: Map<String, List<LiveChannel>> = emptyMap(),
    val guideStatus: GuideStatus = GuideStatus.ABSENT,
    val guide: LiveGuide = emptyMap()
)

private fun ownerFor(profile: Int?, state: AuthState, server: String): LiveOwner? {
    if (profile == null || state == AuthState.Loading) return null
    val account = (state as? AuthState.FullAccount)?.userId ?: "local"
    return LiveOwner(profile, UUID.nameUUIDFromBytes("$server\n$account".toByteArray()))
}

@HiltViewModel
internal class LiveTvViewModel @Inject constructor(
    private val profiles: ProfileManager,
    private val auth: AuthManager,
    configuration: ServerConfiguration,
    private val repository: LiveTvRepository,
    addons: AddonRepository
) : ViewModel() {
    private val server = configuration.backendUrl
    private val current = MutableStateFlow(LiveState())
    val state = current.asStateFlow()
    private var request: Job? = null
    /** Playlist derived from the installed BotLab addon; follows addon sync/reload/reorder. */
    @Volatile private var accountPlaylist: String? = null

    init {
        viewModelScope.launch {
            combine(
                combine(profiles.resolvedActiveProfileId, auth.authState) { profile, account ->
                    ownerFor(profile, account, server)
                },
                addons.getInstalledAddons().map { list -> botlabLivePlaylist(list.enabledAddons().map { it.baseUrl }) }
            ) { owner, playlist -> owner to playlist }
                .distinctUntilChanged()
                .collect { (owner, playlist) ->
                    accountPlaylist = playlist
                    request?.cancel()
                    LiveChannelSession.clear()
                    current.value = LiveState(owner)
                    if (owner != null) reload(owner)
                }
        }
    }

    private fun isCurrent(owner: LiveOwner) = !profiles.isProfileDeleted(owner.profile) &&
        owner == ownerFor(profiles.resolvedActiveProfileId.value, auth.authState.value, server)

    fun reload(owner: LiveOwner) = load(owner, false, null)
    fun save(owner: LiveOwner, source: LiveSource?) = load(owner, true, source)

    private fun load(owner: LiveOwner, save: Boolean, draft: LiveSource?) {
        if (!isCurrent(owner) || current.value.owner != owner) return
        request?.cancel()
        LiveChannelSession.clear()
        current.value = LiveState(owner, source = draft)
        request = viewModelScope.launch {
            try {
                val source = withContext(Dispatchers.IO) {
                    if (save) repository.save(owner, draft) { isCurrent(owner) }
                    repository.read(owner)
                } ?: accountPlaylist?.let { LiveSource(it, "", managed = true) }
                if (!isCurrent(owner)) return@launch
                if (source == null) {
                    current.value = LiveState(owner, LoadStatus.UNSET)
                    return@launch
                }
                current.value = LiveState(owner, source = source)
                val list = repository.channels(source)
                val groups = withContext(Dispatchers.Default) { list.channels.groupBy { it.group } }
                if (!isCurrent(owner)) return@launch
                if (list.channels.isEmpty()) {
                    current.value = LiveState(owner, LoadStatus.EMPTY, source)
                    return@launch
                }
                val url = source.guideFor(list.guideUrl)
                val ready = LiveState(owner, LoadStatus.READY, source, list.channels, groups,
                    if (url == null) GuideStatus.ABSENT else GuideStatus.LOADING)
                current.value = ready
                if (url == null) return@launch
                val schedule = repository.schedule(url, list.channels)
                if (isCurrent(owner)) current.value = ready.copy(
                    guide = schedule,
                    guideStatus = if (schedule.isEmpty()) GuideStatus.EMPTY else GuideStatus.READY
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ensureActive()
                if (!isCurrent(owner)) return@launch
                val previous = current.value
                current.value = if (previous.status == LoadStatus.READY) {
                    previous.copy(guideStatus = GuideStatus.ERROR)
                } else previous.copy(status = LoadStatus.ERROR)
            }
        }
    }

    fun select(owner: LiveOwner, visible: List<LiveChannel>, channel: LiveChannel): Boolean {
        if (!isCurrent(owner) || current.value.owner != owner || channel !in current.value.channels) return false
        // Capture only application-scoped dependencies, never a ViewModel or composition.
        val manager = profiles
        val account = auth
        val serverUrl = server
        LiveChannelSession.select(visible, channel) {
            !manager.isProfileDeleted(owner.profile) &&
                owner == ownerFor(manager.resolvedActiveProfileId.value, account.authState.value, serverUrl)
        }
        return true
    }
}
