package com.tronix.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.unit.*
import com.tronix.app.R
import com.tronix.app.data.Sound
import java.io.File
import java.util.Locale
import kotlinx.coroutines.*

val Violet = Color(0xFFD6C8FF)
val Panel = Color(0xFF191722)
val PanelGlass = Color(0xCC211E2D)
val Muted = Color(0xFFA9A5B8)
val Obsidian = Color(0xFF0C0B10)

@OptIn(ExperimentalTextApi::class)
internal val TronixHeadlineFont = FontFamily(
    Font(
        R.font.google_sans_flex,
        weight = FontWeight.W400,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(400),
            FontVariation.Setting("ROND", 100f),
        ),
    ),
    Font(
        R.font.google_sans_flex,
        weight = FontWeight.W700,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(700),
            FontVariation.Setting("ROND", 100f),
        ),
    ),
)

fun time(ms: Long): String =
    String.format(
        Locale.ROOT,
        "%d:%02d",
        ms.coerceAtLeast(0) / 60000,
        ms.coerceAtLeast(0) / 1000 % 60,
    )

fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000 -> String.format(Locale.ROOT, "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000 -> String.format(Locale.ROOT, "%.0f KB", bytes / 1_000.0)
    else -> "$bytes B"
}

@Composable
fun Action(icon: ImageVector, label: String, enabled: Boolean = true, click: () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    IconButton(onClick = click, enabled = enabled, interactionSource = source) {
        PressIcon(icon, label, source, LocalMotion.current, 24.dp)
    }
}

@Composable
fun Label(text: String, color: Color = Muted) {
    Text(
        text.uppercase(Locale.ROOT),
        fontSize = 11.sp,
        letterSpacing = 1.6.sp,
        fontWeight = FontWeight.Bold,
        color = color,
    )
}

@Composable
internal fun GlassCard(
    modifier: Modifier = Modifier,
    radius: Dp = 22.dp,
    accent: Color = MaterialTheme.colorScheme.primary,
    highlighted: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    val fill = Brush.verticalGradient(
        if (highlighted) {
            listOf(
                Color(0xFF312B42).copy(alpha = .86f),
                Color(0xFF211D2D).copy(alpha = .82f),
            )
        } else {
            listOf(
                Color(0xFF24212E).copy(alpha = .72f),
                Color(0xFF191722).copy(alpha = .72f),
            )
        }
    )
    val border = Brush.linearGradient(
        if (highlighted) {
            listOf(
                Color.White.copy(alpha = .24f),
                accent.copy(alpha = .32f),
                Color.White.copy(alpha = .08f),
            )
        } else {
            listOf(
                Color.White.copy(alpha = .14f),
                Color.White.copy(alpha = .05f),
                accent.copy(alpha = .10f),
            )
        }
    )
    Box(
        modifier
            .clip(shape)
            .background(fill, shape)
            .border(BorderStroke(Dp.Hairline, border), shape),
        content = content,
    )
}

@Composable
fun Cover(sound: Sound?, modifier: Modifier = Modifier, radius: Int = 14) {
    CoverPath(sound?.art, modifier, radius)
}

@Composable
internal fun CoverPath(path: String?, modifier: Modifier, radius: Int = 14) {
    val context = LocalContext.current
    BoxWithConstraints(modifier) {
        val pixels = with(LocalDensity.current) {
            maxOf(maxWidth, maxHeight).roundToPx().coerceIn(48, 1200)
        }
        val picture by key(path, pixels) {
            produceState<ImageBitmap?>(null) {
                if (path == null) return@produceState
                value = withContext(Dispatchers.IO) {
                    decodeCover(File(context.filesDir, path), pixels)?.asImageBitmap()
                }
            }
        }
        ArtworkImage(picture, radius.dp, Modifier.fillMaxSize())
    }
}
