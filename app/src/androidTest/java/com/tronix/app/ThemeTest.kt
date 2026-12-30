package com.tronix.app

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tronix.app.ui.tronixColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeTest {
    // Material compares its colors by identity. A new copy redraws every screen in the app.
    @Test
    fun colorsAreReusedUntilTheyChange() {
        val seen = mutableListOf<ColorScheme>()
        val update = mutableIntStateOf(0)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun waitFor(count: Int) {
                val end = System.currentTimeMillis() + 10_000
                while (System.currentTimeMillis() < end) {
                    var size = 0
                    scenario.onActivity { size = seen.size }
                    if (size >= count) return
                    Thread.sleep(50)
                }
                throw AssertionError("Update $count never drew")
            }
            scenario.onActivity { activity ->
                (activity as ComponentActivity).setContent {
                    val turn = update.intValue
                    val colors = tronixColors(if (turn < 2) Color.Red else Color.Blue, Color.White, Color.Black)
                    SideEffect { seen += colors }
                }
            }
            waitFor(1)
            scenario.onActivity { update.intValue = 1 }
            waitFor(2)
            scenario.onActivity { update.intValue = 2 }
            waitFor(3)
            assertTrue(seen.size >= 3)
            assertSame(seen[0], seen[1])
            assertNotSame(seen[1], seen[2])
            assertEquals(Color.Blue, seen[2].primary)
        }
    }
}
