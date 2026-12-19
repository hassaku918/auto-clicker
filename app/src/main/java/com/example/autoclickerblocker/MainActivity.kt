package com.example.autoclickerblocker

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.lang.ref.WeakReference

private val Ink = Color(0xFF141414)
private val Paper = Color(0xFFFAFAFA)
private val Rule = Color(0xFFD8D8D8)
private val Green = Color(0xFF2E7D32)
private val Red = Color(0xFFC62828)
private val Blue = Color(0xFF1565C0)
private val Mono = FontFamily.Monospace

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppShutdown.activity = WeakReference(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
                .launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        TimeTrigger.schedule(this)
        setContent { AppTheme { Screen() } }
    }

    @Composable
    private fun AppTheme(content: @Composable () -> Unit) {
        val sans = FontFamily.SansSerif
        MaterialTheme(
            colorScheme = lightColorScheme(
                primary = Blue, onPrimary = Color.White,
                secondary = Ink, onSecondary = Color.White,
                background = Paper, onBackground = Ink,
                surface = Paper, onSurface = Ink,
                surfaceVariant = Paper, onSurfaceVariant = Ink,
                error = Red, onError = Color.White, outline = Rule
            ),
            typography = Typography(
                bodyLarge = TextStyle(fontFamily = sans, fontSize = 16.sp),
                bodyMedium = TextStyle(fontFamily = sans, fontSize = 14.sp),
                bodySmall = TextStyle(fontFamily = sans, fontSize = 12.sp),
                labelLarge = TextStyle(fontFamily = sans, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                labelMedium = TextStyle(fontFamily = sans, fontSize = 12.sp),
                labelSmall = TextStyle(fontFamily = sans, fontSize = 12.sp),
                titleLarge = TextStyle(fontFamily = sans, fontSize = 20.sp, fontWeight = FontWeight.Bold),
                titleMedium = TextStyle(fontFamily = sans, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            ),
            content = content
        )
    }

    @Composable
    private fun Screen() {
        val prefs = remember { Prefs.of(this) }
        var tick by remember { mutableIntStateOf(0) }
        var epoch by remember { mutableIntStateOf(0) }
        var remainMs by remember { mutableLongStateOf(ShutdownTimer.remainingMs(this)) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(500)
                tick++
                remainMs = ShutdownTimer.remainingMs(this@MainActivity)
            }
        }
        val running = AutomationService.isRunning
        val points = remember(tick / 2, epoch) { PointStore.load(prefs) }

        Column(
            Modifier.fillMaxSize().background(Paper).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Text("AutoClickerBlocker", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(20.dp))

            // 主役: 状態と開始／停止
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (running) "実行中" else "停止中",
                    fontSize = 28.sp, fontWeight = FontWeight.Bold,
                    color = if (running) Green else Ink
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    "マーカー ${points.size}　間隔 ${Prefs.interval(prefs)}ms",
                    fontSize = 12.sp, color = Ink, fontFamily = Mono
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { AutomationService.start(this@MainActivity) },
                    enabled = !running && points.isNotEmpty(),
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Green),
                    modifier = Modifier.weight(1.4f).height(56.dp)
                ) { Text("開始", fontSize = 20.sp) }
                Button(
                    onClick = { AutomationService.stop(this@MainActivity) },
                    enabled = running,
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Red),
                    modifier = Modifier.weight(1f).height(56.dp)
                ) { Text("停止", fontSize = 20.sp) }
            }

            Spacer(Modifier.height(24.dp))
            HorizontalDivider(color = Rule)

            // 強制ダウン
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("強制ダウン", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.width(16.dp))
                Text(
                    if (remainMs > 0) "残り ${ShutdownTimer.format(remainMs)}" else "—",
                    fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Mono,
                    color = if (remainMs > 0) Red else Ink
                )
            }
            Spacer(Modifier.height(8.dp))
            key(epoch) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("分", Prefs.shutdownMinutes(prefs).toString(), Modifier.width(88.dp)) {
                        it.toIntOrNull()?.let { v ->
                            prefs.edit().putInt("shutdownMinutes", v.coerceAtLeast(0)).apply()
                        }
                    }
                    NumField("秒", Prefs.shutdownSeconds(prefs).toString(), Modifier.width(88.dp)) {
                        it.toIntOrNull()?.let { v ->
                            prefs.edit().putInt("shutdownSeconds", v.coerceIn(0, 59)).apply()
                        }
                    }
                    Button(
                        onClick = {
                            val ms = (Prefs.shutdownMinutes(prefs) * 60L +
                                Prefs.shutdownSeconds(prefs)) * 1000L
                            if (ms > 0) ShutdownTimer.start(this@MainActivity, ms)
                        },
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Red),
                        modifier = Modifier.height(48.dp)
                    ) { Text("開始", fontSize = 14.sp) }
                    OutlinedButton(
                        onClick = { ShutdownTimer.cancel(this@MainActivity) },
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.height(48.dp)
                    ) { Text("取消", fontSize = 14.sp, color = Ink) }
                }
            }

            Section("マーカー", initiallyOpen = true) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("追加", Blue) {
                        if (Settings.canDrawOverlays(this@MainActivity)) {
                            Overlays.showRegister(this@MainActivity) { x, y ->
                                val cur = PointStore.load(prefs).toMutableList()
                                cur.add(ClickPoint(x, y, Prefs.randomRadius(prefs)))
                                PointStore.save(prefs, cur); epoch++
                            }
                            moveTaskToBack(true)
                        } else openOverlaySettings()
                    }
                    ActionButton(if (Overlays.markersShown) "隠す" else "表示", Blue) {
                        if (Overlays.markersShown) Overlays.hideMarkers(this@MainActivity)
                        else {
                            Overlays.showMarkers(this@MainActivity, PointStore.load(prefs)) { idx, x, y ->
                                val cur = PointStore.load(prefs).toMutableList()
                                if (idx in cur.indices) {
                                    cur[idx] = cur[idx].copy(x = x, y = y)
                                    PointStore.save(prefs, cur)
                                }
                            }
                            moveTaskToBack(true)
                        }
                        tick++
                    }
                    ActionButton("末尾削除", Red) {
                        val cur = PointStore.load(prefs).toMutableList()
                        if (cur.isNotEmpty()) { cur.removeAt(cur.lastIndex); PointStore.save(prefs, cur) }
                        Overlays.hideMarkers(this@MainActivity); epoch++
                    }
                    ActionButton("全削除", Red) {
                        PointStore.save(prefs, emptyList())
                        Overlays.hideMarkers(this@MainActivity); epoch++
                    }
                }
                points.forEachIndexed { i, p ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${i + 1}", fontSize = 14.sp, fontFamily = Mono, color = Blue,
                            modifier = Modifier.width(32.dp))
                        Text("x ${p.x.toInt()}　y ${p.y.toInt()}", fontSize = 14.sp,
                            fontFamily = Mono, color = Ink, modifier = Modifier.weight(1f))
                        key(epoch, i) {
                            NumField("半径px", trimNum(p.randomRadius), Modifier.width(104.dp)) { s ->
                                s.toFloatOrNull()?.let { r ->
                                    val cur = PointStore.load(prefs).toMutableList()
                                    if (i in cur.indices) {
                                        cur[i] = cur[i].copy(randomRadius = r.coerceAtLeast(0f))
                                        PointStore.save(prefs, cur)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                ActionButton(if (Overlays.menuShown) "フローティングを隠す" else "フローティング", Ink) {
                    Overlays.toggleMenu(this@MainActivity,
                        onAdd = {
                            Overlays.showRegister(this@MainActivity) { x, y ->
                                val cur = PointStore.load(prefs).toMutableList()
                                cur.add(ClickPoint(x, y, Prefs.randomRadius(prefs)))
                                PointStore.save(prefs, cur)
                            }
                        },
                        onDeleteLast = {
                            val cur = PointStore.load(prefs).toMutableList()
                            if (cur.isNotEmpty()) {
                                cur.removeAt(cur.lastIndex); PointStore.save(prefs, cur)
                            }
                        })
                    if (Overlays.menuShown) moveTaskToBack(true)
                    tick++
                }
            }

            Section("クリック") {
                key(epoch) {
                    FieldRow("間隔 ms") {
                        NumField("", Prefs.interval(prefs).toString(), Modifier.width(120.dp)) {
                            it.toLongOrNull()?.let { v ->
                                prefs.edit().putLong("interval", v.coerceAtLeast(20L)).apply()
                            }
                        }
                    }
                    FieldRow("押下 ms") {
                        NumField("", Prefs.clickDuration(prefs).toString(), Modifier.width(120.dp)) {
                            it.toLongOrNull()?.let { v ->
                                prefs.edit().putLong("clickDuration", v.coerceIn(1L, 1000L)).apply()
                            }
                        }
                    }
                    FieldRow("新規マーカー半径 px") {
                        NumField("", trimNum(Prefs.randomRadius(prefs)), Modifier.width(120.dp)) {
                            it.toFloatOrNull()?.let { v ->
                                prefs.edit().putFloat("randomRadius", v.coerceAtLeast(0f)).apply()
                            }
                        }
                    }
                }
            }

            Section("封鎖") {
                key(epoch) {
                    SwitchRow("アプリ起動時", Prefs.appTrigger(prefs)) {
                        prefs.edit().putBoolean("triggerApp", it).putBoolean("enabled", it).apply()
                    }
                    var target by remember { mutableStateOf(Prefs.target(prefs)) }
                    OutlinedTextField(
                        value = target,
                        onValueChange = {
                            target = it
                            prefs.edit().putString("target", it.trim()).apply()
                        },
                        label = { Text("対象 package", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(4.dp),
                        textStyle = TextStyle(fontSize = 14.sp, fontFamily = Mono),
                        modifier = Modifier.fillMaxWidth()
                    )
                    FieldRow("封鎖時間 ms") {
                        NumField("", Prefs.appBlockMs(prefs).toString(), Modifier.width(120.dp)) {
                            it.toLongOrNull()?.let { v ->
                                prefs.edit().putLong("appBlockDuration", v.coerceAtLeast(100L)).apply()
                            }
                        }
                    }
                    SwitchRow("離脱時に再起動", Prefs.relaunch(prefs)) {
                        prefs.edit().putBoolean("relaunchOnExit", it).apply()
                    }
                    SwitchRow("封鎖と同時にクリック開始", Prefs.resumeClicker(prefs)) {
                        prefs.edit().putBoolean("resumeClickerAfterBlock", it).apply()
                    }
                    Spacer(Modifier.height(8.dp))
                    SwitchRow("時刻", Prefs.timeTrigger(prefs)) {
                        prefs.edit().putBoolean("triggerTime", it).apply()
                        TimeTrigger.schedule(this@MainActivity)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("時", Prefs.hour(prefs).toString(), Modifier.width(88.dp)) {
                            it.toIntOrNull()?.let { v ->
                                prefs.edit().putInt("hour", v.coerceIn(0, 23)).apply()
                                TimeTrigger.schedule(this@MainActivity)
                            }
                        }
                        NumField("分", Prefs.minute(prefs).toString(), Modifier.width(88.dp)) {
                            it.toIntOrNull()?.let { v ->
                                prefs.edit().putInt("minute", v.coerceIn(0, 59)).apply()
                                TimeTrigger.schedule(this@MainActivity)
                            }
                        }
                        NumField("封鎖 ms", Prefs.timeBlockMs(prefs).toString(), Modifier.width(120.dp)) {
                            it.toLongOrNull()?.let { v ->
                                prefs.edit().putLong("timeBlockDuration", v.coerceAtLeast(100L)).apply()
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    var circle by remember { mutableStateOf(Prefs.shapeCircle(prefs)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceButton("矩形", !circle) {
                            circle = false
                            prefs.edit().putString("blockShape", "rect").apply()
                        }
                        ChoiceButton("円", circle) {
                            circle = true
                            prefs.edit().putString("blockShape", "circle").apply()
                        }
                        SwitchRowInline("封鎖を表示", Prefs.showShield(prefs)) {
                            prefs.edit().putBoolean("showBlockShield", it).apply()
                        }
                    }
                    if (circle) {
                        FieldRow("半径 px（アプリ起動時）") {
                            NumField("", trimNum(Prefs.appBlockRadius(prefs)), Modifier.width(120.dp)) {
                                it.toFloatOrNull()?.let { v ->
                                    prefs.edit().putFloat("appBlockRadius", v.coerceAtLeast(0f)).apply()
                                }
                            }
                        }
                        FieldRow("半径 px（時刻）") {
                            NumField("", trimNum(Prefs.timeBlockRadius(prefs)), Modifier.width(120.dp)) {
                                it.toFloatOrNull()?.let { v ->
                                    prefs.edit().putFloat("timeBlockRadius", v.coerceAtLeast(0f)).apply()
                                }
                            }
                        }
                    } else {
                        FieldRow("上端 %") {
                            NumField("", trimNum(Prefs.topPct(prefs)), Modifier.width(120.dp)) {
                                it.toFloatOrNull()?.let { v ->
                                    prefs.edit().putFloat("topPercent", v.coerceIn(0f, 100f)).apply()
                                }
                            }
                        }
                        FieldRow("高さ %") {
                            NumField("", trimNum(Prefs.heightPct(prefs)), Modifier.width(120.dp)) {
                                it.toFloatOrNull()?.let { v ->
                                    prefs.edit().putFloat("heightPercent", v.coerceIn(1f, 100f)).apply()
                                }
                            }
                        }
                        FieldRow("左端 %") {
                            NumField("", trimNum(Prefs.leftPct(prefs)), Modifier.width(120.dp)) {
                                it.toFloatOrNull()?.let { v ->
                                    prefs.edit().putFloat("leftPercent", v.coerceIn(0f, 100f)).apply()
                                }
                            }
                        }
                        FieldRow("幅 %") {
                            NumField("", trimNum(Prefs.widthPct(prefs)), Modifier.width(120.dp)) {
                                it.toFloatOrNull()?.let { v ->
                                    prefs.edit().putFloat("widthPercent", v.coerceIn(1f, 100f)).apply()
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("今すぐ封鎖", Blue) {
                        ClickBlockService.instance?.startManualBlock()
                        moveTaskToBack(true)
                    }
                    ActionButton("解除", Ink) { ClickBlockService.instance?.unblock() }
                }
            }

            Section("プリセット") {
                var name by remember { mutableStateOf("") }
                var names by remember(epoch) { mutableStateOf(SettingSlots.names(this@MainActivity)) }
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        label = { Text("名前", fontSize = 12.sp) }, singleLine = true,
                        shape = RoundedCornerShape(4.dp),
                        textStyle = TextStyle(fontSize = 14.sp),
                        modifier = Modifier.weight(1f)
                    )
                    ActionButton("保存", Ink) {
                        if (name.isNotBlank()) {
                            SettingSlots.save(this@MainActivity, name)
                            names = SettingSlots.names(this@MainActivity)
                        }
                    }
                }
                names.forEach { n ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(n, fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f))
                        ActionButton("読込", Blue) {
                            SettingSlots.load(this@MainActivity, n)
                            TimeTrigger.schedule(this@MainActivity)
                            epoch++
                        }
                        Spacer(Modifier.width(8.dp))
                        ActionButton("削除", Red) {
                            SettingSlots.delete(this@MainActivity, n)
                            names = SettingSlots.names(this@MainActivity)
                        }
                    }
                }
            }

            Section("権限") {
                key(tick / 2) {
                    PermRow("ユーザー補助", accessibilityEnabled()) {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                    PermRow("オーバーレイ", Settings.canDrawOverlays(this@MainActivity)) {
                        openOverlaySettings()
                    }
                    PermRow("通知", Build.VERSION.SDK_INT < 33 ||
                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                        PackageManager.PERMISSION_GRANTED) {
                        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                    }
                    val pm = getSystemService(PowerManager::class.java)
                    PermRow("電池最適化の除外", pm.isIgnoringBatteryOptimizations(packageName)) {
                        runCatching {
                            startActivity(Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:$packageName")))
                        }
                    }
                    val am = getSystemService(AlarmManager::class.java)
                    PermRow("正確なアラーム",
                        Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                        if (Build.VERSION.SDK_INT >= 31) runCatching {
                            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:$packageName")))
                        }
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    private fun accessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return enabled.split(':').any { it.startsWith("$packageName/") }
    }

    private fun openOverlaySettings() {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")))
    }

    @Composable
    private fun Section(title: String, initiallyOpen: Boolean = false,
                        content: @Composable () -> Unit) {
        var open by remember { mutableStateOf(initiallyOpen) }
        Spacer(Modifier.height(24.dp))
        HorizontalDivider(color = Rule)
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink,
                modifier = Modifier.weight(1f))
            Text(if (open) "−" else "＋", fontSize = 16.sp, color = Ink)
        }
        if (open) content()
    }

    @Composable
    private fun FieldRow(label: String, field: @Composable () -> Unit) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f))
            field()
        }
    }

    @Composable
    private fun NumField(label: String, initial: String, modifier: Modifier,
                         onSave: (String) -> Unit) {
        var text by remember { mutableStateOf(initial) }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; onSave(it) },
            label = if (label.isEmpty()) null else ({ Text(label, fontSize = 12.sp) }),
            singleLine = true,
            shape = RoundedCornerShape(4.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = TextStyle(fontSize = 14.sp, fontFamily = Mono),
            modifier = modifier
        )
    }

    @Composable
    private fun SwitchRow(label: String, initial: Boolean, onChange: (Boolean) -> Unit) {
        var checked by remember { mutableStateOf(initial) }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f))
            Switch(
                checked = checked,
                onCheckedChange = { checked = it; onChange(it) },
                colors = SwitchDefaults.colors(
                    checkedTrackColor = Green, checkedThumbColor = Color.White,
                    uncheckedTrackColor = Rule, uncheckedThumbColor = Paper,
                    uncheckedBorderColor = Rule
                )
            )
        }
    }

    @Composable
    private fun SwitchRowInline(label: String, initial: Boolean, onChange: (Boolean) -> Unit) {
        var checked by remember { mutableStateOf(initial) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 14.sp, color = Ink)
            Switch(
                checked = checked,
                onCheckedChange = { checked = it; onChange(it) },
                colors = SwitchDefaults.colors(
                    checkedTrackColor = Green, checkedThumbColor = Color.White,
                    uncheckedTrackColor = Rule, uncheckedThumbColor = Paper,
                    uncheckedBorderColor = Rule
                )
            )
        }
    }

    @Composable
    private fun ActionButton(label: String, color: Color, onClick: () -> Unit) {
        OutlinedButton(onClick = onClick, shape = RoundedCornerShape(6.dp)) {
            Text(label, fontSize = 14.sp, color = color)
        }
    }

    @Composable
    private fun ChoiceButton(label: String, selected: Boolean, onClick: () -> Unit) {
        if (selected) {
            Button(onClick = onClick, shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Blue)) {
                Text(label, fontSize = 14.sp)
            }
        } else {
            OutlinedButton(onClick = onClick, shape = RoundedCornerShape(6.dp)) {
                Text(label, fontSize = 14.sp, color = Ink)
            }
        }
    }

    @Composable
    private fun PermRow(label: String, ok: Boolean, onOpen: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f))
            Text(if (ok) "オン" else "オフ", fontSize = 14.sp, fontFamily = Mono,
                color = if (ok) Green else Red)
            Spacer(Modifier.width(12.dp))
            ActionButton("開く", Ink, onOpen)
        }
    }

    private fun trimNum(v: Float): String =
        if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString()
}
