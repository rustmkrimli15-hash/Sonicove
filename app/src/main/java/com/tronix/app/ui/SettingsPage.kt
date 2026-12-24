package com.tronix.app.ui

import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.datastore.preferences.core.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    app: Tronix,
    prefs: TronixPrefs,
    accent: Color,
    sounds: List<Sound>,
    player: MediaController?,
    visible: Boolean,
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

    var destination by rememberSaveable { mutableStateOf("") }
    androidx.activity.compose.BackHandler(visible && destination.isNotEmpty()) { destination = "" }
    AnimatedContent(destination, transitionSpec = {
        if (!motion) EnterTransition.None togetherWith ExitTransition.None
        else {
            val direction = if (targetState.isEmpty()) -1 else 1
            (slideInHorizontally(tween(310)) { direction * it / 5 } + fadeIn(tween(230)))
                .togetherWith(slideOutHorizontally(tween(200)) { -direction * it / 8 } + fadeOut(tween(150)))
        }
    }, label = "Settings navigation") { page ->
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (page.isEmpty()) {
            Title("Settings")
            val sections = listOf(
                Triple(Icons.Rounded.Palette, "Appearance", "Home, colors and motion"),
                Triple(Icons.Rounded.GraphicEq, "Playback", "Equalizer, sleep timer and crossfade"),
                Triple(Icons.Rounded.LibraryMusic, "Library", "Layout, sorting and listening stats"),
                Triple(Icons.Rounded.Download, "Downloads & imports", "Import history and notifications"),
                Triple(Icons.Rounded.Storage, "Storage & backup", "Cache, backup and restore"),
                Triple(Icons.Rounded.Info, "About Sonicove", "Version 0.6.6 · What’s new"),
            )
            for (group in sections.chunked(3)) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column {
                        group.forEachIndexed { index, (icon, name, detail) ->
                            if (index > 0) HorizontalDivider(Modifier.padding(start = 68.dp), color = Color.White.copy(.07f))
                            ListItem(
                                modifier = Modifier.clickable { destination = name },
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
        } else {
            TextButton(onClick = { destination = "" }) { Text("‹  Settings") }
            Title(page)
        }
        if (page == "Appearance") {
            var name by rememberSaveable { mutableStateOf(prefs.displayName) }
            OutlinedTextField(name, { name = it.take(32) }, label = { Text("Home display name") },
                singleLine = true, trailingIcon = { TextButton(onClick = { update(nameKey, name.trim()) }) { Text("Save") } })
            Label("Show on Home")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (section in listOf("Playlists", "Recently played", "Recently added", "Favourites")) {
                    FilterChip(section !in prefs.hidden, {
                        update(sectionsKey, if (section in prefs.hidden) prefs.hidden - section else prefs.hidden + section)
                    }, { Text(section) })
                }
            }

        // APPEARANCE
        SectionLabel("Appearance")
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
                SettingsDivider()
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
                    subtitle = "Slow movement with Ambient glow enabled. Paused in AMOLED or Reduce motion.",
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

        GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, accent = accent) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    "Accent theme",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AccentTheme.entries.forEach { theme ->
                        val active = prefs.accentTheme == theme
                        Column(
                            Modifier.weight(1f)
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
                                fontSize = 11.sp,
                                color = if (active) Color.White else Muted,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                AppearanceChoices("Glass intensity", GlassIntensity.entries, prefs.glass, { it.label }) { choice ->
                    update(glassKey, choice.name)
                }
                Spacer(Modifier.height(4.dp))
                AppearanceChoices("Interface density", InterfaceDensity.entries, prefs.density, { it.label }) { choice ->
                    update(densityKey, choice.name)
                }
                Spacer(Modifier.height(4.dp))
                AppearanceChoices("Artwork corners", CoverStyle.entries, prefs.coverStyle, { it.label }) { choice ->
                    update(coverStyleKey, choice.name)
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
        val minutes = sounds.sumOf { it.duration } / 60000
        Label("Your library")
        Text("${sounds.size} sounds · ${sounds.count { it.liked }} liked · ${minutes / 60}h ${minutes % 60}m")
        Label("Listening statistics")
        Text("${sounds.sumOf { it.plays.toLong() }} plays · ${sounds.count { it.plays > 0 }} different sounds")
        sounds.filter { it.plays > 0 }.sortedByDescending { it.plays }.take(5).forEachIndexed { rank, track ->
            Text("${rank+1}.  ${track.title} · ${track.plays} plays", color = Muted)
        }
        
        SectionLabel("Library & display")
        GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, accent = accent) {
            Column(Modifier.padding(vertical = 4.dp)) {
                ToggleRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Show codec badge",
                    subtitle = "Show AAC, MP3, or FLAC chip in Now Playing",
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
        Button(onClick = openImports) { Text("Import sounds & view history") }
        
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
                            "${sounds.size} sounds · ${formatSize(sounds.sumOf { it.size })}",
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
                    OutlinedButton(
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
        GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, accent = accent) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.GraphicEq, accent)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Sonicove 0.6.6", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "Liquid glass UI · Offline-first sound library",
                            color = Muted,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        SectionLabel("What’s new")
        for ((version, notes) in listOf(
            "0.6.6" to "Play and Pause respond without scrolling. Speed and pitch update as you move the sliders during preview. Settings now include more playback choices, library totals and storage details.",
            "0.6.5" to "A stronger animated glow, grouped Settings pages, sliding navigation and playback fixes when leaving the editor.",
            "0.6.1" to "Tronix became Sonicove with a new wave and sun icon.",
            "0.6.0" to "Animated ambient glow and more ways to customize Home and playback.",
        )) {
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(version, color = accent, fontWeight = FontWeight.Bold)
                    Text(notes, color = Muted, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
        }
        }
        Spacer(Modifier.height(8.dp))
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
) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { IconBadge(icon, accent) },
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(subtitle, color = Muted, fontSize = 12.sp) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) },
    )
}

private fun dirSize(dir: File): Long {
    if (!dir.exists()) return 0L
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}
