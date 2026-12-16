package com.example.dynamicisland

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat

class IslandService : Service(), IslandUi {

    private data class Battery(val pct: Int, val charging: Boolean, val full: Boolean)
    private enum class Mode { IDLE, CALL, NOTIF, BATTERY, MUSIC }

    private companion object {
        val GREEN = Color.parseColor("#30D158")
        val RED = Color.parseColor("#FF453A")
        val GRAY = Color.parseColor("#9A9A9A")
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }

    private lateinit var wm: WindowManager
    private lateinit var root: LinearLayout
    private lateinit var lp: WindowManager.LayoutParams
    private val h = Handler(Looper.getMainLooper())

    private var viewAdded = false
    private var receiverRegistered = false
    private var expanded = false
    private var tempNotif: NotifItem? = null
    private var tempBattery = false
    private var battery = Battery(0, false, false)
    private var lastCharging: Boolean? = null
    private var lowShown = false

    private val clearNotif = Runnable { tempNotif = null; expanded = false; render() }
    private val clearBattery = Runnable { tempBattery = false; expanded = false; render() }
    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = updateBattery(i, true)
    }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onCreate() {
        super.onCreate()
        startFg()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(Color.BLACK); cornerRadius = dp(20).toFloat() }
            elevation = dp(8).toFloat()
            setOnClickListener { toggle() }
        }
        lp = WindowManager.LayoutParams(
            WRAP, WRAP,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(10) }
        wm.addView(root, lp)
        viewAdded = true

        IslandBus.ui = this
        val sticky = ContextCompat.registerReceiver(
            this, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
        sticky?.let { updateBattery(it, false) }
        render()
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        if (IslandBus.ui === this) IslandBus.ui = null
        if (receiverRegistered) try { unregisterReceiver(batteryReceiver) } catch (e: Exception) {}
        if (viewAdded) try { wm.removeView(root) } catch (e: Exception) {}
        super.onDestroy()
    }

    private fun startFg() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("island", "Dynamic Island", NotificationManager.IMPORTANCE_MIN))
        val n = Notification.Builder(this, "island")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Dynamic Island aktif")
            .setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
    }

    // ---------- Callback dari IslandBus ----------
    override fun onNotification(n: NotifItem) {
        tempNotif = n; expanded = false; render()
        h.removeCallbacks(clearNotif); h.postDelayed(clearNotif, 5000)
    }
    override fun onCall(c: CallInfo?) { if (c == null) expanded = false; render() }
    override fun onMusic(m: MusicInfo?) { if (m == null) expanded = false; render() }

    private fun updateBattery(i: Intent, announce: Boolean) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val pct = if (level >= 0) level * 100 / scale else 0
        val full = status == BatteryManager.BATTERY_STATUS_FULL
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || full
        val prev = lastCharging
        battery = Battery(pct, charging, full)
        lastCharging = charging

        var show = announce && prev != null && prev != charging
        if (announce && !charging && pct <= 20 && !lowShown) { lowShown = true; show = true }
        if (pct > 20) lowShown = false

        if (show) {
            tempBattery = true; expanded = false; render()
            h.removeCallbacks(clearBattery); h.postDelayed(clearBattery, 4000)
        } else if (mode() == Mode.BATTERY) render()
    }

    // ---------- State ----------
    private fun mode(): Mode = when {
        IslandBus.call != null -> Mode.CALL
        tempNotif != null -> Mode.NOTIF
        tempBattery -> Mode.BATTERY
        IslandBus.music != null -> Mode.MUSIC
        else -> Mode.IDLE
    }

    private fun toggle() {
        expanded = !expanded
        render()
        val r = when (mode()) { Mode.NOTIF -> clearNotif; Mode.BATTERY -> clearBattery; else -> null }
        if (r != null) { h.removeCallbacks(r); h.postDelayed(r, if (expanded) 10000L else 5000L) }
    }

    // ---------- Render ----------
    private fun render() {
        if (!viewAdded) return
        root.removeAllViews()
        val m = mode()
        (root.background as GradientDrawable).cornerRadius = dp(if (expanded) 28 else 20).toFloat()
        if (expanded) {
            root.minimumWidth = 0
            lp.width = resources.displayMetrics.widthPixels - dp(24)
            buildExpanded(m)
        } else {
            lp.width = WRAP
            root.minimumWidth = dp(if (m == Mode.IDLE) 84 else 160)
            buildCollapsed(m)
        }
        wm.updateViewLayout(root, lp)
        root.post {
            root.pivotX = root.width / 2f; root.pivotY = 0f
            root.scaleX = 0.85f; root.scaleY = 0.85f
            root.animate().scaleX(1f).scaleY(1f).setDuration(250)
                .setInterpolator(OvershootInterpolator(1.1f)).start()
        }
    }

    private fun buildCollapsed(m: Mode) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        when (m) {
            Mode.IDLE -> {
                row.gravity = Gravity.CENTER
                row.addView(View(this).apply {
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#333333")) }
                    layoutParams = LinearLayout.LayoutParams(dp(8), dp(8))
                })
            }
            Mode.CALL -> {
                val c = IslandBus.call!!
                row.addView(tv("📞", 14f)); row.addView(space(8))
                row.addView(tv(c.name, 13f, bold = true, maxW = 110)); row.addView(space(10))
                row.addView(tv(if (c.ringing) "Dering" else "Aktif", 12f, GREEN))
            }
            Mode.NOTIF -> {
                val n = tempNotif!!
                row.addView(icon(n.icon, 20)); row.addView(space(8))
                row.addView(tv(n.title.ifBlank { n.app }, 13f, bold = true, maxW = 170))
            }
            Mode.BATTERY -> {
                val b = battery
                row.addView(tv(if (b.charging) "⚡" else "🔋", 14f)); row.addView(space(8))
                row.addView(tv("${b.pct}%", 14f, if (b.charging) GREEN else if (b.pct <= 20) RED else Color.WHITE, true))
            }
            Mode.MUSIC -> {
                val mu = IslandBus.music!!
                row.addView(tv("♪", 14f, GREEN)); row.addView(space(8))
                row.addView(tv(mu.title, 13f, maxW = 130)); row.addView(space(10))
                row.addView(eq(mu.playing, 18, 16))
            }
        }
        root.addView(row)
    }

    private fun buildExpanded(m: Mode) {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        when (m) {
            Mode.CALL -> {
                val c = IslandBus.call!!
                col.addView(tv(if (c.ringing) "Panggilan masuk" else "Panggilan", 12f, GRAY))
                col.addView(tv(c.name, 24f, bold = true))
                col.addView(tv(c.status, 14f, GREEN))
                val row = hrow()
                if (c.ringing) {
                    row.addView(btn("Tolak", RED) { endCall(c) }, LinearLayout.LayoutParams(0, WRAP, 1f))
                    row.addView(space(12))
                    row.addView(btn("Jawab", GREEN) { answerCall(c) }, LinearLayout.LayoutParams(0, WRAP, 1f))
                } else {
                    row.addView(btn("Akhiri", RED) { endCall(c) }, LinearLayout.LayoutParams(0, WRAP, 1f))
                }
                col.addView(row, top(14))
            }
            Mode.NOTIF -> {
                val n = tempNotif!!
                val head = hrow()
                head.addView(icon(n.icon, 22)); head.addView(space(8))
                head.addView(tv(n.app, 12f, GRAY))
                col.addView(head)
                col.addView(tv(n.title, 17f, bold = true), top(8))
                col.addView(tv(n.text, 14f, Color.parseColor("#DDDDDD"), lines = 5), top(2))
                if (n.intent != null) {
                    val row = hrow()
                    row.addView(btn("Buka", Color.parseColor("#2C2C2E")) {
                        fire(n.intent); h.removeCallbacks(clearNotif); clearNotif.run()
                    }, LinearLayout.LayoutParams(0, WRAP, 1f))
                    col.addView(row, top(12))
                }
            }
            Mode.BATTERY -> {
                val b = battery
                val label = when { b.full -> "Terisi penuh"; b.charging -> "Sedang mengisi daya"
                    b.pct <= 20 -> "Baterai lemah"; else -> "Baterai" }
                val color = if (b.charging) GREEN else if (b.pct <= 20) RED else Color.WHITE
                col.addView(tv(label, 13f, GRAY))
                col.addView(tv("${b.pct}%", 34f, color, true))
                col.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100; progress = b.pct; progressTintList = ColorStateList.valueOf(color)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(6) })
            }
            Mode.MUSIC -> {
                val mu = IslandBus.music!!
                val top = hrow()
                val txt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                txt.addView(tv(mu.title, 17f, bold = true))
                txt.addView(tv(mu.artist, 14f, GRAY))
                top.addView(txt, LinearLayout.LayoutParams(0, WRAP, 1f))
                top.addView(eq(mu.playing, 28, 24))
                col.addView(top)
                val ctl = hrow().apply { gravity = Gravity.CENTER }
                ctl.addView(ctlBtn("⏮") { mu.controller?.transportControls?.skipToPrevious() })
                ctl.addView(ctlBtn(if (mu.playing) "⏸" else "▶") { togglePlay(mu) })
                ctl.addView(ctlBtn("⏭") { mu.controller?.transportControls?.skipToNext() })
                col.addView(ctl, top(8))
            }
            Mode.IDLE -> {
                col.addView(tv("Notifikasi terbaru", 12f, GRAY))
                val list = IslandBus.history.take(5)
                if (list.isEmpty()) col.addView(tv("Belum ada notifikasi", 14f), top(8))
                list.forEach { n ->
                    val row = hrow().apply { setOnClickListener { fire(n.intent); expanded = false; render() } }
                    row.addView(icon(n.icon, 24)); row.addView(space(10))
                    val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    t.addView(tv(n.title.ifBlank { n.app }, 13f, bold = true))
                    t.addView(tv(n.text, 12f, GRAY))
                    row.addView(t, LinearLayout.LayoutParams(0, WRAP, 1f))
                    col.addView(row, top(10))
                }
            }
        }
        root.addView(col)
    }

    // ---------- Aksi ----------
    private fun fire(pi: PendingIntent?) { try { pi?.send() } catch (e: PendingIntent.CanceledException) {} }

    private fun answerCall(c: CallInfo) {
        if (c.answer != null) fire(c.answer)
        else IslandBus.setCall(c.copy(ringing = false, status = "Panggilan berlangsung"))
        expanded = false
    }

    private fun endCall(c: CallInfo) {
        if (c.decline != null) fire(c.decline) else IslandBus.setCall(null)
        expanded = false
    }

    private fun togglePlay(mu: MusicInfo) {
        val c = mu.controller
        if (c != null) { if (mu.playing) c.transportControls.pause() else c.transportControls.play() }
        else IslandBus.setMusic(mu.copy(playing = !mu.playing))
    }

    // ---------- Helper UI ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun tv(text: String, size: Float = 13f, color: Int = Color.WHITE, bold: Boolean = false,
                   maxW: Int = 0, lines: Int = 1) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        maxLines = lines; ellipsize = TextUtils.TruncateAt.END
        if (maxW > 0) maxWidth = dp(maxW)
    }

    private fun space(w: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(w), 1) }

    private fun hrow() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
    }

    private fun top(dpv: Int) = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(dpv) }

    private fun icon(d: Drawable?, size: Int) = ImageView(this).apply {
        if (d != null) setImageDrawable(d)
        else background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.DKGRAY) }
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
    }

    private fun eq(playing: Boolean, w: Int, hh: Int) = EqualizerView(this).apply {
        isPlaying = playing; layoutParams = LinearLayout.LayoutParams(dp(w), dp(hh))
    }

    private fun btn(label: String, color: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label; setTextColor(Color.WHITE); textSize = 15f; typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER; setPadding(dp(16), dp(10), dp(16), dp(10))
        background = GradientDrawable().apply { setColor(color); cornerRadius = dp(22).toFloat() }
        setOnClickListener { onClick() }
    }

    private fun ctlBtn(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 28f; setTextColor(Color.WHITE)
        setPadding(dp(18), dp(4), dp(18), dp(4))
        setOnClickListener { onClick() }
    }
}
