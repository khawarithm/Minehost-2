package com.minehosting.xeldev.id.service

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.minehosting.xeldev.id.MainActivity
import com.minehosting.xeldev.id.MinehostApplication
import com.minehosting.xeldev.id.R
import kotlinx.coroutines.*

/**
 * Foreground service yang menjaga proses aplikasi tetap prioritas tinggi selama ada server aktif.
 * Tipe specialUse. Tidak menjamin uptime 24/7: OEM dapat tetap menghentikan aplikasi.
 */
class MinehostService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watching = false

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Minehost server", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as MinehostApplication
        ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(app.serverManager.activeCount.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        if (intent?.action == ACTION_STOP_ALL) {
            scope.launch { app.serverManager.stopAll(); ServiceCompat.stopForeground(this@MinehostService, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() }
            return START_NOT_STICKY
        }
        if (!watching) {
            watching = true
            scope.launch {
                app.serverManager.activeCount.collect { n ->
                    getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(n))
                    if (n == 0) { delay(1500); if (app.serverManager.activeCount.value == 0) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() } }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(active: Int): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, MinehostService::class.java).setAction(ACTION_STOP_ALL), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Minehost berjalan")
            .setContentText("Server aktif: $active")
            .setContentIntent(open)
            .addAction(0, "Hentikan semua", stop)
            .setOngoing(true).build()
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object { const val CHANNEL = "minehost_service"; const val NOTIF_ID = 1; const val ACTION_STOP_ALL = "com.minehosting.xeldev.id.STOP_ALL" }
}
