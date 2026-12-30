package com.tronix.app.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.*

internal val LocalAppearance = compositionLocalOf { TronixPrefs() }
internal val LocalArtwork = compositionLocalOf<PlayerArtwork?> { null }
internal val LocalDetailColor = compositionLocalOf<State<Color>> { mutableStateOf(Color(0xFFEE98C2)) }
internal val LocalMotion = compositionLocalOf { true }
internal val LocalPlayingId = compositionLocalOf<String?> { null }
internal val LocalCompanionColor = compositionLocalOf<State<Color>> { mutableStateOf(Color(0xFF88DCEB)) }

@Composable
internal fun rememberTick(): () -> Unit {
    val view = LocalView.current
    return remember(view) {
        { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); Unit }
    }
}

@Composable
internal fun Modifier.pressAction(action: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed && LocalMotion.current) .963f else 1f,
        if (LocalMotion.current) spring(.76f, 760f) else snap(), label = "Press feedback")
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        .clickable(source, LocalIndication.current, onClick = action)
}

// Read the progress on the graphics layer so entering a section doesn't remeasure its children.
@Composable
internal fun Modifier.reveal(order: Int = 0, lift: Int = 12): Modifier {
    if (!LocalMotion.current) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(290, order * 42, FastOutSlowInEasing)) }
    return graphicsLayer {
        alpha = .45f + .55f * progress.value
        translationY = lift.dp.toPx() * (1f - progress.value)
        scaleX = .985f + .015f * progress.value
        scaleY = scaleX
    }
}

internal val LocalGlowPhase = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

// One clock for the page and its glass, sampled only while drawing. Carry the
// phase through track changes, pause and resume without restarting an orbit.
@Composable
internal fun rememberGlowPhase(enabled: Boolean, playing: Boolean, period: Int): State<Float> {
    val phase = remember { mutableFloatStateOf(0f) }
    val speed = animateFloatAsState(if (playing) 1f else .30f,
        if (enabled) tween(1050) else snap(), label = "Ambient drift speed")
    LaunchedEffect(enabled, period) {
        if (!enabled) return@LaunchedEffect
        var last = withFrameNanos { it }
        val rate = (2 * PI / period.coerceAtLeast(1)).toFloat()
        while (true) {
            val now = withFrameNanos { it }
            val dt = (now - last).coerceAtMost(80_000_000L) / 1_000_000f
            phase.floatValue = (phase.floatValue + dt * rate * speed.value) % (6 * PI).toFloat()
            last = now
        }
    }
    return phase
}

@Composable
internal fun AmbientLight(
    color: Color,
    strength: Float,
    animate: Boolean,
    playing: Boolean,
    companion: Color = LocalCompanionColor.current.value,
) {
    val detail = LocalDetailColor.current.value
    val orbit = LocalGlowPhase.current
    val energy = animateFloatAsState(if (playing) 1f else 0f,
        if (animate) tween(700) else snap(), label = "Playback glow")
    Box(Modifier.fillMaxSize().graphicsLayer().drawWithCache {
        val radius = min(size.width, size.height * 1.6f) * .92f
        fun wash(tint: Color) = Brush.radialGradient(
            listOf(tint, tint.copy(alpha = .52f), tint.copy(alpha = 0f)), Offset.Zero, radius
        )
        val primary = wash(color)
        val secondary = wash(companion)
        val mixed = wash(detail)
        onDrawBehind {
            val t = if (animate) orbit.value else 0f
            val swell = sin(t * 2f + .48f * sin(t * 2 / 3))
            val pulse = if (animate) .035f * swell + energy.value * (.07f + .055f * swell) else 0f
            val light = (strength * (1f + pulse)).coerceIn(0f, 1.55f)
            fun pool(brush: Brush, x: Float, y: Float, alpha: Float) {
                translate(x * size.width, y * size.height) {
                    drawCircle(brush, radius, Offset.Zero, alpha * light)
                }
            }
            if (animate) {
                val drift = t + .22f * sin(t * 2 / 3)
                val flow = .34f * cos(drift) + .085f * sin(t * 2 / 3)
                pool(primary, .49f + flow, .23f + .19f * sin(drift), .36f)
                pool(secondary, .52f - flow * .84f, .73f + .18f * cos(drift + .7f), .31f)
                pool(mixed, .5f + .39f * sin(t * 4 / 3 + .8f), .49f + .22f * cos(drift), .18f)
            } else {
                pool(primary, .17f, .06f, .22f)
                pool(secondary, .88f, .79f, .17f)
                pool(mixed, .13f, .95f, .12f)
            }
        }
    })
}

@Composable
internal fun PlayingBars(color: Color, motion: Boolean = LocalMotion.current) {
    val phase = if (motion) rememberInfiniteTransition(label = "Playing").animateFloat(
        0f, 6.2831855f, infiniteRepeatable(tween(1150, easing = LinearEasing)), label = "Bars"
    ) else null
    Canvas(Modifier.size(18.dp).graphicsLayer().semantics { contentDescription = "Now playing" }) {
        repeat(4) { i ->
            val h = size.height * (.50f + .32f * sin((phase?.value ?: 0f) * (1 + i % 2) + i * 2f))
            val x = size.width * (i + 1) / 5
            drawLine(color, Offset(x, center.y - h / 2), Offset(x, center.y + h / 2), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
internal fun PlaybackWave(
    samples: FloatArray, position: Float, accent: Color, moving: Boolean, glowing: Boolean, scrubbing: Boolean,
) {
    val companion = LocalCompanionColor.current.value
    val smooth = animateFloatAsState(position, if (moving) tween(150, easing = LinearEasing) else snap(),
        label = "Waveform playback position")
    val motion = LocalMotion.current
    val entrance = remember(samples, motion) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(samples, motion) { if (motion) entrance.animateTo(1f, tween(330)) }
    // Bin samples once per width or track, not once per display frame.
    Box(Modifier.fillMaxWidth().height(42.dp).graphicsLayer().drawWithCache {
        val halo = Brush.radialGradient(listOf(accent.copy(.48f), accent.copy(0f)), Offset.Zero, 23.dp.toPx())
        val count = (size.width / 4.dp.toPx()).toInt().coerceAtLeast(1)
        val heights = FloatArray(count) { i ->
            val from = i * samples.size / count
            val end = ((i + 1) * samples.size / count).coerceAtLeast(from + 1)
            var peak = 0f
            for (j in from until end) peak = max(peak, samples[j])
            if (samples.size <= 1) 2.dp.toPx() else size.height * .47f * sqrt(peak.coerceIn(.032f, 1f))
        }
        val played = Array(count) { lerp(companion, accent, it.toFloat() / count) }
        onDrawBehind {
            val haloX = smooth.value * size.width
            if (glowing) translate(haloX, center.y) { drawCircle(halo, 23.dp.toPx(), Offset.Zero) }
            val head = (size.width - 4.dp.toPx()).coerceAtLeast(0f) * smooth.value + 2.dp.toPx()
            for (i in 0 until count) {
                val x = (i + .5f) * size.width / count
                val proximity = (1f - abs(x - head) / 23.dp.toPx()).coerceAtLeast(0f)
                val base = 2.dp.toPx()
                val h = base + (heights[i] * (.82f + .23f * proximity) - base) * entrance.value
                val tint = if (x <= head) played[i] else Color.White.copy(.40f)
                drawLine(lerp(tint, Color.White, proximity * .45f),
                    Offset(x, center.y - h), Offset(x, center.y + h), 2.45.dp.toPx(), StrokeCap.Round)
            }
            drawLine(Color.White, Offset(head, 2.dp.toPx()), Offset(head, size.height - 2.dp.toPx()),
                3.dp.toPx(), StrokeCap.Round)
            drawCircle(Color.White, 2.6.dp.toPx(), Offset(head, center.y))
            if (scrubbing) {
                drawCircle(accent.copy(.26f), 12.dp.toPx(), Offset(head, center.y))
                drawCircle(Color.White, 6.dp.toPx(), Offset(head, center.y))
            }
        }
    })
}

// Keep the selected controls live while the content settles behind the tab indicator.
@Composable
internal fun Modifier.panelEntrance(index: Int): Modifier {
    if (!LocalMotion.current) return this
    val previous = remember { mutableIntStateOf(index) }
    val distance = remember(index) { (index - previous.intValue).coerceIn(-1, 1) }
    val progress = remember(index) { Animatable(0f) }
    LaunchedEffect(index) {
        previous.intValue = index
        progress.animateTo(1f, tween(270, easing = FastOutSlowInEasing))
    }
    return graphicsLayer {
        translationX = distance * 24.dp.toPx() * (1f - progress.value)
        alpha = .30f + .70f * progress.value
    }
}
