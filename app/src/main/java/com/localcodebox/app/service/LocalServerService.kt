package com.localcodebox.app.service

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.localcodebox.app.MainActivity
import com.localcodebox.app.R
import com.localcodebox.app.server.FileServer
import com.localcodebox.app.server.LocalAddress
import java.io.File
import java.net.BindException

class LocalServerService : Service() {
    private var server: FileServer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable { override fun run() { if (server != null) { updateNotification(); handler.postDelayed(this, 2_000) } } }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { stopSelf(); return START_NOT_STICKY }
        if (server != null) { updateNotification(); return START_STICKY }
        val ip = LocalAddress.current()
        if (ip == null) { stopSelf(); return START_NOT_STICKY }
        val root = File(intent?.getStringExtra(ROOT) ?: "/sdcard").let { if (it.exists() && it.isDirectory) it else Environment.getExternalStorageDirectory() }
        val base = (intent?.getIntExtra(PORT, 8080) ?: 8080).coerceIn(1024, 65535)
        try {
            var candidate: FileServer? = null
            for (p in base..minOf(base + 50, 65535)) {
                try { candidate = FileServer(this, root.canonicalFile, ip, p).apply { start(5000, false) }; break }
                catch (e: Exception) { if (e.cause !is BindException && e !is BindException) throw e }
            }
            server = candidate ?: throw BindException("No free port in range")
            createChannel()
            val notification = notification(ip, server!!.listeningPort)
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(NOTIFICATION_ID, notification)
            handler.postDelayed(ticker, 2_000)
        } catch (_: SecurityException) { stopSelf() } catch (_: Exception) { stopSelf() }
        return START_STICKY
    }
    private fun createChannel() { if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "LocalCodeBox server", NotificationManager.IMPORTANCE_LOW)) }
    private fun notification(ip: String, port: Int): Notification {
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 2, Intent(this, LocalServerService::class.java).setAction(STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle("LocalCodeBox работает").setContentText("http://$ip:$port/ · запросов: ${server?.requests?.get() ?: 0}").setOngoing(true).setContentIntent(open).addAction(0, "Остановить", stop).build()
    }
    private fun updateNotification() { LocalAddress.current()?.let { getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(it, server?.listeningPort ?: 8080)) } }
    override fun onDestroy() { handler.removeCallbacks(ticker); server?.stop(); server = null; super.onDestroy() }
    companion object { const val STOP = "com.localcodebox.STOP"; const val ROOT = "root"; const val PORT = "port"; private const val CHANNEL = "local_server"; private const val NOTIFICATION_ID = 42 }
}
