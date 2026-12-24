package com.tronix.app

import com.tronix.app.media.*
import org.junit.Assert.*
import org.junit.Test

class ImportRulesTest {
    @Test
    fun findsVideoInShareText() {
        val uri =
            TikTok.link(
                "Watch this edit https://www.tiktok.com/@mix/video/7180000000000000001?x=1&z=2#share"
            )
        assertEquals("7180000000000000001", TikTok.id(uri))
        assertEquals("x=1&z=2", uri.rawQuery)
        assertNull(uri.fragment)
    }

    @Test fun slideshowRedirectKeepsSourceAndSelectsVideoDetailEndpoint() {
        val uri = TikTok.link("https://www.tiktok.com/@unseen.j18/photo/7713650304541134119?_r=1")
        assertTrue(TikTok.isPhoto(uri))
        assertEquals("7713650304541134119", TikTok.id(uri))
        assertEquals("https://www.tiktok.com/@unseen.j18/video/7713650304541134119?_r=1", TikTok.extractorUrl(uri))
    }

    @Test
    fun shortLinksRemainResolvable() {
        listOf(
                "https://vm.tiktok.com/ZABC12/",
                "https://vt.tiktok.com/ZAbc12/",
                "https://www.tiktok.com/t/ZAbc12/",
            )
            .forEach {
                assertEquals(it, TikTok.link(it).toString())
            }
    }

    @Test
    fun rejectsUnsupportedSources() {
        listOf(
                "file:///private",
                "http://vm.tiktok.com/abcd",
                "https://vm.tiktok.com.example.com/abcd",
                "https://bad@vm.tiktok.com/abcd",
                "https://vt.tiktok.com:8080/abcd",
                "https://www.tiktok.com/@name",
                "https://vm.tiktok.com/%2e%2e",
            )
            .forEach {
                assertTrue(it, runCatching { TikTok.link(it) }.isFailure)
            }
    }

    @Test
    fun renderGraphUsesIndependentPitchAndTempo() {
        val filters =
            Edit(
                    1000,
                    3000,
                    .5f,
                    12f,
                    bass = 6f,
                    gain = 3f,
                    reverb = .5f,
                    fadeIn = .1f,
                    fadeOut = .2f,
                )
                .filters()
        listOf(
                "atrim=start=1.0:end=3.0",
                "asetrate=96000",
                "atempo=0.5",
                "bass=f=100",
                "aecho",
                "volume=3.0dB",
                "afade=t=in",
                "afade=t=out",
                "alimiter",
            )
            .forEach { assertTrue(filters.contains(it)) }
    }

    @Test
    fun editFlagsRenderedOnlyEffectsAndClampsFadeOut() {
        assertFalse(Edit(0, 2000, speed = 1.25f, pitch = -2f).hasRenderedOnlyEffects())
        assertTrue(Edit(0, 2000, bass = 6f).hasRenderedOnlyEffects())
        assertTrue(Edit(0, 2000, reverb = 0.5f).hasRenderedOnlyEffects())
        val filters = Edit(0, 1000, speed = 1.5f, fadeOut = 5f).filters()
        assertTrue(filters.contains("afade=t=out:st=0.0:"))
        assertFalse(filters.contains("st=-"))
    }
}
