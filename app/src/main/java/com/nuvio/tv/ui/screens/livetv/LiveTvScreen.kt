package com.nuvio.tv.ui.screens.livetv

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.ui.theme.NuvioTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun LiveTvScreen(
    onPlay: (channel: LiveChannel) -> Unit,
    onBack: () -> Unit,
    viewModel: LiveTvViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = tab != 0) { tab = 0 }
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var editPlaylist by rememberSaveable { mutableStateOf("") }
    var editGuide by rememberSaveable { mutableStateOf("") }
    var editingOwner by remember { mutableStateOf<LiveOwner?>(null) }
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(state.owner?.profile, state.source) {
        if (editingOwner != state.owner) {
            editingOwner = state.owner
            editPlaylist = if (state.source?.document == true || state.source?.managed == true) "" else state.source?.playlist.orEmpty()
            editGuide = state.source?.guide.orEmpty()
        }
    }
    LaunchedEffect(state.channels, tab) {
        if (tab == 0 && state.channels.isNotEmpty()) {
            runCatching { firstFocus.requestFocus() }
        }
    }

    val groups = remember(state.groups, group) {
        val visible = group?.let { state.groups[it].orEmpty() } ?: state.channels
        if (query.isBlank()) visible else visible.filter {
            it.name.contains(query, ignoreCase = true) || it.group.contains(query, ignoreCase = true)
        }
    }

    fun play(channel: LiveChannel) {
        val owner = state.owner ?: return
        if (viewModel.select(owner, groups, channel)) onPlay(channel)
    }

    Column(
        modifier = Modifier.fillMaxSize().background(NuvioTheme.colors.Background).padding(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Live TV", style = MaterialTheme.typography.headlineLarge, color = NuvioTheme.colors.TextPrimary)
                Text(
                    when (val n = state.channels.size) {
                        0 -> "Personal channels, EPG guide and groups"
                        else -> "$n channels" + (if (state.groups.size > 1) " · ${state.groups.size} groups" else "")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = NuvioTheme.colors.TextSecondary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf("Channels", "Guide", "Sources").forEachIndexed { index, label ->
                    Button(
                        onClick = { tab = index },
                        colors = ButtonDefaults.colors(
                            containerColor = if (tab == index) NuvioTheme.colors.FocusBackground else Color(0xD9232730),
                            contentColor = NuvioTheme.colors.TextPrimary,
                            focusedContainerColor = Color.White,
                            focusedContentColor = Color.Black
                        )
                    ) { Text(label) }
                }
            }
        }

        when (tab) {
            0 -> when (state.status) {
                LoadStatus.LOADING -> Notice("Loading playlist…", null, null)
                LoadStatus.UNSET -> Notice("Set up Live TV", "Install your BotLab addon to load Live TV and the guide automatically, or add an M3U playlist in Sources.", "Open Sources") { tab = 2 }
                LoadStatus.ERROR -> Notice("Could not load playlist", "Check the playlist address or network, then try again.", "Retry") {
                    state.owner?.let { viewModel.reload(it) }
                }
                LoadStatus.EMPTY -> Notice("No playable channels found", "This playlist contained no HTTP or HTTPS streams. Check the source and retry.", "Retry") {
                    state.owner?.let { viewModel.reload(it) }
                }
                LoadStatus.READY -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(Modifier.width(250.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GroupChip("All", state.channels.size, group == null) { group = null; query = "" }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.groups.keys.sorted()) { name ->
                                GroupChip(name, state.groups[name].orEmpty().size, group == name) { group = name }
                            }
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SearchBox(query, { query = it }, "Search channels")
                        if (state.guideStatus == GuideStatus.LOADING) {
                            Text("Loading TV guide in background…", style = MaterialTheme.typography.bodySmall, color = NuvioTheme.colors.TextSecondary)
                        }
                        if (groups.isEmpty()) {
                            Notice("No matching channels", "Clear the search or choose another group.", "Clear") { query = ""; group = null }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                itemsIndexed(groups, key = { _, item -> item.id }) { index, channel ->
                                    ChannelRow(
                                        channel = channel,
                                        programme = state.guide[channel.id]?.nowNext(System.currentTimeMillis()),
                                        guideStatus = state.guideStatus,
                                        onClick = { play(channel) },
                                        modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier
                                    )
                                }
                            }
                        }
                    }
                }
            }
            1 -> GuidePage(state, groups, ::play) { state.owner?.let(viewModel::reload) }
            2 -> SourcesPage(
                playlist = editPlaylist, onPlaylist = { editPlaylist = it },
                guide = editGuide, onGuide = { editGuide = it },
                document = state.source?.document == true,
                managed = state.source?.managed == true,
                owner = state.owner,
                onSaveUrl = {
                    state.owner?.let { owner -> viewModel.save(owner, LiveSource(editPlaylist.trim(), editGuide.trim())) }
                },
                onPickFile = { uri -> state.owner?.let { owner -> viewModel.save(owner, LiveSource(uri.toString(), editGuide.trim(), document = true)) } },
                onRemove = { state.owner?.let { owner -> viewModel.save(owner, null) } },
                onBack = { tab = 0 }
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun GroupChip(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.colors(
            containerColor = if (selected) NuvioTheme.colors.FocusBackground else Color(0xD9232730),
            contentColor = NuvioTheme.colors.TextPrimary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black
        )
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(count.toString(), color = NuvioTheme.colors.TextSecondary)
        }
    }
}

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit, hint: String) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
        modifier = Modifier.fillMaxWidth().background(Color(0xE6242831), RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
        decorationBox = { inner ->
            if (value.isEmpty()) Text(hint, color = NuvioTheme.colors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
            inner()
        }
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ChannelRow(channel: LiveChannel, programme: Pair<Programme?, Programme?>?, guideStatus: GuideStatus, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        colors = ButtonDefaults.colors(containerColor = Color(0xD9232730), contentColor = NuvioTheme.colors.TextPrimary)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(channel.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (programme != null) {
                    val (now, next) = programme
                    val format = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
                    val detail = now?.let { "${format.format(Date(it.start))}  ${it.title}" } ?: "No current programme"
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = NuvioTheme.colors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    next?.let { Text("Next ${format.format(Date(it.start))} · ${it.title}", style = MaterialTheme.typography.bodySmall, color = NuvioTheme.colors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                } else {
                    Text(when (guideStatus) {
                        GuideStatus.LOADING -> "Guide loading…"
                        GuideStatus.ERROR -> "Guide unavailable · channel playable"
                        else -> channel.group.ifBlank { "Channel" }
                    }, style = MaterialTheme.typography.bodySmall, color = NuvioTheme.colors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(16.dp))
            Text("Watch", color = NuvioTheme.colors.TextPrimary, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun GuidePage(state: LiveState, groups: List<LiveChannel>, onPlay: (LiveChannel) -> Unit, reload: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val visible = remember(groups, query) {
        val base = state.channels.filter { it in groups || groups.size == state.channels.size }
        if (query.isBlank()) base else base.filter { it.name.contains(query, ignoreCase = true) }
    }
    val format = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SearchBox(query, { query = it }, "Filter guide")
        Text("Programmes in the next 24 hours. Select a channel to watch.", style = MaterialTheme.typography.bodySmall, color = NuvioTheme.colors.TextSecondary)
        if (state.guide.isEmpty()) {
            Notice(
                when (state.guideStatus) {
                    GuideStatus.LOADING -> "Loading TV guide…"
                    GuideStatus.ERROR -> "Guide could not be loaded"
                    GuideStatus.ABSENT -> "No guide address configured"
                    else -> "Guide has no current programmes"
                },
                "Channels can still be watched. Add an XMLTV (.xml or .xml.gz) URL in Sources.",
                "Reload" 
            ) { reload() }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(visible, key = { it.id }) { channel ->
                Column(Modifier.fillMaxWidth().background(Color(0xD9232730), RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(channel.name, style = MaterialTheme.typography.titleMedium, color = NuvioTheme.colors.TextPrimary)
                    val entries = state.guide[channel.id].orEmpty()
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        entries.take(5).forEach { p ->
                            Button(onClick = { onPlay(channel) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                                Text("${format.format(Date(p.start))} ${p.title}", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 210.dp))
                            }
                        }
                        if (entries.isEmpty()) Text("—", color = NuvioTheme.colors.TextSecondary)
                    }
                }
            }
        }
    }
}



@Composable
private fun SourcesPage(
    playlist: String, onPlaylist: (String) -> Unit,
    guide: String, onGuide: (String) -> Unit,
    document: Boolean, managed: Boolean, owner: LiveOwner?,
    onSaveUrl: () -> Unit, onPickFile: (android.net.Uri) -> Unit, onRemove: () -> Unit,
    onBack: () -> Unit
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) onPickFile(uri) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Playlist & TV guide", style = MaterialTheme.typography.titleLarge, color = NuvioTheme.colors.TextPrimary)
        Text("Saved only to the active profile on this TV. Source URLs are never printed in logs.", style = MaterialTheme.typography.bodySmall, color = NuvioTheme.colors.TextSecondary)
        if (managed) Text("Using your BotLab account playlist and TV guide (from the installed BotLab addon). Save a URL or file below to override it; Remove returns to the account playlist.", color = NuvioTheme.colors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        Text("M3U playlist URL", color = NuvioTheme.colors.TextPrimary)
        BasicTextField(
            value = playlist, onValueChange = onPlaylist, singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
            modifier = Modifier.fillMaxWidth().background(Color(0xE6242831), RoundedCornerShape(12.dp)).padding(16.dp)
        )
        if (document) Text("Using an on-device playlist file. Enter an HTTP(S) URL above to switch back to URL mode.", color = NuvioTheme.colors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        Text("XMLTV guide URL (.xml or .xml.gz) — optional when playlist already provides it", color = NuvioTheme.colors.TextPrimary)
        BasicTextField(
            value = guide, onValueChange = onGuide, singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
            modifier = Modifier.fillMaxWidth().background(Color(0xE6242831), RoundedCornerShape(12.dp)).padding(16.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onSaveUrl, enabled = owner != null) { Text("Load & save URL") }
            Button(onClick = { picker.launch(arrayOf("text/*", "application/*", "*/*")) }) { Text("Choose M3U file") }
            Button(onClick = onRemove) { Text("Remove") }
            Button(onClick = onBack) { Text("Done") }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun Notice(title: String, detail: String?, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().background(Color(0xE622262E), RoundedCornerShape(20.dp)).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = NuvioTheme.colors.TextPrimary)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = NuvioTheme.colors.TextSecondary)
        if (action != null && onAction != null) Button(onClick = onAction) { Text(action) }
    }
}
