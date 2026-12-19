package com.example.autoclickerblocker

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    fun of(c: Context): SharedPreferences = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun interval(p: SharedPreferences) = p.getLong("interval", 500L).coerceAtLeast(20L)
    fun clickDuration(p: SharedPreferences) = p.getLong("clickDuration", 16L).coerceIn(1L, 1000L)
    fun randomRadius(p: SharedPreferences) = p.getFloat("randomRadius", 0f).coerceAtLeast(0f)
    fun showShield(p: SharedPreferences) = p.getBoolean("showBlockShield", true)

    fun appTrigger(p: SharedPreferences) =
        p.getBoolean("triggerApp", p.getBoolean("enabled", false))
    fun target(p: SharedPreferences) = p.getString("target", "")?.trim().orEmpty()
    fun appBlockMs(p: SharedPreferences) = p.getLong("appBlockDuration", p.getLong("blockDurationMs", 30_000L)).coerceAtLeast(100L)
    fun appBlockRadius(p: SharedPreferences) = p.getFloat("appBlockRadius", 250f).coerceAtLeast(0f)
    fun relaunch(p: SharedPreferences) = p.getBoolean("relaunchOnExit", false)
    fun resumeClicker(p: SharedPreferences) = p.getBoolean("resumeClickerAfterBlock", false)

    fun timeTrigger(p: SharedPreferences) = p.getBoolean("triggerTime", false)
    fun hour(p: SharedPreferences) = p.getInt("hour", 18).coerceIn(0, 23)
    fun minute(p: SharedPreferences) = p.getInt("minute", 0).coerceIn(0, 59)
    fun timeBlockMs(p: SharedPreferences) = p.getLong("timeBlockDuration", 300_000L).coerceAtLeast(100L)
    fun timeBlockRadius(p: SharedPreferences) = p.getFloat("timeBlockRadius", 250f).coerceAtLeast(0f)

    fun shapeCircle(p: SharedPreferences) = p.getString("blockShape", "rect") == "circle"
    fun topPct(p: SharedPreferences) = p.getFloat("topPercent", p.getFloat("blockYPercent", 0f)).coerceIn(0f, 100f)
    fun heightPct(p: SharedPreferences) = p.getFloat("heightPercent", 20f).coerceIn(1f, 100f)
    fun leftPct(p: SharedPreferences) = p.getFloat("leftPercent", 0f).coerceIn(0f, 100f)
    fun widthPct(p: SharedPreferences) = p.getFloat("widthPercent", 100f).coerceIn(1f, 100f)

    fun shutdownMinutes(p: SharedPreferences) = p.getInt("shutdownMinutes", 30).coerceAtLeast(0)
    fun shutdownSeconds(p: SharedPreferences) = p.getInt("shutdownSeconds", 0).coerceIn(0, 59)
    fun shutdownDeadlineWall(p: SharedPreferences) = p.getLong("shutdownDeadlineWall", 0L)
}
