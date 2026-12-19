package com.example.autoclickerblocker

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

object Overlays {
    private var stopView: View? = null
    private var menuView: View? = null
    private var registerView: View? = null
    private val markerViews = mutableMapOf<Int, View>()

    private fun wm(c: Context) = c.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private fun canDraw(c: Context) = Settings.canDrawOverlays(c)

    private fun lp(w: Int, h: Int, gravity: Int, x: Int = 0, y: Int = 0) =
        WindowManager.LayoutParams(
            w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { this.gravity = gravity; this.x = x; this.y = y }

    private var density = 1f
    private fun roundBg(color: Int, radiusDp: Float, stroke: Int = 0) = GradientDrawable().apply {
        cornerRadius = radiusDp * density; setColor(color)
        if (stroke != 0) setStroke(3, stroke)
    }

    // 停止ボタン（実行中）
    fun showStop(context: Context) {
        if (stopView != null || !canDraw(context)) return
        val app = context.applicationContext
        density = app.resources.displayMetrics.density
        val size = 132
        val params = lp(size, size, Gravity.TOP or Gravity.END, 24, 180)
        val tv = TextView(app).apply {
            text = "停止"; textSize = 16f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = roundBg(Color.rgb(0xC6, 0x28, 0x28), 12f, Color.WHITE)
            var downX = 0f; var downY = 0f; var downLpX = 0; var downLpY = 0; var moved = false
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX; downY = e.rawY; downLpX = params.x; downLpY = params.y; moved = false; true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - downX).toInt(); val dy = (e.rawY - downY).toInt()
                        if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > 12) moved = true
                        params.x = (downLpX - dx).coerceAtLeast(0)
                        params.y = (downLpY + dy).coerceAtLeast(0)
                        runCatching { wm(app).updateViewLayout(v, params) }; true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) { AutomationService.stop(app); hideStop(app) }; true
                    }
                    else -> true
                }
            }
        }
        runCatching { wm(app).addView(tv, params); stopView = tv }
    }

    fun hideStop(context: Context) {
        val app = context.applicationContext
        density = app.resources.displayMetrics.density
        stopView?.let { runCatching { wm(app).removeView(it) } }
        stopView = null
    }

    // フローティングメニュー: 開始／停止／追加／削除
    fun toggleMenu(context: Context, onAdd: () -> Unit, onDeleteLast: () -> Unit) {
        if (menuView != null) { hideMenu(context); return }
        if (!canDraw(context)) return
        val app = context.applicationContext
        density = app.resources.displayMetrics.density
        val box = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 12, 12, 12)
            background = roundBg(Color.rgb(0x14, 0x14, 0x14), 12f)
        }
        fun item(label: String, color: Int, action: () -> Unit) = Button(app).apply {
            text = label; setTextColor(Color.WHITE); textSize = 14f
            background = roundBg(color, 6f)
            setOnClickListener { action() }
        }
        box.addView(item("開始", Color.rgb(0x2E, 0x7D, 0x32)) { AutomationService.start(app) })
        box.addView(item("停止", Color.rgb(0xC6, 0x28, 0x28)) { AutomationService.stop(app) })
        box.addView(item("追加", Color.rgb(0x15, 0x65, 0xC0)) { onAdd() })
        box.addView(item("削除", Color.rgb(0xC6, 0x28, 0x28)) { onDeleteLast() })
        box.addView(item("閉じる", Color.rgb(0x14, 0x14, 0x14)) { hideMenu(app) })
        val params = lp(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.START, 16, 240
        )
        runCatching { wm(app).addView(box, params); menuView = box }
    }

    fun hideMenu(context: Context) {
        val app = context.applicationContext
        density = app.resources.displayMetrics.density
        menuView?.let { runCatching { wm(app).removeView(it) } }
        menuView = null
    }

    val menuShown: Boolean get() = menuView != null

    // マーカー登録
    fun showRegister(context: Context, onPoint: (Float, Float) -> Unit) {
        hideRegister(context)
        if (!canDraw(context)) return
        val app = context.applicationContext
        density = app.resources.displayMetrics.density
        val root = FrameLayout(app).apply { setBackgroundColor(Color.argb(0x4D, 0x15, 0x65, 0xC0)) }
        val count = TextView(app).apply {
            text = "0"; textSize = 28f; setTextColor(Color.WHITE)
            setPadding(32, 32, 32, 32); setBackgroundColor(Color.argb(0xB3, 0x14, 0x14, 0x14))
        }
        root.addView(count, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.TOP or Gravity.START })
        val done = Button(app).apply {
            text = "完了"; setTextColor(Color.WHITE); textSize = 16f
            background = roundBg(Color.rgb(0x15, 0x65, 0xC0), 6f)
            setOnClickListener { hideRegister(app) }
        }
        root.addView(done, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.BOTTOM or Gravity.END; setMargins(0, 0, 32, 64) })
        var n = 0
        root.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_UP) { onPoint(e.rawX, e.rawY); n++; count.text = n.toString() }
            true
        }
        runCatching {
            wm(app).addView(root, lp(-1, -1, Gravity.TOP or Gravity.START))
            registerView = root
        }
    }

    fun hideRegister(context: Context) {
        val app = context.applicationContext
        density = app.resources.displayMetrics.density
        registerView?.let { runCatching { wm(app).removeView(it) } }
        registerView = null
    }

    // マーカー表示（移動可）
    fun showMarkers(context: Context, points: List<ClickPoint>, onMove: (Int, Float, Float) -> Unit) {
        hideMarkers(context)
        if (!canDraw(context)) return
        val app = context.applicationContext
        density = app.resources.displayMetrics.density
        points.forEachIndexed { index, point ->
            val size = 84
            val params = lp(size, size, Gravity.TOP or Gravity.START,
                (point.x - size / 2f).toInt(), (point.y - size / 2f).toInt())
            val v = TextView(app).apply {
                text = "${index + 1}"; textSize = 14f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.rgb(0x15, 0x65, 0xC0)); setStroke(3, Color.WHITE)
                }
                var downX = 0f; var downY = 0f; var downLpX = 0; var downLpY = 0
                setOnTouchListener { view, e ->
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            downX = e.rawX; downY = e.rawY; downLpX = params.x; downLpY = params.y; true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            params.x = (downLpX + (e.rawX - downX)).toInt()
                            params.y = (downLpY + (e.rawY - downY)).toInt()
                            runCatching { wm(app).updateViewLayout(view, params) }
                            onMove(index, params.x + size / 2f, params.y + size / 2f); true
                        }
                        else -> true
                    }
                }
            }
            runCatching { wm(app).addView(v, params); markerViews[index] = v }
        }
    }

    fun hideMarkers(context: Context) {
        val app = context.applicationContext
        density = app.resources.displayMetrics.density
        markerViews.values.forEach { runCatching { wm(app).removeView(it) } }
        markerViews.clear()
    }

    val markersShown: Boolean get() = markerViews.isNotEmpty()

    fun hideAll(context: Context) {
        hideStop(context); hideMenu(context); hideRegister(context); hideMarkers(context)
    }
}
