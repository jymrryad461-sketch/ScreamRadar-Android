package com.screamradar.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlin.math.abs

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var floatingView: View? = null
    private var messageTextView: TextView? = null
    private val hideHandler = Handler(Looper.getMainLooper())
    private var hideRunnable: Runnable? = null

    companion object {
        const val CHANNEL_ID = "screamradar_overlay_channel"
        const val NOTIFICATION_ID = 2026
        const val EXTRA_MESSAGE = "extra_message"
        const val EXTRA_LANG = "extra_lang"
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        createFloatingBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val message = intent?.getStringExtra(EXTRA_MESSAGE)
        val lang = intent?.getStringExtra(EXTRA_LANG) ?: "AR"

        if (!message.isNullOrBlank()) {
            showBubbleMessage("[$lang] $message")
        }
        return START_STICKY
    }

    private fun createFloatingBubble() {
        if (floatingView != null) return

        val bubble = TextView(this).apply {
            text = "ScreamRadar"
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(36, 20, 36, 20)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC14141C"))
                cornerRadius = 48f
                setStroke(3, Color.parseColor("#FF3B5C"))
            }
            elevation = 16f
        }

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 60
            y = 220
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        bubble.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager.updateViewLayout(bubble, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        view.performClick()
                        stopSelf()
                    }
                    true
                }
                else -> false
            }
        }

        floatingView = bubble
        messageTextView = bubble
        windowManager.addView(bubble, params)
    }

    private fun showBubbleMessage(text: String) {
        floatingView?.visibility = View.VISIBLE
        messageTextView?.text = text

        hideRunnable?.let { hideHandler.removeCallbacks(it) }
        hideRunnable = Runnable {
            messageTextView?.text = "ScreamRadar • جاهز"
        }
        hideHandler.postDelayed(hideRunnable!!, 4500)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ScreamRadar Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("ScreamRadar نشط")
            .setContentText("الرادار العائم جاهز للتفاعل مع صوتك داخل اللعبة")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        hideRunnable?.let { hideHandler.removeCallbacks(it) }
        floatingView?.let {
            windowManager.removeView(it)
        }
        floatingView = null
        messageTextView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
