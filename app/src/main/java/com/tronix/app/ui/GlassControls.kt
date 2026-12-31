package com.tronix.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp

// Top-lit glass for surfaces that Android hosts in their own window.
@Composable
internal fun panelTint(): Color {
    val prefs = LocalAppearance.current
    val frost = prefs.glassStyle == GlassStyle.Frosted
    val base = if (prefs.amoled || prefs.background == AppBackground.Obsidian) Panel else lerp(Panel, prefs.ground, .6f)
    val hue = if (frost) LocalCompanionColor.current.value else MaterialTheme.colorScheme.primary
    return lerp(base, hue, if (frost) .105f else .055f)
}

@Composable
internal fun Modifier.panelGlass(sheet: Boolean = false, radius: androidx.compose.ui.unit.Dp = 28.dp): Modifier {
    val prefs = LocalAppearance.current
    val frost = prefs.glassStyle == GlassStyle.Frosted
    val shape = if (sheet) RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp) else RoundedCornerShape(radius)
    val accent = MaterialTheme.colorScheme.primary
    val base = panelTint()
    val top = lerp(base, accent, if (frost) .10f else .14f)
    val opacity = 1f - prefs.transparency * if (frost) .025f else .05f
    return clip(shape)
        .background(Brush.verticalGradient(listOf(top.copy(opacity), base.copy(opacity), if (prefs.background == AppBackground.Obsidian) Panel else base)))
        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(if (frost) .16f else .29f),
            accent.copy(.08f), Color.White.copy(.11f))), shape)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        // The sheet has its own window, which follows the phone's light theme. Our glass is always dark.
        val view = androidx.compose.ui.platform.LocalView.current
        SideEffect {
            (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { window ->
                androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
        Column(Modifier.fillMaxWidth().panelGlass(sheet = true).navigationBarsPadding()) {
            BottomSheetDefaults.DragHandle(Modifier.align(androidx.compose.ui.Alignment.CenterHorizontally))
            content()
        }
    }
}

// The moving highlight is painted in the control's existing clip, never in the page.
@Composable
internal fun Modifier.glassPress(source: MutableInteractionSource): Modifier {
    if (!LocalMotion.current || LocalAppearance.current.glassStyle != GlassStyle.Liquid) return this
    val pressed by source.collectIsPressedAsState()
    val sweep = remember { Animatable(1f) }
    LaunchedEffect(pressed) {
        if (pressed) sweep.snapTo(0f)
        if (sweep.value < 1f) sweep.animateTo(if (pressed) .44f else 1f, tween(if (pressed) 145 else 245))
    }
    return drawWithCache {
        val highlight = Brush.radialGradient(listOf(Color.White.copy(.32f), Color.Transparent),
            Offset.Zero, size.width * .72f + 1f)
        onDrawWithContent {
            drawContent()
            val t = sweep.value
            if (t < 1f) translate((t * 1.6f - .24f) * size.width, size.height * .08f) {
                drawCircle(highlight, size.width * .72f, Offset.Zero, alpha = 1f - t)
            }
        }
    }
}

@Composable
internal fun GlassMenu(open: Boolean, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(open, dismiss, containerColor = panelTint(), shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Brush.linearGradient(
            listOf(Color.White.copy(.26f), Color.White.copy(.07f), Color.White.copy(.14f)))), content = content)
}
