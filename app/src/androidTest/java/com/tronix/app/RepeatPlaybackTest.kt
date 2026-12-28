package com.tronix.app

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tronix.app.service.Playback
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RepeatPlaybackTest {
    @Test
    fun repeatModesAtNaturalQueueBoundaries() = runBlocking {
        val test = InstrumentationRegistry.getInstrumentation()
        val context = test.targetContext
        val activity = test.startActivitySync(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        val audio = File.createTempFile("repeat-fixture", ".m4a", context.cacheDir)
        test.context.assets.open("field.m4a").use { input ->
            audio.outputStream().use { input.copyTo(it) }
        }
        val controller = withContext(Dispatchers.Main) {
            MediaController.Builder(
                context, SessionToken(context, ComponentName(context, Playback::class.java))
            ).buildAsync()
        }.get(15, TimeUnit.SECONDS)

        try {
            for (count in listOf(1, 2)) {
                for (mode in listOf(Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_ALL, Player.REPEAT_MODE_OFF)) {
                    withContext(Dispatchers.Main) {
                        controller.pause()
                        controller.shuffleModeEnabled = false
                        controller.repeatMode = mode
                        controller.setMediaItems(List(count) { i ->
                            MediaItem.Builder().setMediaId("repeat-$i")
                                .setUri(android.net.Uri.fromFile(audio)).build()
                        })
                        controller.prepare()
                        controller.play()
                    }
                    val observed = mutableListOf<String>()
                    var lastId = "repeat-0"
                    var lastPosition = 0L
                    var snapshot = ""
                    val reached = withTimeoutOrNull(14_000) {
                        while (true) {
                            val done = withContext(Dispatchers.Main) {
                                val id = controller.currentMediaItem?.mediaId.orEmpty()
                                val position = controller.currentPosition
                                val state = controller.playbackState
                                if (id.startsWith("repeat-") &&
                                    (id != lastId || position + 150 < lastPosition)
                                ) observed.add(id)
                                lastId = id
                                lastPosition = position
                                snapshot = "state=$state position=$position id=$id playing=${controller.isPlaying} error=${controller.playerError}"
                                if (mode == Player.REPEAT_MODE_OFF) state == Player.STATE_ENDED
                                else observed.size >= count
                            }
                            if (done) break
                            delay(35)
                        }
                        true
                    }
                    assertEquals("mode=$mode queue=$count observed=$observed $snapshot", true, reached)
                    withContext(Dispatchers.Main) {
                        assertEquals(mode, controller.repeatMode)
                        val expected = when (mode) {
                            Player.REPEAT_MODE_ONE -> List(count) { "repeat-0" }
                            Player.REPEAT_MODE_ALL -> (1..count).map { "repeat-${it % count}" }
                            else -> (1 until count).map { "repeat-$it" }
                        }
                        assertEquals("mode=$mode queue=$count", expected, observed)
                        if (mode == Player.REPEAT_MODE_OFF) {
                            assertEquals(count - 1, controller.currentMediaItemIndex)
                        }
                    }
                }
            }
        } finally {
            withContext(Dispatchers.Main) {
                controller.clearMediaItems()
                controller.repeatMode = Player.REPEAT_MODE_OFF
                controller.release()
                activity.finish()
            }
            audio.delete()
        }
    }

    @Test
    fun finiteLoopCountStopsAfterRequestedRepeats() = runBlocking {
        val test = InstrumentationRegistry.getInstrumentation()
        val context = test.targetContext
        val activity = test.startActivitySync(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        val audio = File.createTempFile("finite-loop", ".m4a", context.cacheDir)
        test.context.assets.open("field.m4a").use { input ->
            audio.outputStream().use { input.copyTo(it) }
        }
        val controller = withContext(Dispatchers.Main) {
            MediaController.Builder(
                context, SessionToken(context, ComponentName(context, Playback::class.java))
            ).buildAsync()
        }.get(15, TimeUnit.SECONDS)

        try {
            withContext(Dispatchers.Main) {
                controller.pause()
                controller.shuffleModeEnabled = false
                controller.setMediaItem(
                    MediaItem.Builder().setMediaId("previous").setUri(android.net.Uri.fromFile(audio)).build()
                )
                controller.prepare()
            }
            withTimeoutOrNull(5000) {
                while (withContext(Dispatchers.Main) { controller.playbackState != Player.STATE_READY }) delay(30)
                true
            }.let { assertEquals("Previous track must be ready", true, it) }
            withContext(Dispatchers.Main) {
                controller.setMediaItem(
                    MediaItem.Builder().setMediaId("finite-0")
                        .setUri(android.net.Uri.fromFile(audio)).build()
                )
                controller.sendCustomCommand(
                    SessionCommand(Playback.COMMAND_SET_LOOP, Bundle.EMPTY),
                    bundleOf(Playback.ARG_LOOP_COUNT to 2, Playback.ARG_LOOP_MEDIA_ID to controller.currentMediaItem?.mediaId),
                )
                controller.prepare()
                controller.play()
            }
            var wraps = 0
            var lastPosition = 0L
            var snapshot = ""
            val finished = withTimeoutOrNull(18_000) {
                while (true) {
                    val done = withContext(Dispatchers.Main) {
                        val pos = controller.currentPosition
                        if (lastPosition > 250 && pos + 150 < lastPosition) wraps++
                        lastPosition = pos
                        snapshot = "state=${controller.playbackState} repeat=${controller.repeatMode} pos=$pos wraps=$wraps extras=${controller.sessionExtras}"
                        controller.playbackState == Player.STATE_ENDED
                    }
                    if (done) break
                    delay(35)
                }
                true
            }
            assertEquals("Expected playback to finish after 2 repeats ($snapshot)", true, finished)
            assertEquals(2, wraps)
            withContext(Dispatchers.Main) {
                assertEquals(Player.REPEAT_MODE_OFF, controller.repeatMode)
                assertTrue(controller.sessionExtras.getInt(Playback.EXTRA_LOOP_TOTAL, 0) == 0)
            }
        } finally {
            withContext(Dispatchers.Main) {
                controller.clearMediaItems()
                controller.repeatMode = Player.REPEAT_MODE_OFF
                controller.release()
                activity.finish()
            }
            audio.delete()
        }
    }
}
