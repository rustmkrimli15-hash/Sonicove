package com.tronix.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.tronix.app.Tronix
import com.tronix.app.data.Preset
import com.tronix.app.data.Sound
import com.tronix.app.media.*
import com.tronix.app.service.item
import java.io.File
import java.util.UUID
import kotlin.math.*
import kotlinx.coroutines.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorPage(app: Tronix, sound: Sound, player: MediaController?, visible: Boolean) {
    var from by rememberSaveable(sound.id) { mutableStateOf("0") }
    var to by rememberSaveable(sound.id) { mutableStateOf(sound.duration.toString()) }
    var speed by rememberSaveable(sound.id) { mutableFloatStateOf(1f) }
    var pitch by rememberSaveable(sound.id) { mutableFloatStateOf(0f) }
    var bass by rememberSaveable(sound.id) { mutableFloatStateOf(0f) }
    var gain by rememberSaveable(sound.id) { mutableFloatStateOf(0f) }
    var reverb by rememberSaveable(sound.id) { mutableFloatStateOf(0f) }
    var fi by rememberSaveable(sound.id) { mutableFloatStateOf(0f) }
    var fo by rememberSaveable(sound.id) { mutableFloatStateOf(0f) }
    var activePreset by rememberSaveable(sound.id) { mutableStateOf("Original") }
    var outputTitle by rememberSaveable(sound.id) { mutableStateOf(sound.title + " (edit)") }
    var outputArtist by rememberSaveable(sound.id) { mutableStateOf(sound.artist) }
    var destination by rememberSaveable { mutableStateOf("Library") }
    var format by rememberSaveable { mutableStateOf("m4a") }
    var quality by rememberSaveable { mutableIntStateOf(192) }
    var status by rememberSaveable { mutableStateOf("") }
    var statusIsError by rememberSaveable { mutableStateOf(false) }
    var peaks by remember(sound.id) { mutableStateOf<FloatArray?>(null) }
    var waveformError by remember(sound.id) { mutableStateOf("") }
    var progress by remember { mutableStateOf<Int?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var showCustomPresets by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary

    LaunchedEffect(sound.id) {
        waveformError = ""
        try {
            peaks = Studio.waveform(app, sound)
        } catch (e: Exception) {
            if (e !is CancellationException) {
                waveformError = e.message ?: "Waveform unavailable"
            }
        }
    }

    val start = from.toLongOrNull() ?: -1
    val end = to.toLongOrNull() ?: -1
    val valid = start >= 0 && end <= sound.duration && end > start
    val currentEdit = Edit(
        start = start.coerceAtLeast(0),
        end = end.coerceAtLeast(0),
        speed = speed,
        pitch = pitch,
        bass = bass,
        gain = gain,
        reverb = reverb,
        fadeIn = fi,
        fadeOut = fo,
    )
    val needsRender = currentEdit.hasRenderedOnlyEffects()

    var loop by remember { mutableStateOf(false) }
    var loopCountOption by rememberSaveable { mutableIntStateOf(-1) }
    var loopRemainingPreview by remember { mutableIntStateOf(0) }
    var previewId by remember { mutableStateOf<String?>(null) }
    var renderedEdit by remember { mutableStateOf<Edit?>(null) }
    var loopPlayer by remember { mutableStateOf<MediaController?>(null) }
    var savedIndex by remember { mutableIntStateOf(-1) }
    var savedPos by remember { mutableLongStateOf(0L) }
    var savedShuffle by remember { mutableStateOf(false) }
    var savedRepeat by remember { mutableIntStateOf(0) }
    var savedPlay by remember { mutableStateOf(false) }
    var savedParams by remember { mutableStateOf(PlaybackParameters.DEFAULT) }
    var previewFile by remember { mutableStateOf<File?>(null) }

    var original by remember { mutableStateOf(false) }
    fun liveParams(): PlaybackParameters = if (original) PlaybackParameters.DEFAULT else
        PlaybackParameters(
            speed / (renderedEdit?.speed ?: 1f),
            2.0.pow((pitch - (renderedEdit?.pitch ?: 0f)) / 12.0).toFloat(),
        )

    fun stopPreview() {
        val p = loopPlayer ?: return
        val index =
            (0 until p.mediaItemCount).firstOrNull { p.getMediaItemAt(it).mediaId == previewId }
        if (index != null) {
            p.pause()
            p.repeatMode = savedRepeat
            p.shuffleModeEnabled = savedShuffle
            p.playbackParameters = savedParams
            p.removeMediaItem(index)
            if (savedIndex in 0 until p.mediaItemCount) {
                p.seekTo(savedIndex, savedPos)
                p.playWhenReady = savedPlay
            }
        }
        previewId = null
        renderedEdit = null
        loopPlayer = null
        loop = false
        previewFile?.delete()
        previewFile = null
    }

    // Restore playback before the outgoing editor finishes its exit animation.
    val editorVisible by rememberUpdatedState(visible)
    LaunchedEffect(visible) { if (!visible) stopPreview() }
    DisposableEffect(player, sound.id) { onDispose { stopPreview() } }

    // A rendered preview already contains its starting speed and pitch.
    // Apply only subsequent changes, without restarting the selection.
    LaunchedEffect(speed, pitch, original, previewId, renderedEdit) {
        val p = loopPlayer ?: return@LaunchedEffect
        if (previewId != null && p.currentMediaItem?.mediaId == previewId) {
            p.playbackParameters = liveParams()
        }
    }

    var cursor by remember { mutableLongStateOf(0) }
    LaunchedEffect(previewId, start) {
        var previousPreviewPos = 0L
        while (previewId != null && player != null) {
            val pos = player.currentPosition
            cursor = start + (pos * (renderedEdit?.speed ?: 1f)).toLong()
            if (loop && loopCountOption > 0 && previousPreviewPos > 150 && pos + 250 < previousPreviewPos) {
                loopRemainingPreview--
                if (loopRemainingPreview <= 0) {
                    player.repeatMode = Player.REPEAT_MODE_OFF
                }
            }
            previousPreviewPos = pos
            if (player.playbackState == Player.STATE_ENDED) {
                stopPreview()
                break
            }
            delay(80)
        }
    }

    fun preview(repeat: Boolean, rendered: File? = null, bypass: Boolean = false, baked: Edit? = null, offsetMs: Long = 0L) {
        val p = player ?: return
        stopPreview()
        original = bypass
        savedIndex = p.currentMediaItemIndex
        savedPos = p.currentPosition
        savedRepeat = p.repeatMode
        savedPlay = p.playWhenReady
        savedShuffle = p.shuffleModeEnabled
        savedParams = p.playbackParameters
        previewFile = rendered
        val id = "preview-" + sound.id
        previewId = id
        renderedEdit = baked
        loopPlayer = p
        loop = repeat
        loopRemainingPreview = if (repeat && loopCountOption > 0) loopCountOption else 0
        val item = sound.item(app).buildUpon().setMediaId(id)
        if (rendered != null) {
            item.setUri(Uri.fromFile(rendered))
        } else {
            item.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(start)
                    .setEndPositionMs(end)
                    .build()
            )
        }
        p.addMediaItem(item.build())
        p.shuffleModeEnabled = false
        p.seekTo(p.mediaItemCount - 1, offsetMs)
        p.repeatMode = if (repeat) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        p.playbackParameters = liveParams()
        p.prepare()
        p.play()
    }

    fun adjustLive() {
        original = false
        val p = player ?: return
        if (previewId == null && valid && job == null && p.isPlaying && p.currentMediaItem?.mediaId == sound.id) {
            val pos = p.currentPosition
            preview(false, offsetMs = if (pos in start until end) pos - start else 0L)
        }
    }

    fun render(action: String, uri: Uri? = null) {
        val edit = Edit(start, end, speed, pitch, bass, gain, reverb, fi, fo)
        val extension = format
        val bitrate = quality
        job = scope.launch {
            try {
                statusIsError = false
                status = "Rendering edit…"
                progress = 0
                stopPreview()
                var renderedPreview: File? = null
                var shareIntent: Intent? = null
                withContext(Dispatchers.IO) {
                    val dir = File(app.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
                    try {
                        val output = File(dir, "edit.$extension")
                        Studio.render(
                            app,
                            sound,
                            edit,
                            output,
                            bitrate,
                            outputTitle,
                            outputArtist,
                        ) {
                            progress = it
                        }
                        when (action) {
                            "Device" ->
                                requireNotNull(
                                        app.contentResolver.openOutputStream(
                                            requireNotNull(uri),
                                            "wt",
                                        )
                                    )
                                    .use { dest -> output.inputStream().use { it.copyTo(dest) } }
                            "Preview" -> {
                                val copy =
                                    File(
                                        app.cacheDir,
                                        "preview-" + UUID.randomUUID() + "." + extension,
                                    )
                                output.copyTo(copy, overwrite = true)
                                renderedPreview = copy
                            }
                            "Share" -> {
                                val mime = Audio.inspect(output).mime
                                shareIntent = shareSourceFile(app, output, outputTitle, mime)
                            }
                            else ->
                                app.imports.persist(
                                    MediaSource(output, outputTitle, outputArtist, null, null),
                                    dir,
                                    true,
                                    { stage, _ -> status = stage },
                                    sound.id,
                                )
                        }
                    } finally {
                        dir.deleteRecursively()
                    }
                }
                renderedPreview?.let { if (editorVisible) preview(false, it, baked = edit) else it.delete() }
                shareIntent?.let { app.startActivity(it) }
                status =
                    when (action) {
                        "Preview" -> "Playing rendered preview"
                        "Device" -> "Export saved to device"
                        "Share" -> "Export ready to share"
                        else -> "Saved to your library"
                    }
            } catch (e: CancellationException) {
                status = "Cancelled"
                throw e
            } catch (e: Exception) {
                statusIsError = true
                status = e.message ?: "Could not render this edit."
            } finally {
                progress = null
                job = null
            }
        }
    }

    val saveExport =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument(
                when (format) {
                    "wav" -> "audio/wav"
                    "mp3" -> "audio/mpeg"
                    else -> "audio/mp4"
                }
            )
        ) { uri ->
            uri?.let { render("Device", it) }
        }

    fun applyPreset(preset: String) {
        activePreset = preset
        speed =
            when {
                preset.startsWith("Slowed") -> .85f
                preset == "Sped Up" -> 1.25f
                else -> 1f
            }
        pitch = 0f
        gain = 0f
        fi = 0f
        fo = 0f
        bass =
            when {
                preset == "Deep Bass" -> 12f
                "Bass" in preset -> 6f
                else -> 0f
            }
        reverb =
            when {
                preset == "Atmospheric" -> .85f
                "Reverb" in preset -> .5f
                else -> 0f
            }
    }

    Column(Modifier.fillMaxSize()) {
        // Compact header anchored above the scrollable controls.
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("Sound editor", accent)
                Spacer(Modifier.weight(1f))
                Surface(
                    color = Panel,
                    shape = CircleShape,
                    border = BorderStroke(Dp.Hairline, Color.White.copy(alpha = .12f)),
                ) {
                    Text(
                        "${time(sound.duration)} · ${format.uppercase()}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Muted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                sound.title,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Column(
            Modifier.weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Waveform card
            var zoom by remember { mutableFloatStateOf(1f) }
            var pan by remember { mutableFloatStateOf(0f) }
            val span = sound.duration / zoom
            val left = pan * (sound.duration - span)
            fun at(x: Float, width: Int) =
                (left + span * x / width).toLong().coerceIn(0, sound.duration)

            Surface(
                color = Panel,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(Dp.Hairline, Color.White.copy(alpha = .09f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Box(
                        Modifier.fillMaxWidth()
                            .height(148.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = .28f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (peaks == null) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (waveformError.isBlank()) {
                                    CircularProgressIndicator(
                                        Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                        color = accent,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text("Decoding waveform…", color = Muted, fontSize = 13.sp)
                                } else {
                                    Text(waveformError, color = Muted, fontSize = 13.sp)
                                }
                            }
                        } else {
                            Canvas(
                                Modifier.fillMaxSize()
                                    .pointerInput(zoom, pan, start, end) {
                                        detectTapGestures { pt ->
                                            cursor = at(pt.x, size.width)
                                            if (previewId != null && cursor in start..end) {
                                                val target = ((cursor - start) / (renderedEdit?.speed ?: 1f)).toLong()
                                                player?.seekTo(target.coerceAtLeast(0))
                                            }
                                        }
                                    }
                                    .pointerInput(sound.id) {
                                        detectTransformGestures { _, delta, factor, _ ->
                                            zoom = (zoom * factor).coerceIn(1f, 16f)
                                            if (zoom > 1)
                                                pan =
                                                    (pan - delta.x / size.width / (zoom - 1))
                                                        .coerceIn(0f, 1f)
                                        }
                                    }
                            ) {
                                val samples = peaks!!
                                val x1 =
                                    ((start - left) / span * size.width).coerceIn(0f, size.width)
                                val x2 =
                                    ((end - left) / span * size.width).coerceIn(0f, size.width)
                                if (x2 > x1) {
                                    drawRect(
                                        accent.copy(alpha = .16f),
                                        Offset(x1, 0f),
                                        Size(x2 - x1, size.height),
                                    )
                                }
                                for (x in 0 until size.width.toInt() step 3) {
                                    val idx =
                                        ((left + span * x / size.width) /
                                                sound.duration *
                                                samples.size)
                                            .toInt()
                                            .coerceIn(samples.indices)
                                    val h = max(2f, samples[idx] * size.height * .44f)
                                    drawLine(
                                        if (x.toFloat() in x1..x2) accent
                                        else Muted.copy(alpha = .45f),
                                        Offset(x.toFloat(), size.height / 2 - h),
                                        Offset(x.toFloat(), size.height / 2 + h),
                                        3f,
                                    )
                                }
                                for (x in listOf(x1, x2)) {
                                    drawLine(
                                        accent,
                                        Offset(x, 0f),
                                        Offset(x, size.height),
                                        4f,
                                    )
                                }
                                val cx = (cursor - left) / span * size.width
                                drawLine(
                                    Color.White,
                                    Offset(cx, 0f),
                                    Offset(cx, size.height),
                                    2.5f,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (valid) "${time(start)} → ${time(end)} (${end - start} ms)"
                            else "Enter a valid range within ${sound.duration} ms",
                            color = if (valid) Muted else MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (zoom > 1.05f) {
                            Text(
                                "%.1f×".format(zoom),
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    if (sound.duration > 1) {
                        RangeSlider(
                            value =
                                start.coerceIn(0, sound.duration).toFloat()..end.coerceIn(
                                        start.coerceIn(0, sound.duration),
                                        sound.duration,
                                    )
                                    .toFloat(),
                            onValueChange = {
                                stopPreview()
                                from = it.start.toLong().toString()
                                to = it.endInclusive.toLong().toString()
                            },
                            valueRange = 0f..sound.duration.toFloat(),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            from,
                            {
                                stopPreview()
                                from = it
                            },
                            label = { Text("Start (ms)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            to,
                            {
                                stopPreview()
                                to = it
                            },
                            label = { Text("End (ms)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(previewId != null && original, { preview(false, bypass = true) },
                    { Text("A · Original") }, enabled = valid && player != null && job == null)
                FilterChip(previewId != null && !original, {
                    if (needsRender) render("Preview") else preview(false)
                }, { Text("B · Edited") }, enabled = valid && player != null && job == null)
            }
            Text(if (needsRender) "B renders the selected effects before playback." else "B previews speed and pitch live.", color = Muted, fontSize = 12.sp)
            // Non-clipping transport controls
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilledTonalButton(
                    enabled = valid && player != null,
                    onClick = { if (previewId != null && !loop) stopPreview() else preview(false) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(
                        if (previewId != null && !loop) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        null,
                        Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (previewId != null && !loop) "Stop" else "Preview selection")
                }
                FilledTonalButton(
                    enabled = valid && player != null,
                    onClick = { if (loop) stopPreview() else preview(true) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(
                        if (loop) Icons.Rounded.Stop else Icons.Rounded.Repeat,
                        null,
                        Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (loop) "Stop loop" else "Loop A–B")
                }
                var loopMenu by remember { mutableStateOf(false) }
                Box {
                    val loopText = if (loopCountOption < 0) "∞" else "${loopCountOption}×"
                    OutlinedButton(
                        onClick = { loopMenu = true },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text("Repeat: $loopText")
                    }
                    DropdownMenu(loopMenu, { loopMenu = false }) {
                        listOf(
                                -1 to "Infinite",
                                1 to "1 time",
                                2 to "2 times",
                                5 to "5 times",
                                10 to "10 times",
                                25 to "25 times",
                            )
                            .forEach { (count, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        loopCountOption = count
                                        loopMenu = false
                                        if (loop) preview(true)
                                    },
                                )
                            }
                    }
                }
                OutlinedButton(
                    onClick = {
                        stopPreview()
                        from = "0"
                        to = sound.duration.toString()
                        zoom = 1f
                        pan = 0f
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text("Reset range")
                }
            }

            if (needsRender) {
                Surface(
                    color = accent.copy(alpha = .12f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(Dp.Hairline, accent.copy(alpha = .28f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Live preview plays Speed & Pitch. Tap Preview effects to hear bass, reverb, gain or fades.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = .88f),
                        )
                    }
                }
            }

            // Quick presets
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label("Presets")
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = { showCustomPresets = !showCustomPresets },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Text(if (showCustomPresets) "Hide custom" else "Custom presets", fontSize = 12.sp)
                    }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                            "Original",
                            "Bass Boosted",
                            "Deep Bass",
                            "Slowed",
                            "Slowed + Reverb",
                            "Sped Up",
                            "Slowed + Bass Boosted",
                            "Atmospheric",
                        )
                        .forEach { preset ->
                            FilterChip(
                                selected = activePreset == preset,
                                onClick = { applyPreset(preset) },
                                label = { Text(preset) },
                                shape = CircleShape,
                            )
                        }
                }
                AnimatedVisibility(showCustomPresets) {
                    val dao = app.db.library()
                    val presets by remember { dao.presets() }.collectAsState(emptyList())
                    var presetName by rememberSaveable { mutableStateOf("") }
                    Surface(
                        color = Panel,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    presetName,
                                    { presetName = it },
                                    label = { Text("Custom preset name") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f),
                                )
                                FilledTonalButton(
                                    enabled = presetName.isNotBlank(),
                                    onClick = {
                                        val p = Preset(
                                            presetName.trim(),
                                            speed,
                                            pitch,
                                            bass,
                                            gain,
                                            reverb,
                                            fi,
                                            fo,
                                        )
                                        scope.launch { dao.save(p) }
                                        activePreset = p.name
                                        presetName = ""
                                    },
                                    shape = CircleShape,
                                ) {
                                    Text("Save")
                                }
                            }
                            if (presets.isEmpty()) {
                                Text("No custom presets saved yet.", color = Muted, fontSize = 12.sp)
                            } else {
                                presets.forEach { p ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(
                                            onClick = {
                                                activePreset = p.name
                                                speed = p.speed
                                                pitch = p.pitch
                                                bass = p.bass
                                                gain = p.gain
                                                reverb = p.reverb
                                                fi = p.fadeIn
                                                fo = p.fadeOut
                                            },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(p.name, Modifier.fillMaxWidth())
                                        }
                                        IconButton(onClick = { scope.launch { dao.remove(p) } }) {
                                            Icon(Icons.Rounded.DeleteOutline, "Delete preset", tint = Muted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Grouped audio controls card
            Surface(
                color = Panel,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(Dp.Hairline, Color.White.copy(alpha = .08f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label("Audio controls")
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = { applyPreset("Original") },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text("Reset all", fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    ValueSlider("Speed", "%.2f×".format(speed), speed, .5f..2f, "Live") {
                        activePreset = "Custom"
                        speed = it
                        adjustLive()
                    }
                    ValueSlider("Pitch", "%+.1f st".format(pitch), pitch, -12f..12f, "Live") {
                        activePreset = "Custom"
                        pitch = it
                        adjustLive()
                    }
                    ValueSlider("Bass", "%.1f dB".format(bass), bass, 0f..15f) {
                        activePreset = "Custom"
                        bass = it
                    }
                    ValueSlider("Gain", "%.1f dB".format(gain), gain, -12f..12f) {
                        activePreset = "Custom"
                        gain = it
                    }
                    ValueSlider("Reverb", "%.0f%%".format(reverb * 100), reverb, 0f..1f) {
                        activePreset = "Custom"
                        reverb = it
                    }
                    ValueSlider("Fade in", "%.1f s".format(fi), fi, 0f..5f) {
                        activePreset = "Custom"
                        fi = it
                    }
                    ValueSlider("Fade out", "%.1f s".format(fo), fo, 0f..5f) {
                        activePreset = "Custom"
                        fo = it
                    }
                }
            }

            // Export card
            Surface(
                color = Panel,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(Dp.Hairline, Color.White.copy(alpha = .08f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Label("Export")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("m4a", "wav", "mp3").forEach {
                            FilterChip(
                                selected = format == it,
                                onClick = { format = it },
                                label = { Text(it.uppercase()) },
                                shape = CircleShape,
                            )
                        }
                    }
                    if (format != "wav") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(128, 192, 256).forEach {
                                FilterChip(
                                    selected = quality == it,
                                    onClick = { quality = it },
                                    label = { Text("$it kb/s") },
                                    shape = CircleShape,
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        outputTitle,
                        { outputTitle = it },
                        label = { Text("Export title") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        outputArtist,
                        { outputArtist = it },
                        label = { Text("Export artist") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Library", "Device", "Share").forEach {
                            FilterChip(
                                selected = destination == it,
                                onClick = { destination = it },
                                label = { Text(it) },
                                shape = CircleShape,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }

        // Sticky bottom action bar so Preview / Save are always within reach.
        Surface(
            color = Panel.copy(alpha = .96f),
            tonalElevation = 4.dp,
            border = BorderStroke(Dp.Hairline, Color.White.copy(alpha = .10f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                if (job != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LinearProgressIndicator(
                            progress = { (progress ?: 0) / 100f },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { job?.cancel() }) { Text("Cancel") }
                    }
                    Spacer(Modifier.height(6.dp))
                } else if (status.isNotBlank()) {
                    Text(
                        status,
                        color = if (statusIsError) MaterialTheme.colorScheme.error else accent,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        enabled = valid && player != null && job == null,
                        onClick = {
                            when {
                                needsRender -> render("Preview")
                                previewId != null && !original && renderedEdit == null -> stopPreview()
                                else -> preview(false)
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.Rounded.GraphicEq, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(when {
                            needsRender -> "Preview effects"
                            previewId != null && !original && renderedEdit == null -> "Stop"
                            else -> "Live preview"
                        }, maxLines = 1)
                    }
                    Button(
                        enabled = valid && job == null && outputTitle.isNotBlank(),
                        onClick = {
                            if (destination == "Device") {
                                saveExport.launch(outputTitle.replace('/', '_') + "." + format)
                            } else {
                                render(destination)
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text(
                            if (destination == "Library") "Save new sound" else "Export",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ValueSlider(
    name: String,
    display: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    badge: String? = null,
    change: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, fontWeight = FontWeight.Medium)
        if (badge != null) {
            Spacer(Modifier.width(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = .16f),
                shape = CircleShape,
            ) {
                Text(
                    badge,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(display, color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
    Slider(value, change, valueRange = range)
}
