package com.kriova.store.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import com.kriova.store.KriovaApp
import com.kriova.store.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Menjaga proses tetap hidup selama ada unduhan, walau aplikasi ditinggal. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watcher: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Unduhan", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, notification("Menyiapkan unduhan", -1), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        watcher?.cancel()
        watcher = scope.launch {
            KriovaApp.instance.downloads.tasks.collectLatest { tasks ->
                val active = tasks.values.filter { it.stage == Stage.DOWNLOADING || it.stage == Stage.SCANNING }
                if (active.isEmpty()) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    val first = active.first()
                    val text = if (first.stage == Stage.SCANNING) "Memeriksa ${first.app.name}" else "Mengunduh ${first.app.name}"
                    manager.notify(1, notification(text, (first.progress * 100).toInt()))
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun notification(text: String, percent: Int): Notification =
        Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_kriova)
            .setContentTitle(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent.coerceAtLeast(0), percent < 0)
            .build()

    // Android 15+ membatasi layanan dataSync; berhenti dengan tertib bila waktunya habis
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "unduhan"

        fun start(context: Context) {
            runCatching { context.startForegroundService(Intent(context, DownloadService::class.java)) }
        }
    }
}
