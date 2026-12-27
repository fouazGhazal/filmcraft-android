package io.github.artcraftandroid.filmcraft.mcp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder

/** Keeps the app running while Claude is connected and another app is on screen. */
class McpService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("mcp", "Claude (MCP)", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, Notification.Builder(this, "mcp")
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle("Claude can edit in FilmCraft")
            .build())
        return START_NOT_STICKY
    }
}
