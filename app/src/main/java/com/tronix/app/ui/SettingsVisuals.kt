package com.tronix.app.ui

import androidx.compose.animation.core.*
import androidx.compose.animation.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tronix.app.data.Sound
import kotlin.math.sin

@Composable
internal fun PreviewWave(tint: Color, motion: Boolean, glowDemo: Boolean) {
    val prefs = LocalAppearance.current
    val amplitude = animateFloatAsState(if (glowDemo) {
        if (prefs.amoled || !prefs.ambientGlow) .15f else prefs.glowLevel * .72f
    } else 1f, if (LocalMotion.current) tween(250) else snap(), label = "Glow intensity")
    val phase = if (motion && glowDemo) LocalGlowPhase.current else if (motion) rememberInfiniteTransition(label = "Glass preview").animateFloat(
        0f, 6.2831855f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "Wave")
    else null
    Canvas(Modifier.size(48.dp, 34.dp).graphicsLayer()) {
        repeat(12) { i ->
            val x = size.width * (i + .5f) / 12
            val envelope = sin((i + .5f) * .262f)
            val h = center.y * amplitude.value * (.12f + envelope * (.52f + .32f * sin(i * 1.38f + (phase?.value ?: 0f))))
            drawLine(tint, Offset(x, center.y - h), Offset(x, center.y + h), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

// A visual interpolation of the five gain settings, not a measured frequency response.
@Composable
internal fun BandCurve(levels: List<Int>, tint: Color) {
    val motion = LocalMotion.current
    val gains = levels.map {
        animateFloatAsState(it.coerceIn(-10, 10).toFloat(),
            if (motion) spring(.91f, 780f) else snap(), label = "Band gain")
    }
    Canvas(Modifier.fillMaxWidth().height(84.dp).padding(vertical = 8.dp).graphicsLayer()) {
        val step = size.width / gains.size
        val points = gains.mapIndexed { i, gain ->
            Offset(step * (i + .5f), center.y - center.y * gain.value / 10f)
        }
        val curve = Path()
        points.forEachIndexed { i, point ->
            drawLine(Color.White.copy(.09f), Offset(point.x, 0f), Offset(point.x, size.height), 1.dp.toPx())
            if (i == 0) curve.moveTo(point.x, point.y) else {
                val middle = point.x - step / 2
                curve.cubicTo(middle, points[i-1].y, middle, point.y, point.x, point.y)
            }
        }
        drawLine(Color.White.copy(.16f), Offset(0f, center.y), Offset(size.width, center.y), 1.dp.toPx())
        drawPath(curve, tint, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        curve.lineTo(points.last().x, size.height)
        curve.lineTo(points.first().x, size.height)
        curve.close()
        drawPath(curve, Brush.verticalGradient(listOf(tint.copy(.35f), tint.copy(0f))))
        points.forEach {
            drawCircle(tint.copy(.22f), 7.dp.toPx(), it)
            drawCircle(lerp(tint, Color.White, .46f), 3.5.dp.toPx(), it)
        }
    }
    Row(Modifier.fillMaxWidth()) {
        listOf("60", "230", "910", "3.6k", "14k").forEach { frequency ->
            Text(frequency, Modifier.weight(1f), color = Muted, fontSize = 12.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
internal fun ListeningSummary(sounds: List<Sound>, accent: Color) {
    val duration = remember(sounds) { sounds.sumOf { it.duration } }
    val minutes = duration / 60000
    val length = when {
        minutes == 0L -> time(duration)
        minutes < 60L -> "${minutes}m"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }
    val liked = remember(sounds) { sounds.count { it.liked } }
    val plays = remember(sounds) { sounds.sumOf { it.plays.toLong() } }
    val heard = remember(sounds) { sounds.count { it.plays > 0 } }
    val top = remember(sounds) { sounds.filter { it.plays > 0 }.sortedByDescending { it.plays }.take(5) }
    SectionLabel("Your library")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Sounds" to sounds.size.toString(), "Liked" to liked.toString(), "Duration" to length)
            .forEachIndexed { index, (label, value) ->
                Column(Modifier.weight(if (index == 2) 1.35f else 1f)) {
                    Text(value, fontFamily = TronixHeadlineFont, fontSize = 22.sp,
                        fontWeight = FontWeight.Bold, color = accent)
                    Text(label, fontSize = 14.sp, color = Muted)
                }
            }
    }
    SettingsGroup {
        SectionLabel("Listening statistics")
        if (top.isEmpty()) {
            Text("Your most played sounds will appear here.", color = Muted)
        } else {
            Text("${plays.countLabel("play")} across ${heard.countLabel("sound")}", color = Muted)
            top.forEachIndexed { rank, track ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${rank + 1}", Modifier.width(24.dp), color = Muted, fontSize = 14.sp)
                    Cover(track, Modifier.size(40.dp), radius = 10)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(7.dp))
                        val fraction = animateFloatAsState(track.plays.toFloat() / top.first().plays,
                            if (LocalMotion.current) tween(300) else snap(), label = "Play count")
                        Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(.09f), CircleShape)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.value).background(accent, CircleShape))
                        }
                    }
                    Text(track.plays.toString(), color = accent, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun SettingsReveal(visible: Boolean, content: @Composable () -> Unit) {
    val motion = LocalMotion.current
    AnimatedVisibility(visible,
        enter = if (motion) expandVertically(tween(210), expandFrom = Alignment.Top) + fadeIn(tween(180)) else EnterTransition.None,
        exit = if (motion) shrinkVertically(tween(185), shrinkTowards = Alignment.Top) + fadeOut(tween(135)) else ExitTransition.None
    ) { content() }
}

@Composable
internal fun SettingsAction(
    icon: ImageVector, title: String, detail: String, tint: Color,
    modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val amount = animateFloatAsState(if (pressed) 1f else 0f,
        if (LocalMotion.current) spring(.77f, 740f) else snap(), label = "Settings press")
    Row(modifier.fillMaxWidth().heightIn(min = 78.dp)
        .graphicsLayer { alpha = if (enabled) 1f else .48f; scaleX = 1f - amount.value * .022f; scaleY = scaleX }
        .clip(RoundedCornerShape(18.dp))
        .clickable(touch, androidx.compose.foundation.LocalIndication.current, enabled = enabled, onClick = onClick)
        .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).background(tint.copy(.105f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(26.dp), tint = lerp(tint, Color.White, .19f))
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(detail, color = Color.White.copy(.68f), fontSize = 14.sp, lineHeight = 18.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, Modifier.padding(end = 5.dp).size(19.dp).graphicsLayer {
            translationX = amount.value * 5.dp.toPx()
        }, tint = Muted)
    }
}

internal fun storageSize(bytes: Long) = if (bytes < 1_000_000_000) formatSize(bytes)
    else String.format(java.util.Locale.ROOT, "%.1f GB", bytes / 1_000_000_000.0)

@Composable
internal fun UsageBar(label: String, value: String, fraction: Float) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text(value, color = Muted, fontSize = 14.sp)
        }
        val accent = androidx.compose.material3.MaterialTheme.colorScheme.primary
        val companion = LocalCompanionColor.current.value
        val progress = animateFloatAsState(fraction.coerceIn(0f, 1f),
            if (LocalMotion.current) tween(340) else snap(), label = "Usage")
        Canvas(Modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(Color.White.copy(.10f))) {
            drawRoundRect(Brush.horizontalGradient(listOf(accent, companion)),
                size = size.copy(width = size.width * progress.value),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(center.y))
        }
    }
}

@Composable
internal fun AboutMark(accent: Color, motion: Boolean, glow: Boolean) {
    val entrance = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(motion) {
        if (motion) entrance.animateTo(1f, spring(.68f, 210f)) else entrance.snapTo(1f)
    }
    Box(Modifier.fillMaxWidth().height(136.dp), contentAlignment = Alignment.Center) {
        if (glow) Box(Modifier.size(210.dp, 136.dp).background(
            Brush.radialGradient(listOf(accent.copy(.37f), Color.Transparent), radius = with(androidx.compose.ui.platform.LocalDensity.current) { 70.dp.toPx() })))
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.tronix.app.R.drawable.tronix_icon),
            null, Modifier.size(88.dp).graphicsLayer {
                scaleX = .78f + .22f * entrance.value
                scaleY = scaleX
                rotationZ = -9f * (1f - entrance.value)
            }.clip(RoundedCornerShape(25.dp)))
    }
}
