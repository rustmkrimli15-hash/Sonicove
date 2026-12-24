package com.tronix.app.service

import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.media.audiofx.Equalizer
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.tronix.app.MainActivity
import com.tronix.app.R
import com.tronix.app.ui.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class PlaybackExtras(val context: Context, val main: ExoPlayer, scope: CoroutineScope) : Player.Listener {
    private var equalizer: Equalizer? = null
    private var bands = ""
    private var intro: ExoPlayer? = null
    private var fadeMs = 0L
    private var originalVolume = 1f
    private var expected = -1

    init {
        main.addListener(this)
        scope.launch {
            context.applicationContext.settings.data.map { it[eqKey].orEmpty() to (it[fadeKey] ?: 0) }
                .distinctUntilChanged().collect { (levels, seconds) ->
                    bands = levels
                    applyEq()
                    fadeMs = seconds * 1000L
                    cancelFade()
                }
        }
        scope.launch {
            context.applicationContext.settings.data.map { it[timerKey] ?: 0L }.distinctUntilChanged().collectLatest { end ->
                if (end > 0) {
                    delay((end - System.currentTimeMillis()).coerceAtLeast(0))
                    main.pause()
                    context.applicationContext.settings.edit { if (it[timerKey] == end) it.remove(timerKey) }
                }
            }
        }
        scope.launch {
            while (isActive) {
                delay(if (intro != null) 40 else 250)
                if (fadeMs > 0 && main.isPlaying) updateFade()
            }
        }
    }

    override fun onAudioSessionIdChanged(audioSessionId: Int) = applyEq()

    private fun applyEq() {
        equalizer?.release()
        equalizer = null
        val levels = bands.split(",").mapNotNull { it.toIntOrNull() }
        if (main.audioSessionId <= 0 || levels.size != 5 || levels.all { it == 0 }) return
        runCatching {
            val eq = Equalizer(0, main.audioSessionId)
            equalizer = eq
            val range = eq.bandLevelRange
            for (i in 0 until eq.numberOfBands) {
                val hz = eq.getCenterFreq(i.toShort()) / 1000
                val index = listOf(135, 450, 1450, 5200).count { hz >= it }
                eq.setBandLevel(i.toShort(), (levels[index]*100).coerceIn(range[0].toInt(), range[1].toInt()).toShort())
            }
            eq.enabled = true
        }.onFailure { android.util.Log.w("Tronix", "Equalizer unavailable", it) }
    }

    private fun updateFade() {
        val next = main.nextMediaItemIndex
        val left = main.duration - main.currentPosition
        if (next < 0 || main.repeatMode != Player.REPEAT_MODE_OFF || main.shuffleModeEnabled ||
            main.duration < fadeMs * 2 || left !in 1..fadeMs || main.currentMediaItem?.mediaId?.startsWith("preview-") == true ||
            main.getMediaItemAt(next).mediaId.startsWith("preview-")) {
            cancelFade()
            return
        }
        if (intro == null) {
            expected = next
            originalVolume = main.volume
            intro = ExoPlayer.Builder(context).build().apply {
                volume = 0f
                if (main.audioSessionId > 0) setAudioSessionId(main.audioSessionId)
                playbackParameters = main.playbackParameters
                skipSilenceEnabled = main.skipSilenceEnabled
                setMediaItem(main.getMediaItemAt(next))
                prepare()
            }
        }
        val incoming = intro ?: return
        if (incoming.playbackState != Player.STATE_READY || incoming.duration < fadeMs * 2) return
        if (!incoming.playWhenReady) incoming.play()
        val mix = incoming.currentPosition.toFloat() / (incoming.currentPosition + left)
        main.volume = originalVolume * (1f - mix)
        incoming.volume = originalVolume * mix
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val target = expected
        val position = intro?.currentPosition ?: 0L
        cancelFade()
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && main.currentMediaItemIndex == target && position > 0)
            main.seekTo(position)
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason != Player.DISCONTINUITY_REASON_AUTO_TRANSITION) cancelFade()
    }
    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) cancelFade()
    }
    override fun onIsPlayingChanged(isPlaying: Boolean) { if (!isPlaying) cancelFade() }
    private fun cancelFade() {
        val p = intro ?: return
        intro = null
        expected = -1
        p.release()
        main.volume = originalVolume
    }
    fun release() {
        main.removeListener(this)
        cancelFade()
        equalizer?.release()
        TransportWidget.refresh(context, main.mediaMetadata.title?.toString(), false)
    }
}

class TransportWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val cache = context.getSharedPreferences("widget", 0)
        refresh(context, cache.getString("title", null), cache.getBoolean("playing", false))
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action !in listOf("previous", "toggle", "next")) return super.onReceive(context, intent)
        val pending = goAsync()
        val future = MediaController.Builder(context, SessionToken(context, ComponentName(context, Playback::class.java))).buildAsync()
        future.addListener({
            try {
                val controller = future.get()
                when (action) {
                    "previous" -> controller.seekToPrevious()
                    "next" -> controller.seekToNext()
                    else -> if (controller.isPlaying) controller.pause() else {
                        if (controller.playbackState == Player.STATE_ENDED) controller.seekToDefaultPosition()
                        controller.play()
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("Tronix", "Widget unavailable", e)
            } finally {
                MediaController.releaseFuture(future)
                pending.finish()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    companion object {
        fun refresh(context: Context, title: String?, playing: Boolean) {
            context.getSharedPreferences("widget", 0).edit().putString("title", title).putBoolean("playing", playing).apply()
            val manager = AppWidgetManager.getInstance(context) ?: return
            val component = ComponentName(context, TransportWidget::class.java)
            if (manager.getAppWidgetIds(component).isEmpty()) return
            val views = RemoteViews(context.packageName, R.layout.transport_widget)
            views.setTextViewText(R.id.track, title ?: "Sonicove")
            views.setImageViewResource(R.id.toggle, if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
            views.setOnClickPendingIntent(R.id.track, PendingIntent.getActivity(context, 0,
                Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_PLAYER, true), PendingIntent.FLAG_IMMUTABLE))
            for ((id, action) in listOf(R.id.prev to "previous", R.id.toggle to "toggle", R.id.next_track to "next")) {
                views.setOnClickPendingIntent(id, PendingIntent.getBroadcast(context, id,
                    Intent(context, TransportWidget::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE))
            }
            manager.updateAppWidget(component, views)
        }
    }
}
