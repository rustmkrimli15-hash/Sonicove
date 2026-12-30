package com.tronix.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.datastore.preferences.core.*
import com.tronix.app.Tronix
import kotlinx.coroutines.*

@Composable
internal fun AudioOptions(app: Tronix, prefs: TronixPrefs) {
    val scope = rememberCoroutineScope()
    fun <T> save(key: Preferences.Key<T>, value: T) {
        scope.launch { app.settings.edit { it[key] = value } }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(prefs.sleepUntil) {
        while (now < prefs.sleepUntil) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    SettingsGroup {
        AppearanceChoices("Sleep timer" + if (prefs.sleepUntil > now) " · " + time(prefs.sleepUntil-now) else "",
            listOf(0,15,30,45,60,90), if (prefs.sleepUntil > now) -1 else 0,
            { if (it == 0) "Off" else "$it min" }) {
            save(timerKey, if (it == 0) 0L else System.currentTimeMillis()+it*60000L)
        }
        AppearanceChoices("Crossfade · ordered playback", listOf(0,2,4,6), prefs.fade,
            { if (it == 0) "Off" else "$it s" }) { save(fadeKey, it) }
    }
    Spacer(Modifier.height(4.dp))
    SettingsGroup {
        Label("Equalizer")
        var levels by remember(prefs.eq) {
            mutableStateOf(prefs.eq.split(",").mapNotNull { it.toIntOrNull() }.takeIf { it.size == 5 } ?: List(5) { 0 })
        }
        val presets = listOf("Flat:0,0,0,0,0","Bass:5,3,0,0,0","Voice:-2,0,3,2,0") + prefs.presets.sorted()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            presets.forEach { preset ->
                val value = preset.substringAfter(':')
                FilterChip(value == levels.joinToString(","), { save(eqKey, value) }, { Text(preset.substringBefore(':')) })
            }
        }
        val accent = MaterialTheme.colorScheme.primary
        listOf("60 Hz","230 Hz","910 Hz","3.6 kHz","14 kHz").forEachIndexed { i, hz ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(hz, Modifier.widthIn(min = 58.dp), fontSize = 13.sp)
                ToneSlider(levels[i].toFloat(), { v -> levels = levels.toMutableList().apply { set(i, Math.round(v)) } },
                    Modifier.weight(1f).semantics { contentDescription = hz }, valueRange = -10f..10f, steps = 19,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent.copy(.78f),
                        inactiveTrackColor = Color.White.copy(.12f), activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                    onValueChangeFinished = { save(eqKey, levels.joinToString(",")) })
                Text("${levels[i]} dB", Modifier.widthIn(min = 50.dp), fontSize = 12.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End, color = if (levels[i] == 0) Muted else accent)
            }
        }
        HorizontalDivider(color = Color.White.copy(.09f))
        var name by remember { mutableStateOf("") }
        OutlinedTextField(name, { name = it.replace(":", "").take(24) }, singleLine = true, label = { Text("Preset name") })
        TextButton(enabled = name.isNotBlank(), onClick = {
            save(presetsKey, prefs.presets.filterNot { it.substringBefore(':') == name.trim() }.toSet() +
                (name.trim()+":"+levels.joinToString(",")))
            name = ""
        }) { Text("Save preset") }
    }
}
