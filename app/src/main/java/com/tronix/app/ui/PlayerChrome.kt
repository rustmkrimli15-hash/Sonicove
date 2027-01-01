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
import androidx.compose.foundation.basicMarquee
import androidx.compose.ui.graphics.drawscope.translate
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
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

private val MiniCover = 44.dp
private val RingSize = 56.dp
private val RingInset = (RingSize - MiniCover) / 2
private val RingMargin = 11.dp
internal fun miniPlayerHeight(prefs: TronixPrefs, fontScale: Float) =
    maxOf(prefs.density.miniHeight.dp + 12.dp,
        (38f * fontScale + 16f).dp)

private val PlayerHeader = 56.dp
private val ArtworkTop = PlayerHeader + 22.dp

internal fun tabIndex(route: String) = tabs.indexOfFirst { it.first == route }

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
    inlineSearch: Boolean,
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
    val illumination by animateFloatAsState(when (basePage) {
        "Editor" -> .29f
        else -> .78f
    }, if (motion) tween(360) else snap(), label = "Page illumination")
    val glowStrength = prefs.glowLevel * glass.tint * illumination
    var direction by remember { mutableIntStateOf(1) }
    val miniDrag = remember(sound?.id, expanded) { mutableFloatStateOf(0f) }
    val swipeOffset = animateFloatAsState(if (motion) miniDrag.floatValue else 0f,
        if (motion) spring(dampingRatio = .82f, stiffness = 640f) else snap(), label = "Track swipe")
    val breathe = if (expanded && motion && playing) rememberInfiniteTransition(label = "Artwork")
        .animateFloat(1f, 1.014f, infiniteRepeatable(tween(3950, easing = FastOutSlowInEasing),
            RepeatMode.Reverse), label = "Artwork breath") else null
    val floatY = if (expanded && motion && playing) rememberInfiniteTransition(label = "Cover drift")
        .animateFloat(0f, -2.4f, infiniteRepeatable(tween(3500, easing = FastOutSlowInEasing),
            RepeatMode.Reverse), label = "Cover lift") else null
    val spacing = prefs.density
    val target = if (expanded) 1f else 0f
    val expansion = remember { Animatable(target) }
    val scroll = rememberScrollState()
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    // Settings fields need the room between the keyboard and the header.
    val nav = hasFloatingNavigation(basePage) && !inlineSearch && !(typing && basePage == "Settings")
    val miniRequested = sound != null && basePage != "Editor" && basePage != "Queue" && !typing && !searching
    val miniAppear by animateFloatAsState(
        targetValue = if (miniRequested || expanded) 1f else 0f,
        animationSpec = when {
            !motion -> snap()
            searching -> tween(105)
            else -> spring(dampingRatio = .9f, stiffness = 460f)
        }, label = "Mini-player appearance",
    )
    // Quick search retracts the bar before requesting the keyboard. It stays
    // retracted if Back dismisses only the keyboard and the query is still open.
    val exitingSearchBar = searching && !inlineSearch && !typing && miniAppear > 0f
    val mini = miniRequested || (sound != null && exitingSearchBar)
    val latestClose by rememberUpdatedState(close)
    // Run the player page's first composition in pieces before anyone opens it. Its code is
    // still uncompiled after an install, and building it all in the opening frame skips the slide.
    val canPrepare = sound != null && player != null
    var pageStage by remember { mutableIntStateOf(0) }
    val lastTouch = remember { longArrayOf(0L) }
    LaunchedEffect(canPrepare) {
        if (!canPrepare) { pageStage = 0; return@LaunchedEffect }
        delay(PREPARE_DELAY)
        while (pageStage < PLAYER_STAGES) {
            while (android.os.SystemClock.uptimeMillis() - lastTouch[0] < PREPARE_QUIET) delay(100)
            pageStage++
            withFrameNanos { }
            delay(50)
        }
    }
    val bottomGap = spacing.gap.dp
    val fontScale = LocalDensity.current.fontScale
    val miniHeight = miniPlayerHeight(prefs, fontScale)
    val frosted = prefs.glassStyle == GlassStyle.Frosted
    val navHeight = spacing.navHeight.dp
    val canHide = nav && mini && !searching && !expanded
    var hidden by remember(basePage, canHide) { mutableStateOf(false) }
    val threshold = with(LocalDensity.current) { 10.dp.toPx() }
    val scrollBars = remember(basePage, canHide, threshold) { DockScroll(threshold) { hidden = it } }
    val restoreDock: () -> Unit = remember(scrollBars) { { hidden = false } }
    val hide by animateFloatAsState(if (canHide && hidden) 1f else 0f,
        if (motion) tween(if (frosted) 300 else 260, easing = FastOutSlowInEasing) else snap(), label = "Dock scroll")
    val navShift = (navHeight + bottomGap) * hide
    val overlay = nav && !searching && android.os.Build.VERSION.SDK_INT >= 31
    // Smooth live elapsed position & progress for the floating mini-player.
    var miniProgress by remember(sound?.id, player) { mutableFloatStateOf(0f) }
    LaunchedEffect(sound?.id, player, playing, revision, expanded, mini) {
        if (sound != null && player != null && !expanded && mini) {
            val dur = sound.duration.coerceAtLeast(1L).toFloat()
            do {
                val miniPosition = player.currentPosition.coerceAtLeast(0L)
                miniProgress = (miniPosition / dur).coerceIn(0f, 1f)
                if (playing) delay(200)
            } while (playing)
        }
    }

    Box(Modifier.fillMaxSize().background(background).pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                lastTouch[0] = android.os.SystemClock.uptimeMillis()
            }
        }
    }) {
        if (prefs.ambientGlow && !prefs.amoled)
            AmbientLight(accent, glowStrength, prefs.drift && motion, playing)

        val systemBars = WindowInsets.safeDrawing.asPaddingValues()
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val width = maxWidth
            val height = maxHeight
            // Reserve the transport first. In landscape the action dock sits below the cover.
            val wide = width > height && width >= 560.dp
            val compact = height < 670.dp || width < 350.dp || (fontScale > 1.15f && height < 740.dp)
            val artColumn = if (wide) minOf(width * .44f, width - 310.dp) else width
            val controlsHeight = (if (compact) 310.dp else 379.dp) + (90f * fontScale).dp
            val cover = if (wide) minOf(artColumn - 48.dp, height - 160.dp, 396.dp).coerceAtLeast(60.dp)
                else minOf(width - 56.dp, height - controlsHeight, 392.dp).coerceAtLeast(76.dp)
            val artTop = if (wide) PlayerHeader + ((height - PlayerHeader - 76.dp - cover) / 2).coerceAtLeast(10.dp)
                else if (compact) PlayerHeader + 10.dp else ArtworkTop
            val miniBottom = (height - bottomGap - if (nav) navHeight + bottomGap - navShift else 0.dp)
                .coerceAtLeast(0.dp)
            val miniTop = (miniBottom - miniHeight).coerceAtLeast(0.dp)
            val density = LocalDensity.current
            val travel = with(density) { miniTop.toPx().coerceAtLeast(1f) }
            val dismissDistance = with(density) { 104.dp.toPx() }.coerceAtMost(travel * .42f)
            var drag by remember { mutableStateOf<Float?>(null) }
            var dragging by remember { mutableStateOf(false) }
            val lift = remember(mini, travel) { mutableFloatStateOf(0f) }
            var releaseSpeed by remember { mutableFloatStateOf(0f) }
            var returning by remember { mutableStateOf(false) }
            // Back from a page that covered the player: show it at full size, not from the mini-player.
            val pages = remember { arrayOf(page) }
            val previousPage = remember(page) { pages[0].also { pages[0] = page } }
            val resumed = expanded && (previousPage == "Editor" || previousPage == "Queue")
            var resuming by remember(page) { mutableStateOf(resumed) }
            val enter = remember(page) { Animatable(if (resumed && motion) 0f else 1f) }
            LaunchedEffect(enter) { enter.animateTo(1f, tween(240, easing = FastOutSlowInEasing)) }
            fun enterAlpha() = .4f + .6f * enter.value
            val morph = motion && (expanded || collapseToMini) && mini && !resuming
            LaunchedEffect(expanded, morph, dragging, returning) {
                if (resuming) {
                    expansion.snapTo(1f)
                    resuming = false
                    return@LaunchedEffect
                }
                if ((expanded || returning) && lift.floatValue > 0f) {
                    expansion.snapTo(lift.floatValue)
                    lift.floatValue = 0f
                }
                if (!expanded || !dragging) {
                    drag?.let { expansion.snapTo(1f - it / travel) }
                    drag = null
                    dragging = false
                    val velocity = releaseSpeed
                    releaseSpeed = 0f
                    if (morph || returning) {
                        // Opened before the page was prepared: let its long first frame pass before
                        // the spring's clock starts, or the slide skips ahead by that much.
                        if (expanded && expansion.value < .45f && pageStage < PLAYER_STAGES) repeat(2) { withFrameNanos { } }
                        expansion.animateTo(
                            target,
                            spring(dampingRatio = if (frosted) .96f else .94f, stiffness = if (frosted) 365f else 415f, visibilityThreshold = .001f),
                            initialVelocity = velocity,
                        )
                    } else expansion.snapTo(target)
                    returning = false
                }
            }
            // When scrolled all the way up, let the pane follow a downward pull as well as
            // a header drag. Keep controls mounted until release so the scroll isn't cancelled.
            var bodyPull by remember(expanded, travel) { mutableFloatStateOf(0f) }
            val follow by animateFloatAsState(if (morph && expanded) bodyPull else 0f,
                if (morph && expanded && bodyPull == 0f) spring(dampingRatio = .88f, stiffness = 550f) else snap(), label = "Player pull")
            val progress = when {
                mini && motion && lift.floatValue > 0f -> lift.floatValue
                morph || returning -> (drag?.let { 1f - it / travel }
                    ?: (expansion.value - if (expanded) follow.coerceIn(0f, 1f) else 0f)).coerceIn(0f, 1f)
                else -> target
            }
            // A pull shows the page as it grows. Until it is prepared, wait for the point where it starts to appear.
            val showPlayer = expanded || progress > if (pageStage < PLAYER_STAGES) .10f else 0f
            LaunchedEffect(showPlayer) { if (!showPlayer) scroll.scrollTo(0) }

            val paneTop = lerp(miniTop, 0.dp, progress)
            val paneBottom = lerp(miniBottom, height, progress)
            val inset = lerp(DockMargin, 0.dp, progress)
            val radius = lerp(miniHeight / 2, 0.dp, progress)
            // One reversible timeline, also used while the user holds a partial pull.
            fun phase(start: Float, end: Float): Float {
                val t = ((progress - start) / (end - start)).coerceIn(0f, 1f)
                return t * t * (3f - 2f * t)
            }
            val controls = phase(.34f, .54f)
            val pageAlpha = 1f - phase(.02f, .44f)
            val contentReveal = rememberUpdatedState(controls)
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val artMargin = DockMargin + RingMargin + RingInset
            val miniCoverX = if (rtl) width - artMargin - MiniCover else artMargin
            val scrollOffset = with(density) { scroll.value.toDp() }
            val columnStart = if (rtl && wide) width - artColumn else 0.dp
            val coverX = columnStart + (artColumn - cover) / 2
            val coverY = artTop - if (wide) 0.dp else scrollOffset
            val miniCoverY = miniTop + (miniHeight - MiniCover) / 2
            val animatedSize = lerp(MiniCover, cover, progress)
            // Reach the center early, so the page doesn't unfold from the left edge.
            val across = phase(0f, .43f)
            val animatedX = lerp(miniCoverX + MiniCover / 2, coverX + cover / 2, across) - animatedSize / 2
            val animatedY = lerp(miniCoverY, coverY, progress)
            val miniOffsetPx = with(density) { (22.dp * (1f - miniAppear)).toPx() }
            val artworkPauseScale = animateFloatAsState(
                targetValue = if (!motion || !expanded || playing || progress < .92f) 1f else .95f,
                animationSpec = if (motion) spring(dampingRatio = .86f, stiffness = 450f) else snap(),
                label = "Artwork playback scale",
            )

            val reserved = if (!mini && !nav) 0.dp else bottomGap +
                (if (mini) miniHeight + 10.dp else 0.dp) +
                (if (mini && nav) bottomGap else 0.dp) +
                (if (nav) navHeight - navShift else 0.dp)
            val gestureArea = systemBars.calculateBottomPadding()
            // Leave through the gesture area as well. Stopping above it left a strip that vanished at once.
            val navSlide = navShift + gestureArea * hide + 44.dp * progress
            val navOpacity = (1f - phase(0f, .24f)) * (1f - hide * hide)
            val navTop = height - navHeight - bottomGap + navSlide
            // The page's fade ends at the gesture area. Carry it to the edge of the screen.
            if (overlay) Box(Modifier.align(Alignment.BottomCenter).offset(y = gestureArea)
                .fillMaxWidth().height(gestureArea)
                .graphicsLayer { alpha = pageAlpha }
                .background(prefs.ground.copy(.97f)))
            Column(
                Modifier.fillMaxSize().graphicsLayer { alpha = pageAlpha }
                    .then(if (canHide) Modifier.nestedScroll(scrollBars) else Modifier)
                    .dockBackdrop(overlay && pageAlpha > 0f, miniTop,
                        if (mini && progress < .18f) miniHeight else 0.dp,
                        navTop, if (navOpacity > 0f) navHeight else 0.dp, hide, phase(0f, .18f))
                    .then(if (expanded) Modifier.clearAndSetSemantics {} else Modifier),
            ) {
                // Lists scroll beneath the glass, but the final row can always clear both pills.
                CompositionLocalProvider(LocalRevealDock provides restoreDock,
                    LocalDockInset provides if (overlay) reserved else 0.dp) { content() }
                if (!overlay) Spacer(Modifier.height(reserved.coerceAtLeast(0.dp)))
            }

            // Frosted glass surface shared between mini-player and expanded Now Playing.
            if (mini || showPlayer) {
                GlassSurface(
                    Modifier.offset(y = paneTop - systemBars.calculateTopPadding() * progress)
                        .padding(horizontal = inset).fillMaxWidth().blockTouches()
                        .wrapContentHeight(Alignment.Top, unbounded = true)
                        .height((paneBottom - paneTop + (systemBars.calculateTopPadding() +
                            systemBars.calculateBottomPadding()) * progress).coerceAtLeast(0.dp))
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

            if (showPlayer || (canPrepare && pageStage > 0)) Box(Modifier.fillMaxSize().layout { measurable, constraints ->
                // While closed the page waits past the edge. Its first draw is as slow as its first
                // composition, so it has to be placed, but nothing there can be seen or touched.
                val page = measurable.measure(constraints)
                layout(page.width, page.height) { page.place(if (showPlayer) 0 else page.width * 2, 0) }
            }) {
                Box(Modifier.matchParentSize().blockTouches())
                val controlsEnabled = expanded && !dragging && (progress >= .84f || bodyPull > 0f)
                val pullDown = remember(scroll, dismissDistance, travel, expanded, motion) {
                    object : NestedScrollConnection {
                        // Do not commit a dismissal until release. Reversing the
                        // pull first returns the pane, then scrolls its contents.
                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (source != NestedScrollSource.UserInput || bodyPull <= 0f || available.y >= 0f)
                                return Offset.Zero
                            val consumed = available.y.coerceAtLeast(-bodyPull * travel)
                            bodyPull = (bodyPull + consumed / travel).coerceAtLeast(0f)
                            return Offset(0f, consumed)
                        }
                        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                            if (expanded && source == NestedScrollSource.UserInput && scroll.value == 0 && available.y > 0f) {
                                bodyPull = (bodyPull + available.y / travel).coerceAtMost(1f)
                                return Offset(0f, available.y)
                            }
                            return Offset.Zero
                        }
                        override suspend fun onPreFling(available: Velocity): Velocity {
                            val distance = bodyPull * travel
                            if (distance == 0f) return Velocity.Zero
                            if ((distance > dismissDistance && available.y > -700f * density.density) ||
                                (distance > dismissDistance * .26f && available.y > 920f * density.density)) {
                                if (motion) drag = distance
                                releaseSpeed = -(available.y / travel).coerceIn(0f, 4f)
                                latestClose()
                            }
                            bodyPull = 0f
                            return Velocity(0f, available.y)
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
                                val threshold = 46.dp.toPx()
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
                            alpha = controls * enterAlpha()
                            // Transform about the artwork center, so the frame, title and
                            // transport follow exactly the same path as the shared cover.
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                                (coverX + cover / 2).toPx() / size.width.coerceAtLeast(1f),
                                (coverY + cover / 2).toPx() / size.height.coerceAtLeast(1f),
                            )
                            scaleX = animatedSize / cover
                            scaleY = scaleX
                            translationX = (animatedX - coverX + (animatedSize - cover) / 2 - 18.dp * (1f - enter.value)).toPx()
                            translationY = (animatedY - coverY + (animatedSize - cover) / 2).toPx()
                        },
                ) {
                    Spacer(Modifier.height(PlayerHeader))
                    PlayerPage(
                        sound, player, playing, revision, loopTotal, loopRemaining,
                        scroll, cover, wide, compact, artColumn, artTop - PlayerHeader, contentReveal,
                        motion, controlsEnabled, prefs, swipeOffset, direction, { direction = it },
                        toggle, like, edit, share, onSetLoop,
                        visible = showPlayer, stage = if (showPlayer) PLAYER_STAGES else pageStage,
                    )
                }
                if (expanded && !controlsEnabled) {
                    Box(Modifier.matchParentSize().padding(top = PlayerHeader).blockTouches())
                }
                val inactive = if (!expanded) Modifier.clearAndSetSemantics {} else Modifier
                val swipe = if (expanded) Modifier.pointerInput(travel, dismissDistance) {
                    var start = 0f
                    var distance = 0f
                    val velocity = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = {
                            start = (1f - expansion.value.coerceIn(0f, 1f)) * travel
                            distance = start
                            velocity.resetTracking()
                            dragging = true
                            drag = distance
                        },
                        onVerticalDrag = { change, amount ->
                            distance = (distance + amount).coerceIn(0f, travel)
                            velocity.addPosition(change.uptimeMillis, Offset(0f, distance))
                            drag = distance
                        },
                        onDragEnd = {
                            val speed = velocity.calculateVelocity().y
                            releaseSpeed = (-speed / travel).coerceIn(-4f, 4f)
                            if ((distance - start >= dismissDistance && speed > -700.dp.toPx()) ||
                                (distance - start > 22.dp.toPx() && speed > 920.dp.toPx())) latestClose()
                            dragging = false
                        },
                        onDragCancel = { releaseSpeed = 0f; dragging = false },
                    )
                } else Modifier
                Row(
                    Modifier.fillMaxWidth().offset(y = paneTop).height(PlayerHeader)
                        .padding(horizontal = 14.dp).then(inactive)
                        .graphicsLayer { alpha = phase(.48f, .82f) },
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
            // The mini-player also owns the pull that opens it, so it stays until the finger lifts.
            val pulling = lift.floatValue > 0f
            if ((mini || nav) && (progress < .84f || pulling)) {
                val enableFloating = !expanded && (progress < .48f || pulling)
                Box(Modifier.matchParentSize().zIndex(if (expanded) 0f else 1f).then(
                    if (enableFloating) Modifier else Modifier.clearAndSetSemantics {}
                )) {
                    if (nav && navOpacity > 0f) {
                        FloatingNavigation(
                            basePage, accent, background, motion, navHeight, enableFloating && hide < .4f, navigate, search,
                            searching, query, onQuery, exitSearch,
                            Modifier.align(Alignment.BottomCenter).padding(
                                start = NavMargin, end = NavMargin, bottom = bottomGap,
                            ).graphicsLayer {
                                alpha = navOpacity
                                translationY = navSlide.toPx()
                                val navScale = lerp(1f, .96f, phase(0f, .24f))
                                scaleX = navScale
                                scaleY = navScale
                            },
                        )
                    }
                    if (mini) {
                        Box(
                            Modifier.offset(y = miniTop).padding(horizontal = DockMargin)
                                .fillMaxWidth().height(miniHeight).clip(CircleShape)
                                .graphicsLayer {
                                    alpha = (1f - phase(.04f, .23f)) * miniAppear
                                    translationY = (paneTop - miniTop).toPx() * .45f
                                    translationX = (animatedX - miniCoverX + (animatedSize - MiniCover) / 2).toPx()
                                    if (!expanded && progress == 0f) {
                                        translationY = miniOffsetPx
                                    }
                                },
                        ) {
                            Row(
                                Modifier.fillMaxSize().pointerInput(enableFloating, player, miniDrag) {
                                    if (enableFloating) {
                                        var delta = Offset.Zero
                                        var vertical: Boolean? = null
                                        val speed = androidx.compose.ui.input.pointer.util.VelocityTracker()
                                        detectDragGestures(onDragStart = {
                                            delta = Offset.Zero
                                            vertical = null
                                            speed.resetTracking()
                                        }, onDragCancel = {
                                            miniDrag.floatValue = 0f
                                            returning = lift.floatValue > 0f
                                        }, onDragEnd = {
                                            miniDrag.floatValue = 0f
                                            if (vertical == true) {
                                                val v = -speed.calculateVelocity().y
                                                val projected = -delta.y + v.coerceIn(-2400.dp.toPx(), 2400.dp.toPx()) * .14f
                                                if (delta.y < -14.dp.toPx() && (projected > travel * .32f || v > 780.dp.toPx())) {
                                                    releaseSpeed = (v / travel).coerceIn(0f, 4f)
                                                    open()
                                                } else {
                                                    releaseSpeed = (v / travel).coerceIn(-4f, 0f)
                                                    returning = lift.floatValue > 0f
                                                }
                                            } else if (abs(delta.x) > 42.dp.toPx() ||
                                                (abs(delta.x) > 18.dp.toPx() &&
                                                    speed.calculateVelocity().x * kotlin.math.sign(delta.x) > 850.dp.toPx())) {
                                                direction = if (delta.x < 0) 1 else -1
                                                if (delta.x < 0) player?.seekToNextMediaItem()
                                                else player?.seekToPreviousMediaItem()
                                            }
                                        }) { event, change ->
                                            speed.addPosition(event.uptimeMillis, event.position)
                                            val sideways = delta.x
                                            delta += change
                                            // The first movement decides between opening and changing track.
                                            val up = vertical ?: (abs(delta.y) > abs(delta.x)).also { vertical = it }
                                            if (up) {
                                                if (motion) lift.floatValue = (-delta.y / travel).coerceIn(0f, 1f)
                                            } else {
                                                if (abs(sideways) <= 42.dp.toPx() && abs(delta.x) > 42.dp.toPx()) tick()
                                                miniDrag.floatValue = delta.x.coerceIn(-84.dp.toPx(), 84.dp.toPx()) * .55f
                                            }
                                        }
                                    }
                                },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MiniContent(sound, playing, miniProgress, accent, motion, swipeOffset, direction,
                                    showArtwork = false, onOpen = if (enableFloating && miniRequested) open else null,
                                    toggle = if (enableFloating && miniRequested) toggle else null,
                                    previous = { direction = -1; player?.seekToPrevious() },
                                    next = { direction = 1; player?.seekToNext() })
                            }
                        }
                    }
                }
            }

            // At intermediate sizes the full title would be scaled to a few pixels.
            // Keep a readable caption directly beneath the moving artwork instead.
            if (sound != null && progress > .13f && progress < .44f && !wide) {
                Box(Modifier.fillMaxWidth().offset(y = animatedY + animatedSize + 7.dp)
                    .clearAndSetSemantics {}.graphicsLayer {
                        alpha = phase(.13f, .23f) * (1f - phase(.32f, .43f))
                    }, contentAlignment = Alignment.Center) {
                    Text(sound.title, Modifier.padding(horizontal = 32.dp), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, fontSize = 15.sp,
                        fontFamily = TronixHeadlineFont, fontWeight = FontWeight.Bold)
                }
            }
            if (sound != null && (mini || showPlayer)) {
                val clipTop = minOf(PlayerHeader * progress, miniTop)
                // Measure the cover once. Transform the same texture between the ring and player.
                val cornerRadius = lerp(cover / 2, prefs.coverStyle.playerRadius.dp, progress)
                Box(Modifier.fillMaxSize().zIndex(2f).padding(top = clipTop).clipToBounds()) {
                    ArtworkImage(
                        artwork?.image,
                        cornerRadius,
                        direction = direction,
                        modifier = Modifier.size(cover)
                            .graphicsLayer {
                                alpha = if (!expanded && progress == 0f) miniAppear else enterAlpha()
                                val scale = (animatedSize / cover) * artworkPauseScale.value * lerp(1f, breathe?.value ?: 1f, progress)
                                scaleX = scale
                                scaleY = scale
                                translationX = (animatedX + (animatedSize - cover) / 2 -
                                    (if (rtl) width - cover else 0.dp) - 18.dp * (1f - enter.value)).toPx() +
                                    // In the mini-player only the title slides. The cover belongs to its ring.
                                    swipeOffset.value * progress
                                translationY = (animatedY - clipTop + (animatedSize - cover) / 2).toPx() +
                                    if (!expanded && progress == 0f) miniOffsetPx else 0f
                                translationY += (floatY?.value ?: 0f).dp.toPx() * progress
                                rotationY = progress * (swipeOffset.value / size.width.coerceAtLeast(1f)) * 8f
                                if (prefs.ambientGlow && !prefs.amoled && progress > 0f) {
                                    shadowElevation = 21.dp.toPx() * progress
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

private const val PREPARE_DELAY = 900L
private const val PREPARE_QUIET = 600L

// Only isolate the small title layer when text actually scrolls.
@Composable
private fun Modifier.miniMarquee(available: Dp): Modifier {
    val limit = with(LocalDensity.current) { available.roundToPx() }
    var width by remember { mutableIntStateOf(0) }
    val mask = if (width > limit) Modifier.graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
    }.drawWithCache {
        val edge = (6.dp.toPx() / size.width.coerceAtLeast(1f)).coerceAtMost(.2f)
        val fade = Brush.horizontalGradient(0f to Color.Transparent, edge to Color.Black,
            1f - edge to Color.Black, 1f to Color.Transparent)
        onDrawWithContent {
            drawContent()
            drawRect(fade, blendMode = BlendMode.DstIn)
        }
    } else Modifier
    return then(mask).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1600,
        repeatDelayMillis = 2200, velocity = 24.dp).onSizeChanged { width = it.width }
        .padding(start = 4.dp)
}

@Composable
internal fun RowScope.MiniContent(
    sound: Sound?, playing: Boolean, progress: Float, accent: Color, motion: Boolean,
    swipe: State<Float>, direction: Int, showArtwork: Boolean,
    onOpen: (() -> Unit)? = null, toggle: (() -> Unit)? = null,
    previous: () -> Unit = {}, next: () -> Unit = {},
) {
    val tight = LocalDensity.current.fontScale > 1.12f ||
        with(LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp() } < 360.dp
    val details = Modifier.weight(1f).fillMaxHeight().then(
        if (onOpen != null) Modifier.semantics { contentDescription = "Open Now Playing" }
            // The highlight would stop halfway across the bar. The bar itself answers the tap.
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onOpen) else Modifier
    ).padding(start = RingMargin, end = if (tight) 0.dp else 3.dp)
    Row(details, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(RingSize), contentAlignment = Alignment.Center) {
            key(sound?.id) { PlaybackRing(progress, accent, motion, playing) }
            if (showArtwork) ArtworkImage(LocalArtwork.current?.image,
                MiniCover / 2, Modifier.size(MiniCover))
        }
        BoxWithConstraints(Modifier.weight(1f).padding(start = if (tight) 1.dp else 5.dp).clipToBounds()) {
            val textWidth = maxWidth
            val narrow = textWidth < (86 * LocalDensity.current.fontScale).dp
            val twoLines = narrow && LocalDensity.current.fontScale <= 1.6f
            val lines: @Composable (Pair<String, String>) -> Unit = { (title, artist) ->
                Column(Modifier.fillMaxWidth()) {
                    Text(title, modifier = if (motion && sound != null && !twoLines)
                        Modifier.miniMarquee(textWidth) else Modifier.padding(start = 4.dp),
                        fontWeight = FontWeight.Bold, fontFamily = TronixHeadlineFont,
                        fontSize = if (textWidth < 120.dp) 14.sp else 16.sp, lineHeight = 18.sp,
                        maxLines = if (twoLines) 2 else 1,
                        overflow = if (motion && !twoLines) TextOverflow.Clip else TextOverflow.Ellipsis)
                    if (artist.isNotBlank() && !narrow) {
                        Spacer(Modifier.height(3.dp))
                        Text(artist, Modifier.padding(start = 4.dp), color = Color.White.copy(.82f), fontSize = 13.sp, lineHeight = 16.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (sound != null) TrackTransition(sound, swipe, direction, Modifier.fillMaxWidth(), motion, content = lines)
            else lines("Sonicove" to "Offline sound library")
        }
    }
    MiniSkip(Icons.Rounded.SkipPrevious, "Previous", motion, if (toggle == null) null else previous)
    val playFace = Modifier.background(Brush.linearGradient(
        listOf(Color.White.copy(.15f), Color.White.copy(.055f), Color.White.copy(.10f))), CircleShape)
    if (toggle != null) {
        Box(playFace) { PlayPauseButton(playing, motion, toggle) }
    } else {
        Box(Modifier.size(48.dp).then(playFace), contentAlignment = Alignment.Center) {
            AnimatedPlayPauseIcon(playing, motion, 24.dp)
        }
    }
    MiniSkip(Icons.Rounded.SkipNext,
        "Next", motion, if (toggle == null) null else next)
    Spacer(Modifier.width(5.dp))
}

@Composable
private fun MiniSkip(icon: ImageVector, label: String, motion: Boolean, action: (() -> Unit)?) {
    val size = 24.dp
    if (action == null) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(size)) }
    } else {
        val source = remember { MutableInteractionSource() }
        IconButton(action, Modifier.size(48.dp), interactionSource = source) {
            PressIcon(icon, label, source, motion, size)
        }
    }
}

@Composable
private fun PlaybackRing(progress: Float, accent: Color, motion: Boolean, playing: Boolean) {
    val pulse = if (motion && playing) rememberInfiniteTransition(label = "Ring pulse")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "Ring light") else null
    val shown = animateFloatAsState(progress.coerceIn(0f, 1f),
        if (motion && playing) tween(205, easing = LinearEasing) else snap(), label = "Artwork progress")
    Canvas(Modifier.size(RingSize).graphicsLayer()) {
        val stroke = 4.dp.toPx()
        val edge = Offset(stroke / 2, stroke / 2)
        val bounds = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
        val arc = Stroke(stroke, cap = StrokeCap.Round)
        if (pulse != null) drawCircle(accent.copy(.10f + .16f * pulse.value), size.width * .46f)
        drawArc(accent.copy(.25f), -90f, 360f, false, edge, bounds, style = arc)
        if (shown.value > 0f) drawArc(accent, -90f, 360f * shown.value, false, edge, bounds, style = arc)
    }
}

private fun Modifier.blockTouches() = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent()
    }
}

// A small, static tile avoids frame-to-frame sparkle or per-frame noise generation.
private val frostGrain by lazy {
    val random = kotlin.random.Random(86)
    val pixels = IntArray(64 * 64) { if (random.nextBoolean()) -1 else android.graphics.Color.BLACK }
    val tile = android.graphics.Bitmap.createBitmap(pixels, 64, 64, android.graphics.Bitmap.Config.ARGB_8888)
    androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.ImageShader(
        tile.asImageBitmap(), androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated))
}

@Composable
internal fun GlassSurface(
    modifier: Modifier,
    radius: Dp,
    tint: Color,
    background: Color,
    playerSurface: Boolean = false,
    searchSurface: Boolean = false,
    expansion: Float = 0f,
    playing: Boolean = false,
    motion: Boolean = LocalMotion.current,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val prefs = LocalAppearance.current
    val intensity = prefs.glass
    val cover = if (playerSurface) LocalArtwork.current else null
    val art = if (prefs.glassStyle == GlassStyle.Frosted) cover?.frost else cover?.backdrop
    val companion = LocalCompanionColor.current.value
    val detail = LocalDetailColor.current.value
    val frost by animateFloatAsState(if (prefs.glassStyle == GlassStyle.Frosted) 1f else 0f,
        if (motion) tween(300) else snap(), label = "Glass finish")
    val shape = RoundedCornerShape(radius)
    val clear = prefs.transparency
    val glow = prefs.ambientGlow && !prefs.amoled
    val strength = intensity.tint * prefs.glowLevel
    val liquid = 1f - frost
    val rim = (1f - expansion) * (.48f + .52f * liquid)
    val phase = LocalGlowPhase.current
    val border = remember(rim, tint) { Brush.linearGradient(
        0f to Color.White.copy(.58f * rim),
        .18f to tint.copy(.29f * rim),
        .48f to Color.White.copy(.11f * rim),
        .79f to tint.copy(.20f * rim),
        1f to Color.White.copy(.46f * rim),
    ) }
    val smoked = when {
        playerSurface -> lerp(Color(0xFF141415), tint, .20f * (1f - expansion))
        searchSurface -> lerp(Color(0xFF101012), tint, .32f)
        else -> Color(0xFF08080B)
    }
    val base = lerp(smoked, lerp(Color(0xFF10121E), lerp(companion, tint, .38f), .22f), frost)
    // Keep a neutral tint behind the glyphs while the content passes beneath them.
    // The expanding pane moves beyond the dock blur. Build up its dark backing
    // before Home text can show through the player.
    val backing = if (playerSurface) (expansion / .18f).coerceIn(0f, 1f) else 0f
    val transmission = clear * (1f - .37f * frost)
    val openness = when {
        playerSurface -> .96f - .84f * backing
        searchSurface -> .61f
        else -> .81f
    }
    Box(modifier.clip(shape).background(base.copy(alpha = 1f - transmission * openness))
        .border(1.dp, border, shape)) {
        if (playerSurface) {
            Crossfade(art, Modifier.matchParentSize(),
                animationSpec = if (motion) tween(450) else snap(), label = "Glass backdrop") { backdrop ->
                if (backdrop != null) Image(backdrop, null, Modifier.fillMaxSize().graphicsLayer {
                    val coverAlpha = lerp(.27f + .10f * frost, .83f, expansion)
                    alpha = (transmission * intensity.backdrop * coverAlpha).coerceAtMost(.82f)
                }, contentScale = ContentScale.Crop)
            }
        }
        Box(Modifier.matchParentSize().drawWithCache {
            val haze = Brush.verticalGradient(listOf(
                lerp(tint, Color.White, .42f).copy(.105f * frost),
                companion.copy(.044f * frost), detail.copy(.084f * frost)))
            val sheen = Brush.linearGradient(listOf(
                Color.White.copy(.135f), Color.Transparent, Color.White.copy(.035f), Color.Transparent),
                end = Offset(size.width * .84f, size.height * .55f))
            val glint = Brush.radialGradient(listOf(Color.White.copy(.21f), Color.Transparent),
                Offset.Zero, size.width * .31f + 1f)
            val r = size.width.coerceAtLeast(1f) * (.55f + frost * .28f)
            fun light(color: Color, x: Float, y: Float) = Brush.radialGradient(
                listOf(color, color.copy(0f)), Offset(size.width * x, size.height * y), r)
            val left = light(companion, .06f, .50f)
            val top = light(tint, .50f, -.12f)
            val right = light(detail, .98f, .88f)
            val power = (if (playerSurface) .37f - .16f * liquid * (1f - expansion)
                else .19f * frost) * strength.coerceAtMost(1.42f) *
                (.08f + .92f * clear) * (1f - frost * .33f)
            onDrawBehind {
                if (glow && power > 0f) {
                    drawRect(left, alpha = power)
                    drawRect(top, alpha = power * .82f)
                    drawRect(right, alpha = power * .72f)
                }
                if (frost > 0f) drawRect(haze)
                if (rim > 0f) {
                    if (liquid > 0f) {
                        drawRect(sheen, alpha = liquid * rim)
                        val drift = if (motion && glow && prefs.drift) sin(phase.value) else 0f
                        translate(size.width * (.23f + .18f * drift), -size.width * .16f) {
                            drawCircle(glint, size.width * .31f, Offset.Zero, liquid * rim)
                        }
                    }
                    if (frost > 0f) drawRect(frostGrain, alpha = .016f * frost * rim)
                }
            }
        })
        if (playerSurface && glow && motion && prefs.drift) {
            Box(Modifier.matchParentSize()) {
                AmbientLight(tint, strength * (.16f + transmission) * (.60f + expansion * .25f),
                    true, playing)
            }
        }
        val contrast = ((androidx.compose.ui.graphics.lerp(tint, companion, .5f).luminance() - .40f)
            .coerceIn(0f, .6f) * transmission)
        val shade = if (playerSurface) .105f + .12f * transmission + .076f * frost + .26f * contrast
            else .09f * frost + .28f * contrast
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
            background.copy(shade * .68f), background.copy(shade + .29f * expansion)))))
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
            if (motion) (slideInHorizontally(tween(305)) { direction * it / 6 } + fadeIn(tween(210, 58)))
                .togetherWith(slideOutHorizontally(tween(190)) { -direction * it / 6 } + fadeOut(tween(142)))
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
        if (motion) tween(275, easing = FastOutSlowInEasing) else snap(), label = "Search expansion")
    BoxWithConstraints(modifier.fillMaxWidth().height(navHeight), contentAlignment = Alignment.CenterEnd) {
        val available = maxWidth
        if (reveal < 1f) {
            val tabsEnabled = enabled && !searching && reveal < .1f
            GlassSurface(
                Modifier.align(Alignment.CenterStart).width(available - navHeight - SearchGap).fillMaxHeight().blockTouches()
                    .graphicsLayer {
                        alpha = (1f - reveal * 3f).coerceAtLeast(0f)
                        translationX = -reveal * 22.dp.toPx()
                    }.then(if (tabsEnabled) Modifier else Modifier.clearAndSetSemantics {}),
                navHeight / 2,
                accent,
                background,
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val fontScale = LocalDensity.current.fontScale
                    val compact = maxWidth < 240.dp || fontScale > 1.08f
                    val iconsOnly = maxWidth < 232.dp || fontScale > 1.35f
                    val extra = if (iconsOnly) .28f else if (compact) .92f else 1.66f
                    val slot = (maxWidth - 12.dp) / (tabs.size + extra)
                    val lensWidth = slot * (1f + extra)
                    val selection = updateTransition(page, label = "Navigation")
                    val frost = LocalAppearance.current.glassStyle == GlassStyle.Frosted
                    val slide: FiniteAnimationSpec<Float> = when {
                        !motion -> snap()
                        frost -> spring(.96f, 425f, .001f)
                        else -> spring(.82f, 475f, .001f)
                    }
                    fun index(destination: String) = tabs.indexOfFirst { it.first == destination }.coerceAtLeast(0)
                    val position = selection.animateFloat({ slide }, label = "Lens position") { index(it).toFloat() }
                    val trail = selection.animateFloat({
                        if (motion) spring(.98f, if (frost) 270f else 195f, .002f) else snap()
                    }, label = "Lens trail") { index(it).toFloat() }
                    Box(Modifier.align(Alignment.CenterStart)
                        .offset { IntOffset((6.dp + slot * position.value).roundToPx(), 0) }
                        .width(lensWidth).height(navHeight - 12.dp)
                        .graphicsLayer {
                            val delta = (position.value - trail.value).coerceIn(-1f, 1f)
                            val stretch = abs(delta)
                            translationX = -delta * size.width * if (frost) .019f else .038f
                            scaleX = 1f + stretch * if (frost) .05f else .115f
                            scaleY = 1f - stretch * .045f
                        }
                        .background(Brush.verticalGradient(listOf(lerp(accent, Color.White, .12f).copy(.33f), accent.copy(.22f), accent.copy(.19f))), CircleShape)
                        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.38f),
                            accent.copy(.12f), Color.White.copy(.22f))), CircleShape))
                    // Fixed text measurements and hit areas. Only placement changes while the lens travels.
                    Box(Modifier.fillMaxSize().padding(horizontal = 6.dp).selectableGroup()) {
                        tabs.forEachIndexed { i, (label, icon) ->
                            val active = page == label
                            val amount = selection.animateFloat({ slide }, label = label) { if (it == label) 1f else 0f }
                            val center = selection.animateFloat({ slide }, label = "$label center") {
                                i + .5f + when {
                                    index(it) < i -> extra
                                    index(it) == i -> extra / 2
                                    else -> 0f
                                }
                            }
                            val ink by animateColorAsState(if (active) lerp(Color.White, accent, .22f)
                                else Color.White.copy(.78f), if (motion) tween(210) else snap(), label = "Tab ink")
                            val bounce = selection.animateFloat({
                                if (motion) spring(if (frost) .77f else .55f, 570f) else snap()
                            }, label = "$label lift") { if (it == label) 1f else 0f }
                            val source = remember { MutableInteractionSource() }
                            val pressed by source.collectIsPressedAsState()
                            val press = animateFloatAsState(if (pressed && motion) .93f else 1f,
                                if (motion) spring(.78f, 700f) else snap(), label = "Tab press")
                            val hitWidth = if (active) lensWidth else slot
                            Box(Modifier.align(Alignment.CenterStart)
                                .offset { IntOffset((slot * center.value - hitWidth / 2).roundToPx(), 0) }
                                .width(hitWidth).height((navHeight - 12.dp).coerceAtLeast(48.dp))
                                .graphicsLayer { scaleX = press.value; scaleY = press.value }
                                .then(if (tabsEnabled) Modifier.selectable(
                                    selected = active, role = Role.Tab, interactionSource = source, indication = null,
                                    onClick = { if (!active) tick(); navigate(label) }) else Modifier)
                                .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                                if (!frost) Box(Modifier.matchParentSize().clip(CircleShape).glassPress(source))
                                val showLabel = !iconsOnly
                                val wordWidth = if (compact) 0.dp else minOf(lensWidth - 32.dp,
                                    (label.length * (if (lensWidth < 122.dp) 7.1f else 7.7f) + 8f).dp)
                                Icon(icon, null, Modifier.size(23.dp)
                                    .offset { IntOffset((-wordWidth * amount.value / 2).roundToPx(), 0) }
                                    .graphicsLayer {
                                        translationY = if (compact && showLabel) -8.dp.toPx() * amount.value else 0f
                                        translationY -= (bounce.value - amount.value) * 6.dp.toPx()
                                        scaleX = 1f + .065f * amount.value + .20f * (bounce.value - amount.value)
                                        scaleY = scaleX
                                    }, tint = ink)
                                if (showLabel) Text(label, Modifier
                                    .requiredWidth(if (compact) lensWidth else lensWidth - 28.dp)
                                    .offset { IntOffset(if (compact) 0 else (15.dp * amount.value).roundToPx(), 0) }
                                    .graphicsLayer {
                                        alpha = ((amount.value - .56f) / .44f).coerceIn(0f, 1f)
                                        translationY = if (compact) 12.dp.toPx() else 0f
                                    }.clearAndSetSemantics {},
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    fontFamily = TronixHeadlineFont, color = ink,
                                    fontSize = if (compact) (11f / fontScale).sp else if (lensWidth < 122.dp) 12.sp else 13.sp,
                                    lineHeight = if (compact) (13f / fontScale).sp else 16.sp,
                                    fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        GlassSurface(
            Modifier.width(lerp(navHeight, available, reveal)).fillMaxHeight().blockTouches(),
            navHeight / 2, accent, background, searchSurface = true,
        ) {
            SearchEntry(query, onQuery, exitSearch, accent, navHeight, enabled, searching,
                reveal, { tick(); search() })
        }
    }
}

@Composable
internal fun SearchEntry(
    query: String, onQuery: (String) -> Unit, exitSearch: () -> Unit,
    accent: Color, navHeight: Dp, enabled: Boolean = true, searching: Boolean = true,
    reveal: Float = 1f, search: () -> Unit = {},
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(navHeight).then(
            if (enabled && !searching) Modifier.clickable(role = Role.Button) { search() }
                .semantics { contentDescription = "Quick search" }
            else Modifier
        ), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Search, null, Modifier.size(23.dp), tint = if (searching) accent else Color.White)
        }
        if (searching && reveal > .38f && enabled) {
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

@Composable
internal fun PlayPauseButton(
    playing: Boolean,
    motion: Boolean,
    toggle: () -> Unit,
    large: Boolean = false,
    ambientGlow: Boolean = true,
    compact: Boolean = false,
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
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(if (compact) 76.dp else 92.dp)) {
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
                modifier = Modifier.size(if (compact) 62.dp else 74.dp).clip(CircleShape).glassPress(source).graphicsLayer {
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
            Modifier.size(48.dp).clip(CircleShape).glassPress(source).graphicsLayer {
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
internal fun AnimatedPlayPauseIcon(playing: Boolean, motion: Boolean, size: Dp) {
    val morph = animateFloatAsState(if (playing) 1f else 0f,
        if (motion) tween(195, easing = FastOutSlowInEasing) else snap(), label = "Play shape")
    val ink = LocalContentColor.current
    val label = if (playing) "Pause" else "Play"
    val shape = remember { Path() }
    Canvas(Modifier.size(size).semantics { contentDescription = label }) {
        val t = morph.value
        val unit = this.size.width / 24f
        fun part(left: Float, right: Float, top: Float, end: Float, target: Float) {
            val x1 = lerp(left, target, t) * unit
            val x2 = lerp(right, target + 3f, t) * unit
            val a = lerp(top, 5f, t) * unit
            val b = lerp(end, 5f, t) * unit
            val path = shape.apply {
                reset()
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
