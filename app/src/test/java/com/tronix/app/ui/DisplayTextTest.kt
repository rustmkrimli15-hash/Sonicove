package com.tronix.app.ui

import org.junit.Assert.*
import org.junit.Test

class DisplayTextTest {
    @Test fun allDayGreeting() {
        for (hour in 0..23) {
            val expected = when (hour) {
                in 0..4, 22, 23 -> "Good night"
                in 5..11 -> "Good morning"
                in 12..17 -> "Good afternoon"
                else -> "Good evening"
            }
            assertEquals(expected, greeting(hour))
        }
    }

    @Test fun preciseTimes() {
        assertEquals("00:45.000", trimTime(45000))
        for (ms in listOf(0L, 8L, 59999L, 60000L, 3600001L, 7000000L)) {
            assertEquals(ms, parseTrimTime(trimTime(ms)))
        }
        assertEquals(500L, parseTrimTime("00:00.5"))
        assertEquals(1900L, parseTrimTime("1900"))
        for (invalid in listOf("00:60", "00:01.2222", "-1", "1:2:3", "", ":")) {
            assertNull(parseTrimTime(invalid))
        }
    }
}
