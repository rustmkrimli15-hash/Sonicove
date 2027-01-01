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
import androidx.compose.ui.graphics.asComposeRenderEffect
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import android.graphics.Shader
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

// Work in the coordinates of the downsampled blur. Each capsule is the segment
// [left, right] at y with radius r. The circle is a zero-length segment.
private const val LiquidLens = """
    uniform shader page;
    uniform float4 mini;
    uniform float4 tabs;
    uniform float4 search;
    uniform float strength;

    float2 bend(float2 p, float4 pill) {
        float2 delta = p - float2(clamp(p.x, pill.x, pill.y), pill.z);
        float depth = pill.w - length(delta);
        if (depth < 0.0) return float2(0.0);
        float edge = 1.0 - smoothstep(0.0, pill.w * 0.42 + 0.001, depth);
        return delta * (edge * 0.085);
    }

    half4 main(float2 p) {
        float2 offset = bend(p, mini) + bend(p, tabs) + bend(p, search);
        return page.eval(p - strength * offset);
    }
"""

// Only the strips under the floating controls need a blur pass. Record the page
// once, reuse its display list and keep the controls themselves out of the blur.
@Composable
internal fun Modifier.dockBackdrop(
    enabled: Boolean, miniTop: Dp, miniHeight: Dp, navTop: Dp, navHeight: Dp, hide: Float, lift: Float,
): Modifier {
    if (!enabled || android.os.Build.VERSION.SDK_INT < 31) return this
    val page = rememberGraphicsLayer()
    val glass = rememberGraphicsLayer()
    val ground = LocalAppearance.current.ground
    val frosted = LocalAppearance.current.glassStyle == GlassStyle.Frosted
    val blur by androidx.compose.animation.core.animateFloatAsState(
        if (frosted) 22f else 6.5f,
        if (LocalMotion.current) androidx.compose.animation.core.tween(320) else androidx.compose.animation.core.snap(),
        label = "Dock diffusion")
    val sigma = with(LocalDensity.current) { blur.dp.toPx() }
    // Only soften the backdrop at reduced resolution. Keep the masks and controls pixel sharp.
    val sample = .28f
    val diffusion = remember(sigma) {
        RenderEffect.createBlurEffect(sigma * sample, sigma * sample, Shader.TileMode.CLAMP)
    }
    val lens = if (Build.VERSION.SDK_INT >= 33) remember { RuntimeShader(LiquidLens) } else null
    // The page and blur share the safe viewport. A sliding capsule must never
    // sample outside it, especially under the Android gesture indicator.
    return clipToBounds().drawWithCache {
        val masks = Path()
        val leaving = Path()
        val edge = (if (miniHeight > 0.dp) miniTop else navTop).toPx()
        val top = (edge - sigma * 3).roundToInt().coerceAtLeast(0)
        fun capsule(name: String, left: Dp, y: Dp, width: Dp, height: Dp) {
            val visible = height > 0.dp && width > 0.dp && y.toPx() < size.height
            if (visible) {
                masks.addRoundRect(RoundRect(left.toPx(), y.toPx(), (left + width).toPx(),
                    (y + height).toPx(), CornerRadius(height.toPx() / 2)))
            }
            if (Build.VERSION.SDK_INT >= 33 && lens != null) {
                val radius = if (visible) height.toPx() / 2 else 0f
                val start = left.toPx() + radius
                val end = maxOf(start, (left + width).toPx() - radius)
                lens.setFloatUniform(name, start * sample, end * sample,
                    (y.toPx() + radius - top) * sample, radius * sample)
            }
        }
        val width = size.width.toDp()
        capsule("mini", DockMargin, miniTop, width - DockMargin * 2, miniHeight)
        val rtl = layoutDirection == LayoutDirection.Rtl
        val tabLeft = if (rtl) NavMargin + navHeight + SearchGap else NavMargin
        val searchLeft = if (rtl) NavMargin else width - NavMargin - navHeight
        capsule("tabs", tabLeft, navTop, width - NavMargin * 2 - navHeight - SearchGap, navHeight)
        capsule("search", searchLeft, navTop, navHeight, navHeight)
        // The page ends above the gesture area. While the bar crosses that line, dissolve
        // the picture in its glass instead of cutting it off.
        val melt = (hide * 5f).coerceAtMost(1f)
        if (melt > 0f && navTop.toPx() < size.height)
            leaving.addRect(androidx.compose.ui.geometry.Rect(0f, navTop.toPx(), size.width, size.height))
        val dissolve = Brush.verticalGradient(listOf(ground.copy(0f), ground.copy(.97f)),
            startY = size.height - 44.dp.toPx(), endY = size.height)
        // Dim the gaps between the floating controls without darkening the blurred image.
        val fade = Brush.verticalGradient(
            0f to ground.copy(0f), .45f to ground.copy(.12f), .83f to ground.copy(.62f), 1f to ground.copy(.97f),
            startY = edge - 42.dp.toPx(), endY = edge + 4.dp.toPx())
        val strip = IntSize(kotlin.math.ceil(size.width * sample).toInt().coerceAtLeast(1),
            kotlin.math.ceil((size.height - top) * sample).toInt().coerceAtLeast(1))
        glass.renderEffect = if (Build.VERSION.SDK_INT >= 33 && lens != null && blur < 22f) {
            lens.setFloatUniform("strength", ((22f - blur) / 15.5f).coerceIn(0f, 1f))
            val refraction = RenderEffect.createRuntimeShaderEffect(lens, "page")
            RenderEffect.createChainEffect(refraction, diffusion).asComposeRenderEffect()
        } else diffusion.asComposeRenderEffect()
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
                translate(top = top.toFloat()) {
                    scale(1f / sample, pivot = Offset.Zero) { drawLayer(glass) }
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
