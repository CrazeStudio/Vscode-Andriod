package com.craze.vscode

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import java.io.File
import java.util.Locale

class VsCodeService : Service() {
    private var proc: Process? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i?.action == "stop") { stopSelf(); return START_NOT_STICKY }
        val stop = PendingIntent.getService(
            this, 0, Intent(this, VsCodeService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE
        )
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("vsc", "VSCodium", NotificationManager.IMPORTANCE_LOW))
        startForeground(
            1,
            Notification.Builder(this, "vsc")
                .setContentTitle("VSCodium is running")
                .setSmallIcon(android.R.drawable.ic_menu_edit)
                .addAction(Notification.Action.Builder(android.R.drawable.ic_delete, "Stop", stop).build())
                .build()
        )
        if (proc?.isAlive != true) startServer()
        return START_STICKY
    }

    private fun startServer() {
        val p = getSharedPreferences("s", Context.MODE_PRIVATE)
        // VSCodium UI scale = user UI size x screen density x render quality, so text is crisp and a sensible size.
        val scale = p.getFloat("ui", 0.8f) * resources.displayMetrics.density * p.getFloat("q", 1.0f)
        val log = File(filesDir, "server.log").apply { writeText("") }
        val pr = Proot.builder(this, "/opt/start.sh", mapOf("SCALE" to String.format(Locale.US, "%.3f", scale))).start()
        proc = pr
        Thread {
            try { pr.inputStream.bufferedReader().forEachLine { log.appendText(it + "\n") } } catch (_: Exception) {}
        }.start()
    }

    override fun onDestroy() {
        proc?.destroy()
        super.onDestroy()
    }
}
