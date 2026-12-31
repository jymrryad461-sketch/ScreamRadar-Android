package com.screamradar.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

class MainActivity : Activity() {

    private lateinit var statusText: TextView

    companion object {
        private const val REQ_PERMISSIONS = 100
        private const val REQ_OVERLAY = 101
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }

        statusText = TextView(this).apply {
            textSize = 16f
            gravity = Gravity.CENTER
        }

        val startBtn = Button(this).apply {
            text = "تشغيل الرادار"
            setOnClickListener { startRadar() }
        }

        val stopBtn = Button(this).apply {
            text = "إيقاف الرادار"
            setOnClickListener { stopRadar() }
        }

        val testBtn = Button(this).apply {
            text = "اختبار الفقاعة العائمة"
            setOnClickListener { testBubble() }
        }

        root.addView(statusText)
        root.addView(startBtn)
        root.addView(stopBtn)
        root.addView(testBtn)
        setContentView(root)

        updateStatus()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun hasOverlayPermission(): Boolean =
        Settings.canDrawOverlays(this)

    private fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
    }

    private fun requestRuntimePermissions() {
        val list = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        requestPermissions(list.toTypedArray(), REQ_PERMISSIONS)
    }

    private fun requestOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivityForResult(intent, REQ_OVERLAY)
    }

    private fun startRadar() {
        if (!hasOverlayPermission()) {
            requestOverlayPermission()
            return
        }
        if (!hasAudioPermission() || !hasNotificationPermission()) {
            requestRuntimePermissions()
            return
        }
        ContextCompat.startForegroundService(
            this,
            Intent(this, AudioCaptureService::class.java)
        )
        updateStatus()
    }

    private fun stopRadar() {
        stopService(Intent(this, AudioCaptureService::class.java))
        stopService(Intent(this, OverlayService::class.java))
        updateStatus()
    }

    private fun testBubble() {
        if (!hasOverlayPermission()) {
            requestOverlayPermission()
            return
        }
        val intent = Intent(this, OverlayService::class.java)
            .putExtra(OverlayService.EXTRA_MESSAGE, "اختبار: الفقاعة تعمل")
            .putExtra(OverlayService.EXTRA_LANG, "AR")
        ContextCompat.startForegroundService(this, intent)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_PERMISSIONS &&
            grantResults.isNotEmpty() &&
            grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        ) {
            startRadar()
        } else {
            updateStatus()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_OVERLAY) {
            updateStatus()
        }
    }

    private fun updateStatus() {
        statusText.text = when {
            !hasOverlayPermission() -> "يلزم السماح بالظهور فوق التطبيقات الأخرى"
            !hasAudioPermission() || !hasNotificationPermission() -> "يلزم السماح بالميكروفون والإشعارات"
            else -> "ScreamRadar جاهز"
        }
    }
}
