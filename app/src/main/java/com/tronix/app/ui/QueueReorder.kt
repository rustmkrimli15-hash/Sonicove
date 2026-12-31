package com.tronix.app.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.media3.common.MediaItem
import androidx.compose.animation.core.*

/** Preview a move using actual row positions, including section headers and scaled text.
 * Original indices distinguish repeated sounds. Commit only on release. */
@Composable
internal fun ReorderableQueue(
    queue: List<MediaItem>,
    move: (Int, Int) -> Unit,
    row: @Composable (Int, MediaItem, Modifier) -> Unit,
) {
    val state = rememberLazyListState()
    val motion = LocalMotion.current
    val tick = rememberTick()
    val edge = with(LocalDensity.current) { 42.dp.toPx() }
    val keys = remember(queue) {
        val seen = mutableMapOf<String, Int>()
        queue.map { item ->
            val occurrence = seen.getOrDefault(item.mediaId, 0)
            seen[item.mediaId] = occurrence + 1
            "${item.mediaId}:$occurrence"
        }
    }
    val order = remember(queue) { queue.indices.toList().toMutableStateList() }
    var lifted by remember(queue) { mutableIntStateOf(-1) }
    var center by remember { mutableFloatStateOf(0f) }
    fun updateTarget() {
        val from = order.indexOf(lifted)
        val visible = state.layoutInfo.visibleItemsInfo
        val item = visible.firstOrNull { it.key == keys.getOrNull(lifted) } ?: return
        val target = visible.minByOrNull { kotlin.math.abs(center - it.offset - it.size / 2f) } ?: return
        if (item.index == from && target.index != from && target.index in order.indices) {
            order.add(target.index, order.removeAt(from))
            tick()
        }
    }
    LaunchedEffect(lifted, queue) {
        var previous = withFrameNanos { it }
        while (lifted >= 0) {
            val now = withFrameNanos { it }
            val step = ((now - previous) / 16_666_667f).coerceIn(0f, 2f)
            previous = now
            val end = state.layoutInfo.viewportEndOffset
            val scroll = when {
                center < edge -> (center - edge) * .2f
                center > end - edge -> (center - end + edge) * .2f
                else -> 0f
            }
            if (scroll != 0f) state.scrollBy(scroll * step)
            updateTarget()
        }
    }
    LazyColumn(state = state, modifier = Modifier.floatingEdge(), contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        itemsIndexed(order, key = { _, original -> keys[original] }) { _, i ->
            val dragging = lifted == i
            val grip = Modifier.pointerInput(queue, i) {
                // A dedicated grip owns the drag from touch-down. Waiting for
                // the list's scroll threshold used to lose part of a one-row move.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == keys[i] }
                        ?: return@awaitEachGesture
                    down.consume()
                    center = item.offset + item.size / 2f
                    var destination = i
                    try {
                        val released = verticalDrag(down.id) { change ->
                            val dy = change.positionChange().y
                            change.consume()
                            if (lifted < 0) {
                                lifted = i
                                tick()
                            }
                            center = (center + dy).coerceIn(0f, state.layoutInfo.viewportEndOffset.toFloat())
                            updateTarget()
                        }
                        if (released && lifted == i) destination = order.indexOf(i)
                    } finally {
                        lifted = -1
                        order.sort()
                    }
                    if (destination >= 0 && destination != i) move(i, destination)
                }
            }
            val elevation = animateFloatAsState(if (dragging && motion) 1f else 0f,
                if (motion) spring(.8f, 540f) else snap(), label = "Queue lift")
            val placement = when {
                dragging -> Modifier.zIndex(1f).graphicsLayer {
                    val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == keys[i] }
                    if (item != null) translationY = center - item.offset - item.size / 2f
                    if (motion) {
                        scaleX = 1f + .028f * elevation.value
                        scaleY = 1.018f
                        shadowElevation = 12.dp.toPx() * elevation.value
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
                    }
                }
                motion -> Modifier.animateItem(fadeInSpec = tween(150), placementSpec = spring(.88f, 490f), fadeOutSpec = tween(145))
                else -> Modifier
            }
            Column(placement.padding(vertical = 1.dp)) { row(i, queue[i], grip) }
        }
    }
}

@Composable
internal fun QueueActions(index: Int, last: Int, move: (Int) -> Unit, remove: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Action(Icons.Rounded.MoreVert, "Queue actions") { open = true }
        GlassMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text("Move up") }, enabled = index > 0,
                onClick = { open = false; move(index - 1) })
            DropdownMenuItem(text = { Text("Move down") }, enabled = index < last,
                onClick = { open = false; move(index + 1) })
            DropdownMenuItem(text = { Text("Remove from queue") }, onClick = { open = false; remove() })
        }
    }
}
