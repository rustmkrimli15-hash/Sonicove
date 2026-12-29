package com.tronix.app.ui

import java.util.Locale

internal fun greeting(hour: Int) = when (hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    in 18..21 -> "Good evening"
    else -> "Good night"
}

internal fun Number.countLabel(noun: String) = "$this $noun" + if (toLong() == 1L) "" else "s"

internal fun trimTime(ms: Long): String =
    String.format(Locale.ROOT, "%02d:%02d.%03d", ms / 60000, ms / 1000 % 60, ms % 1000)

// Keep plain millisecond input usable for precision edits and pasted values.
internal fun parseTrimTime(text: String): Long? {
    if (text.all { it in '0'..'9' }) return text.toLongOrNull()
    val parts = text.split(':')
    if (parts.size != 2) return null
    val minutes = parts[0].toLongOrNull()?.takeIf { it in 0..(Long.MAX_VALUE / 60000 - 1) } ?: return null
    val seconds = parts[1].substringBefore('.').toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    val fraction = parts[1].substringAfter('.', "")
    if (fraction.length > 3 || fraction.any { it !in '0'..'9' }) return null
    return minutes * 60000 + seconds * 1000 + fraction.padEnd(3, '0').toInt()
}
