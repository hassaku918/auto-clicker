package com.example.autoclickerblocker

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
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class AutomationService : Service() {
    @Volatile private var running = false
    private var worker: Thread? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        val stop = PendingIntent.getService(
            this, 99, Intent(this, AutomationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setContentTitle("AutoClickerBlocker")
            .setContentText("実行中")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .addAction(android.R.drawable.ic_media_pause, "停止", stop)
            .setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else startForeground(NOTIF_ID, n)
        Overlays.showStop(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        if (!running) {
            running = true; isRunning = true
            val prefs = Prefs.of(this)
            worker = Thread {
                var i = 0
                while (running) {
                    val started = SystemClock.elapsedRealtime()
                    val interval = Prefs.interval(prefs)
                    val points = PointStore.load(prefs)
                    if (points.isNotEmpty()) {
                        val p = points[i % points.size]
                        val angle = Random.nextDouble(0.0, Math.PI * 2)
                        val rad = if (p.randomRadius > 0) sqrt(Random.nextDouble()) * p.randomRadius else 0.0
                        val x = (p.x + cos(angle) * rad).toFloat()
                        val y = (p.y + sin(angle) * rad).toFloat()
                        ClickBlockService.instance?.click(x, y)
                        i++
                    }
                    val sleepFor = interval - (SystemClock.elapsedRealtime() - started)
                    if (sleepFor > 0) {
                        try { Thread.sleep(sleepFor) } catch (_: InterruptedException) { break }
                    }
                }
            }.also { it.start() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false; isRunning = false
        worker?.interrupt(); worker = null
        Overlays.hideStop(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL = "clicker"
        const val NOTIF_ID = 10
        const val ACTION_STOP = "STOP"
        @Volatile var isRunning = false

        fun ensureChannel(c: Context) {
            val ch = NotificationChannel(CHANNEL, "AutoClicker", NotificationManager.IMPORTANCE_LOW)
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        fun start(c: Context) {
            runCatching { c.startForegroundService(Intent(c, AutomationService::class.java)) }
        }
        fun stop(c: Context) {
            runCatching { c.stopService(Intent(c, AutomationService::class.java)) }
            Overlays.hideStop(c)
        }
    }
}

private fun sqrt(v: Double) = kotlin.math.sqrt(v)
