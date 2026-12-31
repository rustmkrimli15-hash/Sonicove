package com.tronix.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

// Appearance preferences
internal val amoledKey = booleanPreferencesKey("amoled")
internal val dynamicKey = booleanPreferencesKey("dynamic")
internal val motionKey = booleanPreferencesKey("reduceMotion")
internal val glassStyleKey = stringPreferencesKey("glassStyle")
internal val transparencyKey = floatPreferencesKey("glassTransparency")
internal val glassKey = stringPreferencesKey("glassIntensity")
internal val densityKey = stringPreferencesKey("interfaceDensity")
internal val accentThemeKey = stringPreferencesKey("accentTheme")
internal val backgroundKey = stringPreferencesKey("background")
internal val customPaletteKey = booleanPreferencesKey("customPalette")
internal val customColorsKey = stringPreferencesKey("customColors")
internal val glowLevelKey = floatPreferencesKey("glowLevel")
internal val glowPeriodKey = intPreferencesKey("glowPeriodMs")
internal val driftKey = booleanPreferencesKey("animatedGlow")
internal val nameKey = stringPreferencesKey("displayName")
internal val sectionsKey = stringSetPreferencesKey("hiddenSections")
internal val fadeKey = intPreferencesKey("crossfadeSeconds")
internal val timerKey = longPreferencesKey("sleepUntil")
internal val timerLengthKey = intPreferencesKey("sleepMinutes")
internal val eqKey = stringPreferencesKey("eqBands")
internal val presetsKey = stringSetPreferencesKey("eqPresets")
internal val ambientGlowKey = booleanPreferencesKey("ambientGlow")
internal val coverStyleKey = stringPreferencesKey("coverStyle")

// Playback preferences
internal val skipSilenceKey = booleanPreferencesKey("skipSilence")
internal val defaultSpeedKey = floatPreferencesKey("defaultSpeed")
internal val seekStepKey = intPreferencesKey("seekStepSeconds")
internal val remainingTimeKey = booleanPreferencesKey("showRemainingTime")
internal val keepScreenOnKey = booleanPreferencesKey("keepScreenOn")
internal val resumePositionKey = booleanPreferencesKey("resumeLastPosition")

// Library & Display preferences
internal val defaultSortKey = stringPreferencesKey("defaultLibrarySort")
internal val defaultGridKey = booleanPreferencesKey("defaultLibraryGrid")
internal val showCodecBadgeKey = booleanPreferencesKey("showCodecBadge")
internal val showFileSizeKey = booleanPreferencesKey("showFileSize")
internal val confirmDeleteKey = booleanPreferencesKey("confirmDelete")

internal val playlistArtworkKey = stringSetPreferencesKey("playlistArtwork")

/** Choices that belong in a backup. A running sleep timer is a moment, not a preference. */
internal val portableSettings: Map<String, Preferences.Key<*>> = listOf(
    amoledKey, dynamicKey, motionKey, glassStyleKey, transparencyKey, glassKey, densityKey, accentThemeKey,
    backgroundKey, customPaletteKey, customColorsKey,
    glowLevelKey, glowPeriodKey, driftKey, nameKey, sectionsKey, fadeKey, eqKey, presetsKey, ambientGlowKey,
    coverStyleKey, skipSilenceKey, defaultSpeedKey, seekStepKey, remainingTimeKey, keepScreenOnKey,
    resumePositionKey, defaultSortKey, defaultGridKey, showCodecBadgeKey, showFileSizeKey, confirmDeleteKey,
).associateBy { it.name }

internal enum class GlassStyle(val label: String) {
    Liquid("Liquid Glass"), Frosted("Frosted Glass"),
}

internal enum class GlassIntensity(val label: String, val tint: Float, val backdrop: Float) {
    Subtle("Subtle", .65f, .45f),
    Soft("Soft", .82f, .72f),
    Balanced("Balanced", 1f, 1f),
    Vivid("Vivid", 1.35f, 1.55f),
}

internal enum class InterfaceDensity(
    val label: String,
    val rowPadding: Int,
    val rowArtwork: Int,
    val gap: Int,
    val miniHeight: Int,
    val navHeight: Int,
) {
    Compact("Compact", 4, 46, 6, 58, 60),
    Comfortable("Comfortable", 7, 52, 8, 64, 64),
    Spacious("Spacious", 10, 56, 10, 70, 70),
}

internal enum class AccentTheme(val label: String, val color: Color, val onColor: Color) {
    Lavender("Lavender", Color(0xFFD6C8FF), Color(0xFF1A1230)),
    Cyan("Cyan", Color(0xFF8BE3FF), Color(0xFF0A2430)),
    Rose("Rose", Color(0xFFFFB2D1), Color(0xFF331122)),
    Amber("Amber", Color(0xFFFFCF8B), Color(0xFF2E1E08)),
    Emerald("Emerald", Color(0xFF91F0C0), Color(0xFF0A2B1B)),
}

/** Where the app's three colors come from. */
internal enum class ColorSource(val label: String) {
    Artwork("Artwork"), Single("One color"), Own("My colors"),
}

internal enum class AppBackground(val color: Color) {
    Obsidian(com.tronix.app.ui.Obsidian),
    Slate(Color(0xFF161B21)),
    Midnight(Color(0xFF081330)),
    Indigo(Color(0xFF151038)),
    Ocean(Color(0xFF05202A)),
    Forest(Color(0xFF0A2015)),
    Plum(Color(0xFF240E2C)),
    Wine(Color(0xFF2A0C16)),
    Cocoa(Color(0xFF21150D)),
}

internal val defaultOwnColors = listOf(Color(0xFFD6C8FF), Color(0xFF8BE3FF), Color(0xFFFFB2D1))

/** Accents are also text on a dark page, so dark picks are lightened until they can be read. */
internal fun ownColor(hue: Float, strength: Float): Color {
    var color = Color.hsv(hue.mod(360f), strength.coerceIn(0f, 1f), 1f)
    while (color.luminance() < .36f) color = lerp(color, Color.White, .06f)
    return color
}

internal fun writeColors(colors: List<Color>) =
    colors.joinToString(",") { "#%06X".format(java.util.Locale.ROOT, it.toArgb() and 0xFFFFFF) }

internal fun readColors(text: String?): List<Color> = text?.split(",")
    ?.mapNotNull { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
    ?.takeIf { it.size == 3 } ?: defaultOwnColors

internal enum class CoverStyle(
    val label: String,
    val rowRadius: Int,
    val playerRadius: Int,
) {
    Rounded("Rounded", 14, 28),
    Soft("Soft", 8, 16),
    Sharp("Sharp", 3, 5),
}

internal data class TronixPrefs(
    val amoled: Boolean = false,
    val dynamic: Boolean = true,
    val reduceMotion: Boolean = false,
    val glassStyle: GlassStyle = GlassStyle.Liquid,
    val transparency: Float = .55f,
    val glass: GlassIntensity = GlassIntensity.Balanced,
    val density: InterfaceDensity = InterfaceDensity.Comfortable,
    val accentTheme: AccentTheme = AccentTheme.Lavender,
    val glowLevel: Float = 1f,
    val glowPeriod: Int = 11000,
    val drift: Boolean = false,
    val displayName: String = "",
    val hidden: Set<String> = emptySet(),
    val fade: Int = 0,
    val sleepUntil: Long = 0,
    val sleepMinutes: Int = -1,
    val eq: String = "",
    val presets: Set<String> = emptySet(),
    val ambientGlow: Boolean = true,
    val coverStyle: CoverStyle = CoverStyle.Rounded,
    val skipSilence: Boolean = false,
    val defaultSpeed: Float = 1f,
    val seekStepSeconds: Int = 10,
    val showRemainingTime: Boolean = true,
    val keepScreenOn: Boolean = false,
    val resumeLastPosition: Boolean = true,
    val defaultLibrarySort: String = "Date added",
    val defaultLibraryGrid: Boolean = false,
    val showCodecBadge: Boolean = true,
    val showFileSize: Boolean = false,
    val confirmDelete: Boolean = true,
    val background: AppBackground = AppBackground.Obsidian,
    val customPalette: Boolean = false,
    val ownColors: List<Color> = defaultOwnColors,
) {
    val ground: Color get() = if (amoled) Color.Black else background.color
    val colorSource: ColorSource get() = when {
        dynamic -> ColorSource.Artwork
        customPalette -> ColorSource.Own
        else -> ColorSource.Single
    }
    val onAccent: Color get() = if (colorSource == ColorSource.Single) accentTheme.onColor else Color(0xFF17131F)
}

internal val speedChoices = listOf(.5f, .75f, .9f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f)
internal val seekChoices = listOf(5, 10, 15, 20, 30, 60)
internal val sortChoices = listOf(
    "Date added",
    "Title",
    "Artist",
    "Duration",
    "Recently played",
    "Play count",
)

@Composable
internal fun <T> AppearanceChoices(
    title: String,
    choices: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val motion = LocalMotion.current
    val tick = rememberTick()
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (title.isNotEmpty()) Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(bottom = 8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
            val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val textWidth = (choices.maxOfOrNull { label(it).length } ?: 1) * 7.35f * scale
            val capacity = (maxWidth.value / (textWidth + 14f)).toInt().coerceAtLeast(1)
            val columns = when {
                choices.size <= capacity && choices.size <= 4 -> choices.size
                choices.size == 6 && capacity >= 3 -> 3
                capacity >= 2 -> 2
                else -> 1
            }.coerceAtLeast(1)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                choices.chunked(columns).forEach { row ->
                    val index = row.indexOf(selected)
                    // A departing highlight fades where it was, even when the next choice is on another row.
                    val position = remember(row.size) { Animatable(index.coerceAtLeast(0).toFloat()) }
                    LaunchedEffect(index, motion, position) {
                        if (index >= 0) {
                            if (motion && position.value != index.toFloat()) position.animateTo(index.toFloat(), spring(.87f, 540f))
                            else position.snapTo(index.toFloat())
                        }
                    }
                    val opacity = animateFloatAsState(if (index >= 0) 1f else 0f,
                        if (motion) tween(140) else snap(), label = "Choice visibility")
                    Row(Modifier.fillMaxWidth().background(Color.White.copy(.055f), RoundedCornerShape(17.dp))
                        .padding(3.dp).drawBehind {
                            val width = size.width / row.size
                            val slot = if (layoutDirection == LayoutDirection.Rtl) row.lastIndex - position.value else position.value
                            if (opacity.value == 0f) return@drawBehind
                            val origin = Offset(width * slot, 0f)
                            val bounds = Size(width, size.height)
                            val radius = CornerRadius(14.dp.toPx())
                            drawRoundRect(Brush.verticalGradient(listOf(accent.copy(.28f), accent.copy(.13f))),
                                origin, bounds, radius, alpha = opacity.value)
                            drawRoundRect(accent.copy(.23f * opacity.value), origin, bounds, radius,
                                style = Stroke(1.dp.toPx()))
                        }) {
                        row.forEach { choice ->
                            val active = choice == selected
                            val ink by androidx.compose.animation.animateColorAsState(if (active) accent else Color.White.copy(.74f),
                                if (motion) tween(150) else snap(), label = "Choice label")
                            Box(Modifier.weight(1f).heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .selectable(active, role = Role.RadioButton) { if (!active) tick(); onSelect(choice) }
                                .padding(horizontal = 3.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center) {
                                Text(label(choice), color = ink,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp, lineHeight = 18.sp,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SegmentBar(labels: List<String>, selected: Int, enabled: Boolean = true, select: (Int) -> Unit) {
    val tick = rememberTick()
    val accent = MaterialTheme.colorScheme.primary
    val position = animateFloatAsState(selected.toFloat(),
        if (LocalMotion.current) spring(dampingRatio = .83f, stiffness = 510f) else snap(),
        label = "Selection")
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
        val segment = maxWidth / labels.size
        val textScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val compact = segment.value < 58f * textScale
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(Color.White.copy(.09f)))
        Box(Modifier.align(Alignment.BottomStart)
            .offset { IntOffset((position.value * segment.toPx()).toInt(), 0) }
            .width(segment).height(2.dp).background(accent, RoundedCornerShape(2.dp)))
        Row(Modifier.selectableGroup()) {
            labels.forEachIndexed { index, label ->
                val active = selected == index
                Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(8.dp))
                    .selectable(active, enabled = enabled, role = Role.Tab) { if (!active) tick(); select(index) },
                    contentAlignment = Alignment.Center) {
                    Text(label, color = if (!enabled) Muted else if (active) accent else Color.White.copy(.75f),
                        fontSize = if (compact) (segment.value / 5.4f / textScale).sp else 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}
