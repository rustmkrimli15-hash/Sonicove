package com.tronix.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.get
import com.tronix.app.data.Sound
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class PlayerArtwork(val image: ImageBitmap, val tint: Color, val companion: Color, val detail: Color, val backdrop: ImageBitmap, val frost: ImageBitmap)

private data class CoverKey(val path: String, val edited: Long, val size: Long, val pixels: Int)
private val covers = object : LruCache<CoverKey, Bitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: CoverKey, value: Bitmap) = value.allocationByteCount
}

private data class CoverLight(val tint: Color, val companion: Color, val detail: Color,
    val backdrop: ImageBitmap, val frost: ImageBitmap)

private val lights = LruCache<CoverKey, CoverLight>(12)

/** Kept above both player layouts so a gesture never starts an artwork load. */
@Composable
internal fun rememberPlayerArtwork(sound: Sound?): PlayerArtwork? {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { 392.dp.roundToPx().coerceIn(256, 1200) }
    // Keep the previous artwork until the next decoding job has finished.
    val path = sound?.art
    val artwork by produceState<PlayerArtwork?>(null, sound?.id, path, pixels) {
        value = if (path == null) null else withContext(Dispatchers.IO) {
            val file = File(context.filesDir, path)
            val key = CoverKey(file.path, file.lastModified(), file.length(), pixels)
            decodeCover(file, pixels, key)?.let { bitmap ->
                val light = lights.get(key) ?: run {
                    val (primary, companion, detail) = artworkPalette(bitmap)
                    CoverLight(primary, companion, detail, softBackdrop(bitmap, 56, 2), softBackdrop(bitmap, 18, 4))
                        .also { lights.put(key, it) }
                }
                PlayerArtwork(bitmap.asImageBitmap(), light.tint, light.companion, light.detail, light.backdrop, light.frost)
            }
        }
    }
    return artwork
}

internal fun decodeCover(file: File, pixels: Int): Bitmap? =
    decodeCover(file, pixels, CoverKey(file.path, file.lastModified(), file.length(), pixels))

private fun decodeCover(file: File, pixels: Int, key: CoverKey): Bitmap? {
    covers.get(key)?.let { return it }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (longest / (sample * 2) >= pixels) sample *= 2
    return BitmapFactory.decodeFile(
        file.path,
        BitmapFactory.Options().apply { inSampleSize = sample },
    )?.also { covers.put(key, it) }
}

/** Blur a small copy once per cover rather than blurring a resizing layer every frame. */
private fun softBackdrop(cover: Bitmap, side: Int, radius: Int): ImageBitmap {
    val thumbnail = Bitmap.createScaledBitmap(cover, side, side, true)
    val original = IntArray(side * side)
    thumbnail.getPixels(original, 0, side, 0, 0, side, side)
    if (thumbnail !== cover) thumbnail.recycle()
    val soft = IntArray(original.size)
    for (y in 0 until side) for (x in 0 until side) {
        var red = 0
        var green = 0
        var blue = 0
        var alpha = 0
        var count = 0
        for (row in maxOf(0, y - radius)..minOf(side - 1, y + radius)) {
            for (column in maxOf(0, x - radius)..minOf(side - 1, x + radius)) {
                val pixel = original[row * side + column]
                alpha += pixel ushr 24
                red += (pixel ushr 16) and 255
                green += (pixel ushr 8) and 255
                blue += pixel and 255
                count++
            }
        }
        soft[y * side + x] = android.graphics.Color.argb(alpha / count, red / count, green / count, blue / count)
    }
    return Bitmap.createBitmap(soft, side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun artworkPalette(bitmap: Bitmap): Triple<Color, Color, Color> {
    val lower = IntArray(24)
    val counts = IntArray(24)
    val hsv = FloatArray(3)
    for (y in 0 until bitmap.height step maxOf(bitmap.height / 24, 1)) {
        for (x in 0 until bitmap.width step maxOf(bitmap.width / 24, 1)) {
            val pixel = bitmap[x, y]
            android.graphics.Color.colorToHSV(pixel, hsv)
            if (android.graphics.Color.alpha(pixel) > 127 && hsv[1] > .18f && hsv[2] > .15f) {
                val bin = (hsv[0] / 15).toInt().coerceIn(0, 23)
                counts[bin]++
                if (y > bitmap.height / 2) lower[bin]++
            }
        }
    }
    val bin = counts.indices.maxBy { counts[it] }
    if (counts[bin] == 0) return Triple(Violet, Color(0xFF90CFFB), Color(0xFFEE98C2))
    // Prefer a second hue from the image, excluding near-duplicates around the hue wheel.
    val second = counts.indices.filter { kotlin.math.abs(it - bin) in 3..21 }.maxBy { counts[it] }
    val other = if (counts[second] * 16 >= counts[bin]) second else (bin + 4) % 24
    fun hue(index: Int, saturation: Float) =
        Color(android.graphics.Color.HSVToColor(floatArrayOf(index * 15f + 7f, saturation, .98f)))
    val detail = counts.indices.filter {
        kotlin.math.abs(it - bin) in 3..21 && kotlin.math.abs(it - other) in 3..21
    }.maxBy { counts[it] + lower[it] * 2 }
    val last = if (counts[detail] * 32 >= counts[bin]) detail else (bin + 21) % 24
    return Triple(hue(bin, .40f), hue(other, .55f), hue(last, .48f))
}

@Composable
internal fun ArtworkImage(image: ImageBitmap?, radius: Dp, modifier: Modifier = Modifier, direction: Int = 0) {
    Box(
        modifier.clip(RoundedCornerShape(radius)).background(Panel),
        contentAlignment = Alignment.Center,
    ) {
        val motion = LocalMotion.current
        AnimatedContent(
            targetState = image,
            transitionSpec = {
                if (motion) (fadeIn(tween(255, 12)) + scaleIn(tween(390), initialScale = 1.05f) +
                    slideInHorizontally(tween(330)) { direction * it / 6 })
                    .togetherWith(fadeOut(tween(230)) + scaleOut(tween(320), targetScale = .96f) +
                        slideOutHorizontally(tween(245)) { -direction * it / 7 })
                else EnterTransition.None togetherWith ExitTransition.None
            },
            label = "Artwork transition",
        ) { current ->
            if (current != null) {
                Image(current, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                val tint = androidx.compose.material3.MaterialTheme.colorScheme.primary
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                    listOf(lerp(Panel, tint, .37f), lerp(Panel, Violet, .14f), Panel))),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.GraphicEq, null, Modifier.fillMaxSize(.42f), tint = tint)
                }
            }
        }
    }
}
