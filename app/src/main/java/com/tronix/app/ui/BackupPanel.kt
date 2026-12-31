package com.tronix.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tronix.app.Tronix

@Composable
fun BackupPanel(app: Tronix, onReplace: () -> Unit) {
    var pending by remember { mutableStateOf<Uri?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val task = app.backup
    val running by task.running.collectAsState()
    val status by task.status.collectAsState()
    val save =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/zip")
        ) {
            it?.let(task::write)
        }
    val open =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pending = it }
    SectionLabel("Local backup")
    val tint = MaterialTheme.colorScheme.primary
    GlassCard(Modifier.fillMaxWidth()) { Column {
    SettingsAction(Icons.Outlined.Backup, "Back up library", "Save sounds, playlists and settings to a file",
        tint, enabled = !running) { save.launch("Library.tronixbackup") }
    SettingsDivider(56)
    SettingsAction(Icons.Outlined.Restore, "Restore", "Merge or replace your library from a backup",
        tint, enabled = !running) { open.launch(arrayOf("*/*")) }
    } }
    if (running) TextButton(onClick = task::cancel) { Text("Cancel") }
    if (status.isNotBlank()) Text(status, Modifier.padding(bottom = 8.dp), color = Muted)
    pending?.let { uri ->
        AlertDialog(
            modifier = Modifier.reveal(lift = 16).panelGlass(),
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            onDismissRequest = {
                pending = null
                confirm = false
            },
            title = { Text(if (confirm) "Replace this library?" else "Restore library") },
            text = {
                Text(
                    if (confirm)
                        "The validated backup will replace your sounds, playlists and presets."
                    else "Merge sounds and playlists, or replace your library with this backup."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val replace = confirm
                        pending = null
                        task.restore(uri, confirm) { if (replace) onReplace() }
                        confirm = false
                    }
                ) {
                    Text(if (confirm) "Confirm replacement" else "Merge")
                }
            },
            dismissButton = {
                Row {
                    if (!confirm) TextButton(onClick = { confirm = true }) { Text("Replace…") }
                    TextButton(
                        onClick = {
                            pending = null
                            confirm = false
                        }
                    ) {
                        Text("Cancel")
                    }
                }
            },
        )
    }
}
