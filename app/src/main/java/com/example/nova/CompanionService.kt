package com.example.nova

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import com.example.nova.ui.Overlay

/** Servicio en primer plano que mantiene viva a la compañera sobre las demás apps. */
class CompanionService : Service() {

    companion object { @Volatile var running = false }

    private var overlay: Overlay? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        if (i?.action == "RELOAD") {
            val o = overlay
            if (o != null) o.applyStyle() else stopSelf()
            return START_STICKY
        }
        startFg()   // Android exige llamarlo enseguida tras startForegroundService
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY }
        if (overlay == null) {
            val o = Overlay(this)
            overlay = o
            o.start()
            running = true
        }
        return START_STICKY
    }

    private fun startFg() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("nova", "Compañera", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(
            this, 0, Intent(this, CompanionService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, "nova")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(Config.name(this) + " está activa")
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Quitar", stop)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
    }

    override fun onDestroy() {
        overlay?.destroy()
        overlay = null
        running = false
        super.onDestroy()
    }
}
