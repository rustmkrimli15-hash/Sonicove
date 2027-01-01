package com.tronix.app.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.tronix.app.MainActivity
import com.tronix.app.R
import com.tronix.app.Tronix
import com.tronix.app.data.Sound
import java.io.File
import com.tronix.app.ui.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.*

fun Sound.item(context: Context): MediaItem =
    MediaItem.Builder()
        .setMediaId(id)
        .setUri(Uri.fromFile(File(context.filesDir, file)))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setDisplayTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setArtworkUri(art?.let { Uri.fromFile(File(context.filesDir, it)) })
                .build()
        )
        .build()

@androidx.annotation.OptIn(UnstableApi::class)
class Playback : MediaSessionService() {
    private lateinit var extras: PlaybackExtras
    private lateinit var session: MediaSession
    private lateinit var player: ExoPlayer
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var restoring = true
    private var loopTotal = 0
    private var loopRemaining = 0
    private var activeLoopMediaId: String? = null
    private var internalRepeatChange = false
    private val prefs by lazy { getSharedPreferences("transport", MODE_PRIVATE) }

    override fun onCreate() {
        super.onCreate()
        val notificationProvider =
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_stat_tronix)
            }
        setMediaNotificationProvider(notificationProvider)
        player =
            ExoPlayer.Builder(this)
                .setHandleAudioBecomingNoisy(true)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .setUsage(C.USAGE_MEDIA)
                        .build(),
                    true,
                )
                .build()
        val savedRepeat = prefs.getInt("repeat", Player.REPEAT_MODE_OFF)
            .coerceIn(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL)
        loopTotal = prefs.getInt("loopTotal", 0)
        loopRemaining = prefs.getInt("loopRemaining", 0)
        if (savedRepeat == Player.REPEAT_MODE_ONE && loopTotal == 0) {
            loopTotal = -1
            loopRemaining = -1
        }
        setRepeatModeInternal(savedRepeat)
        player.shuffleModeEnabled = prefs.getBoolean("shuffle", false)
        player.skipSilenceEnabled = prefs.getBoolean("skipSilence", false)
        extras = PlaybackExtras(this, player, scope)
        val resumeApp = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
                addFlags(
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_NEW_TASK
                )
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(resumeApp)
            .setCallback(
                object : MediaSession.Callback {
                    override fun onConnect(
                        session: MediaSession,
                        controller: MediaSession.ControllerInfo,
                    ): MediaSession.ConnectionResult {
                        val base = super.onConnect(session, controller)
                        val commands =
                            base.availableSessionCommands
                                .buildUpon()
                                .apply {
                                    if (controller.packageName == packageName) {
                                        add(SessionCommand(COMMAND_SET_SHUFFLE_ORDER, Bundle.EMPTY))
                                        add(SessionCommand(COMMAND_ENQUEUE, Bundle.EMPTY))
                                    }
                                }
                                .add(SessionCommand(COMMAND_SET_LOOP, Bundle.EMPTY))
                                .add(SessionCommand(COMMAND_SET_SKIP_SILENCE, Bundle.EMPTY))
                                .add(SessionCommand(COMMAND_SET_RESUME_POSITION, Bundle.EMPTY))
                                .build()
                        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                            .setAvailableSessionCommands(commands)
                            .setAvailablePlayerCommands(base.availablePlayerCommands)
                            .build()
                    }

                    override fun onCustomCommand(
                        session: MediaSession,
                        controller: MediaSession.ControllerInfo,
                        customCommand: SessionCommand,
                        args: Bundle,
                    ): ListenableFuture<SessionResult> {
                        when (customCommand.customAction) {
                            COMMAND_ENQUEUE -> {
                                val binder = args.getBinder("items") ?: return Futures.immediateFuture(
                                    SessionResult(androidx.media3.session.SessionError.ERROR_BAD_VALUE))
                                val items = BundleListRetriever.getList(binder).map { MediaItem.fromBundle(it) }
                                enqueue(items, args.getBoolean("next"))
                                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                            }
                            COMMAND_SET_SHUFFLE_ORDER -> {
                                // ExoPlayer randomizes inserted items, including those restored by Undo.
                                // Accept only a complete permutation of the current timeline.
                                val order = args.getIntArray("order")
                                if (!player.shuffleModeEnabled || order == null || order.size != player.mediaItemCount ||
                                    order.any { it !in order.indices } || order.toSet().size != order.size) {
                                    return Futures.immediateFuture(SessionResult(androidx.media3.session.SessionError.ERROR_BAD_VALUE))
                                }
                                applyOrder(order)
                                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                            }
                            COMMAND_SET_LOOP -> {
                                applyLoopSetting(args.getInt(ARG_LOOP_COUNT, 0), args.getString(ARG_LOOP_MEDIA_ID))
                                return Futures.immediateFuture(
                                    SessionResult(SessionResult.RESULT_SUCCESS)
                                )
                            }
                            COMMAND_SET_SKIP_SILENCE -> {
                                val enabled = args.getBoolean(ARG_ENABLED, false)
                                player.skipSilenceEnabled = enabled
                                prefs.edit().putBoolean("skipSilence", enabled).apply()
                                return Futures.immediateFuture(
                                    SessionResult(SessionResult.RESULT_SUCCESS)
                                )
                            }
                            COMMAND_SET_RESUME_POSITION -> {
                                val enabled = args.getBoolean(ARG_ENABLED, true)
                                prefs.edit().putBoolean("resumePosition", enabled).apply()
                                return Futures.immediateFuture(
                                    SessionResult(SessionResult.RESULT_SUCCESS)
                                )
                            }
                        }
                        return super.onCustomCommand(session, controller, customCommand, args)
                    }
                }
            )
            .build()
        publishLoopExtras()
        val library = (application as Tronix).db.library()
        var counted: String? = null
        player.addListener(
            object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    counted = null
                    if (mediaItem?.mediaId?.startsWith("preview-") == true) return
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT && loopRemaining > 0) {
                        loopRemaining--
                        if (loopRemaining == 0) {
                            loopTotal = 0
                            activeLoopMediaId = null
                            setRepeatModeInternal(Player.REPEAT_MODE_OFF)
                        }
                        publishLoopExtras()
                    } else if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT && loopTotal > 0) {
                        if (activeLoopMediaId == null) {
                            activeLoopMediaId = mediaItem?.mediaId
                        } else if (mediaItem?.mediaId != activeLoopMediaId) {
                            // Clearing only the counters leaves ExoPlayer repeating forever.
                            applyLoopSetting(0, null)
                        }
                    }
                }

                override fun onRepeatModeChanged(repeatMode: Int) {
                    if (internalRepeatChange) return
                    if ((0 until player.mediaItemCount).any {
                            player.getMediaItemAt(it).mediaId.startsWith("preview-")
                        }
                    ) return
                    if (repeatMode == Player.REPEAT_MODE_ONE) {
                        if (loopTotal <= 0) {
                            loopTotal = -1
                            loopRemaining = -1
                            activeLoopMediaId = player.currentMediaItem?.mediaId
                        }
                    } else {
                        loopTotal = 0
                        loopRemaining = 0
                        activeLoopMediaId = null
                    }
                    publishLoopExtras()
                }

                override fun onEvents(p: Player, events: Player.Events) {
                    if (p.isPlaying && counted != p.currentMediaItem?.mediaId) {
                        counted = p.currentMediaItem?.mediaId
                        counted?.let {
                            scope.launch { library.played(it, System.currentTimeMillis()) }
                        }
                    }
                    if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_MEDIA_METADATA_CHANGED))
                        TransportWidget.refresh(this@Playback, player.mediaMetadata.title?.toString(), player.isPlaying)
                    save()
                }
            }
        )
        scope.launch {
            val config = applicationContext.settings.data.first()
            player.playbackParameters = PlaybackParameters(config[defaultSpeedKey] ?: 1f, 1f)
            player.skipSilenceEnabled = config[skipSilenceKey] ?: false
            val ids = prefs.getString("queue", "").orEmpty().split(',').filter(String::isNotBlank)
            // Keep original slots until missing tracks have been removed. Two queue
            // entries for the same sound can have different successors.
            val tracks = ids.distinct().associateWith { library.get(it) }
            val slots = ids.indices.filter { tracks[ids[it]] != null }
            if (slots.isNotEmpty() && player.mediaItemCount == 0) {
                val current = prefs.getString("current", "")
                val savedSlot = prefs.getInt("currentSlot", -1)
                val slot = if (ids.getOrNull(savedSlot) == current) savedSlot else ids.indexOf(current)
                val index = slots.indexOf(slot)
                val startPos = if (index >= 0 && config[resumePositionKey] != false)
                    prefs.getLong("position", 0L) else 0L
                player.setMediaItems(
                    slots.map { tracks.getValue(ids[it])!!.item(this@Playback) },
                    index.coerceAtLeast(0),
                    startPos,
                )
                if (player.shuffleModeEnabled) {
                    val remap = slots.withIndex().associate { it.value to it.index }
                    val order = prefs.getString("shuffleOrder", "").orEmpty().split(',')
                        .mapNotNull { it.toIntOrNull()?.let(remap::get) }
                    if (order.size == slots.size && order.distinct().size == slots.size) {
                        applyOrder(order.toIntArray())
                    }
                }
                player.prepare()
            }
            restoring = false
            while (isActive) {
                delay(5000)
                if (player.isPlaying) save()
            }
        }
    }

    private fun applyOrder(order: IntArray) {
        player.setShuffleOrder(DefaultShuffleOrder(order, kotlin.random.Random.nextLong()))
    }

    // Run both changes on the player's thread. Separate controller commands can
    // reach the service before Media3 has finished inserting the new windows.
    private fun enqueue(items: List<MediaItem>, next: Boolean) {
        val count = player.mediaItemCount
        val current = player.currentMediaItemIndex
        val insertion = if (next) (current + 1).coerceIn(0, count) else count
        val order = if (player.shuffleModeEnabled) player.queueOrder() else null
        player.addMediaItems(insertion, items)
        if (order != null) {
            val at = if (next) order.indexOf(current) + 1 else count
            val updated = order.map { if (it >= insertion) it + items.size else it }.toMutableList()
            updated.addAll(at, items.indices.map { insertion + it })
            applyOrder(updated.toIntArray())
        }
    }

    private fun setRepeatModeInternal(mode: Int) {
        internalRepeatChange = true
        try {
            player.repeatMode = mode
        } finally {
            internalRepeatChange = false
        }
    }

    private fun applyLoopSetting(count: Int, mediaId: String?) {
        when {
            count == 0 -> {
                loopTotal = 0
                loopRemaining = 0
                activeLoopMediaId = null
                setRepeatModeInternal(Player.REPEAT_MODE_OFF)
            }
            count == -2 -> {
                loopTotal = 0
                loopRemaining = 0
                activeLoopMediaId = null
                setRepeatModeInternal(Player.REPEAT_MODE_ALL)
            }
            count == -1 -> {
                loopTotal = -1
                loopRemaining = -1
                activeLoopMediaId = player.currentMediaItem?.mediaId
                setRepeatModeInternal(Player.REPEAT_MODE_ONE)
            }
            count > 0 -> {
                loopTotal = count
                loopRemaining = count
                // The controller may already show a new track while Media3 is still
                // applying its playlist replacement in the service.
                activeLoopMediaId = mediaId ?: player.currentMediaItem?.mediaId
                setRepeatModeInternal(Player.REPEAT_MODE_ONE)
            }
        }
        publishLoopExtras()
        save()
    }

    private fun publishLoopExtras() {
        if (!::session.isInitialized) return
        session.setSessionExtras(
            bundleOf(EXTRA_LOOP_TOTAL to loopTotal, EXTRA_LOOP_REMAINING to loopRemaining)
        )
    }

    private fun save() {
        if (restoring) return
        val ids = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
        // An editor preview temporarily borrows the session and changes its repeat mode.
        if (ids.any { it.startsWith("preview-") }) return
        prefs
            .edit()
            .putString("queue", ids.joinToString(","))
            .putInt("repeat", player.repeatMode)
            .putInt("loopTotal", loopTotal)
            .putInt("loopRemaining", loopRemaining)
            .putBoolean("shuffle", player.shuffleModeEnabled)
            .putString("shuffleOrder", if (player.shuffleModeEnabled) player.queueOrder().joinToString(",") else "")
            .putInt("currentSlot", player.currentMediaItemIndex)
            .putString("current", player.currentMediaItem?.mediaId)
            .putLong("position", player.currentPosition.coerceAtLeast(0))
            .apply()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        save()
        scope.cancel()
        extras.release()
        session.release()
        player.release()
        super.onDestroy()
    }

    companion object {
        const val COMMAND_ENQUEUE = "com.tronix.app.ENQUEUE"
        const val COMMAND_SET_SHUFFLE_ORDER = "com.tronix.app.SET_SHUFFLE_ORDER"
        const val COMMAND_SET_LOOP = "com.tronix.app.SET_LOOP"
        const val COMMAND_SET_SKIP_SILENCE = "com.tronix.app.SET_SKIP_SILENCE"
        const val COMMAND_SET_RESUME_POSITION = "com.tronix.app.SET_RESUME_POSITION"
        const val ARG_LOOP_MEDIA_ID = "loop_media_id"
        const val ARG_LOOP_COUNT = "loop_count"
        const val ARG_ENABLED = "enabled"
        const val EXTRA_LOOP_TOTAL = "loop_total"
        const val EXTRA_LOOP_REMAINING = "loop_remaining"
        val FINITE_LOOP_COUNTS = listOf(1, 2, 5, 10, 25)
    }
}
