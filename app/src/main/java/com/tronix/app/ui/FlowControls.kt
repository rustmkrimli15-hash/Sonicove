package com.tronix.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.datastore.preferences.core.*
import com.tronix.app.Tronix
import kotlinx.coroutines.*

private val builtInPresets = listOf("Flat", "Bass", "Voice")

@Composable
internal fun SleepTimer(app: Tronix, prefs: TronixPrefs) {
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(prefs.sleepUntil) {
        while (now < prefs.sleepUntil) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    AppearanceChoices("Sleep timer" + if (prefs.sleepUntil > now) " · " + time(prefs.sleepUntil-now) else "",
        listOf(0,15,30,45,60,90), if (prefs.sleepUntil > now) prefs.sleepMinutes else 0,
        { if (it == 0) "Off" else "$it min" }) { minutes ->
        scope.launch { app.settings.edit {
            it[timerKey] = if (minutes == 0) 0L else System.currentTimeMillis() + minutes * 60000L
            it[timerLengthKey] = minutes
        } }
    }
}

@Composable
internal fun AudioOptions(app: Tronix, prefs: TronixPrefs) {
    val scope = rememberCoroutineScope()
    fun <T> save(key: Preferences.Key<T>, value: T) {
        scope.launch { app.settings.edit { it[key] = value } }
    }
    SettingsGroup {
        SleepTimer(app, prefs)
        AppearanceChoices("Crossfade", listOf(0,2,4,6), prefs.fade,
            { if (it == 0) "Off" else "$it s" }) { save(fadeKey, it) }
        Text("Blends one track into the next. Works while shuffle and repeat are off.",
            Modifier.padding(bottom = 6.dp), color = Muted, fontSize = 13.sp)
    }
    SectionLabel("Equalizer")
    SettingsGroup {
        var levels by remember(prefs.eq) {
            mutableStateOf(prefs.eq.split(",").mapNotNull { it.toIntOrNull() }.takeIf { it.size == 5 } ?: List(5) { 0 })
        }
        val presets = listOf("Flat:0,0,0,0,0", "Bass:5,3,0,0,0", "Voice:-2,0,3,2,0") + prefs.presets.sorted()
        val accent = MaterialTheme.colorScheme.primary
        val selected = presets.firstOrNull { it.substringAfter(':') == levels.joinToString(",") }
        AppearanceChoices("", presets, selected, { it.orEmpty().substringBefore(':') }) {
            if (it != null) save(eqKey, it.substringAfter(':'))
        }
        BandCurve(levels, accent)
        listOf("60 Hz","230 Hz","910 Hz","3.6 kHz","14 kHz").forEachIndexed { i, hz ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(hz, Modifier.widthIn(min = 58.dp), fontSize = 13.sp)
                ToneSlider(levels[i].toFloat(), { v -> levels = levels.toMutableList().apply { set(i, Math.round(v)) } },
                    Modifier.weight(1f).semantics { contentDescription = hz }, valueRange = -10f..10f, steps = 19,
                    onValueChangeFinished = { save(eqKey, levels.joinToString(",")) })
                Text("${levels[i]} dB", Modifier.widthIn(min = 50.dp), fontSize = 12.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End, color = if (levels[i] == 0) Muted else accent)
            }
        }
        HorizontalDivider(color = Color.White.copy(.09f))
        var name by remember { mutableStateOf("") }
        val taken = builtInPresets.any { it.equals(name.trim(), ignoreCase = true) }
        GlassField(name, { name = it.replace(":", "").take(24) },
            if (taken) "Flat, Bass and Voice are built in" else "Preset name", trailingIcon = {
            TextButton(enabled = name.isNotBlank() && !taken, onClick = {
                save(presetsKey, prefs.presets.filterNot { it.substringBefore(':') == name.trim() }.toSet() +
                    (name.trim() + ":" + levels.joinToString(",")))
                name = ""
            }, modifier = Modifier.semantics { contentDescription = "Save preset" }) { Text("Save") }
        })
        prefs.presets.sorted().forEach { preset ->
            val label = preset.substringBefore(':')
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Action(Icons.Outlined.DeleteOutline, "Delete preset $label") { save(presetsKey, prefs.presets - preset) }
            }
        }
    }
}
