package com.tronix.app.media

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.tronix.app.data.*
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ImportState(
    val id: String,
    val stage: String,
    val percent: Int? = null,
    val title: String? = null,
    val artist: String? = null,
    val thumbnail: String? = null,
)

class Duplicate(val sound: Sound) : Exception()

class Imports(
    private val context: Context,
    private val db: Database,
    private val online: MediaExtractorProvider = TikTokProvider(context),
) {
    private val library = db.library()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lock = Mutex()
    private val jobs = ConcurrentHashMap<String, Job>()
    val pending = MutableStateFlow(0)
    val active = MutableStateFlow<ImportState?>(null)
    private val temporary = File(context.filesDir, "temporary")
    private val ready = scope.async {
        library.recover()
        temporary.listFiles()?.forEach { it.deleteRecursively() }
        // A process can die between moving a validated file and committing its row.
        listOf("audio/originals", "audio/edited", "artwork").forEach { folder ->
            File(context.filesDir, folder).listFiles()?.forEach {
                if (library.references(it.relativeTo(context.filesDir).path) == 0) it.delete()
            }
        }
    }

    fun enqueue(input: String, keepBoth: Boolean = false): String {
        val id = UUID.randomUUID().toString()
        val initial = Attempt(id, input, "Queued")
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                try {
                    ready.await()
                    val document = if (input.startsWith("content://")) describe(Uri.parse(input)) else null
                    val queued = initial.copy(detail = document?.name.orEmpty())
                    library.record(queued)
                    lock.withLock {
                        library.record(queued.copy(status = "Importing"))
                        val dir = File(temporary, id).apply { check(mkdirs()) }
                        try {
                            var state = ImportState(id, "Queued", title = document?.name)
                            val update = { name: String, percent: Int? ->
                                state = state.copy(stage = name, percent = percent)
                                active.value = state
                            }
                            val source =
                                if (document == null) {
                                    update("Resolving link", null)
                                    val url = online.resolve(input)
                                    if (!keepBoth)
                                        TikTok.id(url)
                                            ?.let { library.fromSource(it) }
                                            ?.let { throw Duplicate(it) }
                                    online.fetch(url, dir, id, update) { title, artist, thumb ->
                                        state =
                                            state.copy(
                                                title = title,
                                                artist = artist,
                                                thumbnail = thumb?.path,
                                            )
                                        active.value = state
                                    }
                                } else {
                                    update("Copying file", null)
                                    local(document, dir, update)
                                }
                            currentCoroutineContext().ensureActive()
                            val sound = persist(source, dir, keepBoth, update)
                            withContext(NonCancellable) {
                                library.record(
                                    initial.copy(
                                        status = "Completed",
                                        detail = sound.title,
                                        soundId = sound.id,
                                    )
                                )
                            }
                        } finally {
                            active.value = null
                            dir.deleteRecursively()
                        }
                    }
                } catch (e: Duplicate) {
                    library.record(
                        initial.copy(
                            status = "Duplicate",
                            detail = e.sound.title,
                            soundId = e.sound.id,
                        )
                    )
                } catch (e: CancellationException) {
                    withContext(NonCancellable) {
                        library.record(initial.copy(status = "Cancelled"))
                    }
                } catch (e: Exception) {
                    withContext(NonCancellable) {
                        library.record(
                            initial.copy(
                                status =
                                    if (jobs[id]?.isCancelled == true) "Cancelled" else "Failed",
                                detail =
                                    when (e) {
                                        is SecurityException,
                                        is java.io.FileNotFoundException ->
                                            "File access expired. Select the file again."
                                        is java.io.IOException ->
                                            if (e.message.orEmpty().contains("ENOSPC"))
                                                "Storage is full. Free some space and retry."
                                            else
                                                "Could not read the media. Check access or connectivity and retry."
                                        else ->
                                            e.message?.take(200) ?: "Could not import this file."
                                    },
                            )
                        )
                    }
                } finally {
                    synchronized(jobs) {
                        jobs.remove(id)
                        pending.value = jobs.size
                    }
                }
            }
        synchronized(jobs) {
            jobs[id] = job
            pending.value = jobs.size
        }
        com.tronix.app.service.ImportService.begin(context)
        job.start()
        return id
    }

    fun cancel(id: String) {
        jobs[id]?.cancel()
        scope.launch { online.cancel(id) }
    }

    private data class Document(val uri: Uri, val name: String, val size: Long)

    private fun describe(uri: Uri): Document {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT && !uri.authority.isNullOrBlank()) {
            "Select an audio or video document."
        }
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return context.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val name = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val size = cursor.getColumnIndex(OpenableColumns.SIZE)
            Document(uri, if (name >= 0) cursor.getString(name).orEmpty() else "",
                if (size >= 0) cursor.getLong(size) else 0L)
        } ?: Document(uri, "", 0L)
    }

    private suspend fun local(document: Document, dir: File, update: (String, Int?) -> Unit): MediaSource {
        val (uri, displayName, size) = document
        val name = displayName.ifBlank { "Imported sound" }
        val resolver = context.contentResolver
        val ext =
            name.substringAfterLast('.', "").lowercase().takeIf {
                it.matches(Regex("[a-z0-9]{1,8}"))
            } ?: "media"
        val media = File(dir, "input.$ext")
        requireNotNull(resolver.openInputStream(uri)).use { input ->
            media.outputStream().use { output ->
                val buffer = ByteArray(65536)
                var written = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    written += n
                    if (size > 0)
                        update("Copying file", (written * 100 / size).toInt().coerceIn(0, 100))
                }
            }
        }
        return MediaSource(media, name.substringBeforeLast('.', name), null, null, null)
    }

    suspend fun persist(
        source: MediaSource,
        dir: File,
        keepBoth: Boolean,
        update: (String, Int?) -> Unit,
        parent: String? = null,
    ): Sound {
        val original = Audio.inspect(source.file)
        update("Extracting audio", null)
        val audio =
            Audio.extract(context, source.file, original, dir) { update("Extracting audio", it) }
        val info = Audio.inspect(audio)
        val hash = Audio.checksum(audio)
        if (!keepBoth) library.identical(hash)?.let { throw Duplicate(it) }
        val id = UUID.randomUUID().toString()
        val cover = File(dir, "$id.jpg")
        val meta = MediaMetadataRetriever()
        val result =
            try {
                meta.setDataSource(source.file.path)
                fun tag(key: Int) = meta.extractMetadata(key)?.takeIf(String::isNotBlank)
                update("Processing artwork", null)
                Audio.artwork(meta, original.video, hash, cover, source.thumbnail)
                val folder = if (parent == null) "audio/originals" else "audio/edited"
                Sound(
                    id,
                    tag(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        ?: source.title?.takeIf(String::isNotBlank)
                        ?: "Imported sound",
                    tag(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: source.artist.orEmpty(),
                    tag(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty(),
                    "$folder/$id.${audio.extension}",
                    "artwork/$id.jpg",
                    info.duration.takeIf { it > 0 }
                        ?: tag(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                        ?: 0L,
                    audio.length(),
                    info.mime,
                    info.bitrate,
                    info.sampleRate,
                    info.channels,
                    if (parent != null) "Edited"
                    else if (source.url != null) "TikTok"
                    else if (original.video) "Local video" else "Local audio",
                    source.url,
                    source.id,
                    source.artist,
                    hash,
                    parentId = parent,
                )
            } finally {
                meta.release()
            }
        require(result.duration > 0) { "Could not validate the audio duration." }
        currentCoroutineContext().ensureActive()
        update("Saving", null)
        return withContext(NonCancellable) {
            val dest = File(context.filesDir, result.file)
            val art = File(context.filesDir, result.art!!)
            try {
                dest.parentFile!!.mkdirs()
                art.parentFile!!.mkdirs()
                check(audio.renameTo(dest) && cover.renameTo(art)) {
                    "Could not save the file. Check available storage."
                }
                db.withTransaction { library.add(result) }
            } catch (e: Exception) {
                dest.delete()
                art.delete()
                throw e
            }
            result
        }
    }
}
