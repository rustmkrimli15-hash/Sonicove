package com.tronix.app.media

import android.content.*
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import com.tronix.app.Tronix
import com.tronix.app.data.Sound
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*

suspend fun customArt(app: Tronix, sound: Sound, uri: Uri): Sound =
    withContext(Dispatchers.IO) {
        val path = storeImage(app, uri, "artwork")
        try {
            val dao = app.db.library()
            dao.setArtwork(sound.id, path)
            sound.art?.let { File(app.filesDir, it).delete() }
            requireNotNull(dao.get(sound.id))
        } catch (e: Exception) {
            File(app.filesDir, path).delete()
            throw e
        }
    }

internal suspend fun storeImage(app: Tronix, uri: Uri, directory: String): String =
    withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        app.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Unsupported image." }
        val sample = BitmapFactory.Options()
        sample.inSampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample.inSampleSize > 1024) sample
            .inSampleSize *= 2
        val bitmap =
            app.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, sample)
            } ?: error("Could not read artwork.")
        val path = "$directory/${UUID.randomUUID()}.jpg"
        val file = File(app.filesDir, path)
        try {
            file.parentFile!!.mkdirs()
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
            path
        } catch (e: Exception) {
            file.delete()
            throw e
        } finally {
            bitmap.recycle()
        }
    }

suspend fun shareFile(app: Tronix, sound: Sound): Intent =
    shareSourceFile(app, File(app.filesDir, sound.file), sound.title, sound.mime)

suspend fun shareSourceFile(
    app: Tronix,
    source: File,
    title: String,
    mime: String,
): Intent =
    withContext(Dispatchers.IO) {
        val root = File(app.cacheDir, "exports").apply { mkdirs() }
        root
            .listFiles()
            ?.filter { System.currentTimeMillis() - it.lastModified() > 86400000L }
            ?.forEach { it.deleteRecursively() }
        val dir = File(root, UUID.randomUUID().toString()).apply { mkdir() }
        val safe =
            title
                .map { if (it.isLetterOrDigit() || it in " -_") it else '_' }
                .joinToString("")
                .take(80)
                .ifBlank { "Sound" }
        val out = source.copyTo(File(dir, "$safe.${source.extension}"), overwrite = true)
        val uri = FileProvider.getUriForFile(app, "com.tronix.app.files", out)
        Intent.createChooser(
                Intent(Intent.ACTION_SEND)
                    .setType(mime)
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .apply { clipData = ClipData.newRawUri(title, uri) }
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                "Share sound",
            )
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
