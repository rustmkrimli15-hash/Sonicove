package com.tronix.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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

internal data class PlayerArtwork(val image: ImageBitmap, val tint: Color, val backdrop: ImageBitmap?)

private data class CoverKey(val path: String, val edited: Long, val size: Long, val pixels: Int)
private val covers = object : LruCache<CoverKey, Bitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: CoverKey, value: Bitmap) = value.allocationByteCount
}

/** Kept above both player layouts so a gesture never starts an artwork load. */
@Composable
internal fun rememberPlayerArtwork(sound: Sound?): PlayerArtwork? {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { 294.dp.roundToPx().coerceIn(256, 1200) }
    return key(sound?.id, sound?.art, pixels) {
        val artwork by produceState<PlayerArtwork?>(null) {
            val path = sound?.art ?: return@produceState
            value = withContext(Dispatchers.IO) {
                decodeCover(File(context.filesDir, path), pixels)?.let { bitmap ->
                    val backdrop = if (Build.VERSION.SDK_INT >= 31) softBackdrop(bitmap) else null
                    PlayerArtwork(bitmap.asImageBitmap(), artworkTint(bitmap), backdrop)
                }
            }
        }
        artwork
    }
}

internal fun decodeCover(file: File, pixels: Int): Bitmap? {
    val key = CoverKey(file.path, file.lastModified(), file.length(), pixels)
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
private fun softBackdrop(cover: Bitmap): ImageBitmap {
    val side = 24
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
        for (row in maxOf(0, y - 3)..minOf(side - 1, y + 3)) {
            for (column in maxOf(0, x - 3)..minOf(side - 1, x + 3)) {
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

private fun artworkTint(bitmap: Bitmap): Color {
    val counts = IntArray(24)
    val hsv = FloatArray(3)
    for (y in 0 until bitmap.height step maxOf(bitmap.height / 24, 1)) {
        for (x in 0 until bitmap.width step maxOf(bitmap.width / 24, 1)) {
            val pixel = bitmap[x, y]
            android.graphics.Color.colorToHSV(pixel, hsv)
            if (android.graphics.Color.alpha(pixel) > 127 && hsv[1] > .18f && hsv[2] > .15f) {
                counts[(hsv[0] / 15).toInt().coerceIn(0, 23)]++
            }
        }
    }
    val bin = counts.indices.maxBy { counts[it] }
    if (counts[bin] == 0) return Violet
    return Color(android.graphics.Color.HSVToColor(floatArrayOf(bin * 15f + 7f, .38f, .98f)))
}

@Composable
internal fun ArtworkImage(image: ImageBitmap?, radius: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(radius)).background(Panel),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(
            targetState = image,
            animationSpec = tween(240),
            label = "Artwork crossfade",
        ) { current ->
            if (current != null) {
                Image(current, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.GraphicEq, null, Modifier.fillMaxSize(.42f), tint = Violet)
                }
            }
        }
    }
}
