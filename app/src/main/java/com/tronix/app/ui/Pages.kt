package com.tronix.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.tronix.app.media.Studio
import com.tronix.app.Tronix
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.tronix.app.data.*
import com.tronix.app.media.ImportState
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun Title(text: String) {
    Text(
        text,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-1.1).sp,
        fontWeight = FontWeight.Bold,
        fontFamily = TronixHeadlineFont,
        modifier = Modifier.padding(vertical = 10.dp),
    )
}

@Composable
internal fun SoundRow(
    sound: Sound,
    play: () -> Unit,
    more: () -> Unit,
    density: InterfaceDensity = InterfaceDensity.Comfortable,
    current: Boolean = false,
    coverRadius: Int = 14,
    showFileSize: Boolean = false,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (current) accent.copy(alpha = .14f) else Color.Transparent,
            )
            .then(
                if (current) Modifier.border(Dp.Hairline, accent.copy(alpha = .28f), RoundedCornerShape(18.dp))
                else Modifier
            )
            .clickable(onClick = play)
            .padding(start = 8.dp, end = 2.dp, top = density.rowPadding.dp, bottom = density.rowPadding.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Cover(sound, Modifier.size(density.rowArtwork.dp), radius = coverRadius)
            if (current) {
                Box(
                    Modifier.size(density.rowArtwork.dp)
                        .clip(RoundedCornerShape(coverRadius.dp))
                        .background(accent.copy(alpha = .42f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (sound.id == LocalPlayingId.current) PlayingBars(Color.White)
                    else Icon(
                        Icons.Rounded.GraphicEq,
                        "Now playing",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                sound.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 15.sp,
                color = if (current) accent else LocalContentColor.current,
            )
            Text(
                buildString {
                    append(sound.artist.ifBlank { sound.source })
                    if (showFileSize) append("  ·  ${formatSize(sound.size)}")
                },
                fontSize = 13.sp,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (sound.liked) {
            Icon(
                Icons.Rounded.Favorite,
                "Liked",
                tint = accent,
                modifier = Modifier.padding(end = 6.dp).size(15.dp),
            )
        }
        Text(
            time(sound.duration),
            fontSize = 12.sp,
            color = Muted,
            fontWeight = FontWeight.Medium,
        )
        Action(Icons.Rounded.MoreVert, "Sound actions", click = more)
    }
}

@Composable
fun CollectionRow(name: String, count: Int, liked: Boolean, covers: List<String> = emptyList(), smart: Boolean = false, open: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(onClick = open),
        radius = 20.dp,
        accent = accent,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (liked || smart) SmartCover(name, Modifier.size(52.dp))
            else if (covers.isNotEmpty()) ArtMosaic(covers, Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))) else Box(
                Modifier.size(48.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF49A8FF), Color(0xFF3E4BFF))
                        ),
                        RoundedCornerShape(14.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.QueueMusic,
                    null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(count.countLabel("sound"), color = Muted, fontSize = 12.sp)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
        }
    }
}

@Composable
internal fun ArtMosaic(art: List<String>, modifier: Modifier) {
    if (art.size == 1) {
        CoverPath(art.first(), modifier, radius = 0)
    } else {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            for (column in 0..1) {
                Column(Modifier.weight(if (column == 0 && art.size >= 3) 1.35f else 1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val paths = if (art.size == 3 && column == 0) listOf(art.first())
                        else if (art.size == 3) art.drop(1) else art.filterIndexed { i, _ -> i % 2 == column }
                    for (path in paths) CoverPath(path, Modifier.fillMaxWidth().weight(1f), radius = 0)
                }
            }
        }
    }
}

@Composable
private fun SmartCover(name: String, modifier: Modifier) {
    val (icon, palette) = when (name) {
        "Liked Sounds" -> Icons.Rounded.Favorite to 0
        "Most played" -> Icons.Rounded.GraphicEq to 2
        "Never played" -> Icons.Rounded.Headphones to 1
        else -> Icons.Rounded.History to 3
    }
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(playlistGradients[palette])),
        contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.fillMaxSize(.94f).offset(10.dp, 11.dp).rotate(-18f), tint = Color.White.copy(.18f))
        Icon(icon, null, Modifier.fillMaxSize(.48f), tint = Color.White)
    }
}

@Composable
internal fun PlaylistHeader(name: String, covers: List<String>, count: Int, smart: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth().reveal().padding(vertical = 8.dp).clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(accent.copy(.3f), Panel)))) {
        if (covers.isNotEmpty()) {
            ArtMosaic(covers.take(4), Modifier.matchParentSize().blur(18.dp).alpha(.43f))
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                listOf(Color.Transparent, Color.Black.copy(.58f)))))
        }
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            val artwork = Modifier.size(if (LocalDensity.current.fontScale > 1.2f) 70.dp else 88.dp).reveal(1, lift = 8)
            if (smart) SmartCover(name, artwork)
            else if (covers.isNotEmpty()) ArtMosaic(covers, artwork.clip(RoundedCornerShape(16.dp)))
            else Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, Modifier.size(60.dp), tint = accent)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(name, fontFamily = TronixHeadlineFont, fontSize = 23.sp, lineHeight = 27.sp,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(5.dp))
                Text(count.countLabel("sound"), color = Color.White.copy(.78f),
                    fontSize = 13.sp)
            }
        }
    }
}

private val playlistGradients = listOf(
    listOf(Color(0xFFE77BFF), Color(0xFF9C4DF4), Color(0xFF512DA8)),
    listOf(Color(0xFF7BE8FF), Color(0xFF2B8CFF), Color(0xFF1A35B8)),
    listOf(Color(0xFFFFCE6A), Color(0xFFFF6B57), Color(0xFFE52E71)),
    listOf(Color(0xFF7CFFCB), Color(0xFF2AC4A8), Color(0xFF185A9D)),
)

@Composable
private fun GradientPlaylistCard(
    title: String,
    subtitle: String,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    art: List<String> = emptyList(),
    icon: ImageVector,
    onClick: () -> Unit,
    short: Boolean,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && LocalMotion.current) .95f else 1f,
        spring(dampingRatio = .75f, stiffness = 500f),
        label = "Playlist card press",
    )
    Box(
        modifier.width(if (short) 158.dp else 154.dp).height(if (short) 82.dp else 118.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(colors))
            .border(
                Dp.Hairline,
                Color.White.copy(alpha = .28f),
                RoundedCornerShape(24.dp),
            )
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick),
    ) {
        if (art.isEmpty()) {
            Icon(icon, null, Modifier.align(Alignment.TopStart).offset((-18).dp, (-24).dp)
                .size(130.dp).rotate(-14f), tint = Color.White.copy(.18f))
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                listOf(Color.Transparent, Color.Black.copy(.38f)))))
        } else {
            ArtMosaic(art, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                listOf(colors.first().copy(.10f), colors.last().copy(.30f), Color.Black.copy(.91f)))))
        }
        Box(Modifier.fillMaxSize().padding(14.dp)
    ) {
        if (!short) Box(
            Modifier.align(Alignment.TopEnd)
                .size(32.dp)
                .background(Color.White.copy(alpha = .22f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(17.dp))
        }
        Column(Modifier.align(if (short) Alignment.CenterStart else Alignment.BottomStart)) {
            Text(
                title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = if (short) 14.sp else 15.sp, lineHeight = 17.sp,
                maxLines = if (short) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                color = Color.White.copy(alpha = .82f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    }
}

@Composable
internal fun Home(
    prefs: TronixPrefs,
    sounds: List<Sound>,
    playlists: List<Playlist>,
    covers: Map<String, List<String>>,
    counts: Map<String, Int>,
    playAll: (List<Sound>) -> Unit,
    currentId: String?,
    add: () -> Unit,
    library: () -> Unit,
    play: (Sound) -> Unit,
    more: (Sound) -> Unit,
    collection: (String) -> Unit,
) {
    val density = prefs.density
    val motion = LocalMotion.current
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val short = with(LocalDensity.current) { window.height.toDp() < 710.dp || window.width.toDp() < 350.dp }
    val likedSounds = remember(sounds) { sounds.filter { it.liked } }
    val recent = remember(sounds) { sounds.filter { it.lastPlayed > 0 }.sortedByDescending { it.lastPlayed } }

    LazyColumn(
        modifier = Modifier.floatingEdge(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp + LocalDockInset.current),
        verticalArrangement = Arrangement.spacedBy((density.gap - 2).coerceAtLeast(4).dp),
    ) {
        item {
            Column(Modifier.padding(top = if (short) 0.dp else 4.dp)) {
                val hour by produceState(java.time.LocalTime.now().hour) {
                    while (true) {
                        value = java.time.LocalTime.now().hour
                        delay(60_000L - System.currentTimeMillis() % 60_000L)
                    }
                }
                Row(Modifier.reveal(lift = 7), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (hour in 5..17) Icons.Rounded.WbSunny else Icons.Rounded.DarkMode,
                        null, tint = Color(0xFFFFDA94), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(greeting(hour), color = Color.White.copy(.76f), fontSize = 16.sp, fontFamily = TronixHeadlineFont)
                }
                Text(prefs.displayName.ifBlank { "Home" }, fontFamily = TronixHeadlineFont,
                    fontSize = if (prefs.displayName.length > 18) 32.sp else 38.sp, lineHeight = 42.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, letterSpacing = (-1).sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.reveal(1, lift = 13).padding(top = if (short) 0.dp else 6.dp))
            }
        }
        if ("Playlists" !in prefs.hidden) item {
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Playlists",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = TronixHeadlineFont,
                    modifier = Modifier.weight(1f),
                )
                if (playlists.isNotEmpty()) {
                    TextButton(onClick = { collection("") }) { Text("See all") }
                }
            }
            val rail = rememberLazyListState()
            LazyRow(
                Modifier.fillMaxWidth().reveal(2), state = rail,
                flingBehavior = rememberSnapFlingBehavior(rail, SnapPosition.Start),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    GradientPlaylistCard(
                        modifier = (if (playlists.isEmpty()) Modifier.fillParentMaxWidth(.56f) else Modifier)
                            .railDepth(rail, 0, motion),
                        title = "Liked Sounds", art = remember(likedSounds) {
                            likedSounds.asSequence().mapNotNull { it.art }.distinct().take(4).toList()
                        },
                        subtitle = likedSounds.size.countLabel("track"),
                        colors = playlistGradients[0],
                        icon = Icons.Rounded.Favorite,
                        onClick = { collection("liked") }, short = short,
                    )
                }
                itemsIndexed(playlists.take(5), key = { _, p -> p.id }) { index, p ->
                    GradientPlaylistCard(
                        modifier = Modifier.railDepth(rail, index + 1, motion),
                        title = p.name, art = covers[p.id].orEmpty(),
                        subtitle = (counts[p.id] ?: 0).countLabel("track"),
                        colors = playlistGradients[(index + 1) % playlistGradients.size],
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        onClick = { collection(p.id) }, short = short,
                    )
                }
                item {
                    Column((if (playlists.isEmpty()) Modifier.fillParentMaxWidth(.39f) else Modifier.width(96.dp)).height(if (short) 82.dp else 118.dp).clip(RoundedCornerShape(24.dp))
                        .background(Color.White.copy(.055f)).clickable(onClick = add),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Import", fontSize = 13.sp, color = Muted)
                    }
                }
            }
        }
        val played = if ("Recently played" in prefs.hidden) emptyList() else recent.take(10)
        val added = if ("Recently added" in prefs.hidden) emptyList() else sounds.take(6)
        if (added.isNotEmpty()) item {
            Row(Modifier.fillMaxWidth().reveal(3).padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Recently added", Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.Bold,
                    fontFamily = TronixHeadlineFont)
                if (added.isNotEmpty()) Action(Icons.Rounded.PlayCircle, "Play all") { playAll(added) }
                Action(Icons.Rounded.ChevronRight, "View all", click = library)
            }
        }
        if (sounds.isNotEmpty() && added.isEmpty() && played.isEmpty() &&
            "Playlists" in prefs.hidden && ("Favourites" in prefs.hidden || likedSounds.isEmpty())) item {
            OutlinedButton(onClick = library) { Text("Open library") }
        }
        if (sounds.isEmpty()) {
            item {
                GlassCard(Modifier.fillMaxWidth(), radius = 22.dp) {
                    Column(Modifier.padding(18.dp)) {
                        Text(
                            "Your library is quiet",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            fontFamily = TronixHeadlineFont,
                        )
                        Text(
                            "Import a public TikTok link or choose local audio and video files.",
                            color = Muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                        )
                        Button(onClick = add, shape = CircleShape) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import sound")
                        }
                    }
                }
            }
        }
        items(added, key = { it.id }) {
            Box(if (motion) Modifier.animateItem() else Modifier) {
                SoundRow(
                    it, { play(it) }, { more(it) }, density,
                    current = it.id == currentId,
                    coverRadius = prefs.coverStyle.rowRadius,
                    showFileSize = prefs.showFileSize,
                )
            }
        }
        if ("Recently played" !in prefs.hidden && played.isNotEmpty()) item {
            Text("Recently played", Modifier.padding(top = 12.dp, bottom = 4.dp), fontFamily = TronixHeadlineFont, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            val rail = rememberLazyListState()
            LazyRow(Modifier.reveal(2), state = rail,
                flingBehavior = rememberSnapFlingBehavior(rail, SnapPosition.Start),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(played, key = { _, it -> it.id }) { index, track ->
                    Column(Modifier.railDepth(rail, index, motion).width(106.dp).clip(RoundedCornerShape(14.dp)).clickable { play(track) }.padding(top = 8.dp)) {
                        Cover(track, Modifier.size(106.dp))
                        Text(track.title, Modifier.padding(top = 6.dp), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if ("Favourites" !in prefs.hidden && likedSounds.any { it !in added }) {
            item {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "My Favourites",
                        fontFamily = TronixHeadlineFont,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { collection("liked") }) { Text("Open") }
                }
            }
            items(likedSounds.filter { it !in added }.take(4), key = { "fav-${it.id}" }) { s ->
                SoundRow(
                    s, { play(s) }, { more(s) }, density,
                    current = s.id == currentId,
                    coverRadius = prefs.coverStyle.rowRadius,
                    showFileSize = prefs.showFileSize,
                )
            }
        }
    }
}

// Read placement in the layer so scrolling never recomposes the carousel.
private fun Modifier.railDepth(rail: LazyListState, index: Int, motion: Boolean): Modifier {
    if (!motion) return this
    return graphicsLayer {
        val layout = rail.layoutInfo
        val card = layout.visibleItemsInfo.firstOrNull { it.index == index } ?: return@graphicsLayer
        val clipped = maxOf(0, layout.viewportStartOffset - card.offset,
            card.offset + card.size - layout.viewportEndOffset)
        val amount = (clipped.toFloat() / card.size.coerceAtLeast(1)).coerceIn(0f, 1f)
        scaleX = 1f - .055f * amount
        scaleY = scaleX
        alpha = 1f - .18f * amount
    }
}

// Fade only scrolling rows. End padding lets every control clear the mask at rest.
@Composable
internal fun Modifier.floatingEdge() = if (LocalDockInset.current > 0.dp) this else graphicsLayer {
    compositingStrategy = CompositingStrategy.Offscreen
}.drawWithCache {
    val fade = Brush.verticalGradient(listOf(Color.Black, Color.Transparent),
        startY = size.height - 26.dp.toPx(), endY = size.height)
    onDrawWithContent {
        drawContent()
        drawRect(fade, blendMode = BlendMode.DstIn)
    }
}

@Composable
private fun LibraryMenu(
    modifier: Modifier, icon: ImageVector, label: String, value: String, choices: List<String>,
    pick: (String) -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton(onClick = { visible = true }, contentPadding = PaddingValues(horizontal = 4.dp)) {
            Icon(icon, label, Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (value == "Date added" && androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.1f)
                "Date" else value, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(visible, { visible = false }, containerColor = panelTint(),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) {
            choices.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice) },
                    trailingIcon = { if (choice == value) Icon(Icons.Rounded.Check, null) },
                    onClick = { pick(choice); visible = false },
                )
            }
        }
    }
}

@Composable
internal fun LibraryPage(
    prefs: TronixPrefs,
    sounds: List<Sound>,
    currentId: String?,
    play: (Sound, List<Sound>) -> Unit,
    queue: (List<Sound>) -> Unit,
    bulkAdd: (List<String>) -> Unit,
    searching: Boolean,
    query: String,
    startSearch: () -> Unit,
    more: (Sound) -> Unit,
) {
    val density = prefs.density
    var sort by rememberSaveable(prefs.defaultLibrarySort) { mutableStateOf(prefs.defaultLibrarySort) }
    var filter by rememberSaveable { mutableStateOf("All") }
    var grid by rememberSaveable(prefs.defaultLibraryGrid) { mutableStateOf(prefs.defaultLibraryGrid) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    val appliedFilter = if (searching) "All" else filter
    LaunchedEffect(sounds) {
        if (sounds.isNotEmpty() && selected.isNotEmpty()) {
            val ids = sounds.mapTo(hashSetOf()) { it.id }
            selected = selected.filter { it in ids }
        }
    }
    val list =
        remember(sounds, query, sort, appliedFilter) {
            val matches = sounds.filter {
                (appliedFilter == "All" || appliedFilter == it.source || appliedFilter == "Liked" && it.liked) &&
                    it.matchesSearch(query)
            }
            when (sort) {
                "Title" -> matches.sortedBy { it.title.lowercase() }
                "Artist" -> matches.sortedBy { it.artist.lowercase() }
                "Duration" -> matches.sortedByDescending { it.duration }
                "Recently played" -> matches.sortedByDescending { it.lastPlayed }
                "Play count" -> matches.sortedByDescending { it.plays }
                else -> matches
            }
        }
    val browsing = rememberLazyListState()
    val results = rememberLazyListState()
    LaunchedEffect(query) { if (searching) results.scrollToItem(0) }
    val motion = LocalMotion.current
    val listState = if (searching) results else browsing
    val layoutChange = remember { androidx.compose.animation.core.Animatable(1f) }
    var lastGrid by remember { mutableStateOf(grid) }
    LaunchedEffect(grid, motion) {
        if (motion && grid != lastGrid) {
            lastGrid = grid
            layoutChange.snapTo(0f)
            layoutChange.animateTo(1f, androidx.compose.animation.core.tween(280))
        } else {
            lastGrid = grid
            layoutChange.snapTo(1f)
        }
    }
    val rowMotion = if (motion) Modifier.graphicsLayer {
        val t = layoutChange.value
        scaleX = .94f + .06f * t
        scaleY = scaleX
        translationY = (1f - t) * 12.dp.toPx()
    } else Modifier
    LazyColumn(state = listState,
        modifier = Modifier.fillMaxSize().floatingEdge().drawWithCache {
            val fade = Brush.verticalGradient(listOf(Color.Black.copy(.40f), Color.Transparent),
                endY = 24.dp.toPx())
            onDrawWithContent {
                drawContent()
                if (listState.canScrollBackward) drawRect(fade)
            }
        },
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 32.dp + LocalDockInset.current),
        verticalArrangement = Arrangement.spacedBy(if (grid) 10.dp else 2.dp),
    ) {
        if (!searching) item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title("Library")
                if (filter != "All") {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { filter = "All" },
                        modifier = Modifier.background(MaterialTheme.colorScheme.primary.copy(.13f), CircleShape)) {
                        Text("Clear filter")
                    }
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(.055f))
                .border(Dp.Hairline, Color.White.copy(.12f), RoundedCornerShape(18.dp))
                .clickable(onClick = startSearch).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Search, null, tint = Muted)
                Spacer(Modifier.width(10.dp))
                Text("Search sounds", color = Muted)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LibraryMenu(Modifier.weight(1.18f), Icons.Rounded.SwapVert, "Sort by", sort, sortChoices) { sort = it }
                LibraryMenu(Modifier.weight(1f), Icons.Rounded.FilterList, "Filter", filter,
                    remember(sounds) { (listOf("All", "Liked") + sounds.map { it.source }).distinct() }) {
                    filter = it
                }
                Action(
                    Icons.Rounded.Checklist,
                    if (selecting) "Finish selecting" else "Select sounds",
                ) {
                    selecting = !selecting
                    selected = emptyList()
                }
                Action(
                    if (grid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                    "Change layout",
                ) {
                    grid = !grid
                }
            }
        }
        if (list.isEmpty())
            item(key = "empty-results") {
                Column(Modifier.fillMaxWidth().then(if (searching) Modifier.fillParentMaxHeight(.76f) else Modifier)
                    .reveal().padding(vertical = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(if (searching) Icons.Rounded.Search else Icons.AutoMirrored.Rounded.QueueMusic,
                        null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                    if (searching && sounds.isNotEmpty()) Text("No matching sounds",
                        modifier = Modifier.padding(top = 16.dp), fontFamily = TronixHeadlineFont,
                        fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        when {
                            sounds.isEmpty() -> "Import your first sound."
                            searching -> "Try a different title or artist."
                            else -> "No matching sounds. Try another filter."
                        },
                        color = Muted,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        if (selecting && !searching) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${selected.size}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(enabled = selected.isNotEmpty(), onClick = {
                        bulkAdd(selected.toList())
                        selecting = false
                        selected = emptyList()
                    }) { Text("Playlist") }
                    TextButton(
                        enabled = selected.isNotEmpty(),
                        onClick = {
                            val batch = sounds.filter { it.id in selected }
                            if (batch.isNotEmpty()) play(batch.first(), batch)
                        },
                    ) {
                        Text("Play")
                    }
                    TextButton(
                        enabled = selected.isNotEmpty(),
                        onClick = {
                            queue(sounds.filter { it.id in selected })
                            selecting = false
                            selected = emptyList()
                        },
                    ) {
                        Text("Queue")
                    }
                }
            }
            items(list, key = { it.id }) { s ->
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (s.id in selected) MaterialTheme.colorScheme.primary.copy(.16f) else Color.Transparent)
                        .clickable { selected = if (s.id in selected) selected - s.id else selected + s.id }
                        .padding(vertical = density.rowPadding.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(s.id in selected, null)
                    Spacer(Modifier.width(8.dp))
                    Cover(s, Modifier.size(40.dp), radius = prefs.coverStyle.rowRadius)
                    Text(s.title, Modifier.padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else if (!grid || searching)
            items(list, key = { it.id }) { s ->
                Box(if (motion) Modifier.animateItem(fadeInSpec = androidx.compose.animation.core.tween(220), fadeOutSpec = androidx.compose.animation.core.tween(105)).then(rowMotion) else Modifier) {
                    SoundRow(
                        s, { play(s, list) }, { more(s) }, density,
                        current = s.id == currentId,
                        coverRadius = prefs.coverStyle.rowRadius,
                        showFileSize = prefs.showFileSize,
                    )
                }
            }
        else
            items(list.chunked(2), key = { "grid-" + it.first().id }) { row ->
                Row(if (motion) Modifier.animateItem(fadeInSpec = androidx.compose.animation.core.tween(225), fadeOutSpec = androidx.compose.animation.core.tween(105)).then(rowMotion) else Modifier,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { s ->
                        GlassCard(
                            Modifier.weight(1f).clickable { play(s, list) },
                            radius = 20.dp,
                            highlighted = s.id == currentId,
                        ) {
                            Column(Modifier.padding(8.dp)) {
                                Box {
                                    Cover(s, Modifier.fillMaxWidth().aspectRatio(1f), radius = prefs.coverStyle.rowRadius)
                                    IconButton(onClick = { more(s) },
                                        modifier = Modifier.align(Alignment.TopEnd).size(48.dp)) {
                                        Icon(Icons.Rounded.MoreVert, "Sound actions",
                                            Modifier.size(32.dp).background(Color.Black.copy(.49f), CircleShape).padding(6.dp))
                                    }
                                    if (LocalPlayingId.current == s.id) {
                                        Box(Modifier.align(Alignment.BottomStart).padding(6.dp)
                                            .background(Panel, CircleShape).padding(5.dp)) {
                                            PlayingBars(MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                                Text(s.title, Modifier.padding(start = 4.dp, top = 7.dp), minLines = 2, maxLines = 2, lineHeight = 18.sp,
                                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, overflow = TextOverflow.Ellipsis)
                                Text(s.artist.ifBlank { s.source }, Modifier.padding(start = 4.dp, bottom = 4.dp),
                                    color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
    }
}

@Suppress("DEPRECATION")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportPage(
    history: List<Attempt>,
    active: ImportState?,
    sounds: List<Sound>,
    enqueue: (String) -> Unit,
    pick: () -> Unit,
    cancel: (String) -> Unit,
    open: (String) -> Unit,
    keep: (String) -> Unit,
    showActions: (Sound) -> Unit,
) {
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var link by rememberSaveable { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    LazyColumn(
        modifier = Modifier.floatingEdge(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 32.dp + LocalDockInset.current),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            val motion = LocalMotion.current
            androidx.compose.animation.AnimatedVisibility(
                visible = !typing,
                enter = if (motion) androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn()
                    else androidx.compose.animation.EnterTransition.None,
                exit = if (motion) androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()
                    else androidx.compose.animation.ExitTransition.None,
            ) {
                Column {
                    Title("Import sounds")
                    OutlinedButton(onClick = pick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(18.dp)) {
                        Icon(Icons.Rounded.FolderOpen, null)
                        Spacer(Modifier.width(10.dp))
                        Text("Choose files")
                    }
                    Text("Audio or video from this device", color = Muted, fontSize = 13.sp,
                        modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
                    Label("TikTok video")
                }
            }
        }
        item {
            OutlinedTextField(
                link,
                { link = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Public video link") },
                shape = RoundedCornerShape(18.dp),
                trailingIcon = {
                    Action(Icons.Rounded.ContentPaste, "Paste link") {
                        link = clipboard.getText()?.text.orEmpty()
                    }
                },
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        enqueue(link)
                        link = ""
                    },
                    enabled = link.isNotBlank(),
                    shape = CircleShape,
                ) {
                    Text("Import link")
                }
            }
        }
        item {
            Label("Import history")
        }
        if (history.isEmpty()) item { Text("No imports yet.", color = Muted) }
        items(history, key = { it.id }) { h ->
            val state = active?.takeIf { it.id == h.id }
            val savedSound = h.soundId?.let { id -> sounds.find { it.id == id } }
            val saved = h.status == "Completed" && savedSound != null
            GlassCard(Modifier.fillMaxWidth(), radius = 20.dp) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = if (saved) 7.dp else 14.dp)) {
                    if (h.status == "Completed" && savedSound != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                Cover(savedSound, Modifier.size(44.dp))
                                Icon(Icons.Rounded.CheckCircle, "Saved", Modifier.align(Alignment.BottomEnd)
                                    .size(17.dp).background(Panel, CircleShape), tint = Color(0xFF8FE3B0))
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(savedSound.title, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                                Text(savedSound.artist.ifBlank { savedSound.source },
                                    fontSize = 12.sp, color = Muted, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                            }
                            Action(Icons.Rounded.PlayArrow, "Play sound") { open(savedSound.id) }
                            Action(Icons.Rounded.MoreVert, "Sound menu") { showActions(savedSound) }
                        }
                    } else {
                        Text(
                            state?.stage ?: if (h.status == "Duplicate") "Already in your library" else h.status,
                            fontWeight = FontWeight.Bold,
                            color = when (h.status) {
                                "Failed" -> Color(0xFFFFB5AF)
                                "Duplicate" -> Color(0xFFFFCF8B)
                                else -> MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                    if (state != null && state.title != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                            val thumb by
                                produceState<android.graphics.Bitmap?>(null, state.thumbnail) {
                                    value =
                                        withContext(Dispatchers.IO) {
                                            state.thumbnail?.let {
                                                android.graphics.BitmapFactory.decodeFile(
                                                    it,
                                                    android.graphics.BitmapFactory.Options().apply {
                                                        inSampleSize = 4
                                                    },
                                                )
                                            }
                                        }
                                }
                            thumb?.let {
                                Image(
                                    it.asImageBitmap(),
                                    null,
                                    Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)),
                                )
                            }
                            Column(Modifier.padding(start = 8.dp)) {
                                Text(state.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull("TikTok", state.artist).joinToString(" · "),
                                    color = Muted,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                    if (h.detail.isNotBlank() && !(h.status == "Completed" && savedSound != null && h.detail.trim() == savedSound.title.trim())) Text(h.detail, modifier = Modifier.padding(top = 4.dp), fontSize = 13.sp, color = Muted)
                    if (state != null) {
                        Spacer(Modifier.height(8.dp))
                        state.percent?.let {
                            LinearProgressIndicator(
                                progress = { it / 100f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } ?: LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    FlowRow {
                        if (h.status in listOf("Importing", "Queued"))
                            TextButton(onClick = { cancel(h.id) }) { Text("Cancel") }
                        if (h.status in listOf("Failed", "Interrupted", "Cancelled"))
                            if (h.input.startsWith("content:")) TextButton(onClick = pick) { Text("Choose again") }
                            else TextButton(onClick = { enqueue(h.input) }) { Text("Retry") }
                        if (h.status != "Completed" || savedSound == null) h.soundId?.let { id ->
                            TextButton(onClick = { open(id) }) { Text("Play sound") }
                            savedSound?.let { sound ->
                                TextButton(onClick = { showActions(sound) }) { Text("Sound menu") }
                            }
                        }
                        if (h.status == "Duplicate")
                            TextButton(onClick = { keep(h.input) }) { Text("Keep both", color = Color(0xFFFFCF8B)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerPage(
    sound: Sound?,
    player: MediaController?,
    playing: Boolean,
    revision: Int,
    loopTotal: Int,
    loopRemaining: Int,
    scroll: ScrollState,
    coverSize: Dp,
    wide: Boolean,
    compact: Boolean,
    artColumn: Dp,
    artTop: Dp,
    reveal: State<Float>,
    motion: Boolean,
    active: Boolean,
    prefs: TronixPrefs,
    swipeOffset: State<Float>,
    direction: Int,
    onDirection: (Int) -> Unit,
    toggle: () -> Unit,
    like: () -> Unit,
    edit: () -> Unit,
    share: () -> Unit,
    onSetLoop: (Int) -> Unit,
) {
    if (sound == null || player == null) {
        Text("Select a sound to play.", Modifier.padding(20.dp))
        return
    }
    val accent = MaterialTheme.colorScheme.primary
    var position by remember(sound.id, player) { mutableFloatStateOf(player.currentPosition.toFloat()) }
    var scrub by remember(sound.id, player) { mutableStateOf<Float?>(null) }
    val sliderInteraction = remember(sound.id, player) { MutableInteractionSource() }
    LaunchedEffect(sound.id, player, playing, revision, active) {
        if (active) {
            do {
                position = player.currentPosition.toFloat()
                if (playing) delay(150)
            } while (playing)
        } else {
            scrub = null
        }
    }
    LaunchedEffect(sliderInteraction) {
        sliderInteraction.interactions.collect {
            if (it is DragInteraction.Cancel) scrub = null
        }
    }
    var effects by rememberSaveable { mutableStateOf(false) }
    var showLoopSheet by rememberSaveable { mutableStateOf(false) }
    val artFrameRadius = (prefs.coverStyle.playerRadius + 6).dp
    val likePulse = remember(sound.id) { androidx.compose.animation.core.Animatable(1f) }
    var wasLiked by remember(sound.id) { mutableStateOf(sound.liked) }
    LaunchedEffect(sound.id, sound.liked) {
        val animate = motion && !wasLiked && sound.liked
        wasLiked = sound.liked
        if (animate) {
            likePulse.snapTo(0f)
            likePulse.animateTo(1f, androidx.compose.animation.core.tween(540))
        } else likePulse.snapTo(1f)
    }

    var details by rememberSaveable { mutableStateOf(false) }
    val dock: @Composable () -> Unit = {
        val loopBadge = when {
            player.repeatMode == Player.REPEAT_MODE_ONE && loopTotal > 0 ->
                "Loop · ${loopRemaining}/${loopTotal}×"
            player.repeatMode == Player.REPEAT_MODE_ONE -> "Loop · ∞"
            player.repeatMode == Player.REPEAT_MODE_ALL -> "Loop · All"
            else -> "Loop"
        }
        GlassSurface(Modifier.fillMaxWidth().padding(horizontal = if (compact) 0.dp else 4.dp), 29.dp, accent, Obsidian, searchSurface = true) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 5.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DockAction(
                    icon = if (sound.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = if (sound.liked) "Liked" else "Like",
                    active = sound.liked,
                    pulse = likePulse.asState(),
                    accent = accent,
                    onClick = like,
                )
                DockAction(
                    icon = if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    label = loopBadge,
                    active = player.repeatMode != Player.REPEAT_MODE_OFF,
                    accent = accent,
                    onClick = { showLoopSheet = true },
                )
                DockAction(
                    icon = Icons.Rounded.MoreHoriz,
                    label = "More",
                    active = false,
                    accent = accent,
                    onClick = { details = true },
                )
                DockAction(
                    icon = Icons.Rounded.GraphicEq,
                    label = "Edit sound",
                    active = false,
                    accent = accent,
                    onClick = edit,
                )
            }
        }
    }
    if (details) {
        GlassSheet(onDismissRequest = { details = false }) {
            val codecLabel = sound.codecLabel()
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)
                .navigationBarsPadding().padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(sound.title, style = MaterialTheme.typography.titleLarge)
                Text(sound.artist.ifBlank { sound.source }, color = Muted)
                Text(listOfNotNull(time(sound.duration), codecLabel.takeIf { prefs.showCodecBadge },
                    formatSize(sound.size)).joinToString("  ·  "), color = accent)
                FilledTonalButton(onClick = { details = false; share() }) {
                    Icon(Icons.Rounded.Share, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Share")
                }
            }
        }
    }
    val frame: @Composable () -> Unit = {
        Box(
            Modifier.size(coverSize + 20.dp).graphicsLayer { translationX = swipeOffset.value }
                .pointerInput(sound.id, sound.liked, active) {
                    if (active) detectTapGestures(onDoubleTap = { if (!sound.liked) like() })
                }
                .background(Brush.radialGradient(listOf(accent.copy(.20f), Color.Transparent)),
                    RoundedCornerShape(artFrameRadius)),
            contentAlignment = Alignment.Center,
        ) {
            // The shared artwork morph draws inside this exact centered box.
            Spacer(Modifier.size(coverSize))
        }
    }
    Row(Modifier.fillMaxSize()) {
        if (wide) {
            Column(Modifier.width(artColumn).fillMaxHeight().padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(artTop - 10.dp))
                frame()
                Spacer(Modifier.weight(1f))
                dock()
                Spacer(Modifier.height(6.dp))
            }
        }
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(scroll, enabled = active)
                .padding(horizontal = if (compact) 14.dp else 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (wide) Arrangement.Center else Arrangement.Top,
        ) {
            if (!wide) {
                Spacer(Modifier.height(artTop - 10.dp))
                frame()
            }
            Spacer(Modifier.height(if (wide) 0.dp else if (compact) 12.dp else 18.dp))
            TrackTransition(sound, swipeOffset, direction, Modifier.fillMaxWidth()
                .graphicsLayer {
                    translationY = 9.dp.toPx() * (1f - reveal.value)
                    scaleX = .84f + .16f * reveal.value
                    scaleY = scaleX
                }.clickable(enabled = active, onClickLabel = "Track details") { details = true },
                motion, showSource = true) { (title, artist) ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontFamily = TronixHeadlineFont),
                        fontSize = if (compact) 20.sp else 24.sp, lineHeight = if (compact) 24.sp else 28.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, maxLines = if (wide) 1 else 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(artist, modifier = if (motion) Modifier.basicMarquee(
                        initialDelayMillis = 2600, repeatDelayMillis = 2900, velocity = 29.dp) else Modifier,
                        color = Color.White.copy(.79f), fontSize = 14.sp, lineHeight = 18.sp,
                        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(if (compact) 4.dp else 14.dp))
            // Progress slider
            val end = sound.duration.toFloat().coerceAtLeast(1f)
            val shown = (scrub ?: position).coerceIn(0f, end)
            val app = LocalContext.current.applicationContext as Tronix
            val peaks by produceState<FloatArray?>(null, sound.id) {
                value = null
                try { value = Studio.waveform(app, sound) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { }
            }
            Box(contentAlignment = Alignment.Center) {
            val placeholder = remember { floatArrayOf(0f) }
            PlaybackWave(peaks ?: placeholder, shown / end, accent, active && motion && playing && scrub == null,
                    prefs.ambientGlow && !prefs.amoled, scrub != null)
            Slider(
                shown,
                { scrub = it },
                Modifier.fillMaxWidth().semantics { contentDescription = "Playback position" },
                enabled = active,
                valueRange = 0f..end,
                interactionSource = sliderInteraction,
                colors = SliderDefaults.colors(
                    thumbColor = Color.Transparent,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                ),
                onValueChangeFinished = {
                    scrub?.let {
                        if (active && player.currentMediaItem?.mediaId == sound.id) {
                            position = it
                            player.seekTo(it.toLong())
                        }
                    }
                    scrub = null
                },
            )
            }
            val remainingMs = (sound.duration - shown.toLong()).coerceAtLeast(0L)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(time(shown.toLong()), fontSize = 12.sp, color = Muted, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                PlayerPillChip(
                    label = "-${prefs.seekStepSeconds}s",
                    icon = Icons.Rounded.Replay,
                    active = false,
                    accent = accent,
                    onClick = { player.seekTo((player.currentPosition - prefs.seekStepSeconds * 1000L).coerceAtLeast(0L)) },
                )
                Spacer(Modifier.weight(1f))
                PlayerPillChip(
                    label = "+${prefs.seekStepSeconds}s",
                    icon = Icons.Rounded.FastForward,
                    active = false,
                    accent = accent,
                    onClick = {
                        val max = sound.duration.coerceAtLeast(0L)
                        player.seekTo((player.currentPosition + prefs.seekStepSeconds * 1000L).coerceAtMost(max))
                    },
                )
                Spacer(Modifier.weight(1f))
                Text(
                    if (prefs.showRemainingTime) "-${time(remainingMs)}" else time(sound.duration),
                    fontSize = 12.sp,
                    color = Muted,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(4.dp))
            // Keep the primary controls visible above the action dock.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().graphicsLayer {
                    translationY = 32.dp.toPx() * (1f - reveal.value)
                    alpha = (reveal.value * 1.5f).coerceAtMost(1f)
                },
            ) {
                val shuffleInteraction = remember { MutableInteractionSource() }
                IconToggleButton(
                    player.shuffleModeEnabled,
                    { player.shuffleModeEnabled = it },
                    interactionSource = shuffleInteraction,
                ) {
                    PressIcon(
                        Icons.Rounded.Shuffle,
                        "Shuffle",
                        shuffleInteraction,
                        motion,
                        22.dp,
                        if (player.shuffleModeEnabled) accent else Color.White.copy(alpha = .78f),
                    )
                }
                val prevInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = { onDirection(-1); player.seekToPrevious() },
                    interactionSource = prevInteraction,
                    modifier = Modifier.size(48.dp),
                ) {
                    PressIcon(Icons.Rounded.SkipPrevious, "Previous", prevInteraction, motion, 32.dp)
                }
                PlayPauseButton(playing, motion, toggle, large = true, ambientGlow = prefs.ambientGlow, compact = compact)
                val nextInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = { onDirection(1); player.seekToNext() },
                    interactionSource = nextInteraction,
                    modifier = Modifier.size(48.dp),
                ) {
                    PressIcon(Icons.Rounded.SkipNext, "Next", nextInteraction, motion, 32.dp)
                }
                IconToggleButton(effects, { effects = it }) {
                    Icon(Icons.Rounded.Tune, "Effects", tint = if (effects) accent else Color.White)
                }
            }
            if (!wide) {
                Spacer(Modifier.height(if (compact) 6.dp else 12.dp))
                dock()
            }
            if (effects) {
                GlassSheet(
                    onDismissRequest = { effects = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                ) {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .navigationBarsPadding().padding(horizontal = 22.dp, vertical = 12.dp)) {
                        Text("Effects", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(16.dp))
                        var speed by remember { mutableFloatStateOf(player.playbackParameters.speed) }
                        var pitch by remember {
                            mutableFloatStateOf(
                                (12 * kotlin.math.log2(player.playbackParameters.pitch)).toFloat()
                            )
                        }
                        Text("Speed  %.2f×".format(speed), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        ToneSlider(
                            speed,
                            {
                                speed = it
                                player.playbackParameters =
                                    PlaybackParameters(it, 2.0.pow(pitch / 12.0).toFloat())
                            },
                            valueRange = .5f..2f,
                        )
                        Text("Pitch  %+.1f semitones".format(pitch), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        ToneSlider(
                            pitch.coerceIn(-12f, 12f),
                            {
                                pitch = it
                                player.playbackParameters =
                                    PlaybackParameters(speed, 2.0.pow(it / 12.0).toFloat())
                            },
                            valueRange = -12f..12f,
                        )
                        Spacer(Modifier.height(10.dp))
                        Label("Playback settings")
                        Spacer(Modifier.height(10.dp))
                        AudioOptions(app, prefs)
                    }
                }
            }
            if (!wide) Spacer(Modifier.height(12.dp))
        }
    }
    if (showLoopSheet) {
        LoopOptionsSheet(
            repeatMode = player.repeatMode,
            loopTotal = loopTotal,
            loopRemaining = loopRemaining,
            accent = accent,
            onSelect = { count ->
                onSetLoop(count)
                showLoopSheet = false
            },
            onDismiss = { showLoopSheet = false },
        )
    }
}

@Composable
private fun RowScope.DockAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    pulse: State<Float>? = null,
) {
    Column(
        Modifier
            .weight(if (label.startsWith("Loop") || label == "Edit sound") 1.35f else 1f)
            .clip(RoundedCornerShape(18.dp))
            .pressAction(onClick)
            .drawWithContent {
                drawContent()
                val t = pulse?.value ?: 1f
                if (t < 1f) drawCircle(accent.copy(.72f * (1f - t)), (8 + 19 * t).dp.toPx(),
                    Offset(center.x, 17.dp.toPx()), style = Stroke(2.dp.toPx()))
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            icon,
            null,
            Modifier.size(20.dp).graphicsLayer {
                scaleX = 1f + .28f * kotlin.math.sin((pulse?.value ?: 1f) * kotlin.math.PI).toFloat()
                scaleY = scaleX
            },
            tint = if (active) accent else Color.White.copy(alpha = .88f),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) accent else Color.White.copy(alpha = .78f),
            maxLines = 2, textAlign = TextAlign.Center, lineHeight = 13.sp,
        )
    }
}

private data class LoopOption(val count: Int, val label: String, val subtitle: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LoopOptionsSheet(
    repeatMode: Int,
    loopTotal: Int,
    loopRemaining: Int,
    accent: Color,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = remember {
        listOf(
            LoopOption(0, "Off", "Play once without repeating"),
            LoopOption(-1, "Infinite", "Loop this sound continuously"),
            LoopOption(1, "1 time", "Repeat 1 time"),
            LoopOption(2, "2 times", "Repeat 2 times"),
            LoopOption(5, "5 times", "Repeat 5 times"),
            LoopOption(10, "10 times", "Repeat 10 times"),
            LoopOption(25, "25 times", "Repeat 25 times"),
            LoopOption(-2, "All", "Loop the entire queue"),
        )
    }
    val activeCount = when {
        repeatMode == Player.REPEAT_MODE_OFF -> 0
        repeatMode == Player.REPEAT_MODE_ALL -> -2
        loopTotal > 0 -> loopTotal
        else -> -1
    }
    GlassSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Loop playback", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    if (repeatMode == Player.REPEAT_MODE_ONE && loopTotal > 0) {
                        Text(
                            "$loopRemaining of $loopTotal repeats remaining",
                            color = accent,
                            fontSize = 13.sp,
                        )
                    } else {
                        Text("Choose how many times this sound repeats", color = Muted, fontSize = 13.sp)
                    }
                }
                Action(Icons.Rounded.Close, "Close loop options", click = onDismiss)
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEach { opt ->
                    val selected = opt.count == activeCount
                    FilterChip(
                        selected = selected,
                        onClick = { onSelect(opt.count) },
                        label = {
                            Text(
                                opt.label,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) }
                        } else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerPillChip(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) accent.copy(alpha = .24f) else Color.White.copy(alpha = .07f),
        border = BorderStroke(
            Dp.Hairline,
            if (active) accent.copy(alpha = .48f) else Color.White.copy(alpha = .12f),
        ),
    ) {
        Row(
            Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                null,
                Modifier.size(15.dp),
                tint = if (active) accent else Color.White.copy(alpha = .85f),
            )
            Spacer(Modifier.width(3.dp))
            Text(
                label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (active) accent else Color.White.copy(alpha = .85f),
                maxLines = 1,
            )
        }
    }
}

internal fun Sound.codecLabel() = when {
    mime.contains("opus", true) -> "OPUS"
    mime.contains("flac", true) -> "FLAC"
    mime.contains("mpeg", true) || mime.contains("mp3", true) -> "MP3"
    mime.contains("wav", true) -> "WAV"
    mime.contains("vorbis", true) || mime.contains("ogg", true) -> "OGG"
    else -> "AAC"
}
