package com.tronix.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
internal val glowLevelKey = floatPreferencesKey("glowLevel")
internal val glowPeriodKey = intPreferencesKey("glowPeriodMs")
internal val driftKey = booleanPreferencesKey("animatedGlow")
internal val nameKey = stringPreferencesKey("displayName")
internal val sectionsKey = stringSetPreferencesKey("hiddenSections")
internal val fadeKey = intPreferencesKey("crossfadeSeconds")
internal val timerKey = longPreferencesKey("sleepUntil")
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

internal enum class CoverStyle(
    val label: String,
    val rowRadius: Int,
    val miniRadius: Int,
    val playerRadius: Int,
) {
    Rounded("Rounded", 14, 14, 28),
    Soft("Soft", 20, 21, 34),
    Sharp("Sharp", 6, 6, 12),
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
)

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
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            choices.forEach { choice ->
                val active = choice == selected
                val selectedColor by androidx.compose.animation.animateColorAsState(
                    if (active) accent.copy(.26f) else Color.White.copy(.06f),
                    if (LocalMotion.current) androidx.compose.animation.core.tween(210) else snap(),
                    label = "Option tint")
                val emphasis = animateFloatAsState(if (active) 1f else .97f,
                    if (LocalMotion.current) spring(.6f, 550f) else snap(), label = "Option scale")
                FilterChip(
                    modifier = Modifier.graphicsLayer { scaleX = emphasis.value; scaleY = scaleX },
                    selected = active,
                    onClick = { onSelect(choice) },
                    label = {
                        Text(
                            label(choice),
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = selectedColor,
                        labelColor = Color.White.copy(alpha = .82f),
                        selectedContainerColor = selectedColor,
                        selectedLabelColor = accent,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = active,
                        borderColor = Color.White.copy(alpha = .10f),
                        selectedBorderColor = accent.copy(alpha = .48f),
                        borderWidth = Dp.Hairline,
                        selectedBorderWidth = Dp.Hairline,
                    ),
                )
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
    BoxWithConstraints(Modifier.fillMaxWidth().background(Color.White.copy(.055f), RoundedCornerShape(20.dp))
        .padding(3.dp)) {
        val segment = maxWidth / labels.size
        val textScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val compact = segment.value < 58f * textScale
        Box(Modifier.offset { IntOffset((position.value * segment.toPx()).toInt(), 0) }
            .width(segment).height(44.dp).background(accent.copy(.22f), RoundedCornerShape(17.dp)))
        Row(Modifier.selectableGroup()) {
            labels.forEachIndexed { index, label ->
                val active = selected == index
                Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(17.dp))
                    .selectable(active, enabled = enabled, role = Role.Tab) { if (!active) tick(); select(index) },
                    contentAlignment = Alignment.Center) {
                    Text(label, color = if (!enabled) Muted else if (active) accent else Color.White.copy(.75f),
                        fontSize = if (compact) (segment.value / 5.4f / textScale).sp else 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}
