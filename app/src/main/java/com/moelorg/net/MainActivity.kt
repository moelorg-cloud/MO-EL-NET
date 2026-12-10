package com.moelorg.net

import android.app.Activity
import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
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
    private lateinit var appUsageContainer: LinearLayout
    private lateinit var permissionText: TextView
    private lateinit var meterButton: Button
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
        syncSpeedMeter()
        updateTraffic()
        updateAppUsage()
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
            setPadding(dp(16), dp(18), dp(16), dp(16))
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
        totalText = label("دریافت: --   |   ارسال: --", 20, Color.WHITE, true)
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
        meterButton = actionButton("نمایشگر کنار ساعت: خاموش") {
            toggleSpeedMeter()
        }
        content.addView(meterButton)
        content.addView(actionButton("به‌روزرسانی آمار برنامه‌ها") { updateAppUsage() })
        content.addView(space(12))
        content.addView(label("گزارش مصرف برنامه‌ها · امروز", 19, Color.rgb(255, 65, 75), true))
        content.addView(label("آیکون واقعی برنامه، نام، حجم دانلود و آپلود و نمودار مقایسه‌ای مصرف", 12, Color.LTGRAY, false))
        appUsageContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(appUsageContainer)
        root.addView(scroll)
        setContentView(root)
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        setBackgroundColor(Color.rgb(30, 25, 29))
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
            ).apply { topMargin = dp(6) }
        }

    private fun toggleSpeedMeter() {
        val prefs = getSharedPreferences("moel_net_settings", Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean("speed_meter_enabled", false)
        if (enabled && !Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            return
        } else if (enabled) {
            prefs.edit().putBoolean("speed_meter_enabled", false).apply()
            stopService(Intent(this, SpeedOverlayService::class.java))
        } else {
            prefs.edit().putBoolean("speed_meter_enabled", true).apply()
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            } else {
                startSpeedMeterService()
            }
        }
        syncSpeedMeter()
    }

    private fun syncSpeedMeter() {
        if (!::meterButton.isInitialized) return
        val enabled = getSharedPreferences("moel_net_settings", Context.MODE_PRIVATE)
            .getBoolean("speed_meter_enabled", false)
        if (enabled && Settings.canDrawOverlays(this)) {
            startSpeedMeterService()
            meterButton.text = "نمایشگر کنار ساعت: روشن  ·  خاموش کردن"
            meterButton.setBackgroundColor(Color.rgb(35, 125, 75))
        } else if (enabled) {
            meterButton.text = "نمایشگر روشن است · برای دسترسی لمس کنید"
            meterButton.setBackgroundColor(Color.rgb(155, 25, 40))
        } else {
            meterButton.text = "نمایشگر کنار ساعت: خاموش  ·  روشن کردن"
            meterButton.setBackgroundColor(Color.rgb(155, 25, 40))
        }
    }

    private fun startSpeedMeterService() {
        val serviceIntent = Intent(this, SpeedOverlayService::class.java)
        if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent)
        else startService(serviceIntent)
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
        if (!::appUsageContainer.isInitialized) return
        appUsageContainer.removeAllViews()
        if (!hasUsageAccess()) {
            appUsageContainer.addView(label("ابتدا دسترسی آمار مصرف را از دکمه بالا فعال کنید.", 14, Color.WHITE, false))
            return
        }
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

            val pm = packageManager
            val rows = usage.entries
                .filter { it.key >= 0 && it.value[0] + it.value[1] > 0 }
                .mapNotNull { entry ->
                    val pkg = pm.getPackagesForUid(entry.key)?.firstOrNull()
                    val info = try {
                        if (pkg != null) pm.getApplicationInfo(pkg, 0) else null
                    } catch (_: Exception) { null }
                    if (info == null) null else {
                        val name = pm.getApplicationLabel(info).toString()
                        val icon = try { pm.getApplicationIcon(info) } catch (_: Exception) {
                            pm.defaultActivityIcon
                        }
                        Triple(name, icon, entry.value)
                    }
                }
                .sortedByDescending { it.third[0] + it.third[1] }
                .take(40)

            if (rows.isEmpty()) {
                appUsageContainer.addView(label("برای امروز داده‌ای ثبت نشده است.", 14, Color.WHITE, false))
                return
            }

            val maxTotal = rows.maxOf { it.third[0] + it.third[1] }.coerceAtLeast(1L)
            rows.forEach { row ->
                val total = row.third[0] + row.third[1]
                addAppUsageCard(row.first, row.second, row.third[0], row.third[1], total, maxTotal)
            }
        } catch (e: Exception) {
            appUsageContainer.addView(label(
                "خواندن آمار برنامه‌ها ممکن نشد. مجوز Usage Access و محدودیت‌های نسخه اندروید را بررسی کنید.\n${e.localizedMessage ?: ""}",
                13, Color.WHITE, false
            ))
        }
    }

    private fun addAppUsageCard(
        appName: String,
        appIcon: Drawable,
        downloaded: Long,
        uploaded: Long,
        total: Long,
        maxTotal: Long
    ) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            setBackgroundColor(Color.rgb(25, 24, 30))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(7) }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val icon = ImageView(this).apply {
            setImageDrawable(appIcon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(2), dp(2), dp(2), dp(2))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(43, 40, 48))
                cornerRadius = dp(11).toFloat()
                setStroke(dp(1), Color.rgb(83, 72, 82))
            }
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(11) }
        }
        header.addView(icon)
        val titleBlock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleBlock.addView(label(appName, 15, Color.WHITE, true))
        titleBlock.addView(label("کل مصرف: ${human(total)}  ·  دانلود ${human(downloaded)}  ·  آپلود ${human(uploaded)}", 11, Color.rgb(225, 215, 222), false))
        header.addView(titleBlock)
        panel.addView(header)

        addUsageBar(panel, "دانلود  ${human(downloaded)}", downloaded, maxTotal, Color.rgb(255, 65, 75))
        addUsageBar(panel, "آپلود  ${human(uploaded)}", uploaded, maxTotal, Color.rgb(65, 165, 255))
        val share = (total.toDouble() * 100.0 / maxTotal).coerceIn(0.0, 100.0)
        panel.addView(label("سهم از پرمصرف‌ترین برنامه: ${fmt.format(share)}٪", 10, Color.LTGRAY, false))
        appUsageContainer.addView(panel)
    }

    private fun addUsageBar(parent: LinearLayout, caption: String, value: Long, maxValue: Long, color: Int) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(3), 0, dp(1))
        }
        val text = TextView(this).apply {
            this.text = caption
            textSize = 10f
            setTextColor(Color.LTGRAY)
            layoutParams = LinearLayout.LayoutParams(dp(124), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = ((value.toDouble() / maxValue.coerceAtLeast(1) * 100).toInt()).coerceIn(0, 100)
            progressTintList = ColorStateList.valueOf(color)
            progressBackgroundTintList = ColorStateList.valueOf(Color.rgb(65, 62, 68))
            layoutParams = LinearLayout.LayoutParams(0, dp(9), 1f)
        }
        row.addView(text)
        row.addView(bar)
        parent.addView(row)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
