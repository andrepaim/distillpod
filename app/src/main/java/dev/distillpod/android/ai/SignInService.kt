package dev.distillpod.android.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import dev.distillpod.android.MainActivity
import dev.distillpod.android.R
import dev.distillpod.android.appGraph
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/** Keep the loopback listener runnable while Chrome covers the Activity (#340). */
internal class SignInService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val account get() = applicationContext.appGraph.account
    private var activeStart = 0
    private var attempt = 0L
    private var monitor: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        monitor?.cancel()
        activeStart = startId
        val id = intent?.getLongExtra(ATTEMPT, 0L) ?: 0L
        attempt = id
        try {
            // Promote even if cancellation overtook delivery of the start command.
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE else 0
            startForeground(NOTIFICATION, notification(), type)
        } catch (_: RuntimeException) {
            onTimeout(startId)
            return START_NOT_STICKY
        }
        monitor = scope.launch {
            // Leave headroom before Android's three-minute shortService limit. Older releases
            // have no system timeout. Never discard a callback already waiting for foreground.
            val finished = withTimeoutOrNull(150_000) {
                account.browserWindow.first { it != id }
                true
            }
            if (finished == null) account.endBrowserWindow(id)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) {
        if (startId == activeStart) {
            account.endBrowserWindow(attempt)
            stopSelf(startId)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Sign-in", NotificationManager.IMPORTANCE_LOW)
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_media_ask)
            .setContentTitle("Connecting to ChatGPT")
            .setContentText("Finish in the browser, then return to DistillPod.")
            .setContentIntent(PendingIntent.getActivity(this, NOTIFICATION,
                Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .build()
    }

    companion object {
        private const val CHANNEL = "account-sign-in"
        private const val NOTIFICATION = 8303
        private const val ATTEMPT = "attempt"
        fun intent(context: Context, id: Long) = Intent(context, SignInService::class.java).putExtra(ATTEMPT, id)
    }
}
