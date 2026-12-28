package com.tronix.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.*
import androidx.compose.ui.input.nestedscroll.*
import kotlin.math.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.media3.session.MediaController
import com.tronix.app.data.Sound
import kotlinx.coroutines.delay

private val FloatingMargin = 14.dp
private val MiniCover = 42.dp
private val PlayerHeader = 56.dp
private val ArtworkTop = PlayerHeader + 22.dp

private val tabs = listOf(
    "Home" to Icons.Rounded.Home,
    "Library" to Icons.Rounded.LibraryMusic,
    "Playlists" to Icons.AutoMirrored.Rounded.QueueMusic,
    "Settings" to Icons.Rounded.Tune,
)

internal fun hasFloatingNavigation(page: String) = tabs.any { it.first == page }

@Composable
internal fun PlayerChrome(
    page: String,
    basePage: String,
    collapseToMini: Boolean,
    sound: Sound?,
    artwork: PlayerArtwork?,
    player: MediaController?,
    playing: Boolean,
    revision: Int,
    loopTotal: Int,
    loopRemaining: Int,
    accent: Color,
    background: Color,
    motion: Boolean,
    prefs: TronixPrefs,
    open: () -> Unit,
    close: () -> Unit,
    navigate: (String) -> Unit,
    search: () -> Unit,
    searching: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    exitSearch: () -> Unit,
    toggle: () -> Unit,
    like: () -> Unit,
    edit: () -> Unit,
    share: () -> Unit,
    onSetLoop: (Int) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tick = rememberTick()
    val glass = prefs.glass
    val expanded = page == "Player"
    val glowStrength = prefs.glowLevel * glass.tint
    var direction by remember { mutableIntStateOf(1) }
    val miniDrag = remember(sound?.id, expanded) { mutableFloatStateOf(0f) }
    val swipeOffset = animateFloatAsState(if (motion) miniDrag.floatValue else 0f,
        if (motion) spring(dampingRatio = .82f, stiffness = 640f) else snap(), label = "Track swipe")
    val breathe = if (expanded && motion && playing) rememberInfiniteTransition(label = "Artwork")
        .animateFloat(1f, 1.023f, infiniteRepeatable(tween(3300, easing = FastOutSlowInEasing),
            RepeatMode.Reverse), label = "Artwork breath") else null
    val spacing = prefs.density
    val target = if (expanded) 1f else 0f
    val expansion = remember { Animatable(target) }
    val scroll = rememberScrollState()
    val nav = hasFloatingNavigation(basePage)
    val mini = sound != null && basePage != "Editor"
    val latestClose by rememberUpdatedState(close)
    val bottomGap = spacing.gap.dp
    val fontScale = LocalDensity.current.fontScale
    val miniHeight = maxOf(spacing.miniHeight.dp, (38f * fontScale + 16f).dp)
    val navHeight = spacing.navHeight.dp
    val miniAppear by animateFloatAsState(
        targetValue = if (mini || expanded) 1f else 0f,
        animationSpec = if (motion) spring(dampingRatio = .86f, stiffness = 400f) else snap(),
        label = "Mini-player appearance",
    )

    // Smooth live elapsed position & progress for the floating mini-player.
    var miniProgress by remember(sound?.id, player) { mutableFloatStateOf(0f) }
    var miniPosition by remember(sound?.id, player) { mutableLongStateOf(0L) }
    LaunchedEffect(sound?.id, player, playing, revision, expanded) {
        if (sound != null && player != null && !expanded) {
            val dur = sound.duration.coerceAtLeast(1L).toFloat()
            do {
                miniPosition = player.currentPosition.coerceAtLeast(0L)
                miniProgress = (miniPosition / dur).coerceIn(0f, 1f)
                if (playing) delay(350)
            } while (playing)
        }
    }

    Box(Modifier.fillMaxSize().background(background)) {
        if (prefs.ambientGlow && !prefs.amoled)
            AmbientLight(accent, glowStrength, prefs.drift && motion && !expanded, prefs.glowPeriod, playing)

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().clipToBounds()) {
            val width = maxWidth
            val height = maxHeight
            // Leave space for two title lines, transport and dock even at larger type sizes.
            val controlsHeight = 390.dp + (96f * fontScale).dp
            val cover = minOf(width - 68.dp, height - controlsHeight, 350.dp).coerceAtLeast(80.dp)
            val miniBottom = (height - bottomGap - if (nav) navHeight + bottomGap else 0.dp)
                .coerceAtLeast(0.dp)
            val miniTop = (miniBottom - miniHeight).coerceAtLeast(0.dp)
            val density = LocalDensity.current
            val travel = with(density) { miniTop.toPx().coerceAtLeast(1f) }
            val dismissDistance = with(density) { 104.dp.toPx() }.coerceAtMost(travel * .42f)
            var drag by remember { mutableStateOf<Float?>(null) }
            var dragging by remember { mutableStateOf(false) }
            val morph = motion && (expanded || collapseToMini) && mini
            LaunchedEffect(expanded, morph, dragging) {
                if (!expanded || !dragging) {
                    drag?.let { expansion.snapTo(1f - it / travel) }
                    drag = null
                    dragging = false
                    if (morph) expansion.animateTo(
                        target,
                        spring(dampingRatio = .92f, stiffness = 330f, visibilityThreshold = .002f),
                    )
                    else expansion.snapTo(target)
                }
            }
            // When scrolled all the way up, let the pane follow a downward pull as well as
            // a header drag. Keep controls mounted until release so the scroll isn't cancelled.
            var bodyPull by remember(expanded, travel) { mutableFloatStateOf(0f) }
            val follow by animateFloatAsState(if (morph) bodyPull else 0f,
                if (morph) spring(dampingRatio = .92f, stiffness = 720f) else snap(), label = "Player pull")
            val progress = if (morph) (drag?.let { 1f - it / travel }
                ?: (expansion.value - follow.coerceAtMost(.13f))).coerceIn(0f, 1f) else target
            val showPlayer = expanded || progress > 0f
            LaunchedEffect(showPlayer) { if (!showPlayer) scroll.scrollTo(0) }

            val paneTop = lerp(miniTop, 0.dp, progress)
            val paneBottom = lerp(miniBottom, height, progress)
            val inset = lerp(FloatingMargin, 0.dp, progress)
            val radius = lerp(26.dp, 0.dp, progress)
            val controls = ((progress - .30f) / .70f).coerceIn(0f, 1f)
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val miniCoverX = if (rtl) width - FloatingMargin - 10.dp - MiniCover else FloatingMargin + 10.dp
            val scrollOffset = with(density) { scroll.value.toDp() }
            val miniOffsetPx = with(density) { (22.dp * (1f - miniAppear)).toPx() }
            val artworkPauseScale by animateFloatAsState(
                targetValue = if (!motion || !expanded || playing || progress < .92f) 1f else .95f,
                animationSpec = if (motion) spring(dampingRatio = .78f, stiffness = 320f) else snap(),
                label = "Artwork playback scale",
            )

            Column(
                Modifier.fillMaxSize().graphicsLayer { alpha = (1f - progress * 1.6f).coerceAtLeast(0f) }
                    .then(if (expanded) Modifier.clearAndSetSemantics {} else Modifier),
            ) {
                content()
                if (mini || nav) {
                    // Scrolling rows fade out before this gap, never into the player's top edge.
                    val reserved = bottomGap +
                        (if (mini) miniHeight + 10.dp else 0.dp) +
                        (if (mini && nav) bottomGap else 0.dp) +
                        (if (nav) navHeight else 0.dp)
                    Spacer(Modifier.height(reserved))
                }
            }

            // Frosted glass surface shared between mini-player and expanded Now Playing.
            if (mini || showPlayer) {
                GlassSurface(
                    Modifier.offset(y = paneTop).padding(horizontal = inset).fillMaxWidth()
                        .height((paneBottom - paneTop).coerceAtLeast(0.dp))
                        .graphicsLayer {
                            if (!expanded && progress == 0f) {
                                alpha = miniAppear
                                translationY = miniOffsetPx
                            }
                        },
                    radius,
                    accent,
                    background,
                    playerSurface = true,
                    expansion = progress,
                    playing = playing,
                )
            }

            if (showPlayer) {
                Box(Modifier.matchParentSize().blockTouches())
                val controlsEnabled = expanded && !dragging && progress >= .84f
                val pullDown = remember(scroll, dismissDistance, travel, expanded) {
                    object : NestedScrollConnection {
                        var pulled = 0f
                        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                            if (source == NestedScrollSource.UserInput && scroll.value == 0) {
                                pulled = (pulled + available.y).coerceAtLeast(0f)
                                bodyPull = pulled / travel
                                if (pulled > dismissDistance) {
                                    pulled = 0f
                                    bodyPull = 0f
                                    latestClose()
                                }
                                if (available.y > 0f) return Offset(0f, available.y)
                            } else {
                                pulled = 0f
                                bodyPull = 0f
                            }
                            return Offset.Zero
                        }
                        override suspend fun onPreFling(available: Velocity): Velocity {
                            pulled = 0f
                            bodyPull = 0f
                            return Velocity.Zero
                        }
                    }
                }
                LaunchedEffect(scroll, expanded) {
                    snapshotFlow { scroll.isScrollInProgress }.collect { scrolling ->
                        if (!scrolling) bodyPull = 0f
                    }
                }
                Column(
                    Modifier.fillMaxSize().nestedScroll(pullDown)
                        .pointerInput(controlsEnabled, player) {
                            if (controlsEnabled) run {
                                var dx = 0f
                                val threshold = 54.dp.toPx()
                                detectHorizontalDragGestures(onDragStart = { dx = 0f },
                                    onDragCancel = { miniDrag.floatValue = 0f },
                                    onDragEnd = {
                                        miniDrag.floatValue = 0f
                                        if (abs(dx) > threshold) {
                                            direction = if (dx < 0) 1 else -1
                                            if (dx < 0) player?.seekToNextMediaItem()
                                            else player?.seekToPreviousMediaItem()
                                        }
                                    }) { _, amount ->
                                    if (abs(dx) <= threshold && abs(dx + amount) > threshold) tick()
                                    dx += amount
                                    miniDrag.floatValue = dx.coerceIn(-threshold * 2, threshold * 2) * .53f
                                }
                            }
                        }
                        .then(if (controlsEnabled) Modifier else Modifier.clearAndSetSemantics {})
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            alpha = controls
                            val contentScale = lerp(.96f, 1f, controls)
                            scaleX = contentScale
                            scaleY = contentScale
                            translationY = paneTop.toPx() * .16f
                        },
                ) {
                    Spacer(Modifier.height(PlayerHeader))
                    PlayerPage(
                        sound, player, playing, revision, loopTotal, loopRemaining,
                        scroll, cover, motion, controlsEnabled, prefs, swipeOffset, direction,
                        toggle, like, edit, share, onSetLoop,
                    )
                }
                if (expanded && !controlsEnabled) {
                    Box(Modifier.matchParentSize().padding(top = PlayerHeader).blockTouches())
                }
                val inactive = if (!expanded) Modifier.clearAndSetSemantics {} else Modifier
                val swipe = if (expanded) Modifier.pointerInput(travel, dismissDistance) {
                    var start = 0f
                    var distance = 0f
                    detectVerticalDragGestures(
                        onDragStart = {
                            start = (1f - expansion.value.coerceIn(0f, 1f)) * travel
                            distance = start
                            dragging = true
                            drag = distance
                        },
                        onVerticalDrag = { _, amount ->
                            distance = (distance + amount).coerceIn(0f, travel)
                            drag = distance
                        },
                        onDragEnd = {
                            if (distance - start >= dismissDistance) latestClose()
                            dragging = false
                        },
                        onDragCancel = { dragging = false },
                    )
                } else Modifier
                Row(
                    Modifier.fillMaxWidth().offset(y = paneTop).height(PlayerHeader)
                        .padding(horizontal = 14.dp).then(inactive)
                        .graphicsLayer { alpha = ((progress - .12f) / .55f).coerceIn(0f, 1f) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = close, enabled = expanded) {
                        Box(
                            Modifier.size(38.dp)
                                .background(Color.White.copy(alpha = .08f), CircleShape)
                                .border(Dp.Hairline, Color.White.copy(alpha = .12f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, "Collapse Now Playing", Modifier.size(22.dp))
                        }
                    }
                    Box(
                        Modifier.weight(1f).fillMaxHeight().then(swipe),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                                .size(width = 32.dp, height = 3.dp)
                                .background(Color.White.copy(alpha = .28f), CircleShape)
                        )
                        Label("NOW PLAYING", Color.White.copy(alpha = .82f))
                    }
                    IconButton(onClick = { navigate("Queue") }, enabled = expanded) {
                        Box(
                            Modifier.size(38.dp)
                                .background(Color.White.copy(alpha = .08f), CircleShape)
                                .border(Dp.Hairline, Color.White.copy(alpha = .12f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Open queue", Modifier.size(20.dp))
                        }
                    }
                }
                if (!expanded) Box(Modifier.matchParentSize().blockTouches())
            }

            // An alpha-zero mini-player still hit-tests over the full-size transport.
            // Remove the floating controls before Now Playing accepts taps.
            if ((mini || nav) && progress < .84f) {
                val enableFloating = !expanded && progress < .48f
                Box(Modifier.matchParentSize().zIndex(if (expanded) 0f else 1f).then(
                    if (enableFloating) Modifier else Modifier.clearAndSetSemantics {}
                )) {
                    if (nav) {
                        FloatingNavigation(
                            basePage, accent, background, motion, navHeight, enableFloating, navigate, search,
                            searching, query, onQuery, exitSearch,
                            Modifier.align(Alignment.BottomCenter).padding(
                                start = FloatingMargin, end = FloatingMargin, bottom = bottomGap,
                            ).graphicsLayer {
                                alpha = 1f - progress
                                translationY = with(density) { (18.dp * progress).toPx() }
                                val navScale = lerp(1f, .96f, progress)
                                scaleX = navScale
                                scaleY = navScale
                            },
                        )
                    }
                    if (mini) {
                        Box(
                            Modifier.offset(y = miniTop).padding(horizontal = FloatingMargin)
                                .fillMaxWidth().height(miniHeight).clip(RoundedCornerShape(26.dp))
                                .graphicsLayer {
                                    alpha = ((1f - progress * 2f).coerceAtLeast(0f)) * miniAppear
                                    if (!expanded && progress == 0f) {
                                        translationY = miniOffsetPx
                                    }
                                },
                        ) {
                            key(sound.id) {
                                ProgressLight(miniProgress.coerceIn(0f, 1f), accent,
                                    Modifier.align(Alignment.BottomStart).padding(horizontal = 18.dp).fillMaxWidth(), motion)
                            }
                            Row(
                                Modifier.fillMaxSize().pointerInput(enableFloating, player, miniDrag) {
                                    if (enableFloating) {
                                        var delta = Offset.Zero
                                        detectDragGestures(onDragStart = { delta = Offset.Zero },
                                            onDragCancel = { miniDrag.floatValue = 0f }, onDragEnd = {
                                            miniDrag.floatValue = 0f
                                            if (abs(delta.y) > abs(delta.x)) {
                                                if (delta.y < -32.dp.toPx()) open()
                                            } else if (abs(delta.x) > 42.dp.toPx()) {
                                                direction = if (delta.x < 0) 1 else -1
                                                if (delta.x < 0) player?.seekToNextMediaItem()
                                                else player?.seekToPreviousMediaItem()
                                            }
                                        }) { _, change ->
                                            if (abs(delta.x) <= 42.dp.toPx() &&
                                                abs(delta.x + change.x) > 42.dp.toPx() && abs(delta.x) > abs(delta.y)) tick()
                                            delta += change
                                            if (abs(delta.x) > abs(delta.y))
                                                miniDrag.floatValue = delta.x.coerceIn(-84.dp.toPx(), 84.dp.toPx()) * .55f
                                        }
                                    }
                                },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    Modifier.weight(1f).fillMaxHeight()
                                        .then(
                                            if (enableFloating) Modifier
                                                .semantics { contentDescription = "Open Now Playing" }
                                                .clickable(role = Role.Button, onClick = open)
                                            else Modifier,
                                        )
                                        .padding(start = 10.dp, end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Spacer(Modifier.size(MiniCover))
                                    TrackTransition(sound, swipeOffset, direction,
                                        Modifier.weight(1f).padding(start = 11.dp).clipToBounds(), motion
                                    ) { (title, artist) ->
                                        Column(Modifier.fillMaxWidth()) {
                                            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                                                lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (playing && width >= 340.dp) {
                                                    PlayingBars(accent, motion && !expanded)
                                                    Spacer(Modifier.width(5.dp))
                                                }
                                                Text(artist, Modifier.weight(1f, fill = false), color = Color.White.copy(.78f),
                                                    fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis)
                                                if (width >= 350.dp) Text("  ·  " + time(miniPosition),
                                                    color = Color.White.copy(.68f), fontSize = 12.sp, lineHeight = 16.sp,
                                                    maxLines = 1)
                                            }
                                        }
                                    }
                                }
                                if (enableFloating) {
                                    PlayPauseButton(playing, motion, toggle)
                                    IconButton(
                                        onClick = { direction = 1; player?.seekToNext() },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(22.dp))
                                    }
                                } else {
                                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                            }
                        }
                    }
                }
            }

            if (sound != null && (mini || showPlayer)) {
                val clipTop = minOf(PlayerHeader * progress, miniTop)
                val x = lerp(miniCoverX, (width - cover) / 2, progress)
                val y = lerp(miniTop + (miniHeight - MiniCover) / 2, ArtworkTop - scrollOffset, progress)
                val size = lerp(MiniCover, cover, progress)
                val cornerRadius = lerp(prefs.coverStyle.miniRadius.dp, prefs.coverStyle.playerRadius.dp, progress)
                Box(Modifier.fillMaxSize().zIndex(2f).padding(top = clipTop).clipToBounds()) {
                    ArtworkImage(
                        artwork?.image,
                        cornerRadius,
                        Modifier.absoluteOffset(x = x, y = y - clipTop).size(size)
                            .graphicsLayer {
                                if (!expanded && progress == 0f) {
                                    alpha = miniAppear
                                    translationY = miniOffsetPx
                                }
                                val scale = artworkPauseScale * lerp(1f, breathe?.value ?: 1f, progress)
                                scaleX = scale
                                scaleY = scale
                                translationX = swipeOffset.value
                                if (prefs.ambientGlow && !prefs.amoled && progress > 0f) {
                                    shadowElevation = 24.dp.toPx() * progress
                                    shape = RoundedCornerShape(cornerRadius)
                                    ambientShadowColor = accent
                                    spotShadowColor = accent
                                }
                            },
                    )
                }
            }
        }
    }
}

private fun Modifier.blockTouches() = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent()
    }
}

@Composable
internal fun GlassSurface(
    modifier: Modifier,
    radius: Dp,
    tint: Color,
    background: Color,
    playerSurface: Boolean = false,
    expansion: Float = 0f,
    playing: Boolean = false,
    motion: Boolean = LocalMotion.current,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val prefs = LocalAppearance.current
    val intensity = prefs.glass
    val art = if (playerSurface) LocalArtwork.current?.backdrop else null
    val companion = LocalCompanionColor.current
    val detail = LocalDetailColor.current
    val frost by animateFloatAsState(if (prefs.glassStyle == GlassStyle.Frosted) 1f else 0f,
        if (motion) tween(300) else snap(), label = "Glass finish")
    val shape = RoundedCornerShape(radius)
    val clear = prefs.transparency
    val glow = prefs.ambientGlow && !prefs.amoled
    val strength = intensity.tint * prefs.glowLevel
    val reflection = (1f - expansion) * (1f - .75f * frost)
    val border = Brush.linearGradient(listOf(
        Color.White.copy(.38f * reflection), companion.copy(.09f * reflection),
        Color.White.copy(.05f * reflection), tint.copy(.32f * reflection)))
    val base = lerp(background, PanelGlass, .76f - expansion * .47f)
    // Only the material changes opacity. Artwork, controls and labels stay fully opaque.
    Box(modifier.clip(shape).border(1.dp, border, shape)
        .background(base.copy(alpha = 1f - clear * (.82f - .38f * frost)))) {
        if (playerSurface) {
            Crossfade(art, Modifier.matchParentSize(),
                animationSpec = if (motion) tween(400) else snap(), label = "Glass backdrop") { backdrop ->
                if (backdrop != null) Image(backdrop, null,
                    Modifier.fillMaxSize().graphicsLayer {
                        alpha = (clear * (.40f - frost * .24f) * intensity.backdrop).coerceAtMost(.46f)
                    }, contentScale = ContentScale.Crop)
            }
        }
        Box(Modifier.matchParentSize().drawWithCache {
            val sheen = Brush.verticalGradient(listOf(
                Color.White.copy(.105f * reflection + .085f * frost),
                Color.White.copy(.018f + .06f * frost), Color.White.copy(.04f * reflection + .055f * frost)))
            val r = size.width.coerceAtLeast(1f) * (.52f + frost * .20f)
            fun light(color: Color, x: Float, y: Float) = Brush.radialGradient(
                listOf(color, color.copy(0f)), Offset(size.width * x, size.height * y), r)
            val left = light(companion, .09f, .47f)
            val top = light(tint, .52f, -.1f)
            val right = light(detail, .96f, .96f)
            val power = (if (playerSurface) .34f else .145f) * strength.coerceAtMost(1.45f) * (1f - .4f * frost)
            onDrawBehind {
                if (glow) {
                    drawRect(left, alpha = power)
                    drawRect(top, alpha = power * .93f)
                    drawRect(right, alpha = power * .48f)
                }
                drawRect(sheen)
            }
        })
        if (playerSurface && glow && motion && prefs.drift) {
            Box(Modifier.matchParentSize()) {
                AmbientLight(tint, strength * (.55f + expansion * .37f), true, prefs.glowPeriod, playing)
            }
        }
        // Keep text readable even with pale covers, vivid light and maximum transparency.
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
            background.copy(.07f + .10f * clear), background.copy(.23f + .34f * expansion)))))
        content()
    }
}

@Composable
internal fun TrackTransition(
    sound: Sound, offset: State<Float>, direction: Int, modifier: Modifier, motion: Boolean,
    showSource: Boolean = false,
    content: @Composable (Pair<String, String>) -> Unit,
) {
    val subtitle = if (showSource) listOf(sound.artist, sound.source).filter(String::isNotBlank).distinct()
        .joinToString(" · ") else sound.artist.ifBlank { sound.source }
    AnimatedContent(
        targetState = sound.title to subtitle,
        modifier = modifier.graphicsLayer { translationX = offset.value },
        transitionSpec = {
            if (motion) (slideInHorizontally(tween(350)) { direction * it / 4 } + fadeIn(tween(240, 60)))
                .togetherWith(slideOutHorizontally(tween(210)) { -direction * it / 4 } + fadeOut(tween(150)))
            else androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
        },
        label = "Track details",
    ) { content(it) }
}

@Composable
private fun FloatingNavigation(
    page: String,
    accent: Color,
    background: Color,
    motion: Boolean,
    navHeight: Dp,
    enabled: Boolean,
    navigate: (String) -> Unit,
    search: () -> Unit,
    searching: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    exitSearch: () -> Unit,
    modifier: Modifier,
) {
    val tick = rememberTick()
    val reveal by animateFloatAsState(if (searching) 1f else 0f,
        if (motion) tween(315, easing = FastOutSlowInEasing) else snap(), label = "Search expansion")
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    BoxWithConstraints(modifier.fillMaxWidth().height(navHeight), contentAlignment = Alignment.CenterEnd) {
        val available = maxWidth
        if (reveal < 1f) {
        val tabsEnabled = enabled && !searching && reveal < .1f
        GlassSurface(
            Modifier.align(Alignment.CenterStart).width(available - navHeight - 10.dp).fillMaxHeight()
                .graphicsLayer {
                    alpha = (1f - reveal * 2f).coerceAtLeast(0f)
                    scaleX = 1f - reveal * .16f
                    scaleY = scaleX
                }.then(if (tabsEnabled) Modifier else Modifier.clearAndSetSemantics {}),
            navHeight / 2,
            accent,
            background,
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxWidth < 258.dp || LocalDensity.current.fontScale > 1.1f
            val selected = tabs.indexOfFirst { it.first == page }.coerceAtLeast(0)
            val extra = if (compact) .68f else 1.2f
            val unit = (maxWidth - 8.dp) / (tabs.size + extra)
            val indicator by animateFloatAsState(selected.toFloat(),
                if (motion) spring(dampingRatio = .69f, stiffness = 310f) else snap(), label = "Tab position")
            Box(Modifier.align(Alignment.CenterStart).offset { IntOffset((4.dp + unit * indicator).roundToPx(), 0) }
                .width(unit * (1f + extra)).height(48.dp)
                .graphicsLayer {
                    val stretch = abs(indicator - selected).coerceAtMost(1f)
                    scaleX = 1f + .14f * stretch
                    scaleY = 1f - .09f * stretch
                }
                .background(Brush.verticalGradient(listOf(accent.copy(.36f), accent.copy(.17f))), CircleShape)
                .border(Dp.Hairline, Brush.linearGradient(listOf(Color.White.copy(.5f),
                    accent.copy(.12f), accent.copy(.54f))), CircleShape))
            Row(
                Modifier.fillMaxSize().padding(horizontal = 4.dp).selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                tabs.forEach { (label, icon) ->
                    val active = page == label
                    val weight by animateFloatAsState(if (active) 1f + extra else 1f,
                        if (motion) tween(260) else snap(), label = "Tab width")
                    val contentColor by animateColorAsState(
                        if (active) accent else Color.White.copy(alpha = .68f),
                        if (motion) tween(180) else snap(),
                        label = "Tab content",
                    )
                    val iconScale by animateFloatAsState(
                        if (active && motion) 1.08f else 1f,
                        if (motion) spring(dampingRatio = .7f, stiffness = 480f) else snap(),
                        label = "Tab icon scale",
                    )
                    Row(
                        Modifier.weight(weight).heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .then(
                                if (tabsEnabled) Modifier.selectable(
                                    selected = active,
                                    role = Role.Tab,
                                    onClick = { if (!active) tick(); navigate(label) },
                                ) else Modifier
                            )
                            .semantics { contentDescription = label }
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                icon,
                                null,
                                Modifier.size(21.dp).graphicsLayer {
                                    translationY = (1f - iconScale) * 20.dp.toPx()
                                    rotationZ = (iconScale - 1f) * if (active) 0f else 60f
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                                tint = contentColor,
                            )
                            if (active && compact) {
                                Text(label, color = contentColor, fontSize = 10.sp, lineHeight = 13.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        AnimatedVisibility(visible = active && !compact,
                            enter = if (motion) fadeIn(tween(160, 90)) else androidx.compose.animation.EnterTransition.None,
                            exit = if (motion) fadeOut(tween(80)) else androidx.compose.animation.ExitTransition.None) {
                            Row {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    label,
                                    color = contentColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
        }
        }
        GlassSurface(
            Modifier.width(lerp(navHeight, available, reveal)).fillMaxHeight(),
            navHeight / 2, accent, background,
        ) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(navHeight).then(
                    if (enabled && !searching) Modifier.clickable(role = Role.Button) { tick(); search() }
                        .semantics { contentDescription = "Quick search" }
                    else Modifier
                ), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(23.dp), tint = if (searching) accent else Color.White)
                }
                if (searching && reveal > .5f && enabled) {
                    LaunchedEffect(Unit) {
                        withFrameNanos { }
                        focus.requestFocus()
                        keyboard?.show()
                    }
                    BasicTextField(
                        value = query, onValueChange = onQuery, singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                        modifier = Modifier.weight(1f).focusRequester(focus)
                            .semantics { contentDescription = "Search sounds" },
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                        decorationBox = { field ->
                            Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) Text("Search sounds", color = Muted, maxLines = 1)
                                field()
                            }
                        },
                    )
                    IconButton(onClick = { keyboard?.hide(); onQuery(""); exitSearch() }) {
                        Icon(Icons.Rounded.Close, "Close search")
                    }
                    Spacer(Modifier.width(6.dp))
                }
            }
        }
    }
}

@Composable
internal fun PlayPauseButton(
    playing: Boolean,
    motion: Boolean,
    toggle: () -> Unit,
    large: Boolean = false,
    ambientGlow: Boolean = true,
) {
    val tick = rememberTick()
    val press = { tick(); toggle() }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val buttonScale by animateFloatAsState(
        if (pressed && motion) .92f else 1f,
        if (motion) spring(dampingRatio = .7f, stiffness = 600f) else snap(),
        label = "Play button press",
    )
    val accent = MaterialTheme.colorScheme.primary
    if (large) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(92.dp)) {
            if (ambientGlow) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = .42f), Color.Transparent),
                        ),
                    )
                }
            }
            Surface(
                onClick = press,
                shape = CircleShape,
                color = accent,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                interactionSource = source,
                modifier = Modifier.size(72.dp).graphicsLayer {
                    scaleX = buttonScale
                    scaleY = buttonScale
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AnimatedPlayPauseIcon(playing, motion, 34.dp)
                }
            }
        }
    } else {
        IconButton(
            press,
            Modifier.size(48.dp).graphicsLayer {
                scaleX = buttonScale
                scaleY = buttonScale
            },
            interactionSource = source,
        ) {
            AnimatedPlayPauseIcon(playing, motion, 24.dp)
        }
    }
}

@Composable
private fun AnimatedPlayPauseIcon(playing: Boolean, motion: Boolean, size: Dp) {
    val morph = animateFloatAsState(if (playing) 1f else 0f,
        if (motion) tween(245, easing = FastOutSlowInEasing) else snap(), label = "Play shape")
    val ink = LocalContentColor.current
    val label = if (playing) "Pause" else "Play"
    Canvas(Modifier.size(size).semantics { contentDescription = label }) {
        val t = morph.value
        val unit = this.size.width / 24f
        fun part(left: Float, right: Float, top: Float, end: Float, target: Float) {
            val x1 = lerp(left, target, t) * unit
            val x2 = lerp(right, target + 3f, t) * unit
            val a = lerp(top, 5f, t) * unit
            val b = lerp(end, 5f, t) * unit
            val path = Path().apply {
                moveTo(x1, a)
                lineTo(x2, b)
                lineTo(x2, 24 * unit - b)
                lineTo(x1, 24 * unit - a)
                close()
            }
            drawPath(path, ink)
            drawPath(path, ink, style = Stroke(1.6f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        part(6.6f, 12.6f, 4.8f, 8.4f, 5.6f)
        part(12.6f, 18.6f, 8.4f, 12f, 15.4f)
    }
}

@Composable
internal fun PressIcon(
    icon: ImageVector,
    label: String,
    source: MutableInteractionSource,
    motion: Boolean,
    size: Dp,
    tint: Color = LocalContentColor.current,
) {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && motion) .87f else 1f, if (motion) spring(stiffness = 650f) else snap(),
        label = "Control press",
    )
    Icon(icon, label, Modifier.size(size).graphicsLayer {
        scaleX = scale
        scaleY = scale
    }, tint)
}
