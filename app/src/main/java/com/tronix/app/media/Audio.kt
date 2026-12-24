package com.tronix.app.media

import android.content.Context
import android.graphics.*
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import com.yausername.ffmpeg.FFmpeg
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*

data class AudioInfo(
    val mime: String,
    val duration: Long,
    val sampleRate: Int,
    val channels: Int,
    val bitrate: Int,
    val video: Boolean,
)

object Audio {
    fun inspect(file: File): AudioInfo {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            val formats = (0 until extractor.trackCount).map(extractor::getTrackFormat)
            val audio =
                formats.firstOrNull {
                    it.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
                } ?: error("This file has no audio track.")
            extractor.selectTrack(formats.indexOf(audio))
            require(extractor.sampleTrackIndex >= 0) { "The audio track contains no samples." }
            fun integer(key: String) = if (audio.containsKey(key)) audio.getInteger(key) else 0
            return AudioInfo(
                audio.getString(MediaFormat.KEY_MIME)!!,
                if (audio.containsKey(MediaFormat.KEY_DURATION))
                    audio.getLong(MediaFormat.KEY_DURATION) / 1000
                else 0,
                integer(MediaFormat.KEY_SAMPLE_RATE),
                integer(MediaFormat.KEY_CHANNEL_COUNT),
                integer(MediaFormat.KEY_BIT_RATE),
                formats.any { it.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") },
            )
        } finally {
            extractor.release()
        }
    }

    fun nativeEnvironment(context: Context, builder: ProcessBuilder) {
        ExtractorRuntime.initialize(context)
        FFmpeg.init(context)
        val base = File(context.noBackupFilesDir, "youtubedl-android/packages")
        builder.environment()["LD_LIBRARY_PATH"] =
            listOf(
                    File(base, "python/usr/lib").path,
                    File(base, "ffmpeg/usr/lib").path,
                    context.applicationInfo.nativeLibraryDir,
                )
                .joinToString(":")
    }

    suspend fun run(context: Context, args: List<String>, progress: (Long) -> Unit = {}) =
        coroutineScope {
            val bin = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
            val builder =
                ProcessBuilder(
                    listOf(
                        bin.path,
                        "-nostdin",
                        "-hide_banner",
                        "-loglevel",
                        "error",
                        "-progress",
                        "pipe:1",
                    ) + args
                )
            nativeEnvironment(context, builder)
            val process = builder.redirectErrorStream(true).start()
            try {
                val output =
                    async(Dispatchers.IO) {
                        var last = ""
                        process.inputStream.bufferedReader().useLines { lines ->
                            lines.forEach { line ->
                                if (line.startsWith("out_time_us="))
                                    line.substringAfter('=').toLongOrNull()?.let {
                                        progress(it / 1000)
                                    }
                                if ('=' !in line && line.isNotBlank()) last = line.takeLast(160)
                            }
                        }
                        last
                    }
                while (!process.waitFor(80, TimeUnit.MILLISECONDS)) {
                    ensureActive()
                    yield()
                }
                val detail = output.await()
                check(process.exitValue() == 0) {
                    "Audio processing failed. ${detail.substringAfterLast('/').take(100)}"
                }
            } finally {
                process.destroyForcibly()
            }
        }

    fun input(file: File) =
        listOf(
            "-protocol_whitelist",
            "file,pipe",
            "-format_whitelist",
            "mov,matroska,webm,mp3,aac,flac,wav,ogg,amr,mpegts",
            "-i",
            file.path,
        )

    suspend fun extract(
        context: Context,
        media: File,
        info: AudioInfo,
        dir: File,
        progress: (Int?) -> Unit,
    ): File {
        if (!info.video) return media
        val ext =
            when (info.mime) {
                "audio/mp4a-latm" -> "m4a"
                "audio/mpeg" -> "mp3"
                "audio/opus",
                "audio/vorbis" -> "ogg"
                "audio/flac" -> "flac"
                else -> "m4a"
            }
        val codec =
            if (
                info.mime in
                    setOf(
                        "audio/mp4a-latm",
                        "audio/mpeg",
                        "audio/opus",
                        "audio/vorbis",
                        "audio/flac",
                    )
            )
                "copy"
            else "aac"
        val target = File(dir, "audio.$ext")
        // Preserve AAC priming and edit-list boundaries at audio-sample precision.
        val timing = if (ext == "m4a" && info.sampleRate > 0)
            listOf("-use_editlist", "1", "-movie_timescale", info.sampleRate.toString())
        else emptyList()
        run(context, input(media) + listOf("-map", "0:a:0", "-vn", "-c:a", codec) + timing + target.path) {
            progress(
                if (info.duration > 0) (100 * it / info.duration).toInt().coerceIn(0, 100) else null
            )
        }
        return target
    }

    suspend fun checksum(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val block = ByteArray(65536)
        file.inputStream().use { stream ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = stream.read(block)
                if (count < 0) break
                digest.update(block, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun artwork(
        meta: MediaMetadataRetriever,
        video: Boolean,
        checksum: String,
        dest: File,
        thumbnail: File? = null,
    ) {
        val embedded = runCatching {
            meta.embeddedPicture?.let { bytes ->
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                opts.inJustDecodeBounds = false
                opts.inSampleSize = (maxOf(opts.outWidth, opts.outHeight) / 640).coerceAtLeast(1)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }
        }
            .getOrNull()
        val thumb =
            if (embedded == null && thumbnail != null) {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(thumbnail.path, options)
                options.inJustDecodeBounds = false
                options.inSampleSize =
                    (maxOf(options.outWidth, options.outHeight) / 512).coerceAtLeast(1)
                BitmapFactory.decodeFile(thumbnail.path, options)
            } else null
        val frame =
            if (embedded == null && thumb == null && video)
                runCatching {
                    meta.getScaledFrameAtTime(
                        -1,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        512,
                        512,
                    )
                }
                    .getOrNull()
            else null
        val bitmap =
            embedded
                ?: thumb
                ?: frame
                ?: Bitmap.createBitmap(384, 384, Bitmap.Config.ARGB_8888).also {
                    val canvas = Canvas(it)
                    val hue = checksum.take(4).toInt(16) % 360f
                    canvas.drawColor(Color.HSVToColor(floatArrayOf(hue, .55f, .23f)))
                    val paint =
                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.HSVToColor(floatArrayOf((hue + 28) % 360, .4f, .92f))
                            style = Paint.Style.STROKE
                            strokeWidth = 8f
                        }
                    repeat(11) { i ->
                        canvas.drawOval(
                            -110f + i * 14,
                            38f + i * 8,
                            360f - i * 5,
                            480f - i * 9,
                            paint,
                        )
                    }
                }
        dest.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it)) }
        bitmap.recycle()
    }
}
