package com.tronix.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The app's own controls. Every page uses these, so nothing falls back to a stock Material look.

/** One row for a sound, a playlist, a queued track or an import. */
@Composable
internal fun MediaRow(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: (() -> Unit)? = null,
    verticalPadding: Dp = 6.dp,
    titleLines: Int = 1,
    subtitleLines: Int = 1,
    titleColor: Color = Color.Unspecified,
    leading: (@Composable RowScope.() -> Unit)? = null,
    cover: @Composable () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.fillMaxWidth().clip(shape)
            .background(if (active) accent.copy(.14f) else Color.Transparent)
            .then(if (active) Modifier.border(Dp.Hairline, accent.copy(.28f), shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = if (leading == null) 8.dp else 0.dp, end = 2.dp,
                top = verticalPadding, bottom = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke(this)
        cover()
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, maxLines = titleLines, overflow = TextOverflow.Ellipsis,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, fontSize = 15.sp,
                color = if (active) accent else titleColor)
            if (subtitle.isNotBlank()) Text(subtitle, fontSize = 13.sp, lineHeight = 18.sp, color = Muted,
                maxLines = subtitleLines, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val accent = MaterialTheme.colorScheme.primary
    val clear = Color.Transparent
    TextField(
        value, onValueChange, modifier.fillMaxWidth().border(Dp.Hairline, Color.White.copy(.14f), RoundedCornerShape(18.dp)),
        label = { Text(label) }, singleLine = singleLine, leadingIcon = leadingIcon, trailingIcon = trailingIcon,
        shape = RoundedCornerShape(18.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = accent.copy(.10f), unfocusedContainerColor = Color.White.copy(.055f),
            focusedIndicatorColor = clear, unfocusedIndicatorColor = clear, disabledIndicatorColor = clear,
            errorIndicatorColor = clear, unfocusedLabelColor = Muted, focusedLabelColor = accent,
            unfocusedLeadingIconColor = Muted, focusedLeadingIconColor = accent,
        ),
    )
}

/** Secondary button. The filled accent button is reserved for the one main action on a page. */
@Composable
internal fun QuietButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit,
) = Button(
    onClick, modifier, enabled, shape,
    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(.075f), contentColor = Color.White.copy(.92f),
        disabledContainerColor = Color.White.copy(.035f), disabledContentColor = Color.White.copy(.34f)),
    border = BorderStroke(Dp.Hairline, Color.White.copy(if (enabled) .16f else .07f)),
    contentPadding = contentPadding, content = content,
)

@Composable
internal fun GlassChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val motion = LocalMotion.current
    val fill by animateColorAsState(if (selected) accent.copy(.26f) else Color.White.copy(.06f),
        if (motion) tween(210) else snap(), label = "Option tint")
    val emphasis = animateFloatAsState(if (selected) 1f else .97f,
        if (motion) spring(.6f, 550f) else snap(), label = "Option scale")
    FilterChip(
        modifier = modifier.graphicsLayer { scaleX = emphasis.value; scaleY = scaleX },
        selected = selected, onClick = onClick,
        label = { Text(label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
        shape = RoundedCornerShape(14.dp),
        colors = FilterChipDefaults.filterChipColors(containerColor = fill, labelColor = Color.White.copy(.82f),
            selectedContainerColor = fill, selectedLabelColor = accent),
        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = selected,
            borderColor = Color.White.copy(.10f), selectedBorderColor = accent.copy(.48f),
            borderWidth = Dp.Hairline, selectedBorderWidth = Dp.Hairline),
    )
}

/** Selection state only. The row around it owns the click and its accessibility role. */
@Composable
internal fun SelectMark(checked: Boolean, enabled: Boolean = true) {
    val accent = MaterialTheme.colorScheme.primary
    val fill by animateColorAsState(if (checked) accent.copy(if (enabled) 1f else .3f) else Color.White.copy(.05f),
        if (LocalMotion.current) tween(160) else snap(), label = "Selection mark")
    Box(Modifier.padding(horizontal = 10.dp).size(22.dp).background(fill, CircleShape)
        .border(1.dp, if (checked) Color.Transparent else Color.White.copy(.34f), CircleShape),
        contentAlignment = Alignment.Center) {
        if (checked) Icon(Icons.Rounded.Check, null, Modifier.size(15.dp),
            tint = if (enabled) MaterialTheme.colorScheme.onPrimary else Color.White)
    }
}

/** A thin line with light on the filled part. Two-way controls fill from their neutral point. */
@Composable
internal fun GlassTrack(from: Float, to: Float, tint: Color, origin: Float = 0f) {
    val lit = LocalAppearance.current.run { ambientGlow && !amoled }
    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
        fun x(f: Float) = size.width * if (layoutDirection == LayoutDirection.Rtl) 1f - f else f
        val stroke = 3.5.dp.toPx()
        drawLine(Color.White.copy(.13f), Offset(0f, center.y), Offset(size.width, center.y), stroke, StrokeCap.Round)
        if (origin > 0f) drawCircle(Color.White.copy(.34f), 3.dp.toPx(), Offset(x(origin), center.y))
        if (to - from > .001f) {
            val start = Offset(x(from), center.y)
            val end = Offset(x(to), center.y)
            if (lit) {
                drawLine(tint.copy(.09f), start, end, 15.dp.toPx(), StrokeCap.Round)
                drawLine(tint.copy(.16f), start, end, 9.dp.toPx(), StrokeCap.Round)
            }
            drawLine(tint, start, end, stroke, StrokeCap.Round)
        }
    }
}

@Composable
internal fun GlassGrip(source: MutableInteractionSource, tint: Color) {
    val dragging by source.collectIsDraggedAsState()
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed || dragging) 1.24f else 1f,
        if (LocalMotion.current) spring(.72f, 620f) else snap(), label = "Slider grip")
    Box(Modifier.size(18.dp).graphicsLayer { scaleX = scale.value; scaleY = scaleX }
        .background(lerp(tint, Color.White, .35f), CircleShape).border(1.dp, Color.White.copy(.6f), CircleShape))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ToneSlider(
    value: Float,
    change: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    tint: Color = MaterialTheme.colorScheme.primary,
    neutral: Float = 0f,
) {
    val span = valueRange.endInclusive - valueRange.start
    fun fraction(v: Float) = ((v - valueRange.start) / span).coerceIn(0f, 1f)
    val origin = fraction(neutral)
    val at = fraction(value)
    Slider(value, change, modifier, valueRange = valueRange, steps = steps,
        onValueChangeFinished = onValueChangeFinished, interactionSource = interactionSource,
        thumb = { GlassGrip(interactionSource, tint) },
        track = { GlassTrack(minOf(origin, at), maxOf(origin, at), tint, origin) })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ToneRangeSlider(
    value: ClosedFloatingPointRange<Float>,
    change: (ClosedFloatingPointRange<Float>) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
) {
    val tint = MaterialTheme.colorScheme.primary
    val first = remember { MutableInteractionSource() }
    val last = remember { MutableInteractionSource() }
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
    RangeSlider(value, change, valueRange = valueRange,
        startInteractionSource = first, endInteractionSource = last,
        startThumb = { GlassGrip(first, tint) }, endThumb = { GlassGrip(last, tint) },
        track = { GlassTrack((value.start - valueRange.start) / span, (value.endInclusive - valueRange.start) / span, tint) })
}

/** A labelled slider. The number brightens once it moves away from its neutral value. */
@Composable
internal fun ValueSlider(
    name: String,
    display: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    neutral: Float = 0f,
    change: (Float) -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val source = remember { MutableInteractionSource() }
    val dragging by source.collectIsDraggedAsState()
    val changed = kotlin.math.abs(value - neutral) > .001f
    val ink by animateColorAsState(if (changed || dragging) accent else Muted,
        if (LocalMotion.current) tween(180) else snap(), label = "Value color")
    Column {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(name, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(display, color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        ToneSlider(value.coerceIn(range), change, Modifier.semantics { contentDescription = name },
            valueRange = range, interactionSource = source, neutral = neutral)
    }
}

@Composable
internal fun GlassSwitch(checked: Boolean, enabled: Boolean = true) {
    val accent = MaterialTheme.colorScheme.primary
    Switch(checked, onCheckedChange = null, enabled = enabled, colors = SwitchDefaults.colors(
        checkedTrackColor = accent.copy(.42f), checkedThumbColor = lerp(accent, Color.White, .45f),
        checkedBorderColor = accent.copy(.5f), uncheckedTrackColor = Color.White.copy(.06f),
        uncheckedThumbColor = Color.White.copy(.55f), uncheckedBorderColor = Color.White.copy(.18f)))
}

@Composable
internal fun GlassProgress(fraction: Float, modifier: Modifier = Modifier) {
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f),
        if (LocalMotion.current) tween(240) else snap(), label = "Progress")
    Box(modifier.semantics(mergeDescendants = true) {
        this[androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo] =
            androidx.compose.ui.semantics.ProgressBarRangeInfo(fraction.coerceIn(0f, 1f), 0f..1f)
    }) { GlassTrack(0f, shown, MaterialTheme.colorScheme.primary) }
}

/** Light passing over a cover that hasn't arrived yet. */
@Composable
internal fun Modifier.shimmer(): Modifier {
    val tint = MaterialTheme.colorScheme.primary
    val phase = if (LocalMotion.current) rememberInfiniteTransition(label = "Loading").animateFloat(
        -1f, 2f, infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "Loading light") else null
    return background(Color.White.copy(.07f)).drawWithCache {
        val light = Brush.horizontalGradient(listOf(Color.Transparent, tint.copy(.34f), Color.Transparent),
            endX = size.width.coerceAtLeast(1f))
        onDrawWithContent {
            if (phase != null) translate(phase.value * size.width) { drawRect(light) }
            else drawRect(tint.copy(.12f))
            drawContent()
        }
    }
}

@Composable
internal fun GlassMessages(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data ->
        Row(Modifier.padding(horizontal = 14.dp).fillMaxWidth().panelGlass(radius = 22.dp)
            .heightIn(min = 52.dp).padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(data.visuals.message, Modifier.weight(1f).padding(vertical = 10.dp), color = Color.White,
                fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            data.visuals.actionLabel?.let { label ->
                TextButton(data::performAction) { Text(label, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
