package com.tronix.app.ui

import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.datastore.preferences.core.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.media3.common.PlaybackParameters
import androidx.media3.session.MediaController
import com.tronix.app.Tronix
import com.tronix.app.data.Sound
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SettingsPage(
    previewGlass: (Float?) -> Unit,
    app: Tronix,
    prefs: TronixPrefs,
    accent: Color,
    sounds: List<Sound>,
    player: MediaController?,
    visible: Boolean,
    current: Sound?,
    motion: Boolean,
    openImports: () -> Unit,
    onRequestNotifications: () -> Unit,
    onSetSkipSilence: (Boolean) -> Unit,
    onSetResumePosition: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var freeBytes by remember { mutableLongStateOf(0L) }
    var cacheBytes by remember { mutableLongStateOf(0L) }
    var cacheMessage by remember { mutableStateOf("") }

    LaunchedEffect(cacheMessage) {
        freeBytes = withContext(Dispatchers.IO) { app.filesDir.usableSpace }
        cacheBytes = withContext(Dispatchers.IO) {
            dirSize(File(app.cacheDir, "exports")) + dirSize(File(app.cacheDir, "waveforms"))
        }
    }

    fun <T> update(key: Preferences.Key<T>, value: T) {
        scope.launch { app.settings.edit { it[key] = value } }
    }

    val tick = rememberTick()
    val menuScroll = rememberScrollState()
    var destination by rememberSaveable { mutableStateOf("") }
    val revealDock = LocalRevealDock.current
    LaunchedEffect(destination) { revealDock() }
    androidx.activity.compose.BackHandler(visible && destination.isNotEmpty()) { destination = "" }
    AnimatedContent(destination, transitionSpec = {
        if (!motion) EnterTransition.None togetherWith ExitTransition.None
        else {
            val direction = if (targetState.isEmpty()) -1 else 1
            (slideInHorizontally(tween(310)) { direction * it / 4 } + fadeIn(tween(230, 45)))
                .togetherWith(slideOutHorizontally(tween(235)) { -direction * it / 6 } + fadeOut(tween(150)))
        }
    }, label = "Settings navigation") { page ->
    Column(Modifier.fillMaxSize()) {
        if (page.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val compact = with(LocalDensity.current) {
                    androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp() < 360.dp ||
                        fontScale > 1.12f
                }
                if (compact) {
                    IconButton(onClick = { destination = "" }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Settings")
                    }
                } else {
                    TextButton(onClick = { destination = "" }) { Text("‹  Settings") }
                }
                Text(page, modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium, fontFamily = TronixHeadlineFont,
                    fontWeight = FontWeight.Bold)
                IconBadge(when (page) {
                    "Appearance" -> Icons.Rounded.Palette
                    "Playback" -> Icons.Rounded.GraphicEq
                    "Library" -> Icons.Rounded.LibraryMusic
                    "Downloads & imports" -> Icons.Rounded.Download
                    "Storage & backup" -> Icons.Rounded.Storage
                    else -> Icons.Rounded.Info
                }, accent)
            }
        }
    Column(
        Modifier.fillMaxWidth().weight(1f).verticalScroll(if (page.isEmpty()) menuScroll else rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp).padding(bottom = LocalDockInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (page.isEmpty()) {
            Title("Settings")
            val sections = listOf(
                Triple(Icons.Rounded.Palette, "Appearance", "Home, colors and motion"),
                Triple(Icons.Rounded.GraphicEq, "Playback", "EQ, timer and crossfade"),
                Triple(Icons.Rounded.LibraryMusic, "Library", "Layout, sorting and stats"),
                Triple(Icons.Rounded.Download, "Downloads & imports", "History and notifications"),
                Triple(Icons.Rounded.Storage, "Storage & backup", "Cache, backup and restore"),
                Triple(Icons.Rounded.Info, "About Sonicove", "Version 0.9.9 · What’s new"),
            )
            for (group in sections.chunked(3)) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column {
                        group.forEachIndexed { index, (icon, name, detail) ->
                            if (index > 0) HorizontalDivider(Modifier.padding(start = 68.dp), color = Color.White.copy(.07f))
                            ListItem(
                                modifier = Modifier.pressAction { tick(); destination = name },
                                leadingContent = { IconBadge(icon, accent) },
                                headlineContent = { Text(name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) },
                                supportingContent = { Text(detail, color = Muted, fontSize = 13.sp) },
                                trailingContent = { Icon(Icons.Rounded.ChevronRight, null, tint = Muted) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            )
                        }
                    }
                }
            }
        }
        if (page == "Appearance") {
            var tab by rememberSaveable { mutableIntStateOf(0) }
            DisposableEffect(Unit) { onDispose { previewGlass(null) } }
            var transparency by remember(prefs.transparency) { mutableFloatStateOf(prefs.transparency) }
            SegmentBar(listOf("Colors", "Motion", "Layout", "Home"), tab) { tab = it }
            if (tab != 3 && current == null) {
                Label("Live preview")
                AppearanceSample(prefs, accent, visible && motion)
            }
            val entrance = Modifier.panelEntrance(tab)
            key(tab) {
                Column(entrance, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (tab) {
                        0 -> {
                            GlassCard(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    AppearanceChoices("Player glass", GlassStyle.entries, prefs.glassStyle, { it.label }) {
                                        update(glassStyleKey, it.name)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Transparency", style = MaterialTheme.typography.titleSmall)
                                        Text("%.0f%%".format(transparency * 100), color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    ToneSlider(transparency, { transparency = it; previewGlass(it) },
                                        modifier = Modifier.semantics { contentDescription = "Player transparency" },
                                        onValueChangeFinished = { update(transparencyKey, transparency); previewGlass(null) })
                                    AppearanceChoices("Glass intensity", GlassIntensity.entries, prefs.glass, { it.label }) { choice ->
                                        update(glassKey, choice.name)
                                    }
                                }
                            }
                            GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, accent = accent) {
                                Column(Modifier.padding(vertical = 4.dp)) {
                                    ToggleRow(
                                        icon = Icons.Rounded.DarkMode,
                                        title = "AMOLED black",
                                        subtitle = "Pure black background for OLED screens",
                                        checked = prefs.amoled,
                                        accent = accent,
                                        onCheckedChange = { update(amoledKey, it) },
                                    )
                                    SettingsDivider()
                                    ToggleRow(
                                        icon = Icons.Rounded.Palette,
                                        title = "Artwork colors",
                                        subtitle = "Adapt accent color to current cover art",
                                        checked = prefs.dynamic,
                                        accent = accent,
                                        onCheckedChange = { update(dynamicKey, it) },
                                    )
                                }
                            }
                            GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, accent = accent) {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    Text(
                                        "Accent theme",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(bottom = 8.dp),
                                    )
                                    FlowRow(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        AccentTheme.entries.forEach { theme ->
                                            val active = prefs.accentTheme == theme
                                            Column(
                                                Modifier.widthIn(min = 54.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { update(accentThemeKey, theme.name) }
                                                    .padding(vertical = 4.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                            ) {
                                                Box(
                                                    Modifier.size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(theme.color)
                                                        .then(
                                                            if (active) Modifier.border(2.dp, Color.White, CircleShape)
                                                            else Modifier
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (active) {
                                                        Icon(
                                                            Icons.Rounded.Check,
                                                            null,
                                                            tint = theme.onColor,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    theme.label,
                                                    modifier = Modifier.padding(horizontal = 4.dp),
                                                    fontSize = 11.sp,
                                                    color = if (active) Color.White else Muted,
                                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, accent = accent) {
                                Column(Modifier.padding(vertical = 4.dp)) {
                                    ToggleRow(
                                        icon = Icons.Rounded.BlurOn,
                                        title = "Ambient glow",
                                        subtitle = "Soft radial lighting behind player & cards",
                                        checked = prefs.ambientGlow,
                                        accent = accent,
                                        onCheckedChange = { update(ambientGlowKey, it) },
                                    )
                                    SettingsDivider()
                                    ToggleRow(
                                        icon = Icons.Rounded.Waves,
                                        title = "Animated glow",
                                        subtitle = when {
                                            prefs.amoled -> "Paused while AMOLED black is on"
                                            !prefs.ambientGlow -> "Turn on Ambient glow first"
                                            !motion -> "Paused while motion is reduced"
                                            else -> "Moves more slowly when paused"
                                        },
                                        enabled = prefs.ambientGlow && !prefs.amoled && motion,
                                        checked = prefs.drift,
                                        accent = accent,
                                        onCheckedChange = { update(driftKey, it) },
                                    )
                                    SettingsDivider()
                                    ToggleRow(
                                        icon = Icons.Rounded.MotionPhotosOff,
                                        title = "Reduce motion",
                                        subtitle = "Simplify player transitions and gestures",
                                        checked = prefs.reduceMotion,
                                        accent = accent,
                                        onCheckedChange = { update(motionKey, it) },
                                    )
                                }
                            }
                            if (prefs.ambientGlow && !prefs.amoled) SettingsGroup {
                                AppearanceChoices("Glow intensity", listOf(.6f, 1f, 1.35f), prefs.glowLevel,
                                    { when (it) { .6f -> "Low"; 1f -> "Medium"; else -> "High" } }
                                ) { update(glowLevelKey, it) }
                                if (prefs.drift && motion) {
                                    AppearanceChoices("Glow speed", listOf(18000, 11000, 7000), prefs.glowPeriod,
                                        { when (it) { 18000 -> "Slow"; 11000 -> "Steady"; else -> "Fast" } }
                                    ) { update(glowPeriodKey, it) }
                                }
                            }
                        }
                        2 -> {
                            GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, accent = accent) {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    AppearanceChoices("Interface density", InterfaceDensity.entries, prefs.density, { it.label }) { choice ->
                                        update(densityKey, choice.name)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    AppearanceChoices("Artwork corners", CoverStyle.entries, prefs.coverStyle, { it.label }) { choice ->
                                        update(coverStyleKey, choice.name)
                                    }
                                    val corner by androidx.compose.animation.core.animateDpAsState(
                                        prefs.coverStyle.playerRadius.dp,
                                        if (motion) androidx.compose.animation.core.tween(220) else androidx.compose.animation.core.snap(),
                                        label = "Corner preview")
                                    ArtworkImage(LocalArtwork.current?.image, corner,
                                        Modifier.padding(top = 4.dp, bottom = 6.dp).size(96.dp))
                                }
                            }
                        }
                        3 -> {
                            var name by rememberSaveable { mutableStateOf(prefs.displayName) }
                            GlassField(name, { name = it.take(32) }, "Home display name", trailingIcon = { TextButton(onClick = { update(nameKey, name.trim()) }) { Text("Save") } })
                            Label("Show on Home")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (section in listOf("Playlists", "Recently played", "Recently added", "Favourites")) {
                                    GlassChip(section, section !in prefs.hidden) {
                                        update(sectionsKey, if (section in prefs.hidden) prefs.hidden - section else prefs.hidden + section)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (page == "Playback") {
        AudioOptions(app, prefs)
        

        GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, accent = accent) {
            Column(Modifier.padding(vertical = 4.dp)) {
                ToggleRow(
                    icon = Icons.Rounded.FastForward,
                    title = "Skip silence",
                    subtitle = "Automatically jump over quiet gaps",
                    checked = prefs.skipSilence,
                    accent = accent,
                    onCheckedChange = {
                        update(skipSilenceKey, it)
                        onSetSkipSilence(it)
                    },
                )
                SettingsDivider()
                ToggleRow(
                    icon = Icons.Rounded.Restore,
                    title = "Resume last position",
                    subtitle = "Restore queue timestamp when reopening app",
                    checked = prefs.resumeLastPosition,
                    accent = accent,
                    onCheckedChange = {
                        update(resumePositionKey, it)
                        onSetResumePosition(it)
                    },
                )
                SettingsDivider()
                ToggleRow(
                    icon = Icons.Rounded.Timer,
                    title = "Show remaining time",
                    subtitle = "Display countdown instead of total duration",
                    checked = prefs.showRemainingTime,
                    accent = accent,
                    onCheckedChange = { update(remainingTimeKey, it) },
                )
                SettingsDivider()
                ToggleRow(
                    icon = Icons.Rounded.ScreenLockPortrait,
                    title = "Keep screen on",
                    subtitle = "Stay awake while Now Playing is open",
                    checked = prefs.keepScreenOn,
                    accent = accent,
                    onCheckedChange = { update(keepScreenOnKey, it) },
                )
            }
        }

        GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, accent = accent) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                AppearanceChoices(
                    "Default playback speed",
                    speedChoices,
                    prefs.defaultSpeed,
                    { "$it×" },
                ) { choice ->
                    update(defaultSpeedKey, choice)
                    player?.let { p ->
                        p.playbackParameters = PlaybackParameters(choice, p.playbackParameters.pitch)
                    }
                }
                Spacer(Modifier.height(4.dp))
                AppearanceChoices(
                    "Seek step duration",
                    seekChoices,
                    prefs.seekStepSeconds,
                    { "${it}s" },
                ) { choice ->
                    update(seekStepKey, choice)
                }
            }
        }

        }
        if (page == "Library") {
            SettingsGroup {
                val minutes = sounds.sumOf { it.duration } / 60000
                Label("Your library")
                Text("${sounds.size.countLabel("sound")} · ${sounds.count { it.liked }} liked · " +
                    if (minutes == 0L) time(sounds.sumOf { it.duration }) else "${minutes / 60}h ${minutes % 60}m")
                Label("Listening statistics")
                Text("${sounds.sumOf { it.plays.toLong() }.countLabel("play")} · ${sounds.count { it.plays > 0 }.countLabel("sound")}")
                sounds.filter { it.plays > 0 }.sortedByDescending { it.plays }.take(5).forEachIndexed { rank, track ->
                    Text("${rank+1}.  ${track.title} · ${track.plays.countLabel("play")}", color = Muted, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                }
            }
        
        SectionLabel("Library & display")
        GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, accent = accent) {
            Column(Modifier.padding(vertical = 4.dp)) {
                ToggleRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Show codec badge",
                    subtitle = "Show the audio format in Now Playing details",
                    checked = prefs.showCodecBadge,
                    accent = accent,
                    onCheckedChange = { update(showCodecBadgeKey, it) },
                )
                SettingsDivider()
                ToggleRow(
                    icon = Icons.Rounded.Storage,
                    title = "Show file size in rows",
                    subtitle = "Display track size under artist name",
                    checked = prefs.showFileSize,
                    accent = accent,
                    onCheckedChange = { update(showFileSizeKey, it) },
                )
                SettingsDivider()
                ToggleRow(
                    icon = Icons.Rounded.DeleteOutline,
                    title = "Confirm before deleting",
                    subtitle = "Ask before permanently removing a sound",
                    checked = prefs.confirmDelete,
                    accent = accent,
                    onCheckedChange = { update(confirmDeleteKey, it) },
                )
            }
        }

        GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, accent = accent) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                AppearanceChoices(
                    "Default library sort",
                    sortChoices,
                    prefs.defaultLibrarySort,
                    { it },
                ) { choice ->
                    update(defaultSortKey, choice)
                }
                Spacer(Modifier.height(4.dp))
                AppearanceChoices(
                    "Default library layout",
                    listOf(false, true),
                    prefs.defaultLibraryGrid,
                    { if (it) "Grid" else "List" },
                ) { choice ->
                    update(defaultGridKey, choice)
                }
            }
        }

        }
        if (page == "Downloads & imports") {
        SectionLabel("Saved sounds by source")
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val counts = remember(sounds) {
                    sounds.groupingBy { it.source.ifBlank { "Other" } }.eachCount().entries.sortedByDescending { it.value }
                }
                if (counts.isEmpty()) Text("No saved sounds yet", color = Muted)
                for ((source, count) in counts) {
                    Row {
                        Text(source, Modifier.weight(1f))
                        Text(count.toString(), color = accent)
                    }
                }
            }
        }
        QuietButton(onClick = openImports, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Import sounds & view history") }
        
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            SectionLabel("Notifications")
            GlassCard(
                modifier = Modifier.fillMaxWidth().clickable {
                    if (
                        app.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        app.startActivity(
                            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, app.packageName)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } else {
                        onRequestNotifications()
                    }
                },
                radius = 22.dp,
                accent = accent,
            ) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { IconBadge(Icons.Rounded.Notifications, accent) },
                    headlineContent = { Text("Import notifications") },
                    supportingContent = { Text("Manage progress and playback alerts", color = Muted, fontSize = 12.sp) },
                    trailingContent = { Icon(Icons.Rounded.ChevronRight, null, tint = Muted) },
                )
            }
        }

        }
        if (page == "Storage & backup") {

        GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, accent = accent) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${sounds.size.countLabel("sound")} · ${formatSize(sounds.sumOf { it.size })}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                        )
                        Text(
                            "Temp cache: ${formatSize(cacheBytes)}" +
                                if (cacheMessage.isNotBlank()) " · $cacheMessage" else "",
                            color = Muted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    QuietButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    File(app.cacheDir, "exports").deleteRecursively()
                                    File(app.cacheDir, "waveforms").deleteRecursively()
                                }
                                cacheBytes = 0L
                                cacheMessage = "Cleared"
                            }
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text("Clear cache", fontSize = 12.sp)
                    }
                }
                Text("Free on device · ${formatSize(freeBytes)}", color = Muted, fontSize = 13.sp)
                Text("Clearing the cache removes temporary exports and waveform previews. Your saved sounds stay in the library.",
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
                BackupPanel(app) { player?.clearMediaItems() }
            }
        }

        }
        if (page == "About Sonicove") {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.tronix.app.R.drawable.tronix_icon),
                    null, Modifier.size(76.dp).clip(RoundedCornerShape(21.dp)))
                Text("Sonicove 0.9.9", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Offline sound library", color = Muted, fontSize = 13.sp)
            }
        SectionLabel("What’s new")
        for ((version, notes) in listOf(
            "0.9.9" to "The navigation bar slides fully off the screen when it hides, without popping. Effects keeps speed, pitch and the sleep timer, while crossfade and the equalizer are in Settings. Pulling up the mini-player follows your finger all the way, and its cover stays put when you swipe between tracks. Now Playing opens more smoothly, and Artwork corners shows a preview and applies to more covers.",
            "0.9.1" to "One glass style across every screen, simpler imports and an editor that matches the player. Fixes deleted sounds coming back and choosing playlist covers. Backups now keep your settings and covers.",
            "0.9.0" to "Refined Liquid and Frosted Glass, smoother navigation, more fluid artwork and player transitions, and better layouts on smaller screens.",
            "0.8.8" to "Smoother player and tab transitions, refined glass, more room for large text and a queue that follows shuffle.",
            "0.8.7" to "A smoother opening animation while your library loads.",
            "0.8.6" to "Liquid and Frosted Glass now share playback controls. Navigation moves in one continuous slide. Quick Search checks all sounds, and returning from Import keeps your place and unfinished edits.",
            "0.8.5" to "New player layouts, smoother transitions and clearer glass styles. Search leaves more room for results, the editor shows precise timestamps, and clearing the queue has an Undo action. Home now says Good night.",
            "0.8.1" to "Fixed counted repeats continuing indefinitely after switching tracks.",
            "0.8.0" to "Choose Liquid Glass or Frosted Glass and adjust player transparency. Swipe through tracks, open Effects directly and switch between Trim, Effects and Export in the editor. Home, playlists and the queue have a fresh layout.",
            "0.7.0" to "Artwork now colors the player and moving glow. Adjust glow speed and intensity in Appearance. Home adds playlist collages, Search expands from the navigation bar, and the editor shows live slider values.",
            "0.6.6" to "Play and Pause respond without scrolling. Speed and pitch update as you move the sliders during preview. Settings now include more playback choices, library totals and storage details.",
            "0.6.5" to "A stronger animated glow, grouped Settings pages, sliding navigation and playback fixes when leaving the editor.",
            "0.6.1" to "Tronix became Sonicove with a new wave and sun icon.",
            "0.6.0" to "Animated ambient glow and more ways to customize Home and playback.",
        )) {
            var expanded by rememberSaveable(version) { mutableStateOf(version == "0.9.9") }
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(version, Modifier.weight(1f), color = accent, fontWeight = FontWeight.Bold)
                        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                    }
                    AnimatedVisibility(expanded,
                        enter = if (motion) expandVertically(tween(200)) + fadeIn() else EnterTransition.None,
                        exit = if (motion) shrinkVertically(tween(170)) + fadeOut() else ExitTransition.None) {
                        Text(notes, Modifier.padding(top = 8.dp), color = Muted, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
            }
        }
        }
        Spacer(Modifier.height(8.dp))
    }
    }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Box(Modifier.padding(start = 6.dp, top = 4.dp)) {
        Label(text)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        Modifier.padding(horizontal = 16.dp),
        thickness = Dp.Hairline,
        color = Color.White.copy(alpha = .07f),
    )
}

@Composable
private fun IconBadge(icon: ImageVector, accent: Color) {
    Box(
        Modifier.size(36.dp).background(accent.copy(alpha = .16f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    val tick = rememberTick()
    val iconColor by androidx.compose.animation.animateColorAsState(
        if (enabled && checked) accent else Muted, if (LocalMotion.current) tween(210) else snap(),
        label = "Setting icon")
    val scale by animateFloatAsState(if (checked) 1f else .91f,
        if (LocalMotion.current) spring(dampingRatio = .56f, stiffness = 520f) else snap(), label = "Switch")
    ListItem(
        modifier = Modifier.toggleable(checked, enabled = enabled, role = androidx.compose.ui.semantics.Role.Switch) {
            tick()
            onCheckedChange(it)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) { IconBadge(icon, iconColor) } },
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(subtitle, color = Muted, fontSize = 12.sp) },
        trailingContent = { GlassSwitch(checked, enabled) },
    )
}

private fun dirSize(dir: File): Long {
    if (!dir.exists()) return 0L
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

@Composable
internal fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun AppearanceSample(prefs: TronixPrefs, accent: Color, motion: Boolean) {
    val height = miniPlayerHeight(prefs, LocalDensity.current.fontScale)
    GlassSurface(Modifier.fillMaxWidth().height(height)
        .clearAndSetSemantics { contentDescription = "Mini-player appearance preview" },
        height / 2, accent, if (prefs.amoled) Color.Black else Obsidian,
        playerSurface = true, motion = motion) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            MiniContent(null, false, .38f, accent, motion, remember { mutableFloatStateOf(0f) }, 1,
                showArtwork = true)
        }
    }
}
