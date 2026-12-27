package com.screamradar.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var radarToggleButton: Button
    private lateinit var langToggleButton: Button
    private lateinit var overlayPermButton: Button
    private lateinit var statusText: TextView
    private lateinit var thresholdValueText: TextView
    private lateinit var sensitivitySeekBar: SeekBar

    private var isRadarRunning = false
    private var currentLang = "AR"
    private var currentThreshold = AudioCaptureService.DEFAULT_THRESHOLD_RMS

    private val minThreshold = 7000
    private val maxThreshold = 28000
    private val stepThreshold = 500

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        currentLang = AudioCaptureService.getSavedLanguage(this)
        currentThreshold = AudioCaptureService.getSavedThresholdRms(this)
        requestRequiredPermissionsIfNeeded()

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F0F14"))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(24))
        }

        val headerTitle = TextView(this).apply {
            text = "ScreamRadar"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        }

        val headerSubtitle = TextView(this).apply {
            text = "تحكم مباشر في الرادار، اللغة، وحساسية الصراخ"
            setTextColor(Color.parseColor("#A1A1AA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(4), 0, dp(16))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = cardDrawable("#18181B", "#27272A", 14f)
        }

        radarToggleButton = Button(this).apply {
            text = "تشغيل الرادار"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            background = cardDrawable("#E11D48", "#FB7185", 10f)
            setOnClickListener {
                if (isRadarRunning) stopRadarService() else startRadarService()
            }
        }

        langToggleButton = Button(this).apply {
            text = currentLang
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isAllCaps = false
            background = cardDrawable("#3F3F46", "#52525B", 10f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
            setOnClickListener {
                applyLanguage(if (currentLang == "AR") "EN" else "AR")
            }
        }

        overlayPermButton = Button(this).apply {
            text = "إذن الظهور"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isAllCaps = false
            background = cardDrawable("#27272A", "#3F3F46", 10f)
            setOnClickListener { requestOverlayPermissionIfNeeded() }
        }

        topBar.addView(radarToggleButton)
        topBar.addView(langToggleButton)
        topBar.addView(overlayPermButton)

        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = cardDrawable("#16161D", "#2E2E3A", 14f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }

        statusText = TextView(this).apply {
            text = "الحالة: متوقف"
            setTextColor(Color.parseColor("#F4F4F5"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        }

        val statusHint = TextView(this).apply {
            text = "الفقاعة تظهر فقط عند تجاوز عتبة الصراخ المحددة أدناه."
            setTextColor(Color.parseColor("#A1A1AA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(4), 0, 0)
        }

        statusCard.addView(statusText)
        statusCard.addView(statusHint)

        val sensitivityCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = cardDrawable("#16161D", "#2E2E3A", 14f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }

        val sensHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val sensLabel = TextView(this).apply {
            text = "حساسية الصوت (عتبة الصراخ)"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        thresholdValueText = TextView(this).apply {
            setTextColor(Color.parseColor("#FF3B5C"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }

        sensHeader.addView(sensLabel)
        sensHeader.addView(thresholdValueText)

        val totalSteps = (maxThreshold - minThreshold) / stepThreshold
        sensitivitySeekBar = SeekBar(this).apply {
            max = totalSteps
            progress = thresholdToProgress(currentThreshold)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = progressToThreshold(progress)
                    updateThresholdLabel(value)
                    if (fromUser) {
                        applyThreshold(value, notifyToast = false)
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    val value = progressToThreshold(seekBar?.progress ?: 0)
                    applyThreshold(value, notifyToast = true)
                }
            })
        }

        val presetsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }

        fun addPresetButton(label: String, rmsValue: Double) {
            val btn = Button(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                isAllCaps = false
                background = cardDrawable("#27272A", "#3F3F46", 8f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(4)
                }
                setOnClickListener {
                    sensitivitySeekBar.progress = thresholdToProgress(rmsValue)
                    applyThreshold(rmsValue, notifyToast = true)
                }
            }
            presetsRow.addView(btn)
        }

        addPresetButton("صراخ قوي", 18000.0)
        addPresetButton("متوازن (موصى)", 14000.0)
        addPresetButton("أعلى حساسية", 10000.0)

        sensitivityCard.addView(sensHeader)
        sensitivityCard.addView(sensitivitySeekBar)
        sensitivityCard.addView(presetsRow)

        val testBubbleButton = Button(this).apply {
            text = "اختبار الفقاعة العائمة"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            isAllCaps = false
            background = cardDrawable("#27272A", "#FF3B5C", 12f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
            setOnClickListener { triggerTestBubble() }
        }

        updateThresholdLabel(currentThreshold)

        root.addView(headerTitle)
        root.addView(headerSubtitle)
        root.addView(topBar)
        root.addView(statusCard)
        root.addView(sensitivityCard)
        root.addView(testBubbleButton)

        scrollView.addView(root)
        setContentView(scrollView)
        updateOverlayButtonState()
    }

    private fun thresholdToProgress(value: Double): Int =
        ((value.toInt().coerceIn(minThreshold, maxThreshold) - minThreshold) / stepThreshold)

    private fun progressToThreshold(progress: Int): Double =
        (minThreshold + progress * stepThreshold).toDouble()

    private fun updateThresholdLabel(value: Double) {
        val levelName = when {
            value >= 18000.0 -> "صراخ قوي جداً"
            value >= 13000.0 -> "عالي (يتجاهل الكلام)"
            else -> "متوسط"
        }
        thresholdValueText.text = "${value.toInt()} • $levelName"
    }

    private fun applyThreshold(value: Double, notifyToast: Boolean) {
        currentThreshold = value
        AudioCaptureService.saveThresholdRms(this, value)
        if (isRadarRunning) {
            statusText.text = "الحالة: الرادار نشط (عتبة ${currentThreshold.toInt()})"
        }
        val intent = Intent(this, AudioCaptureService::class.java).apply {
            action = AudioCaptureService.ACTION_SET_THRESHOLD
            putExtra(AudioCaptureService.EXTRA_THRESHOLD_RMS, value)
        }
        try {
            startService(intent)
        } catch (_: Exception) {
        }
        if (notifyToast) {
            Toast.makeText(this, "تم ضبط عتبة الصراخ: ${value.toInt()}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun applyLanguage(lang: String) {
        val normalized = if (lang.equals("EN", ignoreCase = true)) "EN" else "AR"
        currentLang = normalized
        AudioCaptureService.saveLanguage(this, normalized)
        langToggleButton.text = normalized

        val intent = Intent(this, AudioCaptureService::class.java).apply {
            action = AudioCaptureService.ACTION_SET_LANG
            putExtra(OverlayService.EXTRA_LANG, normalized)
        }
        try {
            startService(intent)
        } catch (_: Exception) {
        }

        Toast.makeText(
            this,
            if (normalized == "EN") "Language set to English" else "تم ضبط اللغة على العربية",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun startRadarService() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestRequiredPermissionsIfNeeded()
            Toast.makeText(this, "يرجى السماح بصلاحية الميكروفون أولاً", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            requestOverlayPermissionIfNeeded()
            Toast.makeText(this, "يرجى تفعيل إذن الظهور فوق التطبيقات", Toast.LENGTH_SHORT).show()
            return
        }

        val intent = Intent(this, AudioCaptureService::class.java).apply {
            putExtra(OverlayService.EXTRA_LANG, currentLang)
            putExtra(AudioCaptureService.EXTRA_THRESHOLD_RMS, currentThreshold)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        isRadarRunning = true
        radarToggleButton.text = "إيقاف الرادار"
        statusText.text = "الحالة: الرادار نشط (عتبة ${currentThreshold.toInt()})"
        Toast.makeText(this, "تم تشغيل خدمة التقاط الصوت", Toast.LENGTH_SHORT).show()
    }

    private fun stopRadarService() {
        val intent = Intent(this, AudioCaptureService::class.java).apply {
            action = AudioCaptureService.ACTION_STOP
        }
        startService(intent)
        isRadarRunning = false
        radarToggleButton.text = "تشغيل الرادار"
        statusText.text = "الحالة: متوقف"
        Toast.makeText(this, "تم إيقاف خدمة التقاط الصوت", Toast.LENGTH_SHORT).show()
    }

    private fun triggerTestBubble() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            requestOverlayPermissionIfNeeded()
            return
        }
        val sample = if (currentLang == "EN") "Test scream alert!" else "اختبار تنبيه الصراخ!"
        val intent = Intent(this, OverlayService::class.java).apply {
            putExtra(OverlayService.EXTRA_MESSAGE, sample)
            putExtra(OverlayService.EXTRA_LANG, currentLang)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun requestOverlayPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        } else {
            Toast.makeText(this, "إذن الظهور العائم مفعّل", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateOverlayButtonState() {
        val enabled = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
        overlayPermButton.text = if (enabled) "الظهور مفعّل" else "إذن الظهور"
    }

    private fun requestRequiredPermissionsIfNeeded() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), 101)
        }
    }

    override fun onResume() {
        super.onResume()
        updateOverlayButtonState()
    }

    private fun cardDrawable(bgHex: String, strokeHex: String, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(radiusDp.toInt()).toFloat()
            setStroke(dp(1), Color.parseColor(strokeHex))
        }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
