package com.tronix.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test

class CoverStyleTest {
    @Test
    fun cornersGetSharperFromRoundedToSharp() {
        val radii = listOf(CoverStyle.Rounded, CoverStyle.Soft, CoverStyle.Sharp)
        for (radius in listOf(CoverStyle::rowRadius, CoverStyle::playerRadius))
            assertTrue(radii.map(radius).toString(), radii.zipWithNext().all { (a, b) -> radius(a) >= radius(b) * 3 / 2 })
    }
}
