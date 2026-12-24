package com.tronix.app.media

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class MediaSource(
    val file: File,
    val title: String?,
    val artist: String?,
    val url: String?,
    val id: String?,
    val thumbnail: File? = null,
)

interface MediaExtractorProvider {
    fun resolve(input: String): URI

    fun fetch(
        uri: URI,
        dir: File,
        job: String,
        progress: (String, Int?) -> Unit,
        metadata: (String?, String?, File?) -> Unit,
    ): MediaSource

    fun cancel(job: String)
}

class TikTokProvider(private val context: Context) : MediaExtractorProvider {
    private val client =
        OkHttpClient.Builder().followRedirects(false).callTimeout(15, TimeUnit.SECONDS).build()

    override fun resolve(input: String): URI {
        var uri = TikTok.link(input)
        repeat(6) {
            if (TikTok.id(uri) != null) return uri
            client.newCall(Request.Builder().url(uri.toString()).get().build()).execute().use {
                response ->
                val next = response.header("Location")
                require(response.isRedirect && next != null) {
                    "TikTok did not resolve this short link. Try the full video URL or select the saved video."
                }
                uri =
                    runCatching { TikTok.checked(uri.resolve(next)) }
                        .getOrElse { error("TikTok redirected outside a supported video page.") }
            }
        }
        error("Too many redirects. Try the full video URL.")
    }

    override fun fetch(
        uri: URI,
        dir: File,
        job: String,
        progress: (String, Int?) -> Unit,
        metadata: (String?, String?, File?) -> Unit,
    ): MediaSource {
        progress("Fetching metadata", null)
        val hint = runCatching { this.metadata(uri, dir) }.getOrNull()
        metadata(hint?.first, hint?.second, hint?.third)
        ExtractorRuntime.initialize(context)
        val request =
            YoutubeDLRequest(TikTok.extractorUrl(uri)).apply {
                addOption("--ignore-config")
                addOption("--no-playlist")
                addOption("--use-extractors", "TikTok")
                addOption("--socket-timeout", "20")
                addOption("--retries", "2")
                addOption("--write-info-json")
                addOption("--no-write-playlist-metafiles")
                addOption("--newline")
                // The combined video carries the rendered soundtrack, including voiceovers and
                // edits.
                addOption("-f", if (TikTok.isPhoto(uri)) "bestaudio/best" else "best[vcodec!=none][acodec!=none]/best[vcodec!=none]")
                addOption("-o", File(dir, "source.%(ext)s").absolutePath)
            }
        try {
            YoutubeDL.execute(request, job) { fraction, _, _ ->
                progress(
                    "Downloading media",
                    fraction.takeIf { it >= 0 }?.toInt()?.coerceIn(0, 100),
                )
            }
        } catch (e: Exception) {
            val msg = e.message.orEmpty().lowercase()
            error(
                when {
                    "private" in msg || "login" in msg || "not available" in msg ->
                        "TikTok restricted access. Select a local video you can save."
                    "network" in msg || "timed out" in msg || "resolve" in msg ->
                        "TikTok could not be reached. Check connectivity and retry."
                    else ->
                        "The extractor could not retrieve this video. Retry or select a locally saved video."
                }
            )
        }
        val info = runCatching { JSONObject(File(dir, "source.info.json").readText()) }.getOrNull()
        val media =
            dir.listFiles().orEmpty().singleOrNull {
                it.name.startsWith("source.") && it.extension !in setOf("json", "part", "ytdl")
            }
        require(media != null && media.length() > 0) { "The download contained no playable media." }
        return MediaSource(
            media,
            info?.optString("title")?.ifBlank { null } ?: hint?.first,
            info?.optString("uploader")?.ifBlank { null } ?: hint?.second,
            uri.toString(),
            TikTok.id(uri),
            hint?.third,
        )
    }

    private fun metadata(uri: URI, dir: File): Triple<String?, String?, File?> {
        val endpoint =
            okhttp3.HttpUrl.Builder()
                .scheme("https")
                .host("www.tiktok.com")
                .addPathSegment("oembed")
                .addQueryParameter("url", uri.toString())
                .build()
        val bounded = client.newBuilder().callTimeout(4, TimeUnit.SECONDS).build()
        val json =
            bounded.newCall(Request.Builder().url(endpoint).build()).execute().use { r ->
                require(r.isSuccessful)
                JSONObject(r.peekBody(65536).string())
            }
        val thumb = runCatching {
            val url = java.net.URI(json.getString("thumbnail_url"))
            val host = url.host?.lowercase().orEmpty()
            require(
                url.scheme == "https" &&
                    url.userInfo == null &&
                    url.port in listOf(-1, 443) &&
                    listOf("tiktokcdn.com", "tiktokcdn-us.com", "tiktokcdn-eu.com", "tiktok.com")
                        .any { host == it || host.endsWith("." + it) }
            )
            bounded.newCall(Request.Builder().url(url.toString()).build()).execute().use { r ->
                require(r.isSuccessful && r.header("Content-Type").orEmpty().startsWith("image/"))
                val bytes = r.peekBody(2_000_001).bytes()
                require(bytes.size in 1..2_000_000)
                File(dir, "thumbnail").apply { writeBytes(bytes) }
            }
        }
            .getOrNull()
        return Triple(
            json.optString("title").takeIf { it.isNotBlank() },
            json.optString("author_name").takeIf { it.isNotBlank() },
            thumb,
        )
    }

    override fun cancel(job: String) {
        YoutubeDL.destroyProcessById(job)
    }
}
