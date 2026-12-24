package com.tronix.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tronix.app.ui.Muted
import com.tronix.app.ui.Violet
import kotlinx.coroutines.delay

/** Translucent overlay activity for shares from TikTok and other apps. */
class ShareActivity : ComponentActivity() {
    private var sharedInputs by mutableStateOf<List<String>>(emptyList())
    private var attemptIds by mutableStateOf<List<String>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (savedInstanceState == null) {
            val inputs = extractSharedInputs(intent)
            if (inputs.isEmpty()) {
                finish()
                return
            }
            sharedInputs = inputs
            attemptIds = inputs.map { (application as Tronix).imports.enqueue(it) }
        }
        setContent {
            val app = application as Tronix
            val dao = app.db.library()
            val history by remember(dao) { dao.history() }.collectAsState(emptyList())
            val sounds by remember(dao) { dao.sounds() }.collectAsState(emptyList())
            val active by app.imports.active.collectAsState()
            ShareOverlayCard(
                attemptIds = attemptIds,
                history = history,
                sounds = sounds,
                active = active,
                onRetry = {
                    if (sharedInputs.any { it.startsWith("content:") }) {
                        startActivity(Intent(this, MainActivity::class.java).putExtra("choose_again", true))
                        closeOverlay()
                    } else if (sharedInputs.isNotEmpty()) {
                        attemptIds = sharedInputs.map { app.imports.enqueue(it) }
                    }
                },
                onDismiss = ::closeOverlay,
            )
        }
    }

    private fun closeOverlay() {
        finish()
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, android.R.anim.fade_out)
        } else {
            overridePendingTransition(0, android.R.anim.fade_out)
        }
    }
}

private enum class ShareStage { Saving, Saved, Failed }

@Composable
private fun ShareOverlayCard(
    attemptIds: List<String>,
    history: List<com.tronix.app.data.Attempt>,
    sounds: List<com.tronix.app.data.Sound>,
    active: com.tronix.app.media.ImportState?,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tracked = remember(attemptIds, history) {
        val ids = attemptIds.toSet()
        history.filter { it.id in ids }
    }
    val allRecorded = attemptIds.isNotEmpty() && tracked.size == attemptIds.size
    val anyPending = !allRecorded || tracked.any { it.status in listOf("Queued", "Importing") }
    val failed = allRecorded && tracked.any { it.status in listOf("Failed", "Cancelled") }
    val stage = when {
        anyPending -> ShareStage.Saving
        failed -> ShareStage.Failed
        else -> ShareStage.Saved
    }
    val completedSound = remember(tracked, sounds) {
        val firstSoundId = tracked.firstNotNullOfOrNull { it.soundId }
        firstSoundId?.let { id -> sounds.find { it.id == id } }
    }
    val allDuplicates = allRecorded && tracked.all { it.status == "Duplicate" }
    val errorDetail = remember(tracked) {
        tracked.firstOrNull { it.status in listOf("Failed", "Cancelled") }?.detail.orEmpty()
    }

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val cardScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.92f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f),
        label = "Share card scale",
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(180),
        label = "Share card alpha",
    )

    LaunchedEffect(stage) {
        if (stage == ShareStage.Saved) {
            delay(1550)
            onDismiss()
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Violet,
            surface = Color(0xFF0A0A0D),
            onSurface = Color.White,
        )
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .widthIn(min = 248.dp, max = 320.dp)
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = cardAlpha
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (stage == ShareStage.Saved) onDismiss() },
                    ),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0B0B0E),
                border = BorderStroke(Dp.Hairline, Color.White.copy(alpha = 0.14f)),
                tonalElevation = 8.dp,
                shadowElevation = 20.dp,
            ) {
                AnimatedContent(
                    targetState = stage,
                    transitionSpec = {
                        (fadeIn(tween(200)) + scaleIn(initialScale = 0.94f, animationSpec = tween(200)))
                            .togetherWith(fadeOut(tween(140)))
                    },
                    label = "Share stage",
                ) { current ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        when (current) {
                            ShareStage.Saving -> {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.8.dp,
                                    modifier = Modifier.size(32.dp),
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    if (attemptIds.size > 1) "Saving ${attemptIds.size} sounds to Sonicove..."
                                    else "Saving to Sonicove...",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                )
                                val subtitle = active?.title?.takeIf { it.isNotBlank() }
                                    ?: active?.stage?.takeIf { it != "Queued" }
                                if (subtitle != null) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        subtitle,
                                        color = Muted,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                            ShareStage.Saved -> {
                                Box(
                                    Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color.White),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = "Saved",
                                        tint = Color(0xFF0B0B0E),
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    if (allDuplicates) "Already saved" else "Saved ✓",
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                                val detail = when {
                                    attemptIds.size > 1 -> "${tracked.size} sounds in library"
                                    completedSound != null -> listOfNotNull(
                                        completedSound.title.takeIf { it.isNotBlank() },
                                        completedSound.artist.takeIf { it.isNotBlank() }
                                            ?: completedSound.source.takeIf { it.isNotBlank() },
                                    ).joinToString(" · ")
                                    else -> tracked.firstOrNull()?.detail.orEmpty()
                                }
                                if (detail.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        detail,
                                        color = Muted,
                                        fontSize = 14.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                            ShareStage.Failed -> {
                                Box(
                                    Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF391D22)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Failed",
                                        tint = Color(0xFFFFB5AF),
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    "Could not save",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                                if (errorDetail.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        errorDetail,
                                        color = Muted,
                                        fontSize = 13.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = onRetry) { Text(if (tracked.any { it.input.startsWith("content:") }) "Choose again" else "Retry") }
                                    TextButton(onClick = onDismiss) { Text("Close") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
