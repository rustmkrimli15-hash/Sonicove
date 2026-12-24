package com.tronix.app.data

import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.room.withTransaction
import com.tronix.app.Tronix
import com.tronix.app.media.Audio
import com.tronix.app.media.TikTok
import com.tronix.app.ui.settings
import java.io.*
import java.util.UUID
import java.util.zip.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.*

private fun JSONObject.optional(key: String) = if (isNull(key)) null else getString(key)

private fun uuid(value: String) = value.also {
    require(UUID.fromString(it).toString() == it) { "Invalid record identifier." }
}

private fun JSONArray.objects() = (0 until length()).map(::getJSONObject)

private fun obj(vararg entries: Pair<String, Any?>) =
    JSONObject().also { j -> entries.forEach { (k, v) -> j.put(k, v ?: JSONObject.NULL) } }

private val amoled = booleanPreferencesKey("amoled")

class Backup(private val app: Tronix) {
    private val dao = app.db.library()

    private fun Sound.json(artHash: String?) =
        obj(
            "id" to id,
            "title" to title,
            "artist" to artist,
            "album" to album,
            "artHash" to artHash,
            "ext" to File(file).extension,
            "duration" to duration,
            "size" to size,
            "mime" to mime,
            "bitrate" to bitrate,
            "rate" to rate,
            "channels" to channels,
            "source" to source,
            "url" to url,
            "sourceId" to sourceId,
            "creator" to creator,
            "checksum" to checksum,
            "added" to added,
            "liked" to liked,
            "lastPlayed" to lastPlayed,
            "plays" to plays,
            "parentId" to parentId,
            "description" to description,
            "tags" to tags,
        )

    suspend fun write(uri: Uri, progress: (String) -> Unit) =
        withContext(Dispatchers.IO) {
            val (sounds, lists, members) =
                app.db.withTransaction {
                    Triple(dao.sounds().first(), dao.playlists().first(), dao.members().first())
                }
            val presets = dao.presets().first()
            val settings = app.settings.data.first()
            val rows = JSONArray()
            for ((i, s) in sounds.withIndex()) {
                progress("Checking artwork ${i+1}/${sounds.size}")
                rows.put(s.json(s.art?.let { Audio.checksum(File(app.filesDir, it)) }))
            }
            val manifest =
                obj(
                    "version" to 1,
                    "sounds" to rows,
                    "amoled" to (settings[amoled] ?: false),
                    "dynamic" to (settings[booleanPreferencesKey("dynamic")] ?: true),
                    "reduced" to (settings[booleanPreferencesKey("reduceMotion")] ?: false),
                    "playlists" to JSONArray(lists.map { obj("id" to it.id, "name" to it.name) }),
                    "members" to
                        JSONArray(
                            members.map {
                                obj(
                                    "playlist" to it.playlist,
                                    "sound" to it.sound,
                                    "position" to it.position,
                                )
                            }
                        ),
                    "presets" to
                        JSONArray(
                            presets.map {
                                obj(
                                    "name" to it.name,
                                    "speed" to it.speed,
                                    "pitch" to it.pitch,
                                    "bass" to it.bass,
                                    "gain" to it.gain,
                                    "reverb" to it.reverb,
                                    "fadeIn" to it.fadeIn,
                                    "fadeOut" to it.fadeOut,
                                )
                            }
                        ),
                )
            ZipOutputStream(
                    requireNotNull(app.contentResolver.openOutputStream(uri, "wt")).buffered()
                )
                .use { zip ->
                    zip.putNextEntry(ZipEntry("manifest.json"))
                    zip.write(manifest.toString().toByteArray())
                    zip.closeEntry()
                    for ((i, s) in sounds.withIndex()) {
                        progress("Writing sound ${i+1}/${sounds.size}")
                        for ((key, path) in listOf("audio" to s.file, "art" to s.art)) if (
                            path != null
                        ) {
                            zip.putNextEntry(ZipEntry("${s.id}.$key"))
                            File(app.filesDir, path).inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }
        }

    suspend fun restore(uri: Uri, replace: Boolean, progress: (String) -> Unit) =
        withContext(Dispatchers.IO) {
            val dir = File(app.cacheDir, "restore-" + UUID.randomUUID()).apply { check(mkdir()) }
            try {
                ZipInputStream(requireNotNull(app.contentResolver.openInputStream(uri)).buffered())
                    .use { zip ->
                        require(zip.nextEntry?.name == "manifest.json") {
                            "Missing backup manifest."
                        }
                        val bytes = ByteArrayOutputStream()
                        val buf = ByteArray(65536)
                        while (true) {
                            val n = zip.read(buf)
                            if (n < 0) break
                            require(bytes.size() + n <= 12 * 1024 * 1024) { "Manifest too large." }
                            bytes.write(buf, 0, n)
                        }
                        val manifest = JSONObject(bytes.toString("UTF-8"))
                        require(manifest.getInt("version") == 1) { "Unsupported backup version." }
                        val rows = manifest.getJSONArray("sounds").objects()
                        val expected = mutableMapOf<String, String>()
                        for (j in rows) {
                            val id = uuid(j.getString("id"))
                            require(expected.put("$id.audio", j.getString("checksum")) == null) {
                                "Repeated sound identifier."
                            }
                            j.optional("artHash")?.let { expected["$id.art"] = it }
                        }
                        val limit =
                            (dir.usableSpace - 64L * 1024 * 1024).coerceAtMost(
                                64L * 1024 * 1024 * 1024
                            )
                        var total = 0L
                        val seen = mutableSetOf<String>()
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            require(entry.name in expected && seen.add(entry.name)) {
                                "Unexpected archive entry."
                            }
                            val f = File(dir, entry.name)
                            progress("Validating file ${seen.size}/${expected.size}")
                            f.outputStream().use { out ->
                                while (true) {
                                    ensureActive()
                                    val n = zip.read(buf)
                                    if (n < 0) break
                                    total += n
                                    require(total <= limit) { "Backup exceeds available storage." }
                                    out.write(buf, 0, n)
                                }
                            }
                            require(Audio.checksum(f) == expected[entry.name]) {
                                "Backup checksum mismatch."
                            }
                        }
                        require(seen == expected.keys) { "Backup is missing files." }
                        apply(manifest, rows, dir, replace, progress)
                    }
            } finally {
                dir.deleteRecursively()
            }
        }

    private suspend fun apply(
        manifest: JSONObject,
        rows: List<JSONObject>,
        dir: File,
        replace: Boolean,
        progress: (String) -> Unit,
    ) {
        val lists =
            manifest.getJSONArray("playlists").objects().map {
                Playlist(uuid(it.getString("id")), it.getString("name"))
            }
        val members =
            manifest.getJSONArray("members").objects().map {
                Member(
                    uuid(it.getString("playlist")),
                    uuid(it.getString("sound")),
                    it.getLong("position"),
                )
            }
        val presets =
            manifest.getJSONArray("presets").objects().map { p ->
                fun n(k: String, r: ClosedFloatingPointRange<Float>) =
                    p.getDouble(k).toFloat().also { require(it in r) }
                Preset(
                    p.getString("name"),
                    n("speed", .5f..2f),
                    n("pitch", -12f..12f),
                    n("bass", 0f..15f),
                    n("gain", -12f..12f),
                    n("reverb", 0f..1f),
                    n("fadeIn", 0f..5f),
                    n("fadeOut", 0f..5f),
                )
            }
        val ids = rows.map { it.getString("id") }.toSet()
        val listIds = lists.map { it.id }.toSet()
        require(members.all { it.playlist in listIds && it.sound in ids }) {
            "Playlist references missing media."
        }
        val restored = rows.mapIndexed { i, j ->
            val id = j.getString("id")
            val file = File(dir, "$id.audio")
            progress("Inspecting sound ${i+1}/${rows.size}")
            val info = Audio.inspect(file)
            require(!info.video && file.length() == j.getLong("size") && j.getLong("duration") > 0)
            val ext = j.getString("ext").also { require(it.matches(Regex("[A-Za-z0-9]{1,8}"))) }
            val parent = j.optional("parentId")?.let(::uuid)
            val url = j.optional("url")?.let { TikTok.checked(java.net.URI(it)).toString() }
            val token = UUID.randomUUID().toString()
            Sound(
                id,
                j.getString("title"),
                j.getString("artist"),
                j.getString("album"),
                "audio/" + (if (parent == null) "originals/" else "edited/") + token + "." + ext,
                if (j.optional("artHash") == null) null else "artwork/$token.jpg",
                j.getLong("duration"),
                file.length(),
                info.mime,
                info.bitrate,
                info.sampleRate,
                info.channels,
                j.getString("source"),
                url,
                j.optional("sourceId"),
                j.optional("creator"),
                j.getString("checksum"),
                j.getLong("added"),
                j.getBoolean("liked"),
                j.getLong("lastPlayed"),
                j.getInt("plays"),
                parent,
                j.getString("description"),
                j.getString("tags"),
            )
        }
        var applySettings = replace
        val obsolete = mutableListOf<String>()
        val newFiles = mutableListOf<File>()
        try {
            app.db.withTransaction {
                val existing = dao.sounds().first()
                applySettings = replace || existing.isEmpty()
                val oldLists = dao.playlists().first()
                val oldPresets = dao.presets().first()
                if (replace) {
                    obsolete += existing.flatMap { listOfNotNull(it.file, it.art) }
                    dao.clearSounds()
                    dao.clearPlaylists()
                    dao.clearPresets()
                }
                val byId = if (replace) emptyMap() else existing.associateBy { it.id }
                val byHash = if (replace) emptyMap() else existing.associateBy { it.checksum }
                val map = restored.associate { s ->
                    val match = byId[s.id]
                    s.id to
                        (if (match?.checksum == s.checksum) match.id
                        else
                            byHash[s.checksum]?.id
                                ?: if (match == null) s.id else UUID.randomUUID().toString())
                }
                for (s in restored) {
                    if (map.getValue(s.id) in byId) continue
                    for ((part, path) in listOf("audio" to s.file, "art" to s.art)) if (
                        path != null
                    ) {
                        val f = File(app.filesDir, path)
                        f.parentFile!!.mkdirs()
                        check(!f.exists() && File(dir, "${s.id}.$part").renameTo(f))
                        newFiles += f
                    }
                    dao.add(
                        s.copy(id = map.getValue(s.id), parentId = map[s.parentId] ?: s.parentId)
                    )
                }
                for (list in lists) if (replace || oldLists.none { it.id == list.id }) dao.add(list)
                for (m in members) dao.add(m.copy(sound = map.getValue(m.sound)))
                for (p in presets) if (replace || oldPresets.none { it.name == p.name }) dao.save(p)
            }
        } catch (e: Exception) {
            newFiles.forEach { it.delete() }
            throw e
        }
        for (path in obsolete) File(app.filesDir, path).delete()
        if (applySettings)
            app.settings.edit {
                it[amoled] = manifest.optBoolean("amoled", false)
                it[booleanPreferencesKey("dynamic")] = manifest.optBoolean("dynamic", true)
                it[booleanPreferencesKey("reduceMotion")] = manifest.optBoolean("reduced", false)
            }
    }
}
