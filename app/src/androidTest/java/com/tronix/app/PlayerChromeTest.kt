package com.tronix.app

import android.animation.ValueAnimator
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import android.os.SystemClock
import android.view.InputDevice
import android.os.ParcelFileDescriptor
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.tronix.app.data.Playlist
import com.tronix.app.data.Sound
import com.tronix.app.media.Audio
import com.tronix.app.service.Playback
import com.tronix.app.service.item
import com.tronix.app.service.queueOrder
import com.tronix.app.ui.densityKey
import com.tronix.app.ui.glassKey
import com.tronix.app.ui.glassStyleKey
import com.tronix.app.ui.transparencyKey
import com.tronix.app.ui.settings
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayerChromeTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app = inst.targetContext.applicationContext as Tronix
    private val automation get() = inst.uiAutomation
    private val density get() = app.resources.displayMetrics.density

    @Test
    fun playerGesturesKeepTheSessionAndEditorBackRestoresIt() = runBlocking {
        val sounds = listOf(
            fixture("Bright cover", Color.rgb(255, 232, 185), seconds = 180),
            fixture("Dark cover", Color.rgb(22, 18, 60)),
            fixture("Missing cover", null),
        )
        val reduceMotion = booleanPreferencesKey("reduceMotion")
        val amoled = booleanPreferencesKey("amoled")
        val preferences = app.settings.data.first()
        app.settings.edit {
            it[reduceMotion] = false
            it[amoled] = false
        }
        val activity = inst.startActivitySync(
            Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        val player = withContext(Dispatchers.Main) {
            MediaController.Builder(app, SessionToken(app, ComponentName(app, Playback::class.java)))
                .buildAsync()
        }.get(15, TimeUnit.SECONDS)
        try {
            withContext(Dispatchers.Main) {
                player.setMediaItems(sounds.map { it.item(app) }, 0, 0L)
                player.shuffleModeEnabled = true
                player.repeatMode = Player.REPEAT_MODE_ALL
                player.prepare()
                player.play()
            }
            await("playing") { onMain { player.isPlaying && player.currentPosition > 100 } }
            val before = onMain { player.currentPosition }
            var transportEvents = 0
            val listener = object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    if (events.containsAny(
                            Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_POSITION_DISCONTINUITY,
                            Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                            Player.EVENT_REPEAT_MODE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION,
                        )
                    ) {
                        android.util.Log.i("TronixInteraction", "transport change at ${player.currentPosition} ms, index ${player.currentMediaItemIndex}")
                        transportEvents++
                    }
                }
            }
            onMain { player.addListener(listener) }

            profileFrames(activity, "player") {
                tap(node("Open Now Playing"))
                node("NOW PLAYING")
                back() // Interrupt expansion before it settles.
                tap(node("Open Now Playing"))
                node("NOW PLAYING")
                node("Playback position")
                SystemClock.sleep(400)
                await("header reaches its resting position") {
                    if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
                    (bounds("NOW PLAYING")?.exactCenterY() ?: Float.MAX_VALUE) < 65 * density
                }
                val header = node("NOW PLAYING")

                // A system-canceled gesture beyond the commit threshold must spring back.
                val x = header.exactCenterX()
                val y = header.exactCenterY()
                val down = pointer(MotionEvent.ACTION_DOWN, x, y)
                pointer(MotionEvent.ACTION_MOVE, x, y + 15 * density, down)
                pointer(MotionEvent.ACTION_MOVE, x, y + 140 * density, down)
                if (ValueAnimator.areAnimatorsEnabled()) {
                    await("header follows the drag") {
                        if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
                        (bounds("NOW PLAYING")?.exactCenterY() ?: y) > y + 60 * density
                    }
                } else {
                    SystemClock.sleep(170)
                    assertEquals(y, node("NOW PLAYING").exactCenterY(), density * 3)
                }
                pointer(MotionEvent.ACTION_CANCEL, x, y + 140 * density, down)
                await("canceled drag settles back") {
                    if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
                    (bounds("NOW PLAYING")?.exactCenterY() ?: Float.MAX_VALUE) < y + 6 * density
                }

                drag(node("NOW PLAYING"), 45 * density)
                await("short drag settles back") {
                    (bounds("NOW PLAYING")?.exactCenterY() ?: Float.MAX_VALUE) < y + 6 * density
                }
                clickAction("Collapse Now Playing")
                tap(node("Open Now Playing"))
                await("player ready for swipe") {
                    (bounds("NOW PLAYING")?.exactCenterY() ?: Float.MAX_VALUE) < y + 6 * density
                }
                drag(node("NOW PLAYING"), 145 * density)
                node("Open Now Playing")
            }
            onMain {
                player.removeListener(listener)
                assertEquals(0, transportEvents)
                assertTrue(player.isPlaying)
                assertTrue(player.currentPosition > before)
                assertTransport(player, sounds, 0, true)
            }

            // Replace artwork while the spring is still opening, including a missing image.
            tap(node("Open Now Playing"))
            node("NOW PLAYING")
            onMain { player.seekTo(1, 1200) }
            node("Dark cover")
            saveScreenshot("dark")
            onMain {
                player.seekTo(2, 4000)
                player.pause()
            }
            node("Missing cover")
            await("paused at requested position") {
                onMain { !player.playWhenReady && player.currentPosition in 3900..4250 }
            }

            val slider = node("Playback position")
            val sliderY = slider.exactCenterY()
            val startX = slider.left + slider.width() * .12f
            val endX = slider.left + slider.width() * .73f
            val scrubDown = pointer(MotionEvent.ACTION_DOWN, startX, sliderY)
            for (step in 1..14) {
                SystemClock.sleep(21)
                val xAtStep = startX + (endX - startX) * step / 14
                pointer(MotionEvent.ACTION_MOVE, xAtStep, sliderY, scrubDown)
            }
            SystemClock.sleep(40)
            pointer(MotionEvent.ACTION_MOVE, endX, sliderY, scrubDown)
            await("scrubber under the held finger") {
                (accessibilityNode("Playback position")?.rangeInfo?.current ?: 0f) in 29_000f..37_000f
            }
            assertTrue(onMain { player.currentPosition in 3900..4250 })
            pointer(MotionEvent.ACTION_UP, endX, sliderY, scrubDown)
            await("seek applied on release") { onMain { player.currentPosition in 29_000..37_000 } }

            val held = onMain { player.currentPosition }
            val fineDown = pointer(MotionEvent.ACTION_DOWN, startX, sliderY)
            val middle = slider.exactCenterX()
            for (step in 1..10) {
                SystemClock.sleep(21)
                pointer(MotionEvent.ACTION_MOVE, startX + (middle - startX) * step / 10, sliderY, fineDown)
            }
            await("normal scrub starts") {
                (accessibilityNode("Playback position")?.rangeInfo?.current ?: 0f) in 19_000f..26_000f
            }
            val upY = sliderY - 64 * density
            pointer(MotionEvent.ACTION_MOVE, middle, upY, fineDown)
            // Cached accessibility nodes keep the position from before a move. Refresh until it settles.
            var anchor = requireNotNull(accessibilityNode("Playback position")?.rangeInfo).current
            await("the precise scrub settles") {
                SystemClock.sleep(150)
                if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
                val now = accessibilityNode("Playback position")?.rangeInfo?.current ?: -1f
                (now == anchor).also { anchor = now }
            }
            pointer(MotionEvent.ACTION_MOVE, endX, upY, fineDown)
            await("fine scrub moves one tenth as far") {
                if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
                val value = accessibilityNode("Playback position")?.rangeInfo?.current ?: 0f
                value - anchor in 850f..1200f
            }
            pointer(MotionEvent.ACTION_CANCEL, endX, upY, fineDown)
            await("cancelling a scrub restores the paused position") {
                val value = accessibilityNode("Playback position")?.rangeInfo?.current ?: 0f
                kotlin.math.abs(value - held) < 250 && onMain { player.currentPosition == held }
            }

            tap(node("Edit sound"))
            node("Preview selection")
            setText("Start", "00:00.500")
            setText("End", "00:01.900")
            // Wait for both edits to reach the preview before starting the loop.
            node("00:00.500 → 00:01.900")
            clickAction("Loop A–B")
            await("loop preview running") {
                onMain {
                    player.currentMediaItem?.mediaId == "preview-" + sounds[2].id &&
                        player.isPlaying && player.repeatMode == Player.REPEAT_MODE_ONE
                }
            }
            var previewPeak = 0L
            await("A–B loop crosses its clipped end") {
                onMain {
                    val position = player.currentPosition
                    val wrapped = previewPeak >= 900 && position + 450 < previewPeak
                    previewPeak = maxOf(previewPeak, position)
                    wrapped && player.currentMediaItem?.mediaId == "preview-" + sounds[2].id
                }
            }
            back()
            node("NOW PLAYING")
            clickAction("Collapse Now Playing")
            node("Open Now Playing")
            await("original queue restored after editor exit") {
                onMain {
                    player.currentMediaItem?.mediaId == sounds[2].id &&
                        player.currentPosition in 29_000..37_000 && !player.playWhenReady
                }
            }
            onMain { assertTransport(player, sounds, 2, false) }

            app.settings.edit {
                it[reduceMotion] = true
                it[amoled] = true
            }
            onMain { player.seekTo(0, 4000) }
            tap(node("Open Now Playing"))
            node("Bright cover")
            saveScreenshot("bright-amoled")
            val still = node("NOW PLAYING")
            val stillX = still.exactCenterX()
            val stillY = still.exactCenterY()
            val reducedDown = pointer(MotionEvent.ACTION_DOWN, stillX, stillY)
            pointer(MotionEvent.ACTION_MOVE, stillX, stillY + 18 * density, reducedDown)
            pointer(MotionEvent.ACTION_MOVE, stillX, stillY + 145 * density, reducedDown)
            SystemClock.sleep(170)
            assertEquals(stillY, node("NOW PLAYING").exactCenterY(), density * 3)
            pointer(MotionEvent.ACTION_UP, stillX, stillY + 145 * density, reducedDown)
            node("Open Now Playing")
            saveScreenshot("floating")
            clickAction("Settings")
            clickAction("Appearance")
            clickAction("Motion")
            node("Reduce motion")
            onMain { assertTransport(player, sounds, 0, false) }
        } finally {
            onMain {
                player.clearMediaItems()
                player.release()
                activity.finish()
            }
            app.settings.edit {
                preferences[reduceMotion]?.let { old -> it[reduceMotion] = old } ?: it.remove(reduceMotion)
                preferences[amoled]?.let { old -> it[amoled] = old } ?: it.remove(amoled)
            }
            for (sound in sounds) {
                app.db.library().remove(sound)
                File(app.filesDir, sound.file).delete()
                sound.art?.let { File(app.filesDir, it).delete() }
            }
        }
    }

    @Test
    fun selectingSoundsKeepsContextAndPlaylistPickerAppendsInOrder() = runBlocking {
        val prefix = "Revision ${UUID.randomUUID().toString().take(5)}"
        val alpha = fixture("$prefix Alpha", Color.CYAN)
        val beta = fixture("$prefix Beta", Color.BLUE)
        val gamma = fixture("$prefix Gamma", null)
        val dao = app.db.library()
        val mix = Playlist(UUID.randomUUID().toString(), "$prefix mix")
        dao.add(mix)
        val preferences = app.settings.data.first()
        val activity = inst.startActivitySync(
            Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        val player = withContext(Dispatchers.Main) {
            MediaController.Builder(app, SessionToken(app, ComponentName(app, Playback::class.java)))
                .buildAsync()
        }.get(15, TimeUnit.SECONDS)
        try {
            clickAction(gamma.title)
            await("Home plays the tapped sound") { onMain { player.currentMediaItem?.mediaId == gamma.id } }
            node("Home")
            node("Open Now Playing")
            assertNull(bounds("NOW PLAYING"))

            clickAction("Library")
            node("Search sounds")
            if (profiling) {
                val metrics = activity.resources.displayMetrics
                val x = metrics.widthPixels / 2
                val lower = (metrics.heightPixels * .70f).toInt()
                val upper = (metrics.heightPixels * .36f).toInt()
                profileFrames(activity, "library") {
                    repeat(4) {
                        drag(Rect(x, lower, x + 1, lower + 1), (upper - lower).toFloat())
                        SystemClock.sleep(220)
                        drag(Rect(x, upper, x + 1, upper + 1), (lower - upper).toFloat())
                        SystemClock.sleep(220)
                    }
                }
            }
            clickAction(beta.title)
            await("Library plays the tapped sound") { onMain { player.currentMediaItem?.mediaId == beta.id } }
            node("Search sounds")
            clickAction("Open Now Playing")
            node("NOW PLAYING")
            for ((choice, expected) in listOf("Infinite" to "Loop · ∞", "All" to "Loop · All", "Off" to "Loop")) {
                await("loop dock") { listOf("Loop", "Loop · ∞", "Loop · All").any { bounds(it) != null } }
                clickAction(listOf("Loop", "Loop · ∞", "Loop · All").first { bounds(it) != null })
                clickAction(choice)
                node(expected)
            }
            val loopButton = listOf("Loop", "Loop · ∞", "Loop · All").first { bounds(it) != null }
            clickAction(loopButton)
            for (option in listOf("Off", "Infinite", "1 time", "2 times", "5 times", "10 times", "25 times", "All")) {
                node(option)
            }
            clickAction("2 times")
            node("Loop · 2/2×")
            clickAction("Loop · 2/2×")
            clickAction("Off")
            node("Loop")
            clickAction("Collapse Now Playing")
            node("Search sounds")

            clickAction("Playlists")
            reach(mix.name)
            clickAction(mix.name)
            clickAction("Add sounds")
            setText("Search library sounds", prefix)
            clickAction(gamma.title)
            clickAction(beta.title)
            clickAction("Add selected (2)")
            withTimeoutForPlaylist(mix.id, listOf(beta.id, gamma.id))
            clickAction("Add sounds")
            setText("Search library sounds", prefix)
            node("Already in playlist")
            clickAction(alpha.title)
            clickAction("Add selected (1)")
            withTimeoutForPlaylist(mix.id, listOf(beta.id, gamma.id, alpha.id))

            clickAction(gamma.title)
            await("playlist plays the selected item") {
                onMain {
                    player.currentMediaItem?.mediaId == gamma.id &&
                        (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId } ==
                        listOf(beta.id, gamma.id, alpha.id)
                }
            }
            node(mix.name)
            clickAction("Open Now Playing")
            node("NOW PLAYING")
            back()
            node(mix.name)
            clickAction("Sound actions")
            node("Close sound actions")
            clickAction("Like")
            kotlinx.coroutines.withTimeout(6000) {
                dao.sounds().first { sounds -> sounds.any { it.id == beta.id && it.liked } }
            }
            clickAction("Sound actions")
            clickAction("Unlike")
            kotlinx.coroutines.withTimeout(6000) {
                dao.sounds().first { sounds -> sounds.any { it.id == beta.id && !it.liked } }
            }
            clickAction("Sound actions")
            clickAction("Edit metadata")
            node("Description")
            clickAction("Cancel")
            onMain {
                player.pause()
                player.shuffleModeEnabled = true
            }
            val originalOrder = onMain { player.queueOrder() }
            clickAction("Sound actions")
            clickAction("Play next")
            await("action sheet inserts a sound next") {
                onMain {
                    val next = player.currentMediaItemIndex + 1
                    player.mediaItemCount == 4 && next in 1 until player.mediaItemCount &&
                        player.nextMediaItemIndex == next && player.getMediaItemAt(next).mediaId == beta.id &&
                        player.queueOrder().filter { it != next }.map { if (it > next) it - 1 else it } == originalOrder
                }
            }
            clickAction("Sound actions")
            clickAction("Add to queue")
            await("action sheet appends to the queue") {
                onMain { player.mediaItemCount == 5 && player.queueOrder().last() == 4 &&
                    player.getMediaItemAt(4).mediaId == beta.id }
            }
            onMain { player.shuffleModeEnabled = false }

            clickAction("Settings")
            clickAction("Appearance")
            reach("Liquid Glass")
            saveScreenshot("liquid")
            clickAction("Frosted Glass")
            reach("Player transparency")
            moveSlider(1f, .8f)
            kotlinx.coroutines.withTimeout(6000) {
                app.settings.data.first { it[transparencyKey] == .8f && it[glassStyleKey] == "Frosted" }
            }
            node("Previous")
            node("Next")
            saveScreenshot("frosted")
            clickAction("Subtle")
            scrollBackTo("Layout")
            clickAction("Layout")
            clickAction("Compact")
            kotlinx.coroutines.withTimeout(6000) {
                app.settings.data.first { it[glassKey] == "Subtle" && it[densityKey] == "Compact" }
            }
            clickAction("Open Now Playing")
            node("NOW PLAYING")
            back()
            node("Interface density")
            onMain { activity.recreate() }
            await("settings activity recreated") {
                onMain {
                    ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED)
                        .any { it is MainActivity && it !== activity }
                }
            }
            fun selected(label: String) =
                generateSequence(accessibilityNode(label)) { it.parent }.take(3).any {
                    it.isSelected || (it.isCheckable && it.isChecked)
                }
            await("density survives recreation") { selected("Compact") }
            clickAction("Colors")
            reach("Subtle")
            await("glass survives recreation") { selected("Subtle") && selected("Frosted Glass") }
        } finally {
            onMain {
                player.clearMediaItems()
                player.release()
                activity.finish()
            }
            app.settings.edit {
                preferences[glassStyleKey]?.let { old -> it[glassStyleKey] = old } ?: it.remove(glassStyleKey)
                preferences[transparencyKey]?.let { old -> it[transparencyKey] = old } ?: it.remove(transparencyKey)
                preferences[glassKey]?.let { old -> it[glassKey] = old } ?: it.remove(glassKey)
                preferences[densityKey]?.let { old -> it[densityKey] = old } ?: it.remove(densityKey)
            }
            dao.remove(mix)
            for (sound in listOf(alpha, beta, gamma)) {
                dao.remove(sound)
                File(app.filesDir, sound.file).delete()
                sound.art?.let { File(app.filesDir, it).delete() }
            }
        }
    }

    @Test
    fun searchResultsStayVisibleAboveTheKeyboard() = runBlocking {
        val prefix = UUID.randomUUID().toString().take(5)
        val sounds = listOf(fixture("$prefix Harbor", Color.CYAN), fixture("$prefix Meadow", Color.YELLOW))
        val activity = inst.startActivitySync(
            Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        fun keyboardHeight() = onMain {
            androidx.core.view.ViewCompat.getRootWindowInsets(activity.window.decorView)
                ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())?.bottom ?: 0
        }
        try {
            clickTab("Library")
            node("Search sounds")
            clickTab("Quick search")
            node("Close search")
            await("keyboard opens") { keyboardHeight() > 0 }
            SystemClock.sleep(800)
            setText("Search sounds", "$prefix Harbor")
            await("the search bar sits on the keyboard") {
                if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
                val keyboardTop = onMain { activity.window.decorView.height } - keyboardHeight()
                val bar = bounds("Close search") ?: return@await false
                keyboardTop - bar.bottom in 0..(60 * density).toInt()
            }
            assertTrue("The matching sound is on screen", node(sounds.first().title).top > 0)
        } finally {
            onMain { activity.finish() }
            withContext(Dispatchers.IO) {
                for (sound in sounds) {
                    app.db.library().remove(sound)
                    File(app.filesDir, sound.file).delete()
                    sound.art?.let { File(app.filesDir, it).delete() }
                }
            }
        }
    }

    @Test
    fun expandingSearchFiltersLibraryAndRestoresTabs() = runBlocking {
        val dao = app.db.library()
        val prefix = UUID.randomUUID().toString().take(5)
        val sounds = listOf(
            fixture("$prefix North", Color.rgb(32, 119, 148)),
            fixture("$prefix South", Color.rgb(246, 169, 94)),
            fixture("$prefix East", Color.rgb(72, 40, 144)),
            fixture("$prefix West", Color.rgb(235, 108, 141)),
        )
        sounds.forEach { dao.like(it.id) }
        val activity = inst.startActivitySync(
            Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        try {
            node("Liked Sounds")
            saveScreenshot("rail")
            tap(node("Quick search"))
            node("Close search")
            setText("Search sounds", "$prefix North")
            await("search shows only the requested direction") {
                bounds(sounds.first().title) != null && bounds(sounds.last().title) == null
            }
            saveScreenshot("search")
            // The keyboard can still be repositioning the dock after typing.
            clickAction("Close search")
            node("Quick search")
            node(sounds.last().title)
            node("Recently added")
            clickTab("Library")
            await("Home closed") { bounds("Recently added") == null }
            // The field in Library keeps its position. Only Quick search opens at the bottom.
            val field = node("Search sounds")
            tap(field)
            node("Close search")
            setText("Search sounds", "$prefix Missing")
            node("No matching sounds")
            assertTrue("The search stays in the Library header",
                kotlin.math.abs(field.centerY() - node("Close search").centerY()) < 32 * density)
            assertNull(bounds(sounds.first().title))
            saveScreenshot("inline-empty")
            setText("Search sounds", "$prefix North")
            node(sounds.first().title)
            saveScreenshot("inline-result")
            clickAction("Close search")
            clickAction("Select sounds")
            node("Finish selecting")
            clickAction(sounds.first().title)
            node("1")
            clickTab("Home")
            node("Recently added")
            clickTab("Library")
            node("1")
            clickAction("Finish selecting")
            node("Select sounds")
            if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            dao.like(sounds.first().id)
            clickAction("Filter")
            // The pop-up is a separate window. Wait until the filter choices have focus.
            SystemClock.sleep(400)
            if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            tap(node("Liked"))
            node("Clear filter")
            await("filter hides the unliked sound") { bounds(sounds.first().title) == null }
            clickAction("Quick search")
            node("Close search")
            setText("Search sounds", "$prefix North")
            node(sounds.first().title)
            clickAction("Close search")
            node("Clear filter")
            node("Quick search")
            clickAction("Settings")
            node("Appearance")
            saveScreenshot("sections")
        } finally {
            onMain { activity.finish() }
            withContext(Dispatchers.IO) {
                for (sound in sounds) {
                    dao.remove(sound)
                    File(app.filesDir, sound.file).delete()
                    sound.art?.let { File(app.filesDir, it).delete() }
                }
            }
        }
    }

    @Test
    fun transportAfterEditorPreview() = runBlocking<Unit> {
        val sound = fixture("Editor transport with a title that wraps to two lines", null)
        val activity = inst.startActivitySync(
            Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        val player = withContext(Dispatchers.Main) {
            MediaController.Builder(app, SessionToken(app, ComponentName(app, Playback::class.java)))
                .buildAsync()
        }.get(15, TimeUnit.SECONDS)
        try {
            onMain {
                player.setMediaItem(sound.item(app))
                player.repeatMode = Player.REPEAT_MODE_OFF
                player.prepare()
                player.play()
            }
            await("playing") { onMain { player.isPlaying } }
            tap(node("Open Now Playing"))
            node("Playback position")
            SystemClock.sleep(500)
            tap(node("Edit sound"))
            setText("Start", "00:04.784")
            clickAction("Import sounds")
            node("Public video link")
            back()
            node("Preview selection")
            await("Import preserves the exact trim start") {
                accessibilityNode("Start")?.text?.toString()?.contains("04.784") == true ||
                    bounds("00:04.784 → 00:45.000") != null
            }
            clickAction("Reset range")
            clickAction("Preview selection")
            await("preview") { onMain { player.currentMediaItem?.mediaId == "preview-" + sound.id } }
            back()
            await("original playing") { onMain { player.currentMediaItem?.mediaId == sound.id && player.isPlaying } }
            node("Playback position")
            SystemClock.sleep(500)
            tap(node("Pause"))
            await("paused by tap") { onMain { !player.playWhenReady } }
            SystemClock.sleep(350)
            tap(node("Play"))
            await("resumed by tap") { onMain { player.isPlaying } }

            tap(node("Edit sound"))
            clickAction("Preview selection")
            await("live preview") { onMain { player.currentMediaItem?.mediaId == "preview-" + sound.id && player.isPlaying } }
            clickAction("Effects")
            node("Pitch")
            moveSlider(2f, 1.25f)
            await("live speed") { onMain { player.isPlaying && player.playbackParameters.speed == 1.25f } }
            moveSlider(12f, 6f)
            await("live pitch with speed retained") { onMain {
                player.isPlaying && player.playbackParameters.speed == 1.25f &&
                    player.playbackParameters.pitch in 1.41f..1.42f
            } }
            back()
            await("normal playback restored") { onMain {
                player.currentMediaItem?.mediaId == sound.id && player.playbackParameters.speed == 1f &&
                    player.playbackParameters.pitch == 1f
            } }
            clickAction("Collapse Now Playing")
            clickAction("Import sounds")
            node("Public video link")
            clickAction("Open Now Playing")
            node("NOW PLAYING")
            back()
            node("Public video link")
            back()
            node("Recently added")
        } finally {
            onMain {
                player.clearMediaItems()
                player.release()
                activity.finish()
            }
            app.db.library().remove(sound)
            File(app.filesDir, sound.file).delete()
        }
    }

    @Test
    fun libraryClearsPlayerAndLongTrackKeepsControls() = runBlocking {
        val sounds = (1..10).map { i ->
            fixture(if (i == 10) "A very long title to check the two line player layout and mini-player"
                else "Library row $i", Color.HSVToColor(floatArrayOf(i * 31f, .78f, .86f)),
                // Keep the active row stable through a slow emulator's entire navigation sequence.
                seconds = if (i == 10) 180 else 45)
        }
        val activity = inst.startActivitySync(
            Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        val player = withContext(Dispatchers.Main) {
            MediaController.Builder(app, SessionToken(app, ComponentName(app, Playback::class.java)))
                .buildAsync()
        }.get(15, TimeUnit.SECONDS)
        try {
            onMain {
                player.shuffleModeEnabled = false
                player.setMediaItems(sounds.reversed().map { it.item(app) }, 0, 0L)
                player.prepare()
                player.play()
            }
            node("Open Now Playing")
            clickAction("Library")
            node("Search sounds")
            saveScreenshot("library")
            val dockTop = node("Open Now Playing").top
            val center = activity.resources.displayMetrics.widthPixels / 2
            val touch = Rect(center, dockTop / 2, center + 1, dockTop / 2 + 1)
            // Compose moves the same nodes during the slide. The accessibility cache
            // can still hold their pre-scroll bounds after the animation finishes.
            fun dockMoved(collapsed: Boolean): Boolean {
                if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
                val top = bounds("Open Now Playing")?.top ?: return false
                return if (collapsed) top > dockTop + 35 * density && bounds("Quick search") == null
                else kotlin.math.abs(top - dockTop) <= 2 * density && bounds("Quick search") != null
            }
            drag(touch, -100 * density)
            await("scroll moves the mini-player down and hides navigation") {
                dockMoved(collapsed = true)
            }
            saveScreenshot("collapsed-navigation")
            drag(touch, 155 * density)
            await("reverse scroll restores the navigation bar") {
                dockMoved(collapsed = false)
            }
            node("Library row 9")
            val scroll = generateSequence(accessibilityNode("Library row 9")) { it.parent }
                .first { it.isScrollable }
            for (step in 1..12) {
                if (!scroll.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) break
                SystemClock.sleep(450)
            }
            // Other tests may leave older sounds below these rows, so use whichever row is last.
            fun lastMenu(): Rect? {
                val menus = mutableListOf<Rect>()
                fun collect(node: AccessibilityNodeInfo) {
                    if (node.isVisibleToUser && node.contentDescription?.toString() == "Sound actions")
                        menus += Rect().also(node::getBoundsInScreen)
                    for (i in 0 until node.childCount) node.getChild(i)?.let(::collect)
                }
                automation.rootInActiveWindow?.let(::collect)
                return menus.maxByOrNull { it.bottom }
            }
            // With a transparent dock the last row can first become visible behind it.
            await("last row clears the fade and player") {
                if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
                val last = lastMenu() ?: return@await false
                val mini = bounds("Open Now Playing") ?: return@await false
                last.bottom + 28 * density < mini.top
            }
            saveScreenshot("library-end")
            tap(lastMenu()!!)
            node("Close sound actions")
            back()
            clickAction("Open Now Playing")
            node("Playback position")
            node(sounds.last().title)
            node("Edit sound")
            saveScreenshot("long-title")
            clickAction("Effects")
            node("1.00×")
            saveScreenshot("effects")
            back()
            node("Playback position")
            tap(node("Edit sound"))
            node("Preview selection")
            saveScreenshot("trim")
            clickAction("Effects")
            node("Pitch")
            saveScreenshot("sound-effects")
            clickAction("Export")
            node("Export title")
            saveScreenshot("export")
            back()
            clickAction("Open queue")
            node("Reorder Library row 9")
            SystemClock.sleep(350)
            saveScreenshot("queue")
            assertNull("No duplicate mini-player", bounds("Open Now Playing"))
            // Do not drag from cached bounds recorded while the queue was sliding in.
            if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            val handle = node("Reorder Library row 9")
            val target = node("Reorder Library row 8")
            drag(handle, target.exactCenterY() - handle.exactCenterY())
            await("queue move preserves the playing track") {
                onMain {
                    player.getMediaItemAt(2).mediaId == sounds[8].id &&
                        player.currentMediaItem?.mediaId == sounds.last().id
                }
            }
            onMain { player.pause() }
            val saved = onMain { List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId } }
            val position = onMain { player.currentPosition }
            clickAction("Clear All")
            await("queue cleared") { onMain { player.mediaItemCount == 0 } }
            node("Browse library")
            await("Save is disabled on an empty queue") {
                generateSequence(accessibilityNode("Save")) { it.parent }.take(3).any { !it.isEnabled }
            }
            clickAction("Undo")
            await("Undo restores queue order, paused position and track") {
                onMain {
                    !player.playWhenReady && player.currentMediaItem?.mediaId == sounds.last().id &&
                        kotlin.math.abs(player.currentPosition - position) < 250 &&
                        saved == List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }
                }
            }
            val order = onMain {
                player.shuffleModeEnabled = true
                player.queueOrder().also { player.seekToDefaultPosition(it.first()) }
            }
            await("Shuffle next matches the displayed order") {
                onMain { player.nextMediaItemIndex == order[1] }
            }
            // LazyColumn can retain the previously visible row across a shuffle.
            // The current window is first here, so reveal the start before checking the label.
            scrollBackTo("UP NEXT")
            node("UP NEXT")
            onMain {
                player.sendCustomCommand(
                    androidx.media3.session.SessionCommand(Playback.COMMAND_SET_SHUFFLE_ORDER, Bundle.EMPTY),
                    Bundle().apply {
                        putIntArray("order", order.toMutableList().apply { add(1, removeAt(2)) }.toIntArray())
                    },
                )
            }.get(5, TimeUnit.SECONDS)
            await("Moving a shuffled row changes next and preserves the current item") {
                onMain { player.currentMediaItemIndex == order.first() &&
                    player.nextMediaItemIndex == order[2] && player.queueOrder()[2] == order[1] }
            }
            onMain { player.shuffleModeEnabled = false }
        } finally {
            onMain {
                player.clearMediaItems()
                player.release()
                activity.finish()
            }
            withContext(Dispatchers.IO) {
                for (sound in sounds) {
                    app.db.library().remove(sound)
                    File(app.filesDir, sound.file).delete()
                    File(app.filesDir, sound.art!!).delete()
                }
            }
        }
    }

    @Test
    fun miniPlayerReplaysAnEndedSound() = runBlocking {
        val sound = fixture("End-of-queue replay", null, seconds = 2)
        val activity = inst.startActivitySync(
            Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        val player = withContext(Dispatchers.Main) {
            MediaController.Builder(app, SessionToken(app, ComponentName(app, Playback::class.java)))
                .buildAsync()
        }.get(15, TimeUnit.SECONDS)
        try {
            onMain {
                player.setMediaItem(sound.item(app))
                player.repeatMode = Player.REPEAT_MODE_OFF
                player.prepare()
                player.play()
            }
            await("one sound reaches the natural end") { onMain { player.playbackState == Player.STATE_ENDED } }
            clickAction("Play")
            await("Play starts the ended sound again") {
                onMain { player.isPlaying && player.currentPosition in 20..1700 }
            }
        } finally {
            onMain {
                player.clearMediaItems()
                player.release()
                activity.finish()
            }
            app.db.library().remove(sound)
            File(app.filesDir, sound.file).delete()
        }
    }

    @Test
    fun deletingASecondSoundKeepsTheFirstDeleted() = runBlocking<Unit> {
        val dao = app.db.library()
        val prefix = "Delete ${UUID.randomUUID().toString().take(4)}"
        val first = fixture("$prefix one", null)
        val second = fixture("$prefix two", null)
        val activity = openApp()
        try {
            clickAction("Library")
            deleteFromLibrary(first.title)
            node("Deleted ${first.title}")
            deleteFromLibrary(second.title)
            node("Deleted ${second.title}")
            await("the first sound stays deleted") { runBlocking { dao.get(first.id) } == null }
            assertFalse("its audio file is removed", File(app.filesDir, first.file).exists())
            clickAction("Undo")
            node(second.title)
            assertNotNull("Undo keeps the second sound", dao.get(second.id))
            assertNull(bounds(first.title))
        } finally {
            onMain { activity.finish() }
            discard(first, second)
        }
    }

    @Test
    fun playlistCoverCanBeChosenFromTheMenu() = runBlocking<Unit> {
        val dao = app.db.library()
        val prefix = "Cover ${UUID.randomUUID().toString().take(4)}"
        val sound = fixture("$prefix sound", Color.MAGENTA)
        val mix = Playlist(UUID.randomUUID().toString(), "$prefix mix").also { dao.add(it) }
        val covers = androidx.datastore.preferences.core.stringSetPreferencesKey("playlistArtwork")
        val activity = openApp()
        try {
            clickAction("Library")
            node("Search sounds")
            clickTab("Playlists")
            reach(mix.name)
            clickAction(mix.name)
            clickAction("Playlist options")
            clickAction("Choose cover")
            node("Choose image from device")
            clickAction(sound.title)
            assertNotNull("the chosen cover is stored", kotlinx.coroutines.withTimeoutOrNull(6000) {
                app.settings.data.first { "${mix.id}:${sound.id}" in it[covers].orEmpty() }
            })
        } finally {
            onMain { activity.finish() }
            app.settings.edit { data ->
                data[covers] = data[covers].orEmpty().filterNot { it.startsWith(mix.id) }.toSet()
            }
            dao.remove(mix)
            discard(sound)
        }
    }

    @Test
    fun transportStaysStillBetweenShortAndLongTitles() = runBlocking<Unit> {
        val short = fixture("Tiny", Color.CYAN)
        val long = fixture("A very long title that always needs a second line in the player layout", Color.CYAN)
        val activity = openApp()
        val player = connect()
        try {
            onMain {
                player.shuffleModeEnabled = false
                player.setMediaItems(listOf(short, long).map { it.item(app) })
                player.prepare()
            }
            clickAction("Open Now Playing")
            node("Shuffle")
            SystemClock.sleep(1200)
            // Read the settled positions on both tracks, not the first frame
            // in which the expanding player's accessibility nodes appeared.
            if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            val before = node("Shuffle").top
            onMain { player.seekToNextMediaItem() }
            node(long.title)
            SystemClock.sleep(1200)
            if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            assertEquals("Controls keep their place", before.toFloat(), node("Shuffle").top.toFloat(), density * 1.5f)
        } finally {
            onMain { player.clearMediaItems(); player.release(); activity.finish() }
            discard(short, long)
        }
    }

    @Test
    fun miniPlayerArtworkFollowsPullsButStaysInItsRingOnSwipes() = runBlocking<Unit> {
        val color = Color.rgb(20, 240, 40)
        val sound = fixture("Held cover", color, seconds = 180)
        val activity = openApp()
        val player = connect()
        try {
            onMain {
                player.setMediaItems(listOf(sound.item(app)))
                player.prepare()
            }
            val bar = node("Open Now Playing")
            val screen = activity.resources.displayMetrics
            // The solid cover is the only exact match. The glass only carries a blurred tint of it.
            fun cover(): Rect? {
                val shot = automation.takeScreenshot() ?: return null
                val image = shot.copy(Bitmap.Config.ARGB_8888, false)
                val found = Rect(image.width, image.height, 0, 0)
                for (y in 0 until image.height step 4) for (x in 0 until image.width step 4) {
                    val c = image.getPixel(x, y)
                    if (kotlin.math.abs(Color.red(c) - 20) < 14 && kotlin.math.abs(Color.green(c) - 240) < 14 &&
                        kotlin.math.abs(Color.blue(c) - 40) < 14) found.union(x, y)
                }
                return found.takeIf { it.width() > 20 * density }
            }
            await("cover in the ring") { cover()?.let { it.top > screen.heightPixels / 2 } == true }
            SystemClock.sleep(700)
            val rest = cover()!!
            for (dx in listOf(-110f, 110f)) {
                val down = pointer(MotionEvent.ACTION_DOWN, bar.exactCenterX(), bar.exactCenterY())
                for (step in 1..8) {
                    SystemClock.sleep(16)
                    pointer(MotionEvent.ACTION_MOVE, bar.exactCenterX() + dx * density * step / 8, bar.exactCenterY(), down)
                }
                SystemClock.sleep(500)
                val held = cover()
                pointer(MotionEvent.ACTION_CANCEL, bar.exactCenterX(), bar.exactCenterY(), down)
                assertNotNull("Cover stays in view during a swipe", held)
                assertEquals("Cover stays in its ring", rest.exactCenterX(), held!!.exactCenterX(), 5 * density)
                SystemClock.sleep(500)
            }
            val down = pointer(MotionEvent.ACTION_DOWN, bar.exactCenterX(), bar.exactCenterY())
            val end = bar.exactCenterY() - screen.heightPixels * .72f
            for (step in 1..20) {
                SystemClock.sleep(16)
                pointer(MotionEvent.ACTION_MOVE, bar.exactCenterX(),
                    bar.exactCenterY() + (end - bar.exactCenterY()) * step / 20, down)
                if (step == 7) saveScreenshot("partial-pull")
            }
            SystemClock.sleep(600)
            val pulled = cover()
            saveScreenshot("pulled")
            pointer(MotionEvent.ACTION_UP, bar.exactCenterX(), end, down)
            node("Playback position")
            SystemClock.sleep(900)
            val opened = cover()!!
            assertNotNull("Cover stays in view during a pull", pulled)
            assertTrue("The player follows the finger: ${pulled!!.width()} of ${opened.width()} px",
                pulled.width() > opened.width() * .75f)
        } finally {
            onMain { player.clearMediaItems(); player.release(); activity.finish() }
            discard(sound)
        }
    }

    @Test
    fun navigationBarSlidesAwayWithoutPopping() = runBlocking<Unit> {
        val sounds = (1..12).map { fixture("Slide row $it", Color.WHITE) }
        fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(
            automation.executeShellCommand(command)).use { String(it.readBytes()).trim() }
        val scale = shell("settings get global animator_duration_scale")
        val activity = openApp()
        // Slow the slide down enough to photograph it. The app only notices while it is open.
        shell("settings put global animator_duration_scale 30")
        val player = connect()
        try {
            onMain {
                player.setMediaItems(listOf(sounds.last().item(app)))
                player.prepare()
            }
            val dockTop = node("Open Now Playing").top
            clickAction("Library")
            node("Slide row 12")
            // The page change is slowed down as well.
            SystemClock.sleep(11_000)
            val center = activity.resources.displayMetrics.widthPixels / 2
            val touch = Rect(center, dockTop / 2, center + 1, dockTop / 2 + 1)
            // Only the strip under the page: the bar crosses it last on its way out.
            fun strip(): Float {
                val image = automation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
                val height = (20 * density).toInt()
                val from = (32 * density).toInt()
                val pixels = IntArray((image.width / 3 - from) * height)
                image.getPixels(pixels, 0, image.width / 3 - from, from, image.height - height,
                    image.width / 3 - from, height)
                return pixels.sumOf { Color.red(it) + Color.green(it) + Color.blue(it) } / 3f / pixels.size
            }
            drag(touch, -100 * density)
            val light = mutableListOf(strip())
            val end = SystemClock.uptimeMillis() + 14_000
            while (SystemClock.uptimeMillis() < end) light += strip()
            Log.i("TronixDock", "strip light: $light")
            if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            assertNull("Navigation hides on scroll", bounds("Quick search"))
            val whole = light.max() - light.last()
            assertTrue("The bar crosses the strip: $light", whole > 3f)
            // It used to stop above the gesture area, where its last sliver vanished at full strength.
            val sliver = light.last { it != light.last() } - light.last()
            assertTrue("The last visible part must be faint, $sliver of $whole: $light", sliver < whole * .25f)
        } finally {
            shell("settings put global animator_duration_scale ${scale.takeIf { it.toFloatOrNull() != null } ?: "1"}")
            // Let the open app notice, or the next check runs in slow motion.
            SystemClock.sleep(1500)
            onMain { player.clearMediaItems(); player.release(); activity.finish() }
            discard(*sounds.toTypedArray())
        }
    }

    /** Runs a check inside Settings with chosen values, then puts the old ones back. */
    private fun withSettings(vararg start: androidx.datastore.preferences.core.Preferences.Pair<*>, check: () -> Unit) = runBlocking<Unit> {
        val before = app.settings.data.first()
        app.settings.edit { it.putAll(*start) }
        val activity = openApp()
        try {
            clickAction("Settings")
            node("About Sonicove")
            check()
        } finally {
            app.settings.edit { now ->
                now.clear()
                @Suppress("UNCHECKED_CAST")
                before.asMap().forEach { (key, value) -> now[key as androidx.datastore.preferences.core.Preferences.Key<Any>] = value }
            }
            onMain { activity.finish() }
        }
    }

    private fun saved() = runBlocking { app.settings.data.first() }

    private fun scrollBackTo(label: String) {
        val screen = app.resources.displayMetrics
        val x = screen.widthPixels / 2
        val y = screen.heightPixels / 3
        repeat(4) {
            if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            if (bounds(label) != null) return
            drag(Rect(x, y, x + 1, y + 1), screen.heightPixels * .5f)
            SystemClock.sleep(350)
        }
    }

    private fun reach(label: String): Rect {
        // Let the page finish opening before deciding that it needs a scroll.
        SystemClock.sleep(900)
        var last: Rect? = null
        repeat(12) {
            if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            // Behind the navigation bar is not reached yet, unless the page cannot scroll further.
            val now = bounds(label)
            val clear = inst.targetContext.resources.displayMetrics.heightPixels - 150 * density
            if (now != null && (now.bottom < clear || now == last)) return now
            last = now
            drag(Rect(0, 0, inst.targetContext.resources.displayMetrics.widthPixels,
                inst.targetContext.resources.displayMetrics.heightPixels), -260 * density)
            SystemClock.sleep(350)
        }
        return node(label)
    }

    @Test
    fun settingsSharesTheHeaderAndItsTabReturnsToTheList() = withSettings {
        node("SONICOVE")
        val title = node("Settings")
        assertTrue("The title sits below the shared header", title.top >= node("SONICOVE").bottom)
        clickAction("Library")
        node("Back to Settings")
        clickTab("Settings")
        clickAction("Storage & backup")
        node("Device storage")
        node("SONICOVE")
        clickTab("Settings")
        node("About Sonicove")
        await("the open page closes") {
            if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            bounds("Device storage") == null
        }
    }

    private fun textKey(name: String) = androidx.datastore.preferences.core.stringPreferencesKey(name)

    /** On a black page, any card behind a row lights up the empty space after its title. */
    private fun assertNoCardBehind(label: String) {
        var title = reach(label)
        // A page that is still coasting would put the control below the title under the sample.
        await("$label stops moving") {
            SystemClock.sleep(350)
            if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            val now = bounds(label)
            (now == title).also { if (now != null) title = now }
        }
        SystemClock.sleep(350)
        val image = automation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
        val x = title.right + (24 * density).toInt()
        val light = (title.top..title.bottom step 4).maxOf { y ->
            val pixel = image.getPixel(x, y)
            maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
        }
        assertTrue("$label sits on a card: $light", light <= 3)
    }

    @Test
    fun settingsRowsSitDirectlyOnThePage() = withSettings(com.tronix.app.ui.amoledKey.to(true)) {
        for (row in listOf("Appearance", "Storage & backup", "About Sonicove")) assertNoCardBehind(row)
        for ((page, rows) in listOf(
            "Appearance" to listOf("App colors", "Background", "Player glass"),
            "Playback" to listOf("Crossfade", "Skip silence", "Seek step duration"),
            "Library" to listOf("Listening statistics", "Show codec badge"),
            "Downloads & imports" to listOf("Import sounds & view history", "Notifications"),
            "Storage & backup" to listOf("Clear cache", "Back up library", "Restore"),
        )) {
            clickAction(page)
            node("Back to Settings")
            for (row in rows) assertNoCardBehind(row)
            clickTab("Settings")
            node("About Sonicove")
        }
    }

    @Test
    fun oneColorReplacesArtworkColors() = withSettings(com.tronix.app.ui.dynamicKey.to(true)) {
        clickAction("Appearance")
        reach("One color")
        assertNull("Swatches appear once they apply", bounds("Rose"))
        clickAction("One color")
        reach("Rose")
        clickAction("Rose")
        await("accent is saved") { saved()[textKey("accentTheme")] == "Rose" }
        assertEquals(false, saved()[com.tronix.app.ui.dynamicKey])
    }

    @Test
    fun ownColorsCanBeMixedOneByOne() {
        val colors = textKey("customColors")
        withSettings(com.tronix.app.ui.dynamicKey.to(true), colors.to("#FFB2D1,#8BE3FF,#FFCF8B")) {
            clickAction("Appearance")
            reach("My colors")
            clickAction("My colors")
            await("own colors are on") {
                saved()[booleanPreferencesKey("customPalette")] == true && saved()[com.tronix.app.ui.dynamicKey] == false
            }
            reach("Second color")
            clickAction("Second color")
            reach("Hue color")
            moveSlider(360f, 120f)
            await("only the second color changes") {
                val now = saved()[colors].orEmpty().split(",")
                now.size == 3 && now[0] == "#FFB2D1" && now[1] != "#8BE3FF" && now[2] == "#FFCF8B"
            }
            val green = Color.parseColor(saved()[colors]!!.split(",")[1])
            assertTrue("Hue 120 is green", Color.green(green) > Color.red(green) && Color.green(green) > Color.blue(green))
        }
    }

    /** Average light along the right edge, where no page puts content. */
    private fun edge(): FloatArray {
        SystemClock.sleep(1300)
        val image = automation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
        val sum = FloatArray(3)
        var count = 0
        for (y in image.height / 10 until image.height * 7 / 10 step 9) for (x in image.width - 16 until image.width - 4 step 3) {
            val pixel = image.getPixel(x, y)
            sum[0] += Color.red(pixel).toFloat(); sum[1] += Color.green(pixel).toFloat(); sum[2] += Color.blue(pixel).toFloat()
            count++
        }
        return FloatArray(3) { sum[it] / count }
    }

    @Test
    fun settingsBackgroundIsAsBrightAsTheOtherTabs() = withSettings(
        com.tronix.app.ui.ambientGlowKey.to(true), com.tronix.app.ui.amoledKey.to(false), com.tronix.app.ui.driftKey.to(false),
    ) {
        val settings = edge().sum()
        for (tab in listOf("Home", "Library", "Playlists")) {
            clickAction(tab)
            val other = edge().sum()
            Log.i("TronixDock", "light: Settings $settings, $tab $other")
            assertEquals("Settings matches $tab", other, settings, other * .06f)
        }
    }

    @Test
    fun backgroundColorChangesTheWholeApp() = withSettings(
        com.tronix.app.ui.ambientGlowKey.to(false), com.tronix.app.ui.amoledKey.to(true),
    ) {
        assertTrue("Starts black", edge().sum() < 3f)
        fun canPick(label: String): Boolean {
            if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            val choice = generateSequence(accessibilityNode(label)) { it.parent }.take(3).firstOrNull { it.isCheckable || it.isClickable }
            return choice?.isEnabled == true
        }
        clickAction("Appearance")
        reach("AMOLED black")
        reach("Midnight")
        assertNull("Black is a switch, not a color", bounds("Black"))
        assertFalse("Colors are locked while AMOLED black is on", canPick("Midnight"))
        clickAction("AMOLED black")
        await("AMOLED black is off") { saved()[com.tronix.app.ui.amoledKey] == false }
        await("colors unlock") { canPick("Midnight") }
        clickAction("Midnight")
        await("background is saved") { saved()[textKey("background")] == "Midnight" }
        clickAction("AMOLED black")
        await("colors lock again") { saved()[com.tronix.app.ui.amoledKey] == true && !canPick("Midnight") }
        assertEquals("The color is remembered", "Midnight", saved()[textKey("background")])
        clickAction("AMOLED black")
        await("AMOLED black is off again") { saved()[com.tronix.app.ui.amoledKey] == false }
        clickAction("Home")
        val (red, _, blue) = edge()
        assertTrue("Home turns blue: $red, $blue", blue > red + 8)
    }

    @Test
    fun runningSleepTimerShowsTheChosenLength() = withSettings(com.tronix.app.ui.timerKey.to(0L)) {
        clickAction("Playback")
        clickAction("30 min")
        await("30 min is highlighted") {
            if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            generateSequence(accessibilityNode("30 min")) { it.parent }.take(3).any { it.isChecked || it.isSelected }
        }
        clickAction("Off")
        await("timer is off") { saved()[com.tronix.app.ui.timerKey] == 0L }
    }

    @Test
    fun equalizerPresetsCanBeDeletedAndKeepBuiltInNames() {
        val presets = com.tronix.app.ui.presetsKey
        withSettings(presets.to(setOf("Mine:1,2,3,4,5"))) {
            clickAction("Playback")
            reach("Preset name")
            setText("Preset name", "flat")
            node("Flat, Bass and Voice are built in")
            setText("Flat, Bass and Voice are built in", "Night")
            clickAction("Save preset")
            await("preset is saved") { saved()[presets].orEmpty().any { it.startsWith("Night:") } }
            reach("Delete preset Mine")
            clickAction("Delete preset Mine")
            await("only the other preset stays") { saved()[presets].orEmpty().map { it.substringBefore(':') } == listOf("Night") }
        }
    }

    @Test
    fun presetNameAndSaveStayAboveTheKeyboard() = withSettings {
        clickAction("Playback")
        reach("Preset name")
        SystemClock.sleep(500)
        tap(node("Preset name"))
        fun keyboard() = automation.windows.firstOrNull {
            it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD
        }?.let { window -> Rect().also(window::getBoundsInScreen) }
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        await("keyboard opens") { keyboard() != null }
        SystemClock.sleep(900)
        if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
        saveScreenshot("preset-keyboard")
        val save = node("Save preset")
        assertTrue("Save stays above the keyboard: $save, ${keyboard()}", save.bottom <= keyboard()!!.top)
        assertNull("The navigation bar does not cover the field", bounds("Quick search"))
        back()
    }

    @Test
    fun effectsHoldsOnlySpeedPitchAndSleepTimer() = runBlocking<Unit> {
        val timer = androidx.datastore.preferences.core.longPreferencesKey("sleepUntil")
        val before = app.settings.data.first()[timer]
        val sound = fixture("Effects check", Color.MAGENTA, seconds = 180)
        val activity = openApp()
        val player = connect()
        try {
            onMain {
                player.setMediaItems(listOf(sound.item(app)))
                player.prepare()
            }
            clickAction("Open Now Playing")
            node("Playback position")
            clickAction("Effects")
            node("Speed")
            node("Pitch")
            node("Sleep timer")
            SystemClock.sleep(600)
            saveScreenshot("effects-trimmed")
            assertNull("Crossfade lives in Settings", bounds("Crossfade"))
            assertNull("The equalizer lives in Settings", bounds("Equalizer"))
            val start = System.currentTimeMillis()
            clickAction("15 min")
            await("sleep timer is set") {
                val until = runBlocking { app.settings.data.first() }[timer] ?: 0L
                until - start in 14 * 60_000L..16 * 60_000L
            }
            clickAction("Off")
            await("sleep timer is off") { runBlocking { app.settings.data.first() }[timer] == 0L }
            back()
            node("Playback position")
            back()
            clickAction("Settings")
            clickAction("Playback")
            node("Sleep timer")
            node("Crossfade")
            node("Equalizer")
            clickAction("Back to Settings")
            clickAction("Storage & backup")
            node("Device storage")
            node("Back up library")
            node("Restore")
            back()
            reach("About Sonicove")
            clickAction("About Sonicove")
            node("Version 1.0.3")
            node("What’s new")
        } finally {
            app.settings.edit { if (before == null) it.remove(timer) else it[timer] = before }
            onMain { player.clearMediaItems(); player.release(); activity.finish() }
            discard(sound)
        }
    }

    @Test
    fun importHistoryCanBeClearedAndRestored() = runBlocking<Unit> {
        val dao = app.db.library()
        val before = dao.history().first()
        val failed = com.tronix.app.data.Attempt(UUID.randomUUID().toString(), "https://www.tiktok.com/@a/video/12345678",
            "Failed", detail = "Reason ${UUID.randomUUID()}")
        dao.record(failed)
        val activity = openApp()
        try {
            clickAction("Import sounds")
            node(failed.detail)
            clickAction("Clear history")
            await("history is empty") { runBlocking { dao.history().first() }.isEmpty() }
            node("No imports yet.")
            clickAction("Undo")
            node(failed.detail)
        } finally {
            onMain { activity.finish() }
            dao.record(failed.copy(status = "Cancelled"))
            before.forEach { dao.record(it) }
        }
    }

    private fun openApp(): Activity = inst.startActivitySync(
        Intent(app, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    )

    private suspend fun connect(): MediaController = withContext(Dispatchers.Main) {
        MediaController.Builder(app, SessionToken(app, ComponentName(app, Playback::class.java))).buildAsync()
    }.get(15, TimeUnit.SECONDS)

    private fun deleteFromLibrary(title: String) {
        node(title)
        SystemClock.sleep(600)
        var found: Rect? = null
        await("row for $title") {
            if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            found = generateSequence(accessibilityNode(title)) { it.parent }.firstOrNull { it.isClickable }
                ?.let { row -> Rect().also(row::getBoundsInScreen) }
            found != null
        }
        val row = found!!
        val x = row.right - 24 * density
        val down = pointer(MotionEvent.ACTION_DOWN, x, row.exactCenterY())
        pointer(MotionEvent.ACTION_UP, x, row.exactCenterY(), down)
        clickAction("Delete sound")
        clickAction("Delete")
    }

    private suspend fun discard(vararg sounds: Sound) = withContext(Dispatchers.IO) {
        for (sound in sounds) {
            app.db.library().remove(sound)
            File(app.filesDir, sound.file).delete()
            sound.art?.let { File(app.filesDir, it).delete() }
        }
    }

    private suspend fun withTimeoutForPlaylist(id: String, expected: List<String>) {
        val dao = app.db.library()
        val found = kotlinx.coroutines.withTimeoutOrNull(8000) {
            dao.members().first { members ->
                members.filter { it.playlist == id }.map { it.sound } == expected
            }
        }
        if (found == null) {
            assertEquals(expected, dao.members().first().filter { it.playlist == id }.map { it.sound })
        }
    }

    private fun moveSlider(maximum: Float, value: Float) {
        fun find(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (root.isVisibleToUser && root.rangeInfo?.max == maximum) return root
            for (i in 0 until root.childCount) root.getChild(i)?.let { find(it) }?.let { return it }
            return null
        }
        val args = Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, value) }
        await("slider to $value") {
            automation.rootInActiveWindow?.let { find(it) }
                ?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id, args) == true
        }
    }

    private fun setText(label: String, text: String) {
        node(label)
        var field = accessibilityNode(label)
        while (field != null && !field.isEditable) field = field.parent
        val argument = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        assertTrue("Editable search field", field?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, argument) == true)
    }

    private fun assertTransport(player: Player, sounds: List<Sound>, current: Int, playing: Boolean) {
        assertEquals(sounds.map { it.id }, (0 until player.mediaItemCount).map {
            player.getMediaItemAt(it).mediaId
        })
        assertEquals(sounds[current].id, player.currentMediaItem?.mediaId)
        assertEquals(playing, player.playWhenReady)
        assertTrue(player.shuffleModeEnabled)
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
    }

    private suspend fun fixture(title: String, color: Int?, seconds: Int = 45): Sound = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val audio = File(app.filesDir, "$id.wav")
        val rate = 16_000
        val samples = ByteBuffer.allocate(rate * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            repeat(rate) { sample ->
                putShort((1500 * kotlin.math.sin(sample * 2.0 * Math.PI * 330 / rate)).toInt().toShort())
            }
        }.array()
        audio.outputStream().use { out ->
            val bytes = samples.size * seconds
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                .put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray())
                .putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2)
                .putShort(2).putShort(16).put("data".toByteArray()).putInt(bytes)
            out.write(header.array())
            repeat(seconds) { out.write(samples) }
        }
        val art = color?.let {
            val image = Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888)
            image.eraseColor(it)
            File(app.filesDir, "$id.png").apply {
                outputStream().use { stream -> image.compress(Bitmap.CompressFormat.PNG, 100, stream) }
            }.name.also { image.recycle() }
        }
        Sound(id, title, "Motion verification", "", audio.name, art, seconds * 1000L,
            audio.length(), "audio/wav", rate * 16, rate, 1, "Local", null, null, null, Audio.checksum(audio))
            .also { app.db.library().add(it) }
    }

    private fun <T> onMain(action: () -> T): T {
        var result: Result<T>? = null
        inst.runOnMainSync { result = runCatching(action) }
        return result!!.getOrThrow()
    }

    private fun await(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 9000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(35)
        }
        fun labels(node: AccessibilityNodeInfo): List<String> =
            listOfNotNull(node.text?.toString(), node.contentDescription?.toString()) +
                (0 until node.childCount).flatMap { node.getChild(it)?.let(::labels).orEmpty() }
        val visible = automation.rootInActiveWindow?.let(::labels).orEmpty()
        saveScreenshot("failure")
        fail("Timed out waiting for $description. Visible labels: $visible")
    }

    private fun clickTab(label: String) {
        // Let the outgoing heading disappear and the tab finish moving before tapping.
        SystemClock.sleep(500)
        if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
        tap(node(label))
    }

    private fun accessibilityNode(label: String): AccessibilityNodeInfo? {
        fun find(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (node.isVisibleToUser && (node.text?.toString() == label ||
                    node.contentDescription?.toString() == label ||
                    node.hintText?.toString() == label ||
                    (node.isEditable && node.text?.toString() == ", $label"))
            ) return node
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let { find(it) }?.let { return it }
            }
            return null
        }
        return automation.rootInActiveWindow?.let { find(it) }
    }

    private fun bounds(label: String): Rect? =
        accessibilityNode(label)?.let { node -> Rect().also(node::getBoundsInScreen) }

    private fun clickAction(label: String) {
        // The playlist sheet and its destination can briefly expose the same
        // title. Resolve a fresh clickable ancestor when the sheet detaches.
        await("$label has an accessible click action") {
            var action = accessibilityNode(label)
            while (action != null && !action.isClickable) action = action.parent
            val handled = action?.isEnabled == true &&
                action.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            if (!handled && android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            handled
        }
    }

    private fun node(label: String): Rect {
        var result: Rect? = null
        // A node first cached while a page fades in may still report itself
        // invisible after the transition. Requery without changing the timeout.
        var refreshAt = SystemClock.uptimeMillis() + 350
        await(label) {
            val now = SystemClock.uptimeMillis()
            if (now >= refreshAt && android.os.Build.VERSION.SDK_INT >= 33) {
                automation.clearCache()
                refreshAt = now + 350
            }
            bounds(label)?.also { result = it } != null
        }
        return result!!
    }

    private fun tap(rect: Rect) {
        val x = rect.exactCenterX()
        val y = rect.exactCenterY()
        val time = pointer(MotionEvent.ACTION_DOWN, x, y)
        SystemClock.sleep(45)
        pointer(MotionEvent.ACTION_UP, x, y, time)
    }

    private fun drag(rect: Rect, dy: Float) {
        val x = rect.exactCenterX()
        val y = rect.exactCenterY()
        val down = pointer(MotionEvent.ACTION_DOWN, x, y)
        for (step in 1..8) {
            SystemClock.sleep(16)
            pointer(MotionEvent.ACTION_MOVE, x, y + dy * step / 8, down)
        }
        pointer(MotionEvent.ACTION_UP, x, y + dy, down)
    }

    private fun pointer(action: Int, x: Float, y: Float, down: Long = SystemClock.uptimeMillis()): Long {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        try {
            assertTrue(automation.injectInputEvent(event, true))
        } finally {
            event.recycle()
        }
        return down
    }

    private fun back() {
        ParcelFileDescriptor.AutoCloseInputStream(
            automation.executeShellCommand("input keyevent KEYCODE_BACK")
        ).use { it.readBytes() }
    }

    private val profiling get() = InstrumentationRegistry.getArguments().getString("profile") == "true"

    private fun profileFrames(activity: Activity, label: String, scenario: () -> Unit) {
        if (!profiling) {
            scenario()
            return
        }
        val thread = HandlerThread("tronix-frame-metrics").apply { start() }
        val durations = mutableListOf<Long>()
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            if (total > 0 && metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 0L) {
                durations.add(total)
            }
        }
        onMain { activity.window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper)) }
        try {
            scenario()
        } finally {
            onMain { activity.window.removeOnFrameMetricsAvailableListener(listener) }
            thread.quitSafely()
            thread.join(2000)
            val sorted = durations.sorted()
            if (sorted.isNotEmpty()) {
                val median = sorted[sorted.size / 2] / 1e6
                val p95 = sorted[((sorted.size - 1) * .95).toInt()] / 1e6
                Log.i("TronixFrames", "$label count=${sorted.size} median=$median p95=$p95 over16ms=${sorted.count { it > 16_666_667 }}")
            }
        }
    }

    private fun saveScreenshot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("capturePlayer") != "true") return
        SystemClock.sleep(300)
        val screenshot = automation.takeScreenshot() ?: return
        File(app.cacheDir, "player-$name.png").outputStream().use {
            screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        screenshot.recycle()
    }
}
