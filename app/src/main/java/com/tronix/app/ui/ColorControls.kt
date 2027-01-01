package com.tronix.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Named color circles in even columns. */
@Composable
internal fun ColorSwatches(options: List<Pair<String, Color>>, selected: Int, columns: Int = 5,
    enabled: Boolean = true, select: (Int) -> Unit) {
    val tick = rememberTick()
    val strength by animateFloatAsState(if (enabled) 1f else .48f,
        if (LocalMotion.current) tween(180) else snap(), label = "Swatches")
    val measurer = rememberTextMeasurer()
    val labelStyle = LocalTextStyle.current.copy(fontSize = 12.sp, lineHeight = 16.sp)
    val labels = options.map { it.first }
    val widest = remember(labels, measurer, labelStyle) {
        labels.maxOf { measurer.measure(it, labelStyle.copy(fontWeight = FontWeight.SemiBold)).size.width }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cellWidth = with(androidx.compose.ui.platform.LocalDensity.current) {
            maxOf(48.dp, widest.toDp() + 8.dp)
        }
        val perRow = minOf(columns, (maxWidth / cellWidth).toInt().coerceAtLeast(1))
        Column(Modifier.fillMaxWidth().graphicsLayer { alpha = strength }.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.withIndex().chunked(perRow).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { (index, option) ->
                        val active = index == selected
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .selectable(active, enabled, Role.RadioButton) { if (!active) tick(); select(index) }
                            .padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(36.dp).background(option.second, CircleShape)
                                .border(if (active) 2.dp else 1.dp, Color.White.copy(if (active) 1f else .22f), CircleShape),
                                contentAlignment = Alignment.Center) {
                                if (active) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp),
                                    tint = if (option.second.luminance() > .3f) Color(0xFF17131F) else Color.White)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(option.first, style = labelStyle, textAlign = TextAlign.Center,
                                color = if (active) Color.White else Muted,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Three colors used the way a cover's own three colors are: controls, then the two glows around them. */
@Composable
internal fun OwnColors(colors: List<Color>, save: (List<Color>) -> Unit) {
    var slot by rememberSaveable { mutableIntStateOf(0) }
    val start = remember(slot) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(colors[slot].toArgb(), it) }
    }
    var hue by remember(slot) { mutableFloatStateOf(start[0]) }
    var strength by remember(slot) { mutableFloatStateOf(start[1]) }
    var editing by remember(slot) { mutableStateOf(false) }
    fun mixed() = colors.toMutableList().apply { set(slot, ownColor(hue, strength)) }
    val shown = if (editing) mixed() else colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ColorSwatches(listOf("Main color", "Second color", "Third color").zip(shown), slot, columns = 3) { slot = it }
        Text("Hue", fontSize = 14.sp, color = Muted, modifier = Modifier.padding(top = 6.dp))
        SpectrumSlider(hue, 0f..360f, "Hue color", (0..6).map { ownColor(it * 60f, .75f) },
            { hue = it; editing = true }) { save(mixed()) }
        Text("Strength", fontSize = 14.sp, color = Muted)
        SpectrumSlider(strength, 0f..1f, "Color strength", listOf(ownColor(hue, 0f), ownColor(hue, .5f), ownColor(hue, 1f)),
            { strength = it; editing = true }) { save(mixed()) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpectrumSlider(
    value: Float, range: ClosedFloatingPointRange<Float>, name: String, colors: List<Color>,
    change: (Float) -> Unit, finish: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val done by rememberUpdatedState(finish)
    Slider(value.coerceIn(range), change, Modifier.semantics { contentDescription = name },
        valueRange = range, interactionSource = source, onValueChangeFinished = { done() },
        thumb = { GlassGrip(source, Color.White) },
        track = { Box(Modifier.fillMaxWidth().height(10.dp).background(Brush.horizontalGradient(colors), CircleShape)) })
}
