package com.moelorg.net

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import java.text.DecimalFormat

class SpeedOverlayService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var rx = 0L
    private var tx = 0L
    private var stamp = 0L
    private var pill: LinearLayout? = null
    private var downLabel: TextView? = null
    private var upLabel: TextView? = null
    private var window: WindowManager? = null
    private val fmt = DecimalFormat("#,##0.0")

    private val ticker = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            val newRx = android.net.TrafficStats.getTotalRxBytes()
            val newTx = android.net.TrafficStats.getTotalTxBytes()
            val seconds = ((now - stamp).coerceAtLeast(1)) / 1000.0
            val down = if (rx >= 0 && newRx >= rx) ((newRx - rx) / seconds).toLong() else 0L
            val up = if (tx >= 0 && newTx >= tx) ((newTx - tx) / seconds).toLong() else 0L
            rx = newRx
            tx = newTx
            stamp = now
            downLabel?.text = "↓ ${rate(down)}"
            upLabel?.text = "↑ ${rate(up)}"
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(41, notification())
        if (Settings.canDrawOverlays(this)) addOverlay()
        rx = android.net.TrafficStats.getTotalRxBytes()
        tx = android.net.TrafficStats.getTotalTxBytes()
        stamp = System.currentTimeMillis()
        handler.post(ticker)
    }

    private fun addOverlay() {
        window = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        downLabel = TextView(this).apply {
            text = "↓ 0 B/s"
            textSize = 9f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.rgb(255, 92, 105))
            setPadding(dp(5), dp(3), dp(3), dp(3))
            maxLines = 1
        }
        upLabel = TextView(this).apply {
            text = "↑ 0 B/s"
            textSize = 9f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.rgb(90, 190, 255))
            setPadding(dp(3), dp(3), dp(5), dp(3))
            maxLines = 1
        }

        pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(1), dp(2), dp(1))
            background = GradientDrawable().apply {
                setColor(Color.argb(238, 9, 10, 15))
                cornerRadius = dp(13).toFloat()
                setStroke(dp(1), Color.rgb(220, 32, 53))
            }
            addView(downLabel)
            addView(upLabel)
        }

        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                   else WindowManager.LayoutParams.TYPE_PHONE

        // Pin the compact meter to the top edge, beside the status-bar clock.
        // Do not use NO_LIMITS: on several Samsung builds it shifts the overlay
        // into the middle of the display after a configuration/inset change.
        val isRtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val edgeGravity = if (isRtl) Gravity.RIGHT else Gravity.LEFT

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            // Persian/RTL: clock edge is right; English/LTR: clock edge is left.
            gravity = Gravity.TOP or edgeGravity
            x = dp(72)
            y = 0
        }

        try {
            window?.addView(pill, params)
        } catch (_: Exception) {
            pill = null
            downLabel = null
            upLabel = null
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rate(value: Long): String {
        if (value < 1024) return "$value B/s"
        val kb = value / 1024.0
        return if (kb < 1024) "${fmt.format(kb)} KB/s" else "${fmt.format(kb / 1024)} MB/s"
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("moel_net_speed", "MO.EL NET speed", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "moel_net_speed")
                      else @Suppress("DEPRECATION") Notification.Builder(this)
        return builder.setContentTitle("MO.EL NET")
            .setContentText("نمایشگر کوچک سرعت کنار ساعت فعال است")
            .setSmallIcon(R.drawable.ic_stat_moel_net)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        try { if (pill != null) window?.removeView(pill) } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
