package com.tronix.app.media

import java.net.URI

object TikTok {
    private val hosts =
        setOf("www.tiktok.com", "tiktok.com", "m.tiktok.com", "vm.tiktok.com", "vt.tiktok.com")
    private val video = Regex("/(?:@[A-Za-z0-9._-]+/(?:video|photo)/|v/)([0-9]{5,24})(?:[.]html)?/?")
    private val short = Regex("/(?:t/)?[A-Za-z0-9_-]{3,64}/?")

    fun link(text: String): URI {
        return Regex("""https://[^\s<>"']+""", RegexOption.IGNORE_CASE)
            .findAll(text)
            .mapNotNull {
                runCatching { checked(URI(it.value.trimEnd('.', ',', ')', '!', ']'))) }.getOrNull()
            }
            .firstOrNull() ?: throw IllegalArgumentException("Enter a public TikTok video link.")
    }

    fun checked(uri: URI): URI {
        require(
            uri.scheme.equals("https", true) &&
                uri.host?.lowercase() in hosts &&
                uri.rawUserInfo == null &&
                uri.port in listOf(-1, 443)
        )
        val path = uri.rawPath.orEmpty()
        require(
            video.matches(path) ||
                (short.matches(path) &&
                    (uri.host.lowercase() in setOf("vm.tiktok.com", "vt.tiktok.com") ||
                        path.startsWith("/t/")))
        )
        return URI(uri.toASCIIString().substringBefore('#'))
    }

    fun isPhoto(uri: URI) = uri.rawPath.contains("/photo/")
    fun extractorUrl(uri: URI): String = if (isPhoto(uri))
        uri.toASCIIString().replaceFirst("/photo/", "/video/") else uri.toASCIIString()

    fun id(uri: URI): String? = video.matchEntire(uri.rawPath)?.groupValues?.get(1)
}
