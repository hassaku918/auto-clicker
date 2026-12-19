package com.example.autoclickerblocker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

class ClickBlockService : AccessibilityService() {
    companion object { var instance: ClickBlockService? = null }

    private val handler = Handler(Looper.getMainLooper())
    private var blocker: View? = null
    private var lastPkg = ""
    private var lastRelaunchAt = 0L

    @Volatile private var blockRect: FloatArray? = null // l,t,r,b
    @Volatile private var blockCircleRadius = 0f

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(0x59, 0x15, 0x65, 0xC0); style = Paint.Style.FILL
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0x15, 0x65, 0xC0); style = Paint.Style.STROKE; strokeWidth = 4f
    }
    private val autoUnblock = Runnable { unblock() }

    override fun onServiceConnected() { instance = this }

    fun isBlocked(x: Float, y: Float): Boolean {
        blockRect?.let { return x >= it[0] && x <= it[2] && y >= it[1] && y <= it[3] }
        if (blockCircleRadius > 0f) {
            val dm = resources.displayMetrics
            val dx = x - dm.widthPixels / 2f; val dy = y - dm.heightPixels / 2f
            return sqrt(dx * dx + dy * dy) <= blockCircleRadius
        }
        return false
    }

    fun click(x: Float, y: Float): Boolean {
        if (isBlocked(x, y)) return false
        val dur = Prefs.clickDuration(Prefs.of(this))
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, dur)).build()
        val latch = CountDownLatch(1)
        val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) = latch.countDown()
            override fun onCancelled(g: GestureDescription?) = latch.countDown()
        }, null)
        if (!accepted) return false
        runCatching { latch.await(dur + 80L, TimeUnit.MILLISECONDS) }
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg.startsWith("com.android.systemui")) return
        val p = Prefs.of(this)
        val prev = lastPkg; lastPkg = pkg
        if (!Prefs.appTrigger(p)) return
        val target = Prefs.target(p)
        if (target.isEmpty()) return
        if (pkg == target) {
            if (prev != target) {
                startBlock(Prefs.appBlockMs(p), Prefs.appBlockRadius(p))
                if (Prefs.resumeClicker(p)) AutomationService.start(this)
            }
        } else if (Prefs.relaunch(p) && prev == target) {
            val now = System.currentTimeMillis()
            if (now - lastRelaunchAt > 2500L) {
                lastRelaunchAt = now
                handler.postDelayed({
                    runCatching {
                        packageManager.getLaunchIntentForPackage(target)?.let {
                            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                            startActivity(it)
                        }
                    }
                }, 400L)
            }
        }
    }

    fun triggerTimeBlock() {
        val p = Prefs.of(this)
        startBlock(Prefs.timeBlockMs(p), Prefs.timeBlockRadius(p))
        if (Prefs.resumeClicker(p)) AutomationService.start(this)
    }

    fun startManualBlock() {
        val p = Prefs.of(this)
        startBlock(Prefs.appBlockMs(p), Prefs.appBlockRadius(p))
    }

    fun startBlock(durationMs: Long, radius: Float) {
        handler.post {
            unblockInternal()
            val p = Prefs.of(this)
            val dm = resources.displayMetrics
            val w = dm.widthPixels; val h = dm.heightPixels
            val circle = Prefs.shapeCircle(p)
            val boxL: Int; val boxT: Int; val boxW: Int; val boxH: Int
            if (circle) {
                val r = radius.coerceAtLeast(1f)
                blockCircleRadius = r; blockRect = null
                boxL = 0; boxT = 0; boxW = w; boxH = h
            } else {
                boxL = (w * Prefs.leftPct(p) / 100f).toInt().coerceIn(0, w - 1)
                boxT = (h * Prefs.topPct(p) / 100f).toInt().coerceIn(0, h - 1)
                boxW = (w * Prefs.widthPct(p) / 100f).toInt().coerceAtLeast(1).coerceAtMost(w - boxL)
                boxH = (h * Prefs.heightPct(p) / 100f).toInt().coerceAtLeast(1).coerceAtMost(h - boxT)
                blockRect = floatArrayOf(boxL.toFloat(), boxT.toFloat(), (boxL + boxW).toFloat(), (boxT + boxH).toFloat())
                blockCircleRadius = 0f
            }
            val show = Prefs.showShield(p)
            val v = object : View(this) {
                init { setWillNotDraw(false) }
                override fun onDraw(canvas: Canvas) {
                    if (!show) return
                    if (circle) {
                        canvas.drawCircle(width / 2f, height / 2f, radius, fillPaint)
                        canvas.drawCircle(width / 2f, height / 2f, radius, linePaint)
                    } else {
                        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fillPaint)
                        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), linePaint)
                    }
                }
                override fun onTouchEvent(event: MotionEvent?): Boolean {
                    if (!circle || event == null) return true
                    val dx = event.x - width / 2f; val dy = event.y - height / 2f
                    return sqrt(dx * dx + dy * dy) <= radius
                }
            }
            val lp = WindowManager.LayoutParams(
                boxW, boxH, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.TOP or Gravity.START; lp.x = boxL; lp.y = boxT
            runCatching {
                (getSystemService(WINDOW_SERVICE) as WindowManager).addView(v, lp)
                blocker = v
                handler.removeCallbacks(autoUnblock)
                handler.postDelayed(autoUnblock, durationMs.coerceAtLeast(100L))
            }
        }
    }

    fun unblock() { handler.post { unblockInternal() } }

    private fun unblockInternal() {
        handler.removeCallbacks(autoUnblock)
        blockRect = null; blockCircleRadius = 0f
        blocker?.let {
            runCatching { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) }
            blocker = null
        }
    }

    override fun onInterrupt() {}
    override fun onDestroy() { unblockInternal(); instance = null; super.onDestroy() }
}
