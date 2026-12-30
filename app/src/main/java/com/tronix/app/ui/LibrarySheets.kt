package com.tronix.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tronix.app.data.Sound

private data class MenuAction(val label: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SoundActionsSheet(
    sound: Sound,
    inPlaylist: Boolean,
    onDismiss: () -> Unit,
    onAction: (String) -> Unit,
) {
    val play = listOf(
        MenuAction("Play", Icons.Rounded.PlayArrow),
        MenuAction("Play next", Icons.Rounded.SkipNext),
        MenuAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic),
    )
    val organize = listOf(
        MenuAction(if (sound.liked) "Unlike" else "Like",
            if (sound.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder),
        MenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd),
        MenuAction("Edit metadata", Icons.Rounded.Edit),
        MenuAction("Choose artwork", Icons.Rounded.Image),
        MenuAction("Sound editor", Icons.Rounded.GraphicEq),
    )
    val share = listOf(
        MenuAction("Export file", Icons.Rounded.Download),
        MenuAction("Share file", Icons.Rounded.Share),
    ) + listOfNotNull(sound.url?.let { MenuAction("Open source", Icons.AutoMirrored.Rounded.OpenInNew) })
    val playlist = listOf(
        MenuAction("Move earlier", Icons.Rounded.KeyboardArrowUp),
        MenuAction("Move later", Icons.Rounded.KeyboardArrowDown),
        MenuAction("Remove from playlist", Icons.Rounded.RemoveCircleOutline),
    )

    GlassSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            item {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Cover(sound, Modifier.size(60.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(sound.title, style = MaterialTheme.typography.titleLarge,
                            maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text("${sound.artist.ifBlank { sound.source }} · ${time(sound.duration)}",
                            color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Action(Icons.Rounded.Close, "Close sound actions", click = onDismiss)
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    play.forEach { action ->
                        QuietButton(onClick = { onAction(action.label) }, modifier = Modifier.weight(1f),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(vertical = 10.dp, horizontal = 2.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(action.icon, null)
                                Text(action.label, style = MaterialTheme.typography.labelMedium,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                    }
                }
            }
            items(organize, key = { it.label }) { action -> SheetAction(action, onAction) }
            item { MoreActions("Share & export", share, onAction) }
            if (inPlaylist) item { MoreActions("Playlist options", playlist, onAction) }
            item {
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                SheetAction(MenuAction("Delete sound", Icons.Rounded.DeleteOutline), onAction, true)
            }
        }
    }
}

@Composable
private fun MoreActions(label: String, actions: List<MenuAction>, onAction: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    SheetAction(MenuAction(label, if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore),
        { expanded = !expanded })
    androidx.compose.animation.AnimatedVisibility(expanded,
        enter = if (LocalMotion.current) androidx.compose.animation.expandVertically() else androidx.compose.animation.EnterTransition.None,
        exit = if (LocalMotion.current) androidx.compose.animation.shrinkVertically() else androidx.compose.animation.ExitTransition.None) {
        Column(Modifier.padding(start = 14.dp)) {
            actions.forEach { SheetAction(it, onAction, it.label == "Remove from playlist") }
        }
    }
}

@Composable
private fun SheetAction(action: MenuAction, onAction: (String) -> Unit, destructive: Boolean = false) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    TextButton(
        onClick = { onAction(action.label) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = color),
    ) {
        Icon(action.icon, null)
        Spacer(Modifier.width(14.dp))
        Text(action.label, Modifier.weight(1f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddSoundsSheet(
    playlistName: String,
    sounds: List<Sound>,
    members: Set<String>,
    onDismiss: () -> Unit,
    onAdd: (List<String>) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val ordered = remember(sounds) {
        sounds.sortedWith(compareBy<Sound, String>(String.CASE_INSENSITIVE_ORDER) { it.title }.thenBy { it.id })
    }
    val matches = remember(ordered, query) { ordered.filter { it.matchesSearch(query) } }
    val additions = selected.filterNotTo(mutableSetOf()) { it in members }
    GlassSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.90f).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Add sounds", style = MaterialTheme.typography.headlineSmall)
                    Text(playlistName, color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Action(Icons.Rounded.Close, "Close add sounds", click = onDismiss)
            }
            GlassField(query, { query = it }, "Search library sounds", Modifier.padding(vertical = 12.dp),
                leadingIcon = { Icon(Icons.Rounded.Search, null) })
            LazyColumn(Modifier.weight(1f)) {
                if (matches.isEmpty()) {
                    item { Text(if (sounds.isEmpty()) "Your library is empty." else "No matching sounds.", color = Muted) }
                }
                items(matches, key = { it.id }) { sound ->
                    val existing = sound.id in members
                    val checked = existing || sound.id in selected
                    MediaRow(sound.title,
                        if (existing) "Already in playlist" else sound.artist.ifBlank { sound.source },
                        Modifier.toggleable(checked, enabled = !existing, role = Role.Checkbox) {
                            selected = ArrayList(if (it) selected + sound.id else selected - sound.id)
                        },
                        titleLines = 2,
                        cover = { Cover(sound, Modifier.size(48.dp)) }) {
                        SelectMark(checked, enabled = !existing)
                    }
                }
            }
            Button(
                enabled = additions.isNotEmpty(),
                onClick = { onAdd(ordered.map { it.id }.filter { it in additions }) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(min = 48.dp),
            ) {
                Text(if (additions.isEmpty()) "Add selected" else "Add selected (${additions.size})")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChooseCoverSheet(
    sounds: List<Sound>,
    chosen: String?,
    onDismiss: () -> Unit,
    onDevice: () -> Unit,
    onChoose: (String?) -> Unit,
) {
    val covers = remember(sounds) { sounds.filter { it.art != null } }
    GlassSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        LazyColumn(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            item {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Choose cover", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Action(Icons.Rounded.Close, "Close cover choices", click = onDismiss)
                }
                SheetAction(MenuAction("Choose image from device", Icons.Rounded.Image), { onDevice() })
                if (chosen != null)
                    SheetAction(MenuAction("Use automatic cover", Icons.Rounded.AutoAwesome), { onChoose(null) })
            }
            items(covers, key = { it.id }) { sound ->
                MediaRow(sound.title, sound.artist.ifBlank { sound.source }, active = sound.id == chosen,
                    onClick = { onChoose(sound.id) }, cover = { Cover(sound, Modifier.size(48.dp)) }) {
                    if (sound.id == chosen)
                        Icon(Icons.Rounded.Check, "Current cover", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistPickerSheet(
    playlists: List<com.tronix.app.data.Playlist>,
    covers: Map<String, List<String>>,
    counts: Map<String, Int>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    GlassSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        LazyColumn(
            Modifier.fillMaxWidth().imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            item {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Add to playlist", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Action(Icons.Rounded.Close, "Close playlists", click = onDismiss)
                }
            }
            item {
                GlassField(name, { name = it }, "New playlist name", Modifier.padding(vertical = 8.dp),
                    trailingIcon = {
                        TextButton(enabled = name.isNotBlank(), onClick = { onCreate(name.trim()) }) { Text("Create") }
                    })
            }
            items(playlists, key = { it.id }) { list ->
                CollectionRow(list.name, counts[list.id] ?: 0, false, covers[list.id].orEmpty()) { onPick(list.id) }
            }
        }
    }
}

internal fun Sound.matchesSearch(query: String) =
    listOf(title, artist, album, tags).any { it.contains(query.trim(), ignoreCase = true) }
