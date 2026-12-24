package com.tronix.app.media

import android.content.Context
import com.tronix.app.data.Sound
import java.io.*
import kotlin.math.*
import kotlinx.coroutines.*

data class Edit(
    val start: Long,
    val end: Long,
    val speed: Float = 1f,
    val pitch: Float = 0f,
    val bass: Float = 0f,
    val gain: Float = 0f,
    val reverb: Float = 0f,
    val fadeIn: Float = 0f,
    val fadeOut: Float = 0f,
) {
    fun hasRenderedOnlyEffects(): Boolean =
        bass != 0f || gain != 0f || reverb != 0f || fadeIn != 0f || fadeOut != 0f

    fun filters(): String {
        require(end > start && start >= 0 && speed in .5f..2f && pitch in -12f..12f)
        val factor = 2.0.pow(pitch / 12.0)
        val duration = (end - start) / 1000.0 / speed
        val chain =
            mutableListOf("atrim=start=${start/1000.0}:end=${end/1000.0}", "asetpts=PTS-STARTPTS")
        if (pitch != 0f)
            chain +=
                listOf(
                    "aresample=48000",
                    "asetrate=${(48000*factor).roundToInt()}",
                    "aresample=48000",
                )
        var tempo = speed / factor
        while (tempo < .5) {
            chain += "atempo=0.5"
            tempo /= .5
        }
        while (tempo > 2) {
            chain += "atempo=2"
            tempo /= 2
        }
        if (abs(tempo - 1) > 0.00001) chain += "atempo=$tempo"
        if (bass > 0) chain += "bass=f=100:g=${bass.coerceIn(0f,15f)}"
        if (reverb > 0) {
            val wet = reverb.coerceIn(0f, 1f)
            chain += "aecho=0.8:0.85:43|71|113:${wet*.42}|${wet*.28}|${wet*.18}"
        }
        if (gain != 0f) chain += "volume=${gain.coerceIn(-12f,12f)}dB"
        if (fadeIn > 0) chain += "afade=t=in:d=${min(fadeIn.toDouble(),duration)}"
        if (fadeOut > 0) {
            val d = min(fadeOut.toDouble(), duration)
            chain += "afade=t=out:st=${max(0.0, duration-d)}:d=$d"
        }
        chain += "alimiter=limit=0.97:level=false:latency=true"
        return chain.joinToString(",")
    }
}

object Studio {
    suspend fun render(
        context: Context,
        sound: Sound,
        edit: Edit,
        output: File,
        quality: Int,
        title: String = sound.title + " (edit)",
        artist: String = sound.artist,
        progress: (Int) -> Unit,
    ) {
        val encoding =
            when (output.extension) {
                "wav" -> listOf("-c:a", "pcm_s16le")
                "mp3" -> listOf("-c:a", "libmp3lame", "-b:a", "${quality}k")
                "m4a" -> listOf("-c:a", "aac", "-b:a", "${quality}k", "-movflags", "+faststart")
                else -> error("Unsupported export format.")
            }
        val art =
            sound.art
                ?.let { File(context.filesDir, it) }
                ?.takeIf { it.isFile && output.extension != "wav" }
        val picture = if (art == null) emptyList() else listOf("-i", art.path)
        val mapping =
            if (art == null) listOf("-vn")
            else listOf(
                "-map", "1:v:0",
                "-c:v", "mjpeg",
                "-pix_fmt", "yuvj420p",
                "-disposition:v:0", "attached_pic",
            )
        Audio.run(
            context,
            Audio.input(File(context.filesDir, sound.file)) +
                picture +
                listOf("-map", "0:a:0") +
                mapping +
                listOf(
                    "-af",
                    edit.filters(),
                    "-metadata",
                    "title=$title",
                    "-metadata",
                    "artist=$artist",
                    "-metadata",
                    "album=${sound.album}",
                ) +
                encoding +
                output.path,
        ) {
            progress((it * 100.0 * edit.speed / (edit.end - edit.start)).toInt().coerceIn(0, 100))
        }
        check(output.isFile && output.length() > 0L) { "Rendered output was empty." }
        Audio.inspect(output)
    }

    suspend fun waveform(context: Context, sound: Sound): FloatArray =
        withContext(Dispatchers.IO) {
            val bins = 1200
            val cache = File(context.cacheDir, "waveforms/${sound.checksum}.v1")
            if (cache.length() == bins * 4L)
                return@withContext DataInputStream(cache.inputStream().buffered()).use { stream ->
                    FloatArray(bins) { stream.readFloat() }
                }
            val cmd =
                listOf(
                    File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so").path,
                    "-nostdin",
                    "-v",
                    "error",
                ) +
                    Audio.input(File(context.filesDir, sound.file)) +
                    listOf(
                        "-map",
                        "0:a:0",
                        "-vn",
                        "-ac",
                        "1",
                        "-ar",
                        "8000",
                        "-f",
                        "s16le",
                        "pipe:1",
                    )
            val builder = ProcessBuilder(cmd).redirectError(File("/dev/null"))
            Audio.nativeEnvironment(context, builder)
            val process = builder.start()
            val peaks = FloatArray(bins)
            try {
                DataInputStream(process.inputStream.buffered(65536)).use { pcm ->
                    val samples = (sound.duration * 8).coerceAtLeast(1)
                    var index = 0L
                    while (true) {
                        if (index % 8192 == 0L) ensureActive()
                        val low = pcm.read()
                        if (low < 0) break
                        val high = pcm.read()
                        if (high < 0) break
                        val peak = abs(((high shl 8) or low).toShort().toInt()) / 32768f
                        val bin = (index * bins / samples).coerceAtMost(bins - 1L).toInt()
                        peaks[bin] = max(peaks[bin], peak)
                        index++
                    }
                    require(index > 0 && process.waitFor() == 0) {
                        "Could not decode the waveform."
                    }
                }
            } finally {
                process.destroyForcibly()
            }
            cache.parentFile!!.mkdirs()
            val tmp = File.createTempFile("wave", ".tmp", cache.parentFile)
            try {
                DataOutputStream(tmp.outputStream().buffered()).use { out ->
                    peaks.forEach(out::writeFloat)
                }
                tmp.renameTo(cache)
            } finally {
                tmp.delete()
            }
            peaks
        }
}
