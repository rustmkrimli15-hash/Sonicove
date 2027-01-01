package com.tronix.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.os.bundleOf
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import com.tronix.app.Tronix
import com.tronix.app.data.*
import com.tronix.app.service.Playback
import com.tronix.app.service.item
import com.tronix.app.service.queueOrder
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.map

internal val Context.settings by preferencesDataStore("preferences")

@androidx.annotation.OptIn(UnstableApi::class)
private fun MediaController.enqueueSounds(sounds: List<Sound>, context: Context, next: Boolean = false) {
    if (sounds.isEmpty()) return
    val items = sounds.map { it.item(context).toBundleIncludeLocalConfiguration() }
    sendCustomCommand(
        SessionCommand(Playback.COMMAND_ENQUEUE, Bundle.EMPTY),
        Bundle().apply {
            putBinder("items", androidx.media3.common.BundleListRetriever(items))
            putBoolean("next", next)
        },
    )
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun TronixScreen(
    app: Tronix,
    player: MediaController?,
    incoming: String,
    openPlayerSignal: String = "",
    sessionExtras: Bundle = Bundle.EMPTY,
    launch: Boolean = false,
) {
    val dao = app.db.library()
    val initialSounds by remember(dao) { dao.sounds() }.collectAsState(null)
    val librarySounds = initialSounds.orEmpty()
    var pendingDelete by rememberSaveable { mutableStateOf("") }
    val sounds = remember(librarySounds, pendingDelete) { librarySounds.filterNot { it.id == pendingDelete } }
    val initialPlaylists by remember(dao) { dao.playlists() }.collectAsState(null)
    val playlists = initialPlaylists.orEmpty()
    val members by remember(dao) { dao.members() }.collectAsState(emptyList())
    val history by remember(dao) { dao.history() }.collectAsState(emptyList())
    val active by app.imports.active.collectAsState()
    val scope = rememberCoroutineScope()
    val initialPrefs by remember {
        app.settings.data.map { p ->
            TronixPrefs(
                glowLevel = (p[glowLevelKey] ?: 1f).coerceIn(.5f, 1.4f),
                glowPeriod = (p[glowPeriodKey] ?: 11000).coerceIn(6000, 20000),
                drift = p[driftKey] ?: false,
                displayName = p[nameKey].orEmpty(),
                hidden = p[sectionsKey].orEmpty(),
                fade = p[fadeKey] ?: 0,
                sleepUntil = p[timerKey] ?: 0,
                eq = p[eqKey].orEmpty(),
                presets = p[presetsKey].orEmpty(),
                amoled = p[amoledKey] ?: false,
                dynamic = p[dynamicKey] ?: true,
                reduceMotion = p[motionKey] ?: false,
                glassStyle = GlassStyle.entries.find { it.name == p[glassStyleKey] } ?: GlassStyle.Liquid,
                transparency = (p[transparencyKey] ?: .55f).coerceIn(0f, 1f),
                glass = GlassIntensity.entries.find { it.name == p[glassKey] } ?: GlassIntensity.Balanced,
                density = InterfaceDensity.entries.find { it.name == p[densityKey] } ?: InterfaceDensity.Comfortable,
                accentTheme = AccentTheme.entries.find { it.name == p[accentThemeKey] } ?: AccentTheme.Lavender,
                ambientGlow = p[ambientGlowKey] ?: true,
                coverStyle = CoverStyle.entries.find { it.name == p[coverStyleKey] } ?: CoverStyle.Rounded,
                skipSilence = p[skipSilenceKey] ?: false,
                defaultSpeed = p[defaultSpeedKey] ?: 1f,
                seekStepSeconds = p[seekStepKey] ?: 10,
                showRemainingTime = p[remainingTimeKey] ?: true,
                keepScreenOn = p[keepScreenOnKey] ?: false,
                resumeLastPosition = p[resumePositionKey] ?: true,
                defaultLibrarySort = p[defaultSortKey] ?: "Date added",
                defaultLibraryGrid = p[defaultGridKey] ?: false,
                showCodecBadge = p[showCodecBadgeKey] ?: true,
                showFileSize = p[showFileSizeKey] ?: false,
                confirmDelete = p[confirmDeleteKey] ?: true,
                sleepMinutes = p[timerLengthKey] ?: -1,
                background = AppBackground.entries.find { it.name == p[backgroundKey] } ?: AppBackground.Obsidian,
                customPalette = p[customPaletteKey] ?: false,
                ownColors = readColors(p[customColorsKey]),
            )
        }
    }.collectAsState(null)
    val prefs = initialPrefs ?: remember { TronixPrefs() }
    var opening by remember { mutableStateOf(launch) }
    if (opening && incoming.isEmpty() && openPlayerSignal.isEmpty()) {
        LaunchIntro(initialPrefs != null && initialSounds != null && initialPlaylists != null, prefs.reduceMotion) { opening = false }
    }
    val reduced = prefs.reduceMotion
    val density = prefs.density
    val context = androidx.compose.ui.platform.LocalContext.current
    // Only push on forward navigation. Returning to Import must not rewrite its parent.
    var routes by rememberSaveable { mutableStateOf(arrayListOf("Home")) }
    val page = routes.last().substringBefore(':')
    var searchOrigin by rememberSaveable { mutableStateOf("Library") }
    DisposableEffect(prefs.keepScreenOn, page) {
        val window = (context as? android.app.Activity)?.window
        if (prefs.keepScreenOn && page == "Player") {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    var inlineSearch by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var batchIds by remember { mutableStateOf(emptyList<String>()) }
    val snackbar = remember { SnackbarHostState() }
    var collapseToMini by remember { mutableStateOf(false) }
    var collection by rememberSaveable { mutableStateOf("") }
    var selection by remember { mutableStateOf<Sound?>(null) }
    var dialog by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(player) {
        val listener =
            object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    revision++
                }

                override fun onPlayerError(e: androidx.media3.common.PlaybackException) {
                    error = "Playback failed. ${e.errorCodeName}"
                }
            }
        player?.addListener(listener)
        onDispose { player?.removeListener(listener) }
    }
    val current =
        remember(revision, player, sounds) {
            sounds.find { it.id == player?.currentMediaItem?.mediaId }
        }
    val loopTotal = remember(sessionExtras, revision, player) {
        val extras = if (sessionExtras.isEmpty) player?.sessionExtras ?: Bundle.EMPTY else sessionExtras
        extras.getInt(Playback.EXTRA_LOOP_TOTAL, 0)
    }
    val loopRemaining = remember(sessionExtras, revision, player) {
        val extras = if (sessionExtras.isEmpty) player?.sessionExtras ?: Bundle.EMPTY else sessionExtras
        extras.getInt(Playback.EXTRA_LOOP_REMAINING, 0)
    }
    val artwork = rememberPlayerArtwork(current)
    val motion = !reduced && (scope.coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f) > 0f
    val (themeAccent, themeCompanion, themeDetail) = when (prefs.colorSource) {
        ColorSource.Artwork -> listOf(artwork?.tint ?: prefs.accentTheme.color,
            artwork?.companion ?: Color(0xFF82DADA), artwork?.detail ?: Color(0xFFEE98C2))
        ColorSource.Single -> List(3) { prefs.accentTheme.color }
        ColorSource.Own -> prefs.ownColors
    }
    val animatedAccent = androidx.compose.animation.animateColorAsState(
        themeAccent,
        if (motion) androidx.compose.animation.core.tween(450) else androidx.compose.animation.core.snap(),
        label = "Artwork accent",
    )
    val playing = remember(revision, player) { player != null && !Util.shouldShowPlayButton(player) }
    fun play(sound: Sound, list: List<Sound> = sounds) {
        if (player == null) {
            error = "Playback service is connecting. Try again."
            return
        }
        player.setMediaItems(
            list.map { it.item(app) },
            list.indexOfFirst { it.id == sound.id }.coerceAtLeast(0),
            0,
        )
        player.prepare()
        player.play()
    }
    fun toggle() {
        val controller = player ?: return
        if (controller.playWhenReady && controller.playbackState != Player.STATE_ENDED &&
            controller.playbackState != Player.STATE_IDLE) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_ENDED) controller.seekToDefaultPosition()
            if (controller.playbackState == Player.STATE_IDLE) controller.prepare()
            controller.play()
        }
    }
    val backOwner = LocalOnBackPressedDispatcherOwner.current
    val backCallback = remember {
        object : OnBackPressedCallback(page != "Home") {
            var goBack: () -> Unit = {}
            override fun handleOnBackPressed() = goBack()
        }
    }
    var settingsPage by rememberSaveable { mutableStateOf("") }
    fun show(destination: String) {
        collapseToMini = false
        if (destination != "Library") { searching = false; query = "" }
        routes = when {
            hasFloatingNavigation(destination) -> arrayListOf(destination)
            routes.last() == destination -> routes
            else -> ArrayList(routes).apply { add(destination) }
        }
        backCallback.isEnabled = destination != "Home"
    }
    fun openPlayer() = show("Player")
    fun beginSearch(inline: Boolean) {
        inlineSearch = inline
        searchOrigin = routes.last()
        searching = true
        show("Library")
    }
    fun closeSearch() {
        searching = false
        query = ""
        show(searchOrigin)
    }
    fun back() {
        when {
            searching -> closeSearch()
            routes.size > 1 -> {
                val leaving = routes.last()
                collapseToMini = leaving == "Player"
                routes = ArrayList(routes).apply {
                    removeAt(lastIndex)
                    // An editor preview temporarily replaces the queue until the editor exits.
                    if (leaving == "Queue" && last() == "Player" && player?.mediaItemCount == 0 && size > 1) removeAt(lastIndex)
                }
                backCallback.isEnabled = routes.last() != "Home"
            }
            routes.last() == "Playlists" && collection.isNotEmpty() -> collection = ""
            else -> show("Home")
        }
    }
    // Keep Back in sync with a tap even if the first frame of the new page has not drawn.
    SideEffect { backCallback.goBack = ::back }
    DisposableEffect(backOwner) {
        backOwner?.onBackPressedDispatcher?.addCallback(backOwner, backCallback)
        onDispose { backCallback.remove() }
    }
    var handled by rememberSaveable { mutableStateOf("") }
    var handledOpenPlayer by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(openPlayerSignal, current) {
        if (openPlayerSignal.isNotBlank() && handledOpenPlayer != openPlayerSignal && current != null) {
            handledOpenPlayer = openPlayerSignal
            openPlayer()
        }
    }
    var notificationsGranted by remember {
        mutableStateOf(
            android.os.Build.VERSION.SDK_INT < 33 ||
                app.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    val notificationPrompt =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationsGranted = granted
            if (!granted) error = "Import progress is available in Import history."
        }
    val artPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val sound = selection
            if (uri != null && sound != null)
                scope.launch {
                    try {
                        val edited = com.tronix.app.media.customArt(app, sound, uri)
                        if (player != null)
                            for (i in 0 until player.mediaItemCount) if (
                                player.getMediaItemAt(i).mediaId == edited.id
                            )
                                player.replaceMediaItem(i, edited.item(app))
                    } catch (e: Exception) {
                        error = e.message ?: "Could not set artwork."
                    }
                }
        }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files
            ->
            files.forEach {
                runCatching {
                    app.contentResolver.takePersistableUriPermission(
                        it,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                app.imports.enqueue(it.toString())
            }
            if (files.isNotEmpty()) show("Import")
        }
    LaunchedEffect(incoming) {
        if (incoming.isNotBlank() && handled != incoming) {
            handled = incoming
            show("Import")
            if (incoming.startsWith("pick-")) picker.launch(arrayOf("audio/*", "video/*"))
        }
    }
    val export =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream")
        ) { uri ->
            val sound = selection
            if (uri != null && sound != null)
                scope.launch {
                    runCatching {
                            withContext(Dispatchers.IO) {
                                File(app.filesDir, sound.file).inputStream().use { i ->
                                    requireNotNull(app.contentResolver.openOutputStream(uri, "wt"))
                                        .use(i::copyTo)
                                }
                            }
                        }
                        .onFailure { error = "Could not write the export." }
                }
        }
    val chosenCovers by remember { app.settings.data.map { it[playlistArtworkKey].orEmpty() } }.collectAsState(emptySet())
    suspend fun setCover(target: String, value: String?) {
        val old = chosenCovers.find { it.startsWith("$target:") }?.substringAfter(":")
        app.settings.edit { data ->
            val key = playlistArtworkKey
            val rest = data[key].orEmpty().filterNot { it.startsWith("$target:") }.toSet()
            data[key] = if (value == null) rest else rest + "$target:$value"
        }
        if (old != value && old?.startsWith("playlist-covers/") == true)
            withContext(Dispatchers.IO) { File(app.filesDir, old).delete() }
    }
    var coverTarget by rememberSaveable { mutableStateOf("") }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = coverTarget
        if (uri != null) scope.launch {
            try { setCover(target, com.tronix.app.media.storeImage(app, uri, "playlist-covers")) }
            catch (e: Exception) { error = "Could not save cover." }
        }
    }
    val mosaics = remember(playlists, members, sounds, chosenCovers) {
        val byId = sounds.associateBy { it.id }
        val groups = members.groupBy { it.playlist }
        playlists.associate { pl ->
            val chosen = chosenCovers.find { it.startsWith(pl.id + ":") }?.substringAfter(":")
            val custom = chosen?.takeIf { it.startsWith("playlist-covers/") } ?: byId[chosen]?.art
            pl.id to (custom?.let { listOf(it) } ?: groups[pl.id].orEmpty().asSequence()
                .mapNotNull { byId[it.sound]?.art }.distinct().take(4).toList())
        }
    }
    val smart = remember(sounds) {
        mapOf("Most played" to sounds.filter { it.plays > 0 }.sortedByDescending { it.plays }.take(25),
            "Never played" to sounds.filter { it.plays == 0 },
            "Recently imported" to sounds.take(25))
    }
    suspend fun finishDelete(id: String) {
        val track = dao.get(id) ?: return
        if (player != null) for (i in player.mediaItemCount - 1 downTo 0)
            if (player.getMediaItemAt(i).mediaId == id) player.removeMediaItem(i)
        dao.remove(track)
        withContext(Dispatchers.IO) {
            File(app.filesDir, track.file).delete()
            track.art?.let { File(app.filesDir, it).delete() }
        }
    }
    // Only the latest deletion can be undone, so settle an earlier one before replacing it.
    fun requestDelete(id: String) {
        scope.launch {
            val waiting = pendingDelete
            if (waiting.isNotBlank() && waiting != id) finishDelete(waiting)
            pendingDelete = id
        }
    }
    LaunchedEffect(pendingDelete) {
        val id = pendingDelete.ifBlank { return@LaunchedEffect }
        val track = dao.get(id)
        if (track != null) {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar("Deleted " + track.title, "Undo", duration = SnackbarDuration.Long) != SnackbarResult.ActionPerformed)
                finishDelete(id)
        }
        if (pendingDelete == id) pendingDelete = ""
    }
    val bg = prefs.ground
    val companion = androidx.compose.animation.animateColorAsState(
        themeCompanion,
        if (motion) tween(450) else androidx.compose.animation.core.snap(), label = "Secondary artwork color",
    )
    val detail = androidx.compose.animation.animateColorAsState(
        themeDetail,
        if (motion) tween(450) else androidx.compose.animation.core.snap(), label = "Artwork detail",
    )
    var glassPreview by remember(prefs.transparency, page) { mutableStateOf<Float?>(null) }
    CompositionLocalProvider(
        LocalAppearance provides (glassPreview?.let { prefs.copy(transparency = it) } ?: prefs),
        LocalArtwork provides artwork,
        LocalDetailColor provides detail,
        LocalMotion provides motion,
        LocalGlowPhase provides rememberGlowPhase(motion && prefs.drift && prefs.ambientGlow && !prefs.amoled,
            playing, prefs.glowPeriod),
        LocalPlayingId provides current?.id?.takeIf { playing && page != "Player" },
        LocalCompanionColor provides companion,
    ) {
    MaterialTheme(
        shapes = Shapes(medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            large = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
            extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)),
        typography = Typography().let { type -> type.copy(
            titleLarge = type.titleLarge.copy(fontFamily = TronixHeadlineFont, fontWeight = FontWeight.Bold),
            headlineSmall = type.headlineSmall.copy(fontFamily = TronixHeadlineFont, fontWeight = FontWeight.Bold),
        ) },
        colorScheme =
            tronixColors(themeAccent, prefs.onAccent, bg)
    ) {
        Surface(
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxSize(),
        ) {
            val accent = animatedAccent.value
            val route = if (page == "Player") routes[routes.lastIndex - 1] else routes.last()
            val basePage = route.substringBefore(':')
            val tabStates = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            PlayerChrome(
                page, basePage, collapseToMini, current, artwork, player, playing, revision,
                loopTotal, loopRemaining,
                accent, bg, motion, prefs,
                open = ::openPlayer,
                close = ::back,
                navigate = { destination ->
                    if (destination == "Settings" && basePage == "Settings") settingsPage = ""
                    show(destination)
                    if (hasFloatingNavigation(destination)) collection = ""
                },
                searching = searching,
                inlineSearch = searching && inlineSearch,
                query = query,
                onQuery = { query = it },
                exitSearch = ::closeSearch,
                search = { beginSearch(false) },
                toggle = ::toggle,
                like = { current?.let { scope.launch { dao.like(it.id) } } },
                edit = {
                    current?.let {
                        show("Editor:${it.id}")
                    }
                },
                share = {
                    current?.let { s ->
                        scope.launch {
                            try {
                                app.startActivity(com.tronix.app.media.shareFile(app, s))
                            } catch (e: Exception) {
                                error = "Could not share file."
                            }
                        }
                    }
                },
                onSetLoop = { count ->
                    player?.sendCustomCommand(
                        SessionCommand(Playback.COMMAND_SET_LOOP, Bundle.EMPTY),
                        bundleOf(Playback.ARG_LOOP_COUNT to count, Playback.ARG_LOOP_MEDIA_ID to current?.id),
                    )
                },
            ) {
                val playlistDetail = basePage == "Playlists" && collection.isNotEmpty()
                val settingsDetail = basePage == "Settings" && settingsPage.isNotEmpty()
                if (!searching || inlineSearch) Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (playlistDetail)
                        Action(Icons.AutoMirrored.Rounded.ArrowBack, "All playlists") { collection = "" }
                    if (settingsDetail)
                        Action(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Settings") { settingsPage = "" }
                    if (basePage in listOf("Import", "Queue", "Editor"))
                        Action(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { back() }
                    if (basePage == "Home") {
                        Image(androidx.compose.ui.res.painterResource(com.tronix.app.R.drawable.tronix_icon),
                            null, Modifier.size(24.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp)))
                        Spacer(Modifier.width(8.dp))
                    }
                    Label("SONICOVE")
                    Spacer(Modifier.weight(1f))
                    if (playlistDetail && playlists.any { it.id == collection }) {
                        TextButton(onClick = { dialog = "Add sounds" }) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Add sounds")
                        }
                        Box {
                            var menu by remember(collection) { mutableStateOf(false) }
                            Action(Icons.Rounded.MoreVert, "Playlist options") { menu = true }
                            GlassMenu(menu, { menu = false }) {
                                listOf("Choose cover", "Rename playlist", "Delete playlist").forEach { option ->
                                    if (option == "Delete playlist") HorizontalDivider()
                                    DropdownMenuItem(text = {
                                        Text(option, color = if (option == "Delete playlist")
                                            MaterialTheme.colorScheme.error else LocalContentColor.current)
                                    }, onClick = { menu = false; dialog = option })
                                }
                            }
                        }
                    }
                    if (!playlistDetail && !settingsDetail && !notificationsGranted && android.os.Build.VERSION.SDK_INT >= 33) {
                        Action(Icons.Rounded.NotificationsNone, "Enable notifications") {
                            notificationPrompt.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    if (!playlistDetail && !settingsDetail && basePage != "Import")
                        Action(Icons.Rounded.AddCircleOutline, "Import sounds") { show("Import") }
                }
                Box(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = route,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        if (motion) {
                            val from = tabIndex(initialState)
                            val to = tabIndex(targetState)
                            val tabs = from >= 0 && to >= 0
                            val direction = if (if (tabs) to > from else to < 0) 1 else -1
                            val fromPlayer = targetState.startsWith("Editor:") || targetState == "Queue"
                            val gap = if (fromPlayer) 0 else 90
                            // The player is gone at once, so start partly visible to avoid a blank screen.
                            (fadeIn(tween(175, delayMillis = gap), if (fromPlayer) .6f else 0f) +
                                androidx.compose.animation.slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) {
                                    direction * it / if (tabs) 16 else 8
                                }).togetherWith(if (fromPlayer) ExitTransition.None else
                                fadeOut(tween(90, easing = FastOutSlowInEasing)) +
                                    androidx.compose.animation.slideOutHorizontally(tween(112)) { -direction * it / 28 })
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    label = "Page transition",
                ) { activeRoute ->
                    val activePage = activeRoute.substringBefore(':')
                    val screen: @Composable () -> Unit = {
                    Box(
                        Modifier.fillMaxSize().then(
                            if (activePage != basePage) Modifier.clearAndSetSemantics {} else Modifier
                        )
                        // The player covered this page. Without it the page would flash behind the new one.
                        .graphicsLayer {
                            alpha = if (activePage != basePage && basePage in listOf("Editor", "Queue")) 0f else 1f
                        }
                    ) {
                        when (activePage) {
                        "Import" ->
                            ImportPage(
                                history,
                                active,
                                sounds,
                                { app.imports.enqueue(it) },
                                { picker.launch(arrayOf("audio/*", "video/*")) },
                                { app.imports.cancel(it) },
                                { id ->
                                    sounds
                                        .find { it.id == id }
                                        ?.let { play(it) }
                                },
                                { app.imports.enqueue(it, true) },
                                {
                                    val cleared = history.filterNot { it.status in listOf("Queued", "Importing") }
                                    scope.launch {
                                        dao.clearHistory()
                                        if (snackbar.showSnackbar("Import history cleared", "Undo",
                                                duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed)
                                            cleared.forEach { dao.record(it) }
                                    }
                                },
                                { sound ->
                                    selection = sound
                                    dialog = "Actions"
                                },
                            )
                        "Editor" ->
                            sounds.find { it.id == activeRoute.substringAfter(':') }?.let { EditorPage(app, it, player, page == "Editor") }
                        "Queue" ->
                            Column(Modifier.padding(horizontal = 20.dp)) {
                                fun MediaController.applyShuffle(order: List<Int>?) {
                                    if (order != null && shuffleModeEnabled) sendCustomCommand(
                                        SessionCommand(Playback.COMMAND_SET_SHUFFLE_ORDER, Bundle.EMPTY),
                                        bundleOf("order" to order.toIntArray())
                                    )
                                }
                                Row(
                                    Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.weight(1f)) { Title("Queue") }
                                    TextButton(enabled = (player?.mediaItemCount ?: 0) > 0, onClick = {
                                        selection = null
                                        val controller = player ?: return@TextButton
                                        batchIds = controller.queueOrder().map { controller.getMediaItemAt(it).mediaId }
                                        if (batchIds.isEmpty()) return@TextButton
                                        dialog = "Add to playlist"
                                    }) { Text("Save") }
                                    TextButton(enabled = (player?.mediaItemCount ?: 0) > 0, onClick = {
                                        val controller = player ?: return@TextButton
                                        val items = List(controller.mediaItemCount) { controller.getMediaItemAt(it) }
                                        if (items.isEmpty()) return@TextButton
                                        val shuffled = if (controller.shuffleModeEnabled) controller.queueOrder() else null
                                        val index = controller.currentMediaItemIndex.coerceIn(items.indices)
                                        val position = controller.currentPosition.coerceAtLeast(0L)
                                        val resume = controller.playWhenReady
                                        controller.clearMediaItems()
                                        scope.launch {
                                            val result = snackbar.showSnackbar("Queue cleared", "Undo",
                                                duration = SnackbarDuration.Short)
                                            if (result == SnackbarResult.ActionPerformed && controller.isConnected &&
                                                controller.mediaItemCount == 0) {
                                                controller.setMediaItems(items, index, position)
                                                controller.applyShuffle(shuffled)
                                                controller.prepare()
                                                controller.playWhenReady = resume
                                            }
                                        }
                                    }) {
                                        Text("Clear All", color = Muted)
                                    }
                                }
                                val windows = remember(player, revision) { player?.queueOrder().orEmpty() }
                                val queue = remember(player, revision) {
                                    windows.map { player!!.getMediaItemAt(it) }
                                }
                                val currentIndex = windows.indexOf(player?.currentMediaItemIndex ?: -1)
                                val nextIndex = windows.indexOf(player?.nextMediaItemIndex ?: -1)
                                fun moveSlot(from: Int, to: Int) {
                                    val controller = player ?: return
                                    if (from !in windows.indices || to !in windows.indices || controller.queueOrder() != windows) return
                                    if (controller.shuffleModeEnabled) {
                                        controller.applyShuffle(windows.toMutableList().apply { add(to, removeAt(from)) })
                                    } else controller.moveMediaItem(from, to)
                                }
                                if (queue.isEmpty()) {
                                    GlassCard(Modifier.fillMaxWidth(), radius = 22.dp) {
                                        Column(Modifier.padding(18.dp)) {
                                            Text("Your queue is empty.", color = Muted)
                                            TextButton(onClick = { show("Library") }) { Text("Browse library") }
                                        }
                                    }
                                } else {
                                    ReorderableQueue(queue, ::moveSlot) { i, m, grip ->
                                        if (i == currentIndex) Label("Now playing", accent)
                                        else if (i == nextIndex) Label("Up next")
                                        else if (i == 0 && currentIndex > 0) Label("Played")
                                        val isActive = i == currentIndex
                                        val matching = sounds.find { it.id == m.mediaId }
                                        MediaRow(
                                            m.mediaMetadata.title?.toString().orEmpty(),
                                            matching?.artist?.ifBlank { matching.source } ?: m.mediaMetadata.artist?.toString().orEmpty(),
                                            active = isActive,
                                            onClick = {
                                                player?.seekToDefaultPosition(windows[i])
                                                player?.play()
                                            },
                                            titleLines = if (isActive || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.1f) 2 else 1,
                                            leading = {
                                                // The equaliser stands where the other rows have a grip, so covers line up.
                                                if (isActive) Box(Modifier.size(36.dp, 48.dp), contentAlignment = Alignment.Center) {
                                                    if (playing) PlayingBars(accent)
                                                    else Icon(Icons.Rounded.GraphicEq, "Paused", Modifier.size(18.dp), tint = accent.copy(alpha = .6f))
                                                } else Icon(Icons.Rounded.DragIndicator, "Reorder " + m.mediaMetadata.title,
                                                    Modifier.size(36.dp, 48.dp).then(grip), tint = Muted.copy(alpha = .55f))
                                            },
                                            cover = { Cover(matching, Modifier.size(46.dp), radius = prefs.coverStyle.rowRadius) },
                                        ) {
                                                if (isActive) {
                                                    Surface(
                                                        onClick = ::toggle,
                                                        shape = androidx.compose.foundation.shape.CircleShape,
                                                        color = accent,
                                                        contentColor = prefs.onAccent,
                                                        modifier = Modifier.padding(end = 4.dp).size(40.dp),
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                                if (playing) "Pause" else "Play",
                                                                Modifier.size(20.dp),
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    QueueActions(i, queue.lastIndex, { to ->
                                                        moveSlot(i, to)
                                                    }) {
                                                        val controller = player ?: return@QueueActions
                                                        val removedWindow = windows[i]
                                                        val shuffled = windows.takeIf { controller.shuffleModeEnabled }
                                                        controller.removeMediaItem(removedWindow)
                                                        scope.launch {
                                                            val undo = snackbar.showSnackbar("Removed from queue", "Undo",
                                                                duration = SnackbarDuration.Short)
                                                            if (undo == SnackbarResult.ActionPerformed && controller.isConnected &&
                                                                matching != null) {
                                                                controller.addMediaItem(removedWindow.coerceAtMost(controller.mediaItemCount), m)
                                                                controller.applyShuffle(shuffled)
                                                            }
                                                        }
                                                    }
                                                }
                                        }
                                    }
                                }
                            }
                        "Settings" ->
                            SettingsPage(
                                destination = settingsPage,
                                open = { settingsPage = it },
                                previewGlass = { glassPreview = it },
                                app = app,
                                prefs = prefs,
                                accent = accent,
                                sounds = sounds,
                                player = player,
                                visible = page == "Settings",
                                current = current,
                                motion = motion,
                                openImports = { show("Import") },
                                onRequestNotifications = {
                                    notificationPrompt.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                },
                                onSetSkipSilence = { enabled ->
                                    player?.sendCustomCommand(
                                        SessionCommand(Playback.COMMAND_SET_SKIP_SILENCE, Bundle.EMPTY),
                                        bundleOf(Playback.ARG_ENABLED to enabled),
                                    )
                                },
                                onSetResumePosition = { enabled ->
                                    player?.sendCustomCommand(
                                        SessionCommand(Playback.COMMAND_SET_RESUME_POSITION, Bundle.EMPTY),
                                        bundleOf(Playback.ARG_ENABLED to enabled),
                                    )
                                },
                            )
                        "Playlists" -> {
                            val pl = playlists.find { it.id == collection }
                            val group =
                                if (collection == "liked") sounds.filter { it.liked }
                                else if (collection in smart) smart.getValue(collection)
                                else
                                    members
                                        .filter { it.playlist == collection }
                                        .mapNotNull { m -> sounds.find { it.id == m.sound } }
                            val playlistList = rememberLazyListState()
                            val detailList = androidx.compose.runtime.key(collection) { rememberLazyListState() }
                            LazyColumn(
                                state = if (collection.isEmpty()) playlistList else detailList,
                                modifier = Modifier.floatingEdge(),
                                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp + LocalDockInset.current)
                            ) {
                                item {
                                    if (collection.isEmpty()) Title("Playlists")
                                    else PlaylistHeader(pl?.name ?: if (collection == "liked") "Liked Sounds" else collection,
                                        mosaics[collection] ?: group.mapNotNull { it.art }.distinct().take(4), group.size, pl == null)
                                }
                                if (collection.isEmpty()) {
                                    item {
                                        QuietButton(onClick = { dialog = "New playlist" },
                                            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)) {
                                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Create playlist")
                                        }
                                    }
                                    item {
                                        SectionLabel("Smart playlists")
                                        CollectionRow(
                                            "Liked Sounds",
                                            sounds.count { it.liked },
                                            true, sounds.filter { it.liked }.mapNotNull { it.art }.distinct().take(4),
                                        ) {
                                            collection = "liked"
                                        }
                                    }
                                    items(smart.keys.toList()) { name ->
                                        val tracks = smart.getValue(name)
                                        CollectionRow(name, tracks.size, false,
                                            smart = true) { collection = name }
                                    }
                                    if (playlists.isNotEmpty()) item {
                                        Spacer(Modifier.height(12.dp))
                                        SectionLabel("Your playlists")
                                    }
                                    items(playlists, key = { it.id }) { p ->
                                        CollectionRow(
                                            p.name,
                                            members.count { it.playlist == p.id },
                                            false, mosaics[p.id].orEmpty(),
                                        ) {
                                            collection = p.id
                                        }
                                    }
                                } else {
                                    if (group.isNotEmpty())
                                        item {
                                            Row(
                                                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Button(
                                                    onClick = {
                                                        player?.shuffleModeEnabled = false
                                                        play(group.first(), group)
                                                    },
                                                    shape = androidx.compose.foundation.shape.CircleShape,
                                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                                ) {
                                                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Play all")
                                                }
                                                QuietButton(
                                                    onClick = {
                                                        player?.shuffleModeEnabled = true
                                                        play(group.random(), group)
                                                    },
                                                    shape = androidx.compose.foundation.shape.CircleShape,
                                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                                ) {
                                                    Icon(Icons.Rounded.Shuffle, null, Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Shuffle")
                                                }
                                            }
                                        }
                                    if (group.isEmpty())
                                        item {
                                            GlassCard(Modifier.fillMaxWidth()) {
                                                Column(Modifier.padding(16.dp)) {
                                                    Text(when (collection) {
                                                        "liked" -> "Tap the heart in Now Playing to see your liked sounds here."
                                                        "Most played" -> "Play a sound to start your listening history."
                                                        "Never played" -> "Every sound in your library has been played."
                                                        "Recently imported" -> "New imports appear here."
                                                        else -> "Use Add sounds to choose tracks from your library."
                                                    }, color = Muted)
                                                    if (pl == null) TextButton(onClick = {
                                                        if (sounds.isEmpty()) show("Import") else show("Library")
                                                    }) { Text(if (sounds.isEmpty()) "Import sounds" else "Open library") }
                                                }
                                            }
                                        }
                                    items(group, key = { it.id }) { s ->
                                        SoundRow(
                                            s,
                                            { play(s, group) },
                                            {
                                                selection = s
                                                dialog = "Actions"
                                            },
                                            density,
                                            current = s.id == current?.id,
                                        )
                                    }
                                }
                            }
                        }
                        "Library" ->
                            LibraryPage(
                                prefs,
                                sounds,
                                current?.id,
                                { s, l -> play(s, l) },
                                { batch -> player?.enqueueSounds(batch, app) },
                                { batchIds = it; selection = null; dialog = "Add to playlist" },
                                searching, query, { beginSearch(true) }, searching && inlineSearch, { query = it }, ::closeSearch,
                                {
                                    selection = it
                                    dialog = "Actions"
                                },
                            )
                        else ->
                            Home(
                                prefs,
                                sounds,
                                playlists,
                                mosaics,
                                remember(members) { members.groupingBy { it.playlist }.eachCount() },
                                { added -> player?.shuffleModeEnabled = false; play(added.first(), added) },
                                current?.id,
                                { show("Import") },
                                { show("Library") },
                                { play(it) },
                                {
                                    selection = it
                                    dialog = "Actions"
                                },
                                {
                                    collection = it
                                    show("Playlists")
                                },
                            )
                    }
                    }
                    }
                    if (hasFloatingNavigation(activePage) || activePage == "Editor" || activePage == "Import") tabStates.SaveableStateProvider(activeRoute, screen)
                    else screen()
                }
                GlassMessages(snackbar, Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = LocalDockInset.current + 10.dp))
                }
            }
        }
        if (dialog == "Actions")
            selection?.let { s ->
                SoundActionsSheet(
                    sound = s,
                    inPlaylist = page == "Playlists" && playlists.any { it.id == collection },
                    onDismiss = { dialog = "" },
                ) { action ->
                    dialog = ""
                    batchIds = emptyList()
                    when (action) {
                        "Play" -> play(s)
                        "Play next" -> player?.enqueueSounds(listOf(s), app, next = true)
                        "Add to queue" -> player?.enqueueSounds(listOf(s), app)
                        "Like",
                        "Unlike" -> scope.launch { dao.like(s.id) }
                        "Sound editor" -> {
                            show("Editor:${s.id}")
                        }
                        "Choose artwork" ->
                            artPicker.launch(arrayOf("image/*"))
                        "Share file" ->
                            scope.launch {
                                try {
                                    app.startActivity(
                                        com.tronix.app.media.shareFile(
                                            app,
                                            s,
                                        )
                                    )
                                } catch (e: Exception) {
                                    error = "Could not share file."
                                }
                            }
                        "Export file" ->
                            export.launch(
                                s.title.replace('/', '_') +
                                    "." +
                                    File(s.file).extension
                            )
                        "Open source" ->
                            runCatching {
                                    app.startActivity(
                                        Intent(
                                                Intent.ACTION_VIEW,
                                                Uri.parse(s.url),
                                            )
                                            .addFlags(
                                                Intent
                                                    .FLAG_ACTIVITY_NEW_TASK
                                            )
                                    )
                                }
                                .onFailure {
                                    error = "No browser available."
                                }
                        "Move earlier",
                        "Move later" ->
                            scope.launch {
                                val ordered =
                                    members
                                        .filter {
                                            it.playlist == collection
                                        }
                                        .toMutableList()
                                val index = ordered.indexOfFirst {
                                    it.sound == s.id
                                }
                                val target =
                                    index +
                                        if (action == "Move earlier") -1
                                        else 1
                                if (
                                    index >= 0 && target in ordered.indices
                                ) {
                                    ordered.add(
                                        target,
                                        ordered.removeAt(index),
                                    )
                                    dao.reorder(
                                        ordered.mapIndexed { position, m ->
                                            m.copy(
                                                position = position.toLong()
                                            )
                                        }
                                    )
                                }
                            }
                        "Remove from playlist" ->
                            scope.launch {
                                dao.remove(Member(collection, s.id))
                            }
                        "Delete sound" -> {
                            if (prefs.confirmDelete) {
                                dialog = action
                            } else {
                                requestDelete(s.id)
                            }
                        }
                        else -> dialog = action
                    }
                }
            }
        if (dialog == "Add sounds") {
            val target = playlists.find { it.id == collection }
            if (target != null) {
                AddSoundsSheet(
                    target.name, sounds,
                    members.filter { it.playlist == target.id }.map { it.sound }.toSet(),
                    onDismiss = { dialog = "" },
                    onAdd = { ids ->
                        dialog = ""
                        scope.launch { dao.appendToPlaylist(target.id, ids) }
                    },
                )
            }
        }
        if (dialog == "Add to playlist") {
            val ids = selection?.let { listOf(it.id) } ?: batchIds
            PlaylistPickerSheet(playlists, mosaics, remember(members) { members.groupingBy { it.playlist }.eachCount() },
                onDismiss = { dialog = "" },
                onPick = { list ->
                    dialog = ""
                    scope.launch { dao.appendToPlaylist(list, ids) }
                },
                onCreate = { name ->
                    dialog = ""
                    scope.launch {
                        val list = Playlist(UUID.randomUUID().toString(), name)
                        dao.add(list)
                        dao.appendToPlaylist(list.id, ids)
                        snackbar.showSnackbar("Created " + list.name)
                    }
                })
        }
        if (dialog == "Choose cover") {
            val target = collection
            ChooseCoverSheet(
                sounds,
                chosen = chosenCovers.find { it.startsWith("$target:") }?.substringAfter(":"),
                onDismiss = { dialog = "" },
                onDevice = {
                    coverTarget = target
                    dialog = ""
                    coverPicker.launch(arrayOf("image/*"))
                },
                onChoose = { id ->
                    dialog = ""
                    scope.launch { setCover(target, id) }
                },
            )
        }
        if (
            dialog in
                listOf(
                    "New playlist",
                    "Rename playlist",
                    "Edit metadata",
                    "Delete sound",
                    "Delete playlist",
                )
        ) {
            val s = selection
            val pl = playlists.find { it.id == collection }
            var name by
                remember(dialog) {
                    mutableStateOf(
                        when (dialog) {
                            "Edit metadata" -> s?.title.orEmpty()
                            "Rename playlist" -> pl?.name.orEmpty()
                            else -> ""
                        }
                    )
                }
            var artist by remember(dialog) { mutableStateOf(s?.artist.orEmpty()) }
            var album by remember(dialog) { mutableStateOf(s?.album.orEmpty()) }
            var description by remember(dialog) { mutableStateOf(s?.description.orEmpty()) }
            var tags by remember(dialog) { mutableStateOf(s?.tags.orEmpty()) }
            AlertDialog(
                modifier = Modifier.reveal(lift = 16).panelGlass(),
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                onDismissRequest = { dialog = "" },
                title = { Text(dialog) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (dialog) {
                            "Delete sound" ->
                                Text("Delete “${s?.title}” from Sonicove and its playlists?")
                            "Delete playlist" ->
                                Text("Delete “${pl?.name}”? Its sounds will stay in your library.")
                            else ->
                                GlassField(name, { name = it }, if (dialog == "Edit metadata") "Title" else "Name")
                        }
                        if (dialog == "Edit metadata") {
                            GlassField(artist, { artist = it }, "Artist")
                            GlassField(album, { album = it }, "Album")
                            GlassField(description, { description = it }, "Description", singleLine = false)
                            GlassField(tags, { tags = it }, "Tags")
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = name.isNotBlank() || dialog.startsWith("Delete"),
                        onClick = {
                            val action = dialog
                            dialog = ""
                            scope.launch {
                                when (action) {
                                    "New playlist" -> {
                                        val created = Playlist(UUID.randomUUID().toString(), name.trim())
                                        dao.add(created)
                                        if (routes.last() == "Playlists" && collection.isEmpty()) {
                                            collection = created.id
                                        }
                                    }
                                    "Rename playlist" ->
                                        pl?.let { dao.update(it.copy(name = name.trim())) }
                                    "Delete playlist" -> {
                                        pl?.let { dao.remove(it); setCover(it.id, null) }
                                        collection = ""
                                    }
                                    "Delete sound" -> s?.let { requestDelete(it.id) }
                                    "Edit metadata" ->
                                        s?.let {
                                            dao.describe(
                                                it.id,
                                                name.trim(),
                                                artist,
                                                album,
                                                description,
                                                tags,
                                            )
                                            val updated = dao.get(it.id)
                                            if (player != null && updated != null)
                                                for (i in 0 until player.mediaItemCount) if (
                                                    player.getMediaItemAt(i).mediaId == it.id
                                                )
                                                    player.replaceMediaItem(i, updated.item(app))
                                        }
                                }
                            }
                        },
                    ) {
                        if (dialog.startsWith("Delete")) Text("Delete", color = MaterialTheme.colorScheme.error)
                        else Text("Save")
                    }
                },
                dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancel") } },
            )
        }
        if (error.isNotBlank())
            AlertDialog(
                modifier = Modifier.reveal(lift = 16).panelGlass(),
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                onDismissRequest = { error = "" },
                text = { Text(error) },
                confirmButton = { TextButton(onClick = { error = "" }) { Text("Close") } },
            )
    }
}
}

// Material compares its colors by identity: a new copy on each update would redraw every screen.
@Composable
internal fun tronixColors(accent: Color, onAccent: Color, background: Color): ColorScheme =
    remember(accent, onAccent, background) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            surface = Panel,
            background = background,
            onBackground = Color(0xFFF6F3FA),
            onSurface = Color(0xFFF6F3FA),
            secondaryContainer = Color(0xFF332D46),
        )
    }
