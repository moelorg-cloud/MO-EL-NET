package com.moelorg.net

import android.app.Activity
import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.DecimalFormat
import java.util.Calendar

class MainActivity : Activity() {
    private lateinit var totalText: TextView
    private lateinit var downText: TextView
    private lateinit var upText: TextView
    private lateinit var appList: TextView
    private lateinit var permissionText: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var lastRx = TrafficStats.getTotalRxBytes()
    private var lastTx = TrafficStats.getTotalTxBytes()
    private var lastAt = System.currentTimeMillis()
    private val fmt = DecimalFormat("#,##0.00")

    private val refresh = object : Runnable {
        override fun run() {
            updateTraffic()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        updateTraffic()
        handler.removeCallbacks(refresh)
        handler.post(refresh)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(refresh)
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 26, 22, 20)
            setBackgroundColor(Color.rgb(10, 10, 13))
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)

        content.addView(label("MO.EL NET", 29, Color.WHITE, true))
        content.addView(label("مدیریت هوشمند مصرف اینترنت", 14, Color.LTGRAY, false))
        content.addView(space(22))
        val totalCard = card()
        totalCard.addView(label("مجموع مصرف از روشن شدن گوشی", 15, Color.LTGRAY, false))
        totalText = label("دریافت: --   |   ارسال: --", 20, Color.WHITE, true)
        totalCard.addView(totalText)
        content.addView(totalCard)

        content.addView(space(14))
        val speedCard = card()
        speedCard.addView(label("سرعت لحظه‌ای", 17, Color.rgb(255, 65, 75), true))
        downText = label("↓ دانلود: 0 B/s", 19, Color.WHITE, true)
        upText = label("↑ آپلود: 0 B/s", 19, Color.WHITE, true)
        speedCard.addView(downText)
        speedCard.addView(upText)
        content.addView(speedCard)

        content.addView(space(14))
        permissionText = label("", 13, Color.LTGRAY, false)
        content.addView(permissionText)
        val access = actionButton("فعال‌سازی دسترسی آمار برنامه‌ها") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        content.addView(access)
        content.addView(actionButton("نمایش نشانگر شناور سرعت") {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            } else {
                startService(Intent(this, SpeedOverlayService::class.java))
            }
        })
        content.addView(actionButton("به‌روزرسانی آمار برنامه‌ها") { updateAppUsage() })
        content.addView(space(12))
        content.addView(label("مصرف برنامه‌ها (امروز)", 18, Color.rgb(255, 65, 75), true))
        appList = label("برای مشاهده جزئیات، دسترسی آمار مصرف را فعال کنید.", 14, Color.WHITE, false)
        content.addView(appList)
        root.addView(scroll)
        setContentView(root)
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(18, 18, 18, 18)
        setBackgroundColor(Color.rgb(30, 25, 29))
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            gravity = Gravity.CENTER_VERTICAL
            if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(4, 7, 4, 7)
        }

    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, height)
    }

    private fun actionButton(text: String, action: () -> Unit) =
        Button(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(155, 25, 40))
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8 }
        }

    private fun updateTraffic() {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        val now = System.currentTimeMillis()
        val elapsed = ((now - lastAt).coerceAtLeast(1)) / 1000.0
        val down = if (rx >= 0 && lastRx >= 0) ((rx - lastRx).coerceAtLeast(0) / elapsed).toLong() else 0L
        val up = if (tx >= 0 && lastTx >= 0) ((tx - lastTx).coerceAtLeast(0) / elapsed).toLong() else 0L
        if (rx >= 0 && tx >= 0) {
            totalText.text = "دریافت: ${human(rx)}   |   ارسال: ${human(tx)}\nمجموع: ${human(rx + tx)}"
        } else {
            totalText.text = "آمار ترافیک در این دستگاه در دسترس نیست."
        }
        downText.text = "↓ دانلود: ${human(down)}/s"
        upText.text = "↑ آپلود: ${human(up)}/s"
        lastRx = rx
        lastTx = tx
        lastAt = now
    }

    private fun human(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var index = -1
        do { value /= 1024.0; index++ } while (value >= 1024 && index < units.lastIndex)
        return "${fmt.format(value)} ${units[index]}"
    }

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun refreshPermissions() {
        permissionText.text = if (hasUsageAccess()) {
            "دسترسی آمار مصرف: فعال"
        } else {
            "برای گزارش مصرف هر برنامه، دسترسی ویژه Usage Access را فعال کنید."
        }
    }

    private fun updateAppUsage() {
        if (!hasUsageAccess()) {
            appList.text = "ابتدا دسترسی آمار مصرف را از دکمه بالا فعال کنید."
            return
        }
        try {
            val manager = getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
            val start = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val end = System.currentTimeMillis()
            val usage = HashMap<Int, LongArray>()
            for (type in intArrayOf(ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE)) {
                var stats: NetworkStats? = null
                try {
                    stats = manager.querySummary(type, null, start, end)
                    val bucket = NetworkStats.Bucket()
                    while (stats.hasNextBucket()) {
                        if (stats.getNextBucket(bucket)) {
                            val uid = bucket.uid
                            val values = usage.getOrPut(uid) { longArrayOf(0, 0) }
                            values[0] += bucket.rxBytes
                            values[1] += bucket.txBytes
                        }
                    }
                } finally { stats?.close() }
            }
            val pm = packageManager
            val lines = usage.entries
                .filter { it.key >= 0 && it.value[0] + it.value[1] > 0 }
                .sortedByDescending { it.value[0] + it.value[1] }
                .take(20)
                .map { entry ->
                    val name = try {
                        val ai = pm.getApplicationInfo(getPackageForUid(entry.key) ?: "", 0)
                        pm.getApplicationLabel(ai).toString()
                    } catch (_: Exception) { "UID ${entry.key}" }
                    "$name\n  ↓ ${human(entry.value[0])}   ↑ ${human(entry.value[1])}"
                }
            appList.text = if (lines.isEmpty()) "برای امروز داده‌ای ثبت نشده است." else lines.joinToString("\n\n")
        } catch (e: Exception) {
            appList.text = "خواندن آمار برنامه‌ها ممکن نشد. مجوز Usage Access و محدودیت‌های نسخه اندروید را بررسی کنید.\n${e.localizedMessage ?: ""}"
        }
    }

    private fun getPackageForUid(uid: Int): String? {
        val packages = packageManager.getPackagesForUid(uid)
        return packages?.firstOrNull()
    }
}
