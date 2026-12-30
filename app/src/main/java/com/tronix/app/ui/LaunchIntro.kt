package com.tronix.app.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tronix.app.R
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun LaunchIntro(ready: Boolean, reduced: Boolean, finish: () -> Unit) {
    val loaded by rememberUpdatedState(ready)
    val rise = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(reduced) {
        // Keep the initial empty library and default theme behind the launch surface.
        // Overlap the lift with library loading. A slow query can extend the hold, never the lift.
        if (reduced || !ValueAnimator.areAnimatorsEnabled()) {
            withTimeoutOrNull(900) { snapshotFlow { loaded }.first { it } }
        }
        if (!reduced && ValueAnimator.areAnimatorsEnabled()) {
            rise.animateTo(1f, tween(510, easing = FastOutSlowInEasing))
            withTimeoutOrNull(500) { snapshotFlow { loaded }.first { it } }
            fade.animateTo(0f, tween(290, delayMillis = 105, easing = FastOutSlowInEasing))
        }
        finish()
    }
    Box(Modifier.fillMaxSize().zIndex(100f)
        .graphicsLayer { alpha = fade.value }
        .background(Color(0xFF0B0B0F))
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(320.dp).graphicsLayer {
            alpha = rise.value
            scaleX = .55f + rise.value * .45f
            scaleY = scaleX
        }.background(Brush.radialGradient(listOf(Color(0x3837CEFF), Color(0x198675FA), Color.Transparent))))
        // Match the 288dp unbacked Android splash icon exactly at the handoff.
        Image(painterResource(R.drawable.launch_wave), null, Modifier.size(288.dp).graphicsLayer {
            translationY = -24.dp.toPx() * rise.value
            scaleX = 1f + .16f * rise.value
            scaleY = scaleX
        })
        Text("Sonicove", color = Color.White, fontFamily = TronixHeadlineFont,
            fontWeight = FontWeight.Bold, fontSize = 29.sp,
            modifier = Modifier.graphicsLayer {
                alpha = ((rise.value - .2f) / .8f).coerceIn(0f, 1f)
                translationY = (56f - 17f * rise.value).dp.toPx()
            })
    }
}
