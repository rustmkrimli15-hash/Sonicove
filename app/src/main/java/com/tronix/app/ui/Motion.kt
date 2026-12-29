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
internal val LocalDetailColor = compositionLocalOf { Color(0xFFEE98C2) }
internal val LocalMotion = compositionLocalOf { true }
internal val LocalPlayingId = compositionLocalOf<String?> { null }
internal val LocalCompanionColor = compositionLocalOf { Color(0xFF88DCEB) }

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

@Composable
internal fun AmbientLight(
    color: Color,
    strength: Float,
    animate: Boolean,
    period: Int,
    playing: Boolean,
    companion: Color = LocalCompanionColor.current,
) {
    val detail = LocalDetailColor.current
    val orbit = if (animate) rememberInfiniteTransition(label = "Ambient light").animateFloat(
        0f, (PI * 6).toFloat(), infiniteRepeatable(tween(period * 3, easing = LinearEasing)), label = "Orbit"
    ) else null
    val energy = animateFloatAsState(if (playing) 1f else 0f,
        if (animate) tween(700) else snap(), label = "Playback glow")
    Box(Modifier.fillMaxSize().drawWithCache {
        val radius = min(size.width, size.height * 1.6f) * .92f
        fun wash(tint: Color) = Brush.radialGradient(
            listOf(tint, tint.copy(alpha = .52f), tint.copy(alpha = 0f)), Offset.Zero, radius
        )
        val primary = wash(color)
        val secondary = wash(companion)
        val mixed = wash(detail)
        onDrawBehind {
            val t = orbit?.value ?: 0f
            val pulse = if (animate) energy.value * (.08f + .055f * sin(t * 2f) + .025f * cos(t * 3f)) else 0f
            val light = (strength * (1f + pulse)).coerceIn(0f, 1.55f)
            fun pool(brush: Brush, x: Float, y: Float, alpha: Float) {
                translate(x * size.width, y * size.height) {
                    drawCircle(brush, radius, Offset.Zero, alpha * light)
                }
            }
            if (animate) {
                pool(primary, .46f + .34f * cos(t) + .08f * sin(t * 2 / 3), .20f + .20f * sin(t), .35f)
                pool(secondary, .53f + .40f * sin(t * 2 / 3), .75f + .22f * cos(t + .7f), .29f)
                pool(mixed, .5f + .47f * sin(t * 4 / 3 + .8f), .48f + .25f * cos(t), .17f)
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
    Canvas(Modifier.size(18.dp).semantics { contentDescription = "Now playing" }) {
        repeat(4) { i ->
            val h = size.height * (.50f + .32f * sin((phase?.value ?: 0f) * (1 + i % 2) + i * 2f))
            val x = size.width * (i + 1) / 5
            drawLine(color, Offset(x, center.y - h / 2), Offset(x, center.y + h / 2), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
internal fun ProgressLight(progress: Float, accent: Color, modifier: Modifier, motion: Boolean) {
    val shown = animateFloatAsState(progress, if (motion) tween(200, easing = LinearEasing) else snap(),
        label = "Mini progress")
    Canvas(modifier.height(10.dp)) {
        val x = shown.value * size.width
        val y = size.height - 4.dp.toPx()
        drawLine(Color.White.copy(.12f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
        if (x > 0f) {
            drawLine(accent.copy(.17f), Offset(0f, y), Offset(x, y), 6.dp.toPx(), StrokeCap.Round)
            drawLine(accent, Offset(0f, y), Offset(x, y), 2.dp.toPx(), StrokeCap.Round)
            drawCircle(accent.copy(.25f), 6.dp.toPx(), Offset(x, y))
            drawCircle(Color.White, 2.dp.toPx(), Offset(x, y))
        }
    }
}

@Composable
internal fun PlaybackWave(
    samples: FloatArray, position: Float, accent: Color, moving: Boolean, glowing: Boolean,
) {
    val companion = LocalCompanionColor.current
    val smooth = animateFloatAsState(position, if (moving) tween(150, easing = LinearEasing) else snap(),
        label = "Waveform playback position")
    val motion = LocalMotion.current
    val entrance = remember(samples, motion) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(samples, motion) { if (motion) entrance.animateTo(1f, tween(330)) }
    Canvas(Modifier.fillMaxWidth().height(42.dp).drawWithCache {
        val halo = Brush.radialGradient(listOf(accent.copy(.48f), accent.copy(0f)), Offset.Zero, 23.dp.toPx())
        onDrawBehind {
            val x = smooth.value * size.width
            if (glowing) translate(x, center.y) { drawCircle(halo, 23.dp.toPx(), Offset.Zero) }
        }
    }) {
        val head = (size.width - 4.dp.toPx()).coerceAtLeast(0f) * smooth.value + 2.dp.toPx()
        val count = (size.width / 3.6.dp.toPx()).toInt().coerceAtLeast(1)
        for (i in 0 until count) {
            val x = (i + .5f) * size.width / count
            val proximity = (1f - abs(x - head) / 16.dp.toPx()).coerceAtLeast(0f)
            val from = i * samples.size / count
            val end = ((i + 1) * samples.size / count).coerceAtLeast(from + 1)
            var peak = 0f
            for (j in from until end) peak = max(peak, samples[j])
            val h = center.y * peak.coerceIn(.07f, 1f) *
                (.77f + .18f * proximity) * entrance.value
            val tint = if (x <= head) lerp(companion, accent, i.toFloat() / count) else Color.White.copy(.27f)
            drawLine(lerp(tint, Color.White, proximity * .45f),
                Offset(x, center.y - h), Offset(x, center.y + h), 2.1.dp.toPx(), StrokeCap.Round)
        }
        drawLine(Color.White, Offset(head, 2.dp.toPx()), Offset(head, size.height - 2.dp.toPx()),
            3.dp.toPx(), StrokeCap.Round)
    }
}
