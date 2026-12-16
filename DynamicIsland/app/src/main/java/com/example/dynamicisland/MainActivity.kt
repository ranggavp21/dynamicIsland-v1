package com.example.dynamicisland

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat

class MainActivity : Activity() {

    private lateinit var status: TextView
    private val items = ArrayList<String>()
    private lateinit var adapter: ArrayAdapter<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }

        status = TextView(this).apply { textSize = 15f }
        root.addView(status)
        root.addView(button("1. Izinkan tampil di atas aplikasi lain") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        root.addView(button("2. Izinkan akses notifikasi") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        root.addView(button("3. Aktifkan Dynamic Island") { startIsland() })

        val demo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        demo.addView(button("Demo notif") { demoNotif() }, lp)
        demo.addView(button("Demo telepon") { demoCall() }, lp)
        demo.addView(button("Demo musik") { demoMusic() }, lp)
        root.addView(demo)

        root.addView(TextView(this).apply { text = "\nSemua notifikasi masuk:"; textSize = 14f })
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, items)
        root.addView(ListView(this).apply { this.adapter = this@MainActivity.adapter },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        val overlay = Settings.canDrawOverlays(this)
        val listener = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        status.text = "Overlay: ${if (overlay) "✅" else "❌"}\nAkses notifikasi: ${if (listener) "✅" else "❌"}"
        items.clear()
        IslandBus.history.take(50).forEach { items.add("${it.app} • ${it.title}\n${it.text}") }
        adapter.notifyDataSetChanged()
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; setOnClickListener { onClick() }
    }

    private fun startIsland(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Berikan izin overlay dulu", Toast.LENGTH_SHORT).show(); return false
        }
        startForegroundService(Intent(this, IslandService::class.java))
        return true
    }

    private fun demoNotif() {
        if (!startIsland()) return
        Handler(Looper.getMainLooper()).postDelayed({
            val now = System.currentTimeMillis()
            IslandBus.notify(
                NotifItem("demo$now", "demo", "Pesan", "Budi", "Halo, jadi ketemu nanti sore?",
                    packageManager.getApplicationIcon(packageName), now, null), true)
        }, 600)
    }

    private fun demoCall() {
        if (!startIsland()) return
        IslandBus.setCall(CallInfo("demo", "Ibu", "Panggilan masuk", true, null, null))
    }

    private fun demoMusic() {
        if (!startIsland()) return
        IslandBus.setMusic(MusicInfo("Lagu Demo", "Artis Demo", true, null))
    }
}
