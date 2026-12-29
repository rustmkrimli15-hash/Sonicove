package com.tronix.app

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.tronix.app.service.Playback
import com.tronix.app.ui.TronixScreen
import java.util.UUID

class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf("")
    private var openPlayerSignal by mutableStateOf("")
    private var sessionExtras by mutableStateOf(Bundle.EMPTY)
    private var controller by mutableStateOf<MediaController?>(null)
    private var connection: com.google.common.util.concurrent.ListenableFuture<MediaController>? =
        null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (savedInstanceState == null) receive(intent)
        val launch = savedInstanceState == null && intent.action == Intent.ACTION_MAIN && openPlayerSignal.isEmpty() && incoming.isEmpty()
        if (launch && android.os.Build.VERSION.SDK_INT >= 31) {
            splashScreen.setOnExitAnimationListener { it.remove() }
        }
        setContent {
            TronixScreen(application as Tronix, controller, incoming, openPlayerSignal, sessionExtras, launch)
        }
    }

    override fun onStart() {
        super.onStart()
        val future =
            MediaController.Builder(
                    this,
                    SessionToken(this, ComponentName(this, Playback::class.java)),
                )
                .setListener(
                    object : MediaController.Listener {
                        override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
                            sessionExtras = Bundle(extras)
                        }
                    }
                )
                .buildAsync()
        connection = future
        future.addListener(
            {
                if (connection === future) {
                    val mc = runCatching { future.get() }.getOrNull()
                    controller = mc
                    sessionExtras = mc?.sessionExtras?.let(::Bundle) ?: Bundle.EMPTY
                }
            },
            ContextCompat.getMainExecutor(this),
        )
    }

    override fun onStop() {
        val future = connection
        connection = null
        controller = null
        future?.let(MediaController::releaseFuture)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent) {
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) {
            openPlayerSignal = UUID.randomUUID().toString()
        }
        if (intent.getBooleanExtra("choose_again", false)) {
            incoming = "pick-" + UUID.randomUUID()
            return
        }
        val inputs = extractSharedInputs(intent)
        if (inputs.isEmpty()) return
        inputs.forEach { (application as Tronix).imports.enqueue(it) }
        incoming = UUID.randomUUID().toString()
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "open_player"
    }
}

@Suppress("DEPRECATION")
internal fun extractSharedInputs(intent: Intent): List<String> {
    if (intent.action !in listOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)) return emptyList()
    val inputs = linkedSetOf<String>()
    fun accept(uri: Uri?) {
        if (uri?.scheme == "content" && inputs.size < 100) inputs.add(uri.toString())
    }
    if (intent.action == Intent.ACTION_SEND)
        accept(intent.getParcelableExtra(Intent.EXTRA_STREAM))
    else intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.forEach(::accept)
    intent.clipData?.let { clip ->
        repeat(clip.itemCount.coerceAtMost(100)) { accept(clip.getItemAt(it).uri) }
    }
    if (inputs.isEmpty()) {
        val text =
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
                ?: intent.clipData?.let { if (it.itemCount > 0) it.getItemAt(0).text else null }
        inputs.add(text?.toString()?.take(8192).orEmpty())
    }
    return inputs.toList()
}
