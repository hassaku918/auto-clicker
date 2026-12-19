package com.example.autoclickerblocker

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import java.lang.ref.WeakReference
import kotlin.system.exitProcess

object AppShutdown {
    var activity: WeakReference<android.app.Activity>? = null

    fun kill(c: Context) {
        val app = c.applicationContext
        ShutdownTimer.clearDeadline(app)
        AutomationService.stop(app)
        Overlays.hideAll(app)
        ClickBlockService.instance?.let { svc ->
            svc.unblock()
            runCatching { svc.disableSelf() }
        }
        runCatching { app.stopService(Intent(app, ShutdownTimerService::class.java)) }
        runCatching { app.stopService(Intent(app, AutomationService::class.java)) }
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.cancel(AutomationService.NOTIF_ID); nm.cancel(ShutdownTimerService.NOTIF_ID)
        activity?.get()?.let { runCatching { it.finishAndRemoveTask() } }
        Handler(Looper.getMainLooper()).postDelayed({
            android.os.Process.killProcess(android.os.Process.myPid())
            exitProcess(0)
        }, 300L)
    }
}

object ShutdownTimer {
    private const val REQUEST_CODE = 778

    fun remainingMs(c: Context): Long {
        val deadline = Prefs.shutdownDeadlineWall(Prefs.of(c))
        if (deadline <= 0L) return 0L
        return (deadline - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    fun start(c: Context, durationMs: Long) {
        val app = c.applicationContext
        val deadline = System.currentTimeMillis() + durationMs.coerceAtLeast(1_000L)
        Prefs.of(app).edit().putLong("shutdownDeadlineWall", deadline).commit()
        scheduleAlarm(app, deadline)
        runCatching { app.startForegroundService(Intent(app, ShutdownTimerService::class.java)) }
    }

    fun cancel(c: Context) {
        val app = c.applicationContext
        clearDeadline(app)
        runCatching { app.stopService(Intent(app, ShutdownTimerService::class.java)) }
    }

    fun clearDeadline(c: Context) {
        Prefs.of(c).edit().putLong("shutdownDeadlineWall", 0L).commit()
        val am = c.getSystemService(AlarmManager::class.java)
        runCatching { am.cancel(pendingIntent(c)) }
    }

    fun rescheduleIfPending(c: Context) {
        val deadline = Prefs.shutdownDeadlineWall(Prefs.of(c))
        if (deadline <= 0L) return
        if (deadline <= System.currentTimeMillis()) AppShutdown.kill(c)
        else {
            scheduleAlarm(c, deadline)
            runCatching { c.startForegroundService(Intent(c, ShutdownTimerService::class.java)) }
        }
    }

    private fun pendingIntent(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, REQUEST_CODE, Intent(c, ShutdownReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun scheduleAlarm(c: Context, deadline: Long) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = pendingIntent(c)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        runCatching {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, deadline, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, deadline, pi)
        }
    }

    fun format(ms: Long): String {
        val totalSec = (ms + 999L) / 1000L
        val h = totalSec / 3600; val m = (totalSec % 3600) / 60; val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }
}

class ShutdownReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (Prefs.shutdownDeadlineWall(Prefs.of(context)) > 0L) AppShutdown.kill(context)
    }
}

class ShutdownTimerService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastShownSec = -1L

    private val tick = object : Runnable {
        override fun run() {
            val remain = ShutdownTimer.remainingMs(this@ShutdownTimerService)
            if (remain <= 0L) { AppShutdown.kill(this@ShutdownTimerService); return }
            val sec = remain / 1000L
            if (sec != lastShownSec) {
                lastShownSec = sec
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIF_ID, buildNotification(remain))
            }
            handler.postDelayed(this, 250L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val ch = NotificationChannel(CHANNEL, "強制ダウン", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        val n = buildNotification(ShutdownTimer.remainingMs(this))
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else startForeground(NOTIF_ID, n)
        handler.post(tick)
    }

    private fun buildNotification(remainMs: Long): Notification {
        val cancel = PendingIntent.getService(
            this, 98, Intent(this, ShutdownTimerService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setContentTitle("強制ダウン")
            .setContentText("残り ${ShutdownTimer.format(remainMs)}")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "取消", cancel)
            .setOngoing(true).setOnlyAlertOnce(true).build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            ShutdownTimer.cancel(this)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() { handler.removeCallbacks(tick); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL = "shutdown"
        const val NOTIF_ID = 11
        const val ACTION_CANCEL = "CANCEL_SHUTDOWN"
    }
}
