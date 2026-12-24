package com.tronix.app.media

import android.content.Context
import com.tronix.app.R
import com.yausername.youtubedl_android.YoutubeDL
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

object ExtractorRuntime {
    private var initialized = false

    @Synchronized fun initialize(context: Context) {
        if (initialized) return
        YoutubeDL.init(context)
        // The wrapper otherwise keeps the first installed script across APK upgrades.
        val destination = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp")
        val staged = File.createTempFile("bundle-", ".tmp", destination.parentFile)
        try {
            context.resources.openRawResource(R.raw.ytdlp).use { input ->
                staged.outputStream().use { output -> input.copyTo(output) }
            }
            Files.move(staged.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            initialized = true
        } finally { staged.delete() }
    }
}
