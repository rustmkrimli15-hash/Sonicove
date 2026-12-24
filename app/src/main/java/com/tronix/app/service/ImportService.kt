package com.tronix.app.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.tronix.app.MainActivity
import com.tronix.app.R
import com.tronix.app.Tronix
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine

class ImportService : Service() {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private lateinit var notifications: NotificationManager

    override fun onCreate() {
        super.onCreate()
        notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel("imports", "Sound imports", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val imports = (application as Tronix).imports
        fun notification(stage: String, percent: Int?) =
            Notification.Builder(this, "imports")
                .setSmallIcon(R.drawable.tronix_icon)
                .setContentTitle("Importing into Sonicove")
                .setContentText(stage)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, percent ?: 0, percent == null)
                .setContentIntent(
                    PendingIntent.getActivity(
                        this,
                        0,
                        Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                )
                .build()
        startForeground(31, notification("Queued", null))
        scope.coroutineContext.cancelChildren()
        scope.launch {
            combine(imports.active, imports.pending) { active, count -> active to count }
                .collect { (active, count) ->
                    if (count == 0) stopSelfResult(startId)
                    else if (
                        android.os.Build.VERSION.SDK_INT < 33 ||
                            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                                android.content.pm.PackageManager.PERMISSION_GRANTED
                    )
                        notifications.notify(
                            31,
                            notification(active?.stage ?: "Queued", active?.percent),
                        )
                }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun begin(context: Context) {
            // Android may decline a foreground start if the user has just left the activity.
            try {
                context.startForegroundService(Intent(context, ImportService::class.java))
            } catch (_: IllegalStateException) {}
        }
    }
}
