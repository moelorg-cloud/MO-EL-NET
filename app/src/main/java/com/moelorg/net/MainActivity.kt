package com.moelorg.net

import android.app.Activity
import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.text.DecimalFormat
import java.util.Calendar

class MainActivity : Activity() {
    private lateinit var totalText: TextView
    private lateinit var downText: TextView
    private lateinit var upText: TextView
    private lateinit var usageContainer: LinearLayout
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
        if (hasUsageAccess()) updateAppUsage()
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
            setPadding(dp(18), dp(20), dp(18), dp(16))
            setBackgroundColor(Color.rgb(10, 10, 13))
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)

        content.addView(label("MO.EL NET", 29, Color.WHITE, true))
        content.addView(label("مدیریت هوشمند مصرف اینترنت", 14, Color.LTGRAY, false))
        content.addView(space(18))
        val totalCard = card()
        totalCard.addView(label("مجموع مصرف از روشن شدن گوشی", 15, Color.LTGRAY, false))
        totalText = label("دریافت: --   |   ارسال: --", 19, Color.WHITE, true)
        totalCard.addView(totalText)
        content.addView(totalCard)

        content.addView(space(12))
        val speedCard = card()
        speedCard.addView(label("سرعت لحظه‌ای", 17, Color.rgb(255, 65, 75), true))
        downText = label("↓ دانلود: 0 B/s", 18, Color.WHITE, true)
        upText = label("↑ آپلود: 0 B/s", 18, Color.WHITE, true)
        speedCard.addView(downText)
        speedCard.addView(upText)
        content.addView(speedCard)

        content.addView(space(12))
        permissionText = label("", 13, Color.LTGRAY, false)
        content.addView(permissionText)
        content.addView(actionButton("فعال‌سازی دسترسی آمار برنامه‌ها") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        })
        content.addView(actionButton("نمایش نشانگر سرعت کنار نوار وضعیت") {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            } else {
                startService(Intent(this, SpeedOverlayService::class.java))
            }
        })
        content.addView(actionButton("به‌روزرسانی آمار برنامه‌ها") { updateAppUsage() })
        content.addView(space(16))
        content.addView(label("مصرف برنامه‌ها (امروز)", 19, Color.rgb(255, 65, 75), true))
        content.addView(label("برنامه‌های پرمصرف در ابتدا نمایش داده می‌شوند.", 12, Color.LTGRAY, false))
        usageContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(usageContainer)
        root.addView(scroll)
        setContentView(root)
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = rounded(Color.rgb(29, 24, 29), dp(16), Color.rgb(90, 30, 42))
    }

    private fun rounded(fill: Int, radius: Int, stroke: Int = Color.TRANSPARENT) =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radius.toFloat()
            if (stroke != Color.TRANSPARENT) setStroke(dp(1), stroke)
        }

    private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            gravity = Gravity.CENTER_VERTICAL
            if (bold) setTypeface(null, Typeface.BOLD)
            setPadding(dp(3), dp(6), dp(3), dp(6))
        }

    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(height))
    }

    private fun actionButton(text: String, action: () -> Unit) =
        Button(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(155, 25, 40))
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(7) }
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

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
            usageContainer.removeAllViews()
            usageContainer.addView(label("ابتدا دسترسی آمار مصرف را از دکمه بالا فعال کنید.", 14, Color.WHITE, false))
            return
        }
        usageContainer.removeAllViews()
        try {
            val manager = getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
            val start = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val end = System.currentTimeMillis()
            val usage = HashMap<Int, LongArray>()
            for (type in intArrayOf(ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE)) {
                val stats = manager.querySummary(type, null, start, end)
                try {
                    val bucket = NetworkStats.Bucket()
                    while (stats.hasNextBucket()) {
                        if (stats.getNextBucket(bucket)) {
                            val values = usage.getOrPut(bucket.uid) { longArrayOf(0, 0) }
                            values[0] += bucket.rxBytes
                            values[1] += bucket.txBytes
                        }
                    }
                } finally {
                    stats.close()
                }
            }

            data class AppUsage(val name: String, val packageName: String, val icon: android.graphics.drawable.Drawable, val rx: Long, val tx: Long) {
                val total: Long get() = rx + tx
            }

            val apps = usage.entries.mapNotNull { entry ->
                if (entry.key < 0 || entry.value[0] + entry.value[1] <= 0) return@mapNotNull null
                val packages = packageManager.getPackagesForUid(entry.key) ?: return@mapNotNull null
                val packageName = packages.firstOrNull { pkg ->
                    try { packageManager.getApplicationInfo(pkg, 0); true } catch (_: Exception) { false }
                } ?: return@mapNotNull null
                try {
                    val info = packageManager.getApplicationInfo(packageName, 0)
                    AppUsage(
                        packageManager.getApplicationLabel(info).toString(),
                        packageName,
                        packageManager.getApplicationIcon(packageName),
                        entry.value[0],
                        entry.value[1]
                    )
                } catch (_: Exception) { null }
            }.sortedByDescending { it.total }.take(30)

            if (apps.isEmpty()) {
                usageContainer.addView(label("برای امروز داده‌ای ثبت نشده است.", 14, Color.WHITE, false))
                return
            }
            val max = apps.maxOf { it.total }.coerceAtLeast(1L)
            apps.forEachIndexed { index, app ->
                usageContainer.addView(appUsageRow(index + 1, app.name, app.icon, app.rx, app.tx, max))
            }
        } catch (e: Exception) {
            usageContainer.addView(label(
                "خواندن آمار برنامه‌ها ممکن نشد. مجوز Usage Access و محدودیت‌های نسخه اندروید را بررسی کنید.",
                14, Color.WHITE, false
            ))
        }
    }

    private fun appUsageRow(
        rank: Int,
        name: String,
        icon: android.graphics.drawable.Drawable,
        rx: Long,
        tx: Long,
        max: Long
    ): View {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = rounded(Color.rgb(27, 25, 29), dp(13), Color.rgb(65, 35, 43))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(7) }
        }
        val appIcon = ImageView(this).apply {
            setImageDrawable(icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
        }
        outer.addView(appIcon)

        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(4), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val title = TextView(this).apply {
            text = "$rank. $name"
            textSize = 14f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
        }
        details.addView(title)
        val totals = TextView(this).apply {
            text = "↓ ${human(rx)}   ↑ ${human(tx)}   |   جمع: ${human(rx + tx)}"
            textSize = 11f
            setTextColor(Color.LTGRAY)
            maxLines = 2
        }
        details.addView(totals)
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = (((rx + tx).toDouble() / max.toDouble()) * 100).toInt().coerceIn(1, 100)
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(245, 45, 65))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(65, 60, 65))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(6)
            ).apply { topMargin = dp(5) }
        }
        details.addView(progress)
        outer.addView(details)
        return outer
    }
}
