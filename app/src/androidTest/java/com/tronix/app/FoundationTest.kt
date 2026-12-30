package com.tronix.app

import android.content.*
import android.net.Uri
import android.provider.MediaStore
import androidx.datastore.preferences.core.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tronix.app.data.*
import com.tronix.app.media.*
import com.tronix.app.service.item
import com.tronix.app.ui.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FoundationTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app = inst.targetContext.applicationContext as Tronix
    private val dao = app.db.library()
    private val created = mutableListOf<Uri>()

    private fun document(name: String): Uri {
        val type =
            when (name.substringAfterLast('.')) {
                "mp4" -> "video/mp4"
                "mp3" -> "audio/mpeg"
                else -> "audio/mp4"
            }
        val values =
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, type)
            }
        val uri =
            app.contentResolver.insert(
                if (type.startsWith("audio")) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                else MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                values,
            )!!
        app.contentResolver.openOutputStream(uri)!!.use { out ->
            inst.context.assets.open(name).use { it.copyTo(out) }
        }
        created += uri
        return uri
    }

    private suspend fun result(id: String) =
        withTimeout(60000) {
            dao.history()
                .first { rows ->
                    rows.any { it.id == id && it.status !in listOf("Queued", "Importing") }
                }
                .first { it.id == id }
        }

    private suspend fun load(name: String): Sound {
        val attempt = result(app.imports.enqueue(document(name).toString(), true))
        assertEquals(attempt.detail, "Completed", attempt.status)
        return dao.get(attempt.soundId!!)!!
    }

    @After
    fun clean() {
        created.forEach { app.contentResolver.delete(it, null, null) }
    }

    @Test
    fun localVideoRetainsAudioAndOfflineCover() = runBlocking {
        val s = load("field.mp4")
        val f = File(app.filesDir, s.file)
        assertFalse(Audio.inspect(f).video)
        assertEquals("audio/mp4a-latm", s.mime)
        assertTrue(s.duration in 1900..2200)
        assertTrue(File(app.filesDir, s.art!!).length() > 0)
        val expected = File(app.cacheDir, "expected.m4a")
        expected.outputStream().use { o ->
            inst.context.assets.open("field.m4a").use { it.copyTo(o) }
        }
        fun packets(file: File): String {
            val d = java.security.MessageDigest.getInstance("SHA-256")
            val e = android.media.MediaExtractor()
            try {
                e.setDataSource(file.path)
                e.selectTrack(0)
                val buffer = java.nio.ByteBuffer.allocate(65536)
                while (true) {
                    buffer.clear()
                    val n = e.readSampleData(buffer, 0)
                    if (n < 0) break
                    buffer.position(0)
                    buffer.limit(n)
                    d.update(buffer)
                    e.advance()
                }
            } finally {
                e.release()
            }
            return android.util.Base64.encodeToString(d.digest(), 0)
        }
        assertEquals(packets(expected), packets(f))
        // Packet equality alone misses a lost AAC priming edit.
        suspend fun decodedHash(file: File): String {
            val pcm = File.createTempFile("decoded", ".pcm", app.cacheDir)
            try {
                Audio.run(app, Audio.input(file) + listOf("-map", "0:a:0", "-f", "s16le", "-y", pcm.path))
                return Audio.checksum(pcm)
            } finally { pcm.delete() }
        }
        assertEquals(decodedHash(expected), decodedHash(f))
        Unit
    }

    @Test
    fun audioCopyAndDuplicates() = runBlocking {
        val uri = document("pulse.mp3")
        val first = result(app.imports.enqueue(uri.toString(), true))
        assertEquals(first.detail, "Completed", first.status)
        val sound = dao.get(first.soundId!!)!!
        val reference = File(app.cacheDir, "ref.mp3")
        reference.outputStream().use { out ->
            inst.context.assets.open("pulse.mp3").use { it.copyTo(out) }
        }
        assertEquals(Audio.checksum(reference), sound.checksum)
        val duplicate = result(app.imports.enqueue(uri.toString()))
        assertEquals("Duplicate", duplicate.status)
        assertNotNull(duplicate.soundId)
        app.contentResolver.delete(uri, null, null)
        created.remove(uri)
        assertEquals(sound.checksum, Audio.checksum(File(app.filesDir, sound.file)))
    }

    @Test
    fun rejectsSilentVideoAndInvalidLink() = runBlocking {
        val invalid = result(app.imports.enqueue("no URL here"))
        assertEquals("Failed", invalid.status)
        repeat(2) {
            val bad = result(app.imports.enqueue(document("silent.mp4").toString()))
            assertEquals("Failed", bad.status)
            assertTrue(bad.detail, bad.detail.contains("no audio"))
        }
    }

    @Test
    fun waveformAndRenderedFormats() = runBlocking {
        val s = load("field.m4a")
        val raw = File(app.filesDir, s.file)
        val hash = Audio.checksum(raw)
        val wave = Studio.waveform(app, s)
        assertTrue(wave.any { it > .01f })
        assertArrayEquals(wave, Studio.waveform(app, s), 0f)
        val edit = Edit(250, 1750, 1.25f, 2f, 6f, 3f, .4f, .1f, .1f)
        for (ext in listOf("wav", "m4a", "mp3")) {
            val out = File.createTempFile("render", ".$ext", app.cacheDir)
            out.delete()
            Studio.render(app, s, edit, out, 192) {}
            assertTrue(
                "$ext duration ${Audio.inspect(out).duration}",
                Audio.inspect(out).duration in 1050..1550,
            )
            out.delete()
        }
        assertEquals(hash, Audio.checksum(raw))
    }

    @Test
    fun shareMultipleThroughActivity() = runBlocking {
        val uris = arrayListOf(document("pulse.mp3"), document("field.m4a"))
        val intent =
            Intent(app, MainActivity::class.java)
                .setAction(Intent.ACTION_SEND_MULTIPLE)
                .setType("audio/*")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val activity = inst.startActivitySync(intent)
        withTimeout(60000) {
            dao.history().first { rows ->
                uris.all { u ->
                    rows.any {
                        it.input == u.toString() && it.status in listOf("Completed", "Duplicate")
                    }
                }
            }
        }
        val before = dao.history().first().count { it.input in uris.map(Uri::toString) }
        inst.runOnMainSync { activity.recreate() }
        inst.waitForIdleSync()
        delay(350)
        assertEquals(before, dao.history().first().count { it.input in uris.map(Uri::toString) })
    }

    @Test
    fun shareOverlayImportsAndAutoClosesWithoutMainActivity() = runBlocking {
        val uri = document("pulse.mp3")
        val intent =
            Intent(app, ShareActivity::class.java)
                .setAction(Intent.ACTION_SEND)
                .setType("audio/*")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val activity = inst.startActivitySync(intent)
        withTimeout(60000) {
            dao.history().first { rows ->
                rows.any {
                    it.input == uri.toString() && it.status in listOf("Completed", "Duplicate")
                }
            }
        }
        withTimeout(6000) {
            while (!activity.isFinishing && !activity.isDestroyed) {
                delay(50)
            }
        }
        assertTrue(activity.isFinishing || activity.isDestroyed)
    }

    @Test
    fun nativeExtractorStarts() {
        val dir = File(app.cacheDir, "extractor-test").apply { mkdirs() }
        ExtractorRuntime.initialize(app)
        val req =
            com.yausername.youtubedl_android.YoutubeDLRequest(emptyList<String>()).apply {
                addOption("--version")
            }
        val response =
            com.yausername.youtubedl_android.YoutubeDL.execute(req, "version-test", false, null)
        assertEquals("2026.12.06", response.out.trim())
        dir.delete()
    }

    @Test
    fun localBackupRoundTripAndCorruptionRollback() = runBlocking {
        val s = load("pulse.mp3")
        val list = Playlist(java.util.UUID.randomUUID().toString(), "Test playlist")
        dao.add(list)
        dao.add(Member(list.id, s.id, 321))
        val values =
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "fixture.tronixbackup")
                put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
            }
        val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
        created += uri
        val backup = Backup(app)
        backup.write(uri) {}
        val before = dao.sounds().first()
        backup.restore(uri, false) {}
        assertEquals(before.size, dao.sounds().first().size)
        backup.restore(uri, true) {}
        val restored = dao.get(s.id)!!
        assertEquals(s.checksum, Audio.checksum(File(app.filesDir, restored.file)))
        assertEquals(321L, dao.members().first().first { it.playlist == list.id }.position)
        assertTrue(File(app.filesDir, restored.art!!).isFile)
        app.contentResolver.openOutputStream(uri, "wt")!!.use {
            it.write("truncated".toByteArray())
        }
        assertTrue(runCatching { backup.restore(uri, true) {} }.isFailure)
        assertEquals(s.checksum, Audio.checksum(File(app.filesDir, dao.get(s.id)!!.file)))
    }

    @Test
    fun backupRestoresSettingsAndPlaylistCovers() = runBlocking {
        val s = load("pulse.mp3")
        val chosen = Playlist(java.util.UUID.randomUUID().toString(), "Chosen cover").also { dao.add(it) }
        val custom = Playlist(java.util.UUID.randomUUID().toString(), "Custom cover").also { dao.add(it) }
        val covers = stringSetPreferencesKey("playlistArtwork")
        val image = File(app.filesDir, "playlist-covers/${java.util.UUID.randomUUID()}.jpg")
        image.parentFile!!.mkdirs()
        val picture = File(app.filesDir, s.art!!).readBytes()
        image.writeBytes(picture)
        val old = app.settings.data.first()
        val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "settings.tronixbackup")
            put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
        })!!
        created += uri
        try {
            app.settings.edit {
                it[seekStepKey] = 30
                it[accentThemeKey] = "Rose"
                it[eqKey] = "5,3,0,0,0"
                it[presetsKey] = setOf("Mine:1,2,3,4,5")
                it[glowLevelKey] = 1.35f
                it[confirmDeleteKey] = false
                it[timerKey] = 123L
                it[covers] = setOf("${chosen.id}:${s.id}", "${custom.id}:${image.relativeTo(app.filesDir).path}")
            }
            Backup(app).write(uri) {}
            app.settings.edit { it.clear(); it[seekStepKey] = 5; it[showFileSizeKey] = true }
            image.delete()
            Backup(app).restore(uri, true) {}
            val now = app.settings.data.first()
            assertEquals(30, now[seekStepKey])
            assertEquals("Rose", now[accentThemeKey])
            assertEquals("5,3,0,0,0", now[eqKey])
            assertEquals(setOf("Mine:1,2,3,4,5"), now[presetsKey])
            assertEquals(1.35f, now[glowLevelKey])
            assertEquals(false, now[confirmDeleteKey])
            assertNull("Settings the backup left at default are reset", now[showFileSizeKey])
            assertNull("A running sleep timer is not a preference", now[timerKey])
            val restored = now[covers].orEmpty().associate { it.substringBefore(':') to it.substringAfter(':') }
            assertEquals(s.id, restored[chosen.id])
            assertArrayEquals(picture, File(app.filesDir, restored.getValue(custom.id)).readBytes())
        } finally {
            app.settings.edit { it.clear(); it += old }
            dao.remove(chosen)
            dao.remove(custom)
            File(app.filesDir, "playlist-covers").deleteRecursively()
        }
    }

    @Test
    fun backupFinishesAfterItsScreenCloses() = runBlocking {
        load("pulse.mp3")
        val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "background.tronixbackup")
            put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
        })!!
        created += uri
        val activity = inst.startActivitySync(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        withContext(Dispatchers.Main) {
            app.backup.write(uri)
            assertTrue(app.backup.running.value)
            activity.finish()
        }
        withTimeout(20000) { app.backup.running.first { !it } }
        assertEquals("Backup saved", app.backup.status.value)
        Backup(app).restore(uri, false) {}
    }

    @Test
    fun servicePlaysSeeksAndKeepsPlayingWhenActivityStops() = runBlocking {
        val s = load("pulse.mp3")
        val intent =
            Intent(app, MainActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val activity = inst.startActivitySync(intent)
        val controller =
            withContext(Dispatchers.Main) {
                    androidx.media3.session.MediaController.Builder(
                            app,
                            androidx.media3.session.SessionToken(
                                app,
                                ComponentName(app, com.tronix.app.service.Playback::class.java),
                            ),
                        )
                        .buildAsync()
                }
                .get(15, java.util.concurrent.TimeUnit.SECONDS)
        try {
            withContext(Dispatchers.Main) {
                controller.setMediaItem(s.item(app))
                controller.repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
                controller.prepare()
                controller.play()
            }
            withTimeout(15000) {
                while (
                    !withContext(Dispatchers.Main) {
                        controller.isPlaying && controller.currentPosition > 100
                    }
                ) delay(100)
            }
            withContext(Dispatchers.Main) {
                controller.seekTo(1200)
                activity.moveTaskToBack(true)
            }
            withTimeout(12000) {
                while (
                    !withContext(Dispatchers.Main) {
                        controller.isPlaying && controller.currentPosition > 1700
                    }
                ) delay(100)
            }
            withContext(Dispatchers.Main) { controller.pause() }
        } finally {
            withContext(Dispatchers.Main) {
                controller.release()
                activity.finish()
            }
        }
    }

    @Test
    fun measuresRenderedGainBassPitchFadeAndReverb() = runBlocking {
        val s = load("field.m4a")
        suspend fun pcm(edit: Edit): ShortArray {
            val file = File.createTempFile("measure", ".wav", app.cacheDir).apply { delete() }
            val raw = File.createTempFile("measure", ".pcm", app.cacheDir).apply { delete() }
            try {
                Studio.render(app, s, edit, file, 192) {}
                Audio.run(
                    app,
                    Audio.input(file) +
                        listOf("-map", "0:a:0", "-ac", "1", "-ar", "8000", "-f", "s16le", raw.path),
                )
                val bytes =
                    java.nio.ByteBuffer.wrap(raw.readBytes())
                        .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                        .asShortBuffer()
                return ShortArray(bytes.remaining()).also { bytes.get(it) }
            } finally {
                file.delete()
                raw.delete()
            }
        }
        fun rms(data: ShortArray, from: Int, to: Int) =
            kotlin.math.sqrt((from until to).sumOf { data[it].toDouble() * data[it] } / (to - from))
        val plain = pcm(Edit(100, 1600))
        val gain = pcm(Edit(100, 1600, gain = 6f))
        val pitch = pcm(Edit(100, 1600, pitch = 12f))
        val faded = pcm(Edit(100, 1600, fadeIn = .4f, fadeOut = .4f))
        val wet = pcm(Edit(100, 1600, reverb = .8f))
        val bass = pcm(Edit(100, 1600, bass = 15f))
        fun zeroCrossings(a: ShortArray) = (2000 until 8000).count { a[it - 1] < 0 && a[it] >= 0 }
        assertTrue("Gain ratio", rms(gain, 2000, 8000) / rms(plain, 2000, 8000) in 1.8..2.2)
        assertTrue(
            "Bass shelf changes this 330 Hz signal",
            rms(bass, 2000, 8000) > rms(plain, 2000, 8000) * 1.01,
        )
        assertTrue(
            "Pitch ratio",
            zeroCrossings(pitch).toDouble() / zeroCrossings(plain) in 1.9..2.1,
        )
        assertTrue("Pitch duration", kotlin.math.abs(pitch.size - plain.size) < 500)
        assertTrue("Fade in", rms(faded, 40, 400) < rms(plain, 40, 400) * .2)
        assertTrue(
            "Fade out",
            rms(faded, faded.size - 450, faded.size - 50) <
                rms(plain, plain.size - 450, plain.size - 50) * .25,
        )
        assertTrue(
            "Reverb tail",
            wet.size > plain.size + 500 && rms(wet, plain.size + 100, plain.size + 300) > 30,
        )
        for (buffer in listOf(gain, bass, wet)) assertTrue(
            buffer.all { kotlin.math.abs(it.toInt()) <= 32000 }
        )
    }
}
