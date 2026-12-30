package com.tronix.app.service

import androidx.media3.common.Player

/** Ordered by playback, retaining the real window indices even for duplicate tracks.
 * Walk one pass, without letting repeat-one or repeat-all make the list cyclic. */
internal fun Player.queueOrder(): List<Int> {
    val source = currentTimeline
    val natural = (0 until source.windowCount)
    if (!shuffleModeEnabled) return natural.toList()
    val order = ArrayList<Int>(source.windowCount)
    var index = source.getFirstWindowIndex(true)
    while (index in natural && order.size < source.windowCount) {
        order.add(index)
        index = source.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
    }
    return if (order.size == source.windowCount) order else natural.toList()
}
