package com.tronix.app.ui

import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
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
    actions: @Composable RowScope.() -> Unit,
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

    var totalBytes by remember { mutableLongStateOf(0L) }
    var refresh by remember { mutableIntStateOf(0) }
    var clearing by remember { mutableStateOf(false) }

    fun <T> update(key: Preferences.Key<T>, value: T) {
        scope.launch { app.settings.edit { it[key] = value } }
    }

    val tick = rememberTick()
    val menuScroll = rememberScrollState()
    var destination by rememberSaveable { mutableStateOf("") }
    val revealDock = LocalRevealDock.current
    LaunchedEffect(destination) { revealDock() }
    val navigation = remember { SeekableTransitionState(destination) }
    val route = rememberTransition(navigation, label = "Settings navigation")
    LaunchedEffect(destination) {
        if (motion) navigation.animateTo(destination) else navigation.snapTo(destination)
    }
    androidx.activity.compose.PredictiveBackHandler(visible && destination.isNotEmpty()) { events ->
        try {
            events.collect { if (motion) navigation.seekTo(it.progress.coerceIn(0f, 1f), "") }
            destination = ""
        } catch (cancelled: CancellationException) {
            scope.launch { navigation.animateTo(destination) }
            throw cancelled
        }
    }
    val firstVisit = remember { mutableStateOf(true) }
    LaunchedEffect(destination) { if (destination.isNotEmpty()) firstVisit.value = false }
    route.AnimatedContent(transitionSpec = {
        if (!motion) EnterTransition.None togetherWith ExitTransition.None
        else {
            val direction = if (targetState.isEmpty()) -1 else 1
            (slideInHorizontally(tween(285)) { direction * it / 4 } + fadeIn(tween(170, 32)))
                .togetherWith(slideOutHorizontally(tween(225)) { -direction * it / 5 } + fadeOut(tween(145)))
        }
    }) { page ->
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = if (page.isEmpty()) 22.dp else 8.dp,
            end = 10.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (page.isNotEmpty()) {
                IconButton(onClick = { destination = "" }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Settings")
                }
            }
            Text(page.ifEmpty { "Settings" }, Modifier.weight(1f),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                fontFamily = TronixHeadlineFont, fontWeight = FontWeight.Bold,
                letterSpacing = (-.6).sp,
                fontSize = if (page.isEmpty()) 32.sp else 23.sp,
                lineHeight = if (page.isEmpty()) 38.sp else 27.sp)
            if (page.isEmpty()) actions()
        }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val appearance = page == "Appearance"
    val screen = androidx.compose.ui.platform.LocalConfiguration.current
    val pin = appearance && screen.screenHeightDp >= 700 && LocalDensity.current.fontScale <= 1.3f
    val preview: @Composable () -> Unit = {
        SegmentBar(listOf("Colors", "Motion", "Layout", "Home"), tab) { tab = it }
        SettingsReveal(tab != 3) { AppearanceSample(prefs, accent, visible && motion, current, tab == 1) }
    }
    if (pin) Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) { preview() }
    val scroll = if (page.isEmpty()) menuScroll else key(tab) { rememberScrollState() }
    Column(
        Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)
            .padding(horizontal = 20.dp, vertical = 8.dp).padding(bottom = LocalDockInset.current + 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (page.isEmpty()) {
            val sections = listOf(
                Triple(Icons.Outlined.Palette, "Appearance", "Glass, motion and layout"),
                Triple(Icons.Outlined.GraphicEq, "Playback", "Equalizer, sleep timer and crossfade"),
                Triple(Icons.Outlined.LibraryMusic, "Library", "Sorting and listening history"),
                Triple(Icons.Outlined.Download, "Downloads & imports", "Saved sounds and notifications"),
                Triple(Icons.Outlined.Storage, "Storage & backup", "Cache, backup and restore"),
                Triple(Icons.Outlined.Info, "About Sonicove", "1.0.0 · What’s new"),
            )
            val colors = listOf(accent, LocalCompanionColor.current.value, LocalDetailColor.current.value)
            Column {
                sections.forEachIndexed { index, (icon, name, detail) ->
                    if (index == 3 || index == 5) {
                        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color.White.copy(.10f))
                    }
                    val tint = androidx.compose.ui.graphics.lerp(accent, colors[index % 3], .50f)
                    val intro = if (firstVisit.value) Modifier.reveal(index, 7) else Modifier
                    SettingsAction(icon, name, detail, tint, intro) { tick(); destination = name }
                }
            }
        }
        if (page == "Appearance") {

            DisposableEffect(Unit) { onDispose { previewGlass(null) } }
            var transparency by remember(prefs.transparency) { mutableFloatStateOf(prefs.transparency) }
            if (!pin) preview()
            val entrance = Modifier.panelEntrance(tab)
            Column(if (motion) entrance.animateContentSize(tween(225)) else entrance, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                key(tab) {
                    when (tab) {
                        0 -> {
                            SettingsSection(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(vertical = 6.dp)) {
                                    AppearanceChoices("Player glass", GlassStyle.entries, prefs.glassStyle, { it.label }) {
                                        update(glassStyleKey, it.name)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Transparency", fontSize = 16.sp, fontWeight = FontWeight.Medium)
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
                            SettingsSection(Modifier.fillMaxWidth()) {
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
                            SettingsSection(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(vertical = 8.dp)) {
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
                            SettingsSection(Modifier.fillMaxWidth()) {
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
                            SettingsReveal(prefs.ambientGlow && !prefs.amoled) { SettingsGroup {
                                AppearanceChoices("Glow intensity", listOf(.6f, 1f, 1.35f), prefs.glowLevel,
                                    { when (it) { .6f -> "Low"; 1f -> "Medium"; else -> "High" } }
                                ) { update(glowLevelKey, it) }
                                SettingsReveal(prefs.drift && motion) {
                                    AppearanceChoices("Glow speed", listOf(18000, 11000, 7000), prefs.glowPeriod,
                                        { when (it) { 18000 -> "Slow"; 11000 -> "Steady"; else -> "Fast" } }
                                    ) { update(glowPeriodKey, it) }
                                }
                            } }
                        }
                        2 -> {
                            SettingsSection(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(vertical = 8.dp)) {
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
                            SectionLabel("Show on Home")
                            for (section in listOf("Playlists", "Recently played", "Recently added", "Favourites")) {
                                val shown = section !in prefs.hidden
                                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .toggleable(shown, role = androidx.compose.ui.semantics.Role.Switch) {
                                        tick()
                                        update(sectionsKey, if (it) prefs.hidden - section else prefs.hidden + section)
                                    }, verticalAlignment = Alignment.CenterVertically) {
                                    Text(section, Modifier.weight(1f))
                                    GlassSwitch(shown, true)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (page == "Playback") {
        AudioOptions(app, prefs)
        

        SettingsSection(Modifier.fillMaxWidth()) {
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

        SettingsSection(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 8.dp)) {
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
            ListeningSummary(sounds, accent)
        SectionLabel("Display")
        SettingsSection(Modifier.fillMaxWidth()) {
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

        SettingsSection(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 8.dp)) {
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
            val counts = remember(sounds) {
                sounds.groupingBy { it.source.ifBlank { "Other" } }.eachCount().entries.sortedByDescending { it.value }
            }
            SectionLabel("Saved sounds by source")
            if (counts.isEmpty()) Text("Import your first sound to see its source here.", color = Muted)
            counts.forEach { (source, count) ->
                UsageBar(source, count.countLabel("sound"), count.toFloat() / sounds.size)
            }
            SettingsAction(Icons.Outlined.Download, "Import sounds & view history",
                "Add files or check past imports", accent, onClick = openImports)

        if (android.os.Build.VERSION.SDK_INT >= 33) {
            SectionLabel("Notifications")
            SettingsAction(Icons.Outlined.Notifications, "Import notifications",
                "Manage progress and playback alerts", accent) {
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
            }
        }
        }
        if (page == "Storage & backup") {
            LaunchedEffect(refresh) {
                val sizes = withContext(Dispatchers.IO) {
                    Triple(app.filesDir.totalSpace, app.filesDir.usableSpace,
                        dirSize(File(app.cacheDir, "exports")) + dirSize(File(app.cacheDir, "waveforms")))
                }
                totalBytes = sizes.first
                freeBytes = sizes.second
                cacheBytes = sizes.third
            }
            SectionLabel("Device storage")
            UsageBar(if (totalBytes > 0) "${storageSize(freeBytes)} free" else "Checking space…",
                if (totalBytes > 0) "${storageSize(totalBytes)} total" else "",
                if (totalBytes > 0) 1f - freeBytes.toFloat() / totalBytes else 0f)
            Text("${sounds.size.countLabel("sound")} · ${storageSize(remember(sounds) { sounds.sumOf { it.size } })} in your library",
                color = Muted, fontSize = 14.sp)
            SettingsAction(Icons.Outlined.CleaningServices, "Clear cache",
                "${storageSize(cacheBytes)} of temporary exports and waveforms", accent, enabled = !clearing) {
                clearing = true
                scope.launch {
                    try {
                        val cleared = withContext(Dispatchers.IO) {
                            listOf("exports", "waveforms").map { File(app.cacheDir, it).deleteRecursively() }.all { it }
                        }
                        cacheMessage = if (cleared) "Cache cleared" else "Some files could not be removed"
                        refresh++
                    } finally { clearing = false }
                }
            }
            Text(cacheMessage.ifEmpty { "Clearing the cache keeps your saved sounds." }, color = Muted, fontSize = 13.sp)
            BackupPanel(app) { player?.clearMediaItems() }
        }
        if (page == "About Sonicove") {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                AboutMark(accent, motion, prefs.ambientGlow && !prefs.amoled)
                Text("Sonicove", fontFamily = TronixHeadlineFont, fontSize = 29.sp, fontWeight = FontWeight.Bold)
                Text("Version 1.0.0", color = accent, fontSize = 14.sp)
            }
        SectionLabel("What’s new")
        for ((version, notes) in listOf(
            "1.0.0" to "Settings adapts to your artwork. Compare glass finishes, preview the glow and see your equalizer curve. Explore your listening history and manage storage and backups.",
            "1.0.0 RC2" to "Settings now follows your artwork colors. See your equalizer curve as you adjust it, compare glass finishes and explore your most played sounds.",
            "1.0.0 RC1" to "A more fluid player, two distinct glass finishes, simpler settings and search that stays where you open it.",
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
            var expanded by rememberSaveable(version) { mutableStateOf(version == "1.0.0") }
            HorizontalDivider(color = Color.White.copy(.09f))
            SettingsSection(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(version, Modifier.weight(1f), color = accent, fontWeight = FontWeight.Bold)
                        val angle = animateFloatAsState(if (expanded) 180f else 0f,
                            if (motion) tween(200) else snap(), label = "Release notes")
                        Icon(Icons.Rounded.ExpandMore, null, Modifier.graphicsLayer { rotationZ = angle.value })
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
internal fun SectionLabel(text: String) {
    Text(text, Modifier.padding(top = 10.dp), fontFamily = TronixHeadlineFont,
        fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        Modifier.padding(start = 40.dp),
        thickness = Dp.Hairline,
        color = Color.White.copy(alpha = .07f),
    )
}

@Composable
private fun IconBadge(icon: ImageVector, accent: Color) {
    Box(
        Modifier.size(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(21.dp))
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
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val squeeze = animateFloatAsState(if (pressed) .91f else 1f,
        if (LocalMotion.current) spring(.76f, 690f) else snap(), label = "Switch press")
    val ink by androidx.compose.animation.animateColorAsState(
        if (enabled && checked) accent else Muted, if (LocalMotion.current) tween(180) else snap(),
        label = "Setting icon")
    Row(Modifier.fillMaxWidth().heightIn(min = 70.dp)
        .clip(RoundedCornerShape(14.dp))
        .toggleable(checked, interactionSource = touch, indication = null, enabled = enabled, role = androidx.compose.ui.semantics.Role.Switch) {
            tick()
            onCheckedChange(it)
        }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(21.dp), tint = ink)
        Column(Modifier.weight(1f).padding(start = 19.dp, end = 14.dp)) {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 21.sp)
            Text(subtitle, color = Color.White.copy(.68f), fontSize = 14.sp, lineHeight = 18.sp)
        }
        Box(Modifier.graphicsLayer { scaleX = squeeze.value; scaleY = scaleX }) { GlassSwitch(checked, enabled) }
    }
}

private fun dirSize(dir: File): Long {
    if (!dir.exists()) return 0L
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

@Composable
internal fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    SettingsSection(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun SettingsSection(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier, content = content)
}

@Composable
private fun AppearanceSample(prefs: TronixPrefs, accent: Color, motion: Boolean, current: Sound?, glowDemo: Boolean) {
    val appearance = LocalAppearance.current
    val alternate = if (prefs.glassStyle == GlassStyle.Liquid) GlassStyle.Frosted else GlassStyle.Liquid
    var comparing by remember { mutableStateOf(false) }
    val finish = if (comparing) alternate else prefs.glassStyle
    val radius = androidx.compose.animation.core.animateDpAsState(
        prefs.coverStyle.rowRadius.dp, if (motion) tween(220) else snap(), label = "Preview corners")
    val companion = LocalCompanionColor.current.value
    val detail = LocalDetailColor.current.value
    val press = animateFloatAsState(if (comparing) .975f else 1f,
        if (motion) spring(.8f, 610f) else snap(), label = "Compare glass")
    Box(Modifier.fillMaxWidth().graphicsLayer { scaleX = press.value; scaleY = scaleX }
        .clip(RoundedCornerShape(24.dp))
        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(
            companion.copy(.85f), Panel, detail.copy(.78f), accent.copy(.82f))))
        .pointerInput(Unit) {
            detectTapGestures(onPress = {
                kotlinx.coroutines.coroutineScope {
                    val hold = launch { delay(300); comparing = true }
                    try { tryAwaitRelease() } finally { hold.cancel(); comparing = false }
                }
            })
        }
        ) {
        val artwork = LocalArtwork.current
        val diffuse = if (finish == GlassStyle.Frosted) artwork?.frost else artwork?.backdrop
        Crossfade(diffuse, Modifier.matchParentSize(), if (motion) tween(240) else snap(), label = "Sample diffusion") { bitmap ->
            if (bitmap != null) androidx.compose.foundation.Image(bitmap, null,
                Modifier.fillMaxSize().graphicsLayer { alpha = .78f; scaleX = 1.15f; scaleY = 1.15f },
                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
        CompositionLocalProvider(LocalAppearance provides appearance.copy(glassStyle = finish)) {
            GlassSurface(Modifier.fillMaxWidth(), 24.dp, accent,
                if (prefs.amoled) Color.Black else Obsidian, playerSurface = true, motion = motion) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    ArtworkImage(LocalArtwork.current?.image, radius.value, Modifier.size(54.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(current?.title ?: "Sonicove", fontFamily = TronixHeadlineFont,
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (comparing) finish.label else "Hold to compare", color = Color.White.copy(.8f),
                            fontSize = 12.sp)
                    }
                    val moving = motion && (!glowDemo || (prefs.ambientGlow && prefs.drift && !prefs.amoled))
                    PreviewWave(accent, moving, glowDemo)
                }
            }
        }
    }
}
