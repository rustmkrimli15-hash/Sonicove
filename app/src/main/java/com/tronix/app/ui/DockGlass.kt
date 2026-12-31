package com.tronix.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

internal val LocalRevealDock = compositionLocalOf<() -> Unit> { {} }
internal val LocalDockInset = compositionLocalOf { 0.dp }
internal val DockMargin = 12.dp
internal val NavMargin = 20.dp
internal val SearchGap = 8.dp

// Only the strips under the floating controls need a blur pass. Record the page
// once, reuse its display list and keep the controls themselves out of the blur.
@Composable
internal fun Modifier.dockBackdrop(
    enabled: Boolean, miniTop: Dp, miniHeight: Dp, navTop: Dp, navHeight: Dp, hide: Float, lift: Float,
): Modifier {
    if (!enabled || android.os.Build.VERSION.SDK_INT < 31) return this
    val page = rememberGraphicsLayer()
    val glass = rememberGraphicsLayer()
    val ground = if (LocalAppearance.current.amoled) Color.Black else Obsidian
    val frosted = LocalAppearance.current.glassStyle == GlassStyle.Frosted
    val blur by androidx.compose.animation.core.animateFloatAsState(
        if (frosted) 22f else 6.5f,
        if (LocalMotion.current) androidx.compose.animation.core.tween(320) else androidx.compose.animation.core.snap(),
        label = "Dock diffusion")
    val sigma = with(LocalDensity.current) { blur.dp.toPx() }
    // Only soften the backdrop at reduced resolution. Keep the masks and controls pixel sharp.
    // Frost diffuses a wider area, so a smaller texture preserves its soft edges.
    val sample = .28f
    val effect = remember(sigma) { BlurEffect(sigma * sample, sigma * sample, TileMode.Clamp) }
    // The page and blur share the safe viewport. A sliding capsule must never
    // sample outside it, especially under the Android gesture indicator.
    return clipToBounds().drawWithCache {
        val masks = Path()
        val interiors = Path()
        val leaving = Path()
        val lens = blur < 22f
        fun capsule(left: Dp, top: Dp, width: Dp, height: Dp) {
            if (height <= 0.dp || width <= 0.dp || top.toPx() >= size.height) return
            masks.addRoundRect(RoundRect(left.toPx(), top.toPx(), (left + width).toPx(),
                (top + height).toPx(), CornerRadius(height.toPx() / 2)))
            if (lens) {
                val lip = 5.dp.toPx()
                interiors.addRoundRect(RoundRect(left.toPx() + lip, top.toPx() + lip,
                    (left + width).toPx() - lip, (top + height).toPx() - lip,
                    CornerRadius(height.toPx() / 2 - lip)))
            }
        }
        val width = size.width.toDp()
        capsule(DockMargin, miniTop, width - DockMargin * 2, miniHeight)
        val rtl = layoutDirection == LayoutDirection.Rtl
        val tabLeft = if (rtl) NavMargin + navHeight + SearchGap else NavMargin
        val searchLeft = if (rtl) NavMargin else width - NavMargin - navHeight
        capsule(tabLeft, navTop, width - NavMargin * 2 - navHeight - SearchGap, navHeight)
        capsule(searchLeft, navTop, navHeight, navHeight)
        // The page ends above the gesture area. While the bar crosses that line, dissolve
        // the picture in its glass instead of cutting it off.
        val melt = (hide * 5f).coerceAtMost(1f)
        if (melt > 0f && navTop.toPx() < size.height)
            leaving.addRect(androidx.compose.ui.geometry.Rect(0f, navTop.toPx(), size.width, size.height))
        val dissolve = Brush.verticalGradient(listOf(ground.copy(0f), ground.copy(.97f)),
            startY = size.height - 44.dp.toPx(), endY = size.height)
        // Dim the gaps between the floating controls without darkening the blurred image.
        val edge = (if (miniHeight > 0.dp) miniTop else navTop).toPx()
        val fade = Brush.verticalGradient(
            0f to ground.copy(0f), .32f to ground.copy(.18f), .77f to ground.copy(.93f), 1f to ground.copy(.98f),
            startY = edge - 62.dp.toPx(), endY = edge + 2.dp.toPx())
        val top = (edge - sigma * 3)
            .roundToInt().coerceAtLeast(0)
        val strip = IntSize(kotlin.math.ceil(size.width * sample).toInt().coerceAtLeast(1),
            kotlin.math.ceil((size.height - top) * sample).toInt().coerceAtLeast(1))
        glass.renderEffect = effect
        // Keep the transformed reference to the live page until the mask/strip changes.
        // Child invalidations still update the referenced display list.
        var linked = false
        onDrawWithContent {
            page.record { this@onDrawWithContent.drawContent() }
            if (!linked) {
                glass.record(size = strip) {
                    scale(sample, pivot = Offset.Zero) {
                        translate(top = -top.toFloat()) { drawLayer(page) }
                    }
                }
                linked = true
            }
            clipPath(masks, ClipOp.Difference) {
                drawLayer(page)
                drawRect(fade)
            }
            clipPath(masks) {
                fun backdrop() = translate(top = top.toFloat()) {
                    scale(1f / sample, pivot = Offset.Zero) { drawLayer(glass) }
                }
                backdrop()
                // Reuse the same filtered texture. Only the narrow glass lip
                // magnifies the backdrop, without a second capture or blur.
                if (lens) clipPath(interiors, ClipOp.Difference) {
                    val refraction = ((22f - blur) / 15.5f).coerceIn(0f, 1f)
                    scale(1f + .073f * refraction, pivot = Offset(center.x, (edge + size.height) / 2)) { backdrop() }
                }
                // Dissolve the mask as its floating surface lifts out of the dock.
                if (lift > 0f) drawRect(ground, alpha = lift * .97f)
                if (!leaving.isEmpty) clipPath(leaving) { drawRect(dissolve, alpha = melt) }
            }
        }
    }.graphicsLayer()
}

// Follow deliberate vertical scrolling without consuming it or reacting to flings,
// horizontal carousels, programmatic scrolling or small changes of direction.
internal class DockScroll(private val threshold: Float, private val hide: (Boolean) -> Unit) :
    NestedScrollConnection {
    private var distance = 0f

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && available.y > 0f) track(available.y)
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && consumed.y < 0f) track(consumed.y)
        return Offset.Zero
    }

    private fun track(dy: Float) {
        if (dy * distance < 0f) distance = 0f
        distance += dy
        if (abs(distance) >= threshold) {
            hide(distance < 0f)
            distance = 0f
        }
    }
}
