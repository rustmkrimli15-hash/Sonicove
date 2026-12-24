package com.tronix.app.ui

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.drawscope.translate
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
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
    toggle: () -> Unit,
    like: () -> Unit,
    edit: () -> Unit,
    share: () -> Unit,
    onSetLoop: (Int) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = prefs.glass
    val spacing = prefs.density
    val expanded = page == "Player"
    val target = if (expanded) 1f else 0f
    val expansion = remember { Animatable(target) }
    val scroll = rememberScrollState()
    val nav = hasFloatingNavigation(basePage)
    val mini = sound != null && basePage != "Editor"
    val latestClose by rememberUpdatedState(close)
    val bottomGap = spacing.gap.dp
    val miniHeight = spacing.miniHeight.dp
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
            AmbientLight(accent, glass.tint, prefs.drift && motion && !expanded)

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().clipToBounds()) {
            val width = maxWidth
            val height = maxHeight
            val cover = minOf((width - 88.dp).coerceAtLeast(1.dp), ((height - 472.dp).coerceIn(height * .28f, height * .42f)).coerceAtLeast(1.dp), 310.dp)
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
                        spring(dampingRatio = .86f, stiffness = 380f, visibilityThreshold = .002f),
                    )
                    else expansion.snapTo(target)
                }
            }
            val progress = if (morph) (drag?.let { 1f - it / travel } ?: expansion.value).coerceIn(0f, 1f)
                else target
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
                Modifier.fillMaxSize().then(if (expanded) Modifier.clearAndSetSemantics {} else Modifier),
            ) {
                content()
                if (mini || nav) {
                    val reserved = bottomGap +
                        (if (mini) miniHeight else 0.dp) +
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
                    artwork,
                    intensity = glass,
                    ambientGlow = prefs.ambientGlow,
                    surfaceOpacity = lerp(.92f, 1f, progress),
                    accentOpacity = lerp(.16f, .28f, progress),
                    animateGlow = motion && prefs.drift && !prefs.amoled && expanded,
                    deepGradient = progress > .4f,
                )
            }

            if (showPlayer) {
                Box(Modifier.matchParentSize().blockTouches())
                val controlsEnabled = expanded && !dragging && progress >= .84f
                val pullDown = remember(scroll, dismissDistance) {
                    object : NestedScrollConnection {
                        var pulled = 0f
                        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                            if (source == NestedScrollSource.UserInput && scroll.value == 0) {
                                pulled = (pulled + available.y).coerceAtLeast(0f)
                                if (pulled > dismissDistance) { pulled = 0f; latestClose() }
                            } else pulled = 0f
                            return Offset.Zero
                        }
                        override suspend fun onPreFling(available: Velocity): Velocity {
                            pulled = 0f
                            return Velocity.Zero
                        }
                    }
                }
                Column(
                    Modifier.fillMaxSize().nestedScroll(pullDown)
                        .pointerInput(controlsEnabled, player) {
                            if (controlsEnabled) run {
                                var dx = 0f
                                detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
                                    if (dx < -54.dp.toPx()) player?.seekToNextMediaItem()
                                    if (dx > 54.dp.toPx()) player?.seekToPreviousMediaItem()
                                }) { _, amount -> dx += amount }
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
                        scroll, cover, motion, controlsEnabled, prefs,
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
                            basePage, accent, background, motion, glass, navHeight, enableFloating, navigate, search,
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
                            // Subtle glowing hairline progress strip along bottom edge of mini-player.
                            Box(
                                Modifier.align(Alignment.BottomStart)
                                    .padding(horizontal = 20.dp)
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(Color.White.copy(alpha = .08f), CircleShape)
                            ) {
                                Box(
                                    Modifier.fillMaxHeight()
                                        .fillMaxWidth(miniProgress)
                                        .background(accent, CircleShape)
                                )
                            }
                            Row(
                                Modifier.fillMaxSize().pointerInput(enableFloating, player) {
                                    if (enableFloating) {
                                        var delta = Offset.Zero
                                        detectDragGestures(onDragStart = { delta = Offset.Zero }, onDragEnd = {
                                            if (abs(delta.y) > abs(delta.x)) {
                                                if (delta.y < -32.dp.toPx()) open()
                                            } else if (delta.x < -42.dp.toPx()) player?.seekToNextMediaItem()
                                            else if (delta.x > 42.dp.toPx()) player?.seekToPreviousMediaItem()
                                        }) { _, change -> delta += change }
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
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text(
                                            sound.title,
                                            modifier = if (motion && !expanded) Modifier.basicMarquee() else Modifier,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            sound.artist.ifBlank { sound.source },
                                            color = Muted,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (!expanded && playing && width >= 370.dp) PlayingBars(accent, motion)
                                    if (width >= 350.dp) Text(
                                        time(miniPosition),
                                        color = Muted,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(start = 6.dp),
                                    )
                                }
                                if (enableFloating) {
                                    PlayPauseButton(playing, motion, toggle)
                                    IconButton(
                                        onClick = { player?.seekToNext() },
                                        modifier = Modifier.size(38.dp),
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
                                scaleX = artworkPauseScale
                                scaleY = artworkPauseScale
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
private fun GlassSurface(
    modifier: Modifier,
    radius: Dp,
    tint: Color,
    background: Color,
    artwork: PlayerArtwork? = null,
    intensity: GlassIntensity = GlassIntensity.Balanced,
    ambientGlow: Boolean = true,
    surfaceOpacity: Float = .93f,
    accentOpacity: Float = .18f,
    animateGlow: Boolean = false,
    deepGradient: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val shape = RoundedCornerShape(radius)
    val edge = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = if (deepGradient) .06f else .22f),
            tint.copy(alpha = if (deepGradient) .04f else .10f),
            tint.copy(alpha = if (deepGradient) .02f else .26f * intensity.tint),
        )
    )
    val glass = if (deepGradient) lerp(background, Color(0xFF0A090F), .82f) else lerp(background, PanelGlass, .78f)
    Box(
        modifier
            .then(if (deepGradient) Modifier else Modifier.shadow(12.dp, shape, clip = false))
            .clip(shape)
            .then(if (deepGradient) Modifier else Modifier.border(Dp.Hairline, edge, shape))
            .background(glass.copy(alpha = surfaceOpacity)),
    ) {
        Crossfade(
            targetState = artwork?.backdrop,
            animationSpec = tween(320, easing = FastOutSlowInEasing),
            label = "Backdrop crossfade",
        ) { backdrop ->
            if (backdrop != null) {
                Box(Modifier.matchParentSize(), contentAlignment = Alignment.TopCenter) {
                    Image(
                        backdrop,
                        null,
                        Modifier.fillMaxWidth()
                            .then(if (deepGradient) Modifier.fillMaxHeight(.58f) else Modifier.heightIn(max = 168.dp).fillMaxHeight())
                            .graphicsLayer { alpha = (if (deepGradient) .24f else .10f) * intensity.backdrop },
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
        if (ambientGlow) {
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        if (deepGradient) {
                            listOf(
                                tint.copy(alpha = accentOpacity * intensity.tint),
                                background.copy(alpha = .78f),
                                background,
                            )
                        } else {
                            listOf(
                                tint.copy(alpha = accentOpacity * intensity.tint),
                                tint.copy(alpha = .03f * intensity.tint),
                                Color.Transparent,
                            )
                        }
                    )
                )
            )
        }
        if (ambientGlow && animateGlow) AmbientLight(tint, intensity.tint, true)
        content()
    }
}

@Composable
private fun FloatingNavigation(
    page: String,
    accent: Color,
    background: Color,
    motion: Boolean,
    intensity: GlassIntensity,
    navHeight: Dp,
    enabled: Boolean,
    navigate: (String) -> Unit,
    search: () -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(navHeight),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassSurface(
            Modifier.weight(1f).fillMaxHeight(),
            navHeight / 2,
            accent,
            background,
            intensity = intensity,
            surfaceOpacity = .88f,
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxWidth < 258.dp || LocalDensity.current.fontScale > 1.1f
            val selected = tabs.indexOfFirst { it.first == page }.coerceAtLeast(0)
            val extra = if (compact) 0f else 1.2f
            val unit = (maxWidth - 8.dp) / (tabs.size + extra)
            val indicator by animateFloatAsState(selected.toFloat(),
                if (motion) spring(dampingRatio = .84f, stiffness = 360f) else snap(), label = "Tab position")
            Box(Modifier.align(Alignment.CenterStart).offset(x = 4.dp + unit * indicator)
                .width(unit * (1f + extra)).height(48.dp)
                .background(accent.copy(alpha = .24f), CircleShape)
                .border(Dp.Hairline, accent.copy(alpha = .38f), CircleShape))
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
                                if (enabled) Modifier.selectable(
                                    selected = active,
                                    role = Role.Tab,
                                    onClick = { navigate(label) },
                                ) else Modifier
                            )
                            .semantics { contentDescription = label }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            icon,
                            null,
                            Modifier.size(21.dp).graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                            tint = contentColor,
                        )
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
        GlassSurface(
            Modifier.size(navHeight),
            navHeight / 2,
            accent,
            background,
            intensity = intensity,
            surfaceOpacity = .88f,
        ) {
            Box(
                Modifier.fillMaxSize()
                    .then(
                        if (enabled) Modifier.clickable(role = Role.Button, onClick = search)
                        else Modifier
                    )
                    .semantics { contentDescription = "Quick search" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Search,
                    null,
                    Modifier.size(23.dp),
                    tint = Color.White.copy(alpha = .90f),
                )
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
                onClick = toggle,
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
            toggle,
            Modifier.size(40.dp).graphicsLayer {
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
    val icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
    val label = if (playing) "Pause" else "Play"
    if (motion) {
        AnimatedContent(
            targetState = playing,
            transitionSpec = {
                (scaleIn(initialScale = .72f, animationSpec = tween(140)) + fadeIn(tween(120)))
                    .togetherWith(
                        scaleOut(targetScale = .72f, animationSpec = tween(100)) + fadeOut(tween(100))
                    )
            },
            label = "Play pause icon",
        ) { isPlaying ->
            Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (isPlaying) "Pause" else "Play",
                Modifier.size(size),
            )
        }
    } else {
        Icon(icon, label, Modifier.size(size))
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

@Composable
private fun AmbientLight(color: Color, strength: Float, animate: Boolean) {
    val phase = if (animate) rememberInfiniteTransition(label = "Ambient").animateFloat(
        0f, 6.2831855f, infiniteRepeatable(tween(10500, easing = LinearEasing)), label = "Light orbit"
    ) else null
    // Cache the gradients and move only their drawing origins.
    Box(Modifier.fillMaxSize().drawWithCache {
        val radius = size.width * .95f
        val brush = Brush.radialGradient(listOf(color.copy(alpha = (if (animate) .34f else .17f) * strength), Color.Transparent), Offset.Zero, radius)
        onDrawBehind {
            val t = phase?.value ?: 0f
            val x = if (phase == null) 0f else size.width * (.25f + .36f * cos(t))
            val y = size.height * (if (animate) .10f + .16f * sin(t) else 0f)
            translate(size.width * .18f + x, size.height * .08f + y) { drawCircle(brush, radius, Offset.Zero) }
            translate(size.width * .88f - x, size.height * .72f - y * .65f) { drawCircle(brush, radius, Offset.Zero, .65f) }
        }
    })
}

@Composable
private fun PlayingBars(color: Color, motion: Boolean) {
    val phase = if (motion) rememberInfiniteTransition(label = "Playing").animateFloat(
        0f, 6.2831855f, infiniteRepeatable(tween(950, easing = LinearEasing)), label = "Bars"
    ) else null
    Canvas(Modifier.size(16.dp)) {
        repeat(3) { i ->
            val height = size.height * (.5f + .32f * sin((phase?.value ?: 0f) + i * 2f))
            val x = size.width * (i+1)/4
            drawLine(color, Offset(x, center.y-height/2), Offset(x, center.y+height/2), 2.dp.toPx())
        }
    }
}
