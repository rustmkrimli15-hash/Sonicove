package com.tronix.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tronix.app.Tronix
import com.tronix.app.data.Backup
import kotlinx.coroutines.*

@Composable
fun BackupPanel(app: Tronix, onReplace: () -> Unit) {
    var pending by remember { mutableStateOf<Uri?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var task by remember { mutableStateOf<Job?>(null) }
    var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val backup = remember { Backup(app) }
    fun run(uri: Uri, write: Boolean, replace: Boolean = false) {
        task = scope.launch {
            try {
                if (write) backup.write(uri) { status = it }
                else backup.restore(uri, replace) { status = it }
                if (replace) onReplace()
                status = if (write) "Backup saved" else "Library restored"
            } catch (e: CancellationException) {
                status = "Cancelled"
                throw e
            } catch (e: Exception) {
                status = e.message ?: "Could not open backup."
            } finally {
                task = null
            }
        }
    }
    val save =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/zip")
        ) {
            it?.let { uri -> run(uri, true) }
        }
    val open =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pending = it }
    Spacer(Modifier.height(16.dp))
    Label("Local backup")
    Row {
        TextButton(enabled = task == null, onClick = { save.launch("Library.tronixbackup") }) {
            Text("Back up library")
        }
        TextButton(enabled = task == null, onClick = { open.launch(arrayOf("*/*")) }) {
            Text("Restore")
        }
    }
    if (status.isNotBlank()) Text(status, Modifier.padding(bottom = 8.dp))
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
                        pending = null
                        run(uri, false, confirm)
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
