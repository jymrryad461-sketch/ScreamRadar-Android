package com.screamradar.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var radarToggleButton: Button
    private lateinit var langButton: Button
    private lateinit var overlayPermButton: Button
    private lateinit var statusText: TextView
    private lateinit var thresholdValueText: TextView
    private lateinit var meterView: ScreamMeterView
    private lateinit var testBubbleButton: Button

    private var isRadarRunning = false
    private var currentLang = "AR"
    private var currentThreshold = AudioCaptureService.DEFAULT_THRESHOLD_RMS
    private var receiverRegistered = false

    private val langLabels = mapOf(
        "AR" to "العربية (AR)",
        "EN" to "English (EN)",
        "ZH" to "中文 (ZH)",
        "KO" to "한국어 (KO)",
        "JA" to "日本語 (JA)",
        "RU" to "Русский (RU)",
        "HI" to "हिन्दी (HI)"
    )

    private val meterReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != AudioCaptureService.ACTION_METER_UPDATE) return
            val running = intent.getBooleanExtra(AudioCaptureService.EXTRA_IS_RUNNING, isRadarRunning)
            val rms = intent.getDoubleExtra(AudioCaptureService.EXTRA_RMS_LEVEL, 0.0)
            isRadarRunning = running
            meterView.updateLiveRms(rms)
            refreshRadarStatusUi()
        }
    }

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
            maxLines = 1
        }

        val headerSubtitle = TextView(this).apply {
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
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isAllCaps = false
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener {
                if (isRadarRunning) stopRadarService() else startRadarService()
            }
        }

        langButton = Button(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            isAllCaps = false
            maxLines = 1
            background = cardDrawable("#3F3F46", "#52525B", 10f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(48)
            ).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { showLanguagePickerDialog() }
        }

        overlayPermButton = Button(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            isAllCaps = false
            maxLines = 1
            background = cardDrawable("#27272A", "#3F3F46", 10f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(48)
            )
            setOnClickListener { requestOverlayPermissionIfNeeded() }
        }

        topBar.addView(radarToggleButton)
        topBar.addView(langButton)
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
            setTextColor(Color.parseColor("#F4F4F5"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            textDirection = View.TEXT_DIRECTION_LOCALE
        }

        val statusHint = TextView(this).apply {
            setTextColor(Color.parseColor("#A1A1AA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(4), 0, 0)
            textDirection = View.TEXT_DIRECTION_LOCALE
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
            orientation = LinearLayout.VERTICAL
        }

        val sensLabel = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            textDirection = View.TEXT_DIRECTION_LOCALE
        }

        thresholdValueText = TextView(this).apply {
            setTextColor(Color.parseColor("#FF3B5C"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(4), 0, dp(10))
            textDirection = View.TEXT_DIRECTION_LTR
        }

        sensHeader.addView(sensLabel)
        sensHeader.addView(thresholdValueText)

        meterView = ScreamMeterView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(116)
            )
            thresholdRms = currentThreshold
            onThresholdChanged = { value, finalRelease ->
                applyThreshold(value, notifyToast = finalRelease)
            }
        }

        sensitivityCard.addView(sensHeader)
        sensitivityCard.addView(meterView)

        testBubbleButton = Button(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            isAllCaps = false
            background = cardDrawable("#27272A", "#FF3B5C", 12f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(50)
            ).apply { topMargin = dp(14) }
            setOnClickListener { triggerTestBubble() }
        }

        root.addView(headerTitle)
        root.addView(headerSubtitle)
        root.addView(topBar)
        root.addView(statusCard)
        root.addView(sensitivityCard)
        root.addView(testBubbleButton)

        // ربط النصوص باللغة الحالية
        headerSubtitle.text = "تحكم مباشر في الرادار، اللغة، وعدّاد الصراخ"
        sensLabel.text = "عدّاد الصراخ ونقطة الاصطدام (اسحب الأيقونة)"
        statusHint.text = "قرّب الأيقونة لالتقاط الصرخات الخفيفة، أو أبعدها للصرخات القوية فقط."
        testBubbleButton.text = "اختبار الفقاعة العائمة"

        applyLanguageUiOnly(currentLang)
        updateThresholdLabel(currentThreshold)
        refreshRadarStatusUi()

        scrollView.addView(root)
        setContentView(scrollView)
        updateOverlayButtonState()
    }

    private fun showLanguagePickerDialog() {
        val codes = AudioCaptureService.SUPPORTED_LANGS
        val items = codes.map { code -> langLabels[code] ?: code }.toTypedArray()
        val currentIndex = codes.indexOf(currentLang).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle("اختر لغة التفاعلات / Language")
            .setSingleChoiceItems(items, currentIndex) { dialog, which ->
                val selectedCode = codes[which]
                applyLanguage(selectedCode)
                dialog.dismiss()
            }
            .show()
    }

    private fun applyLanguageUiOnly(lang: String) {
        val normalized = AudioCaptureService.normalizeLang(lang)
        langButton.text = "🌐 $normalized"
    }

    private fun applyLanguage(lang: String) {
        val normalized = AudioCaptureService.normalizeLang(lang)
        currentLang = normalized
        AudioCaptureService.saveLanguage(this, normalized)
        applyLanguageUiOnly(normalized)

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
            "Language: ${langLabels[normalized] ?: normalized}",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun updateThresholdLabel(value: Double) {
        val levelName = when {
            value >= 19000.0 -> "صراخ قوي جداً"
            value >= 13500.0 -> "يتجاهل الكلام العادي"
            else -> "قريب (يلتقط الخفيف)"
        }
        thresholdValueText.text = "Target: ${value.toInt()} RMS  •  $levelName"
    }

    private fun applyThreshold(value: Double, notifyToast: Boolean) {
        val clamped = value.coerceIn(
            AudioCaptureService.MIN_THRESHOLD_RMS,
            AudioCaptureService.MAX_THRESHOLD_RMS
        )
        currentThreshold = clamped
        meterView.thresholdRms = clamped
        AudioCaptureService.saveThresholdRms(this, clamped)
        updateThresholdLabel(clamped)
        refreshRadarStatusUi()

        val intent = Intent(this, AudioCaptureService::class.java).apply {
            action = AudioCaptureService.ACTION_SET_THRESHOLD
            putExtra(AudioCaptureService.EXTRA_THRESHOLD_RMS, clamped)
        }
        try {
            startService(intent)
        } catch (_: Exception) {
        }
        if (notifyToast) {
            Toast.makeText(this, "العتبة: ${clamped.toInt()}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshRadarStatusUi() {
        if (isRadarRunning) {
            radarToggleButton.text = "إيقاف الرادار"
            radarToggleButton.background = cardDrawable("#BE123C", "#FB7185", 10f)
            statusText.text = "الحالة: نشط • العتبة ${currentThreshold.toInt()}"
        } else {
            radarToggleButton.text = "تشغيل الرادار"
            radarToggleButton.background = cardDrawable("#E11D48", "#FB7185", 10f)
            statusText.text = "الحالة: متوقف • العتبة ${currentThreshold.toInt()}"
        }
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
        refreshRadarStatusUi()
    }

    private fun stopRadarService() {
        val intent = Intent(this, AudioCaptureService::class.java).apply {
            action = AudioCaptureService.ACTION_STOP
        }
        startService(intent)
        isRadarRunning = false
        meterView.updateLiveRms(0.0)
        refreshRadarStatusUi()
    }

    private fun triggerTestBubble() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            requestOverlayPermissionIfNeeded()
            return
        }
        val sample = when (currentLang) {
            "EN" -> "Test scream alert!"
            "ZH" -> "测试尖叫提醒！"
            "KO" -> "비명 알림 테스트!"
            "JA" -> "叫び声テスト！"
            "RU" -> "Тест оповещения!"
            "HI" -> "अलर्ट टेस्ट!"
            else -> "اختبار تنبيه الصراخ!"
        }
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

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            val filter = IntentFilter(AudioCaptureService.ACTION_METER_UPDATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(meterReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(meterReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    override fun onStop() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(meterReceiver)
            } catch (_: Exception) {
            }
            receiverRegistered = false
        }
        super.onStop()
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

/**
 * عدّاد صوت حي + أيقونة عتبة قابلة للسحب:
 * شريط الصوت يتمدد من اليسار لليمين، وعندما يصطدم بالأيقونة يتوهج أحمر.
 */
class ScreamMeterView(context: Context) : View(context) {

    var thresholdRms: Double = AudioCaptureService.DEFAULT_THRESHOLD_RMS
        set(value) {
            field = value.coerceIn(
                AudioCaptureService.MIN_THRESHOLD_RMS,
                AudioCaptureService.MAX_THRESHOLD_RMS
            )
            invalidate()
        }

    var onThresholdChanged: ((Double, Boolean) -> Unit)? = null

    private var liveRms: Double = 0.0
    private var isDraggingHandle = false

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#27272A")
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thresholdLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF3B5C")
        strokeWidth = 5f
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF3B5C")
    }
    private val handleBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D4D4D8")
        textSize = 32f
    }

    fun updateLiveRms(rms: Double) {
        liveRms = rms.coerceAtLeast(0.0)
        invalidate()
    }

    private fun rmsToFraction(rms: Double): Float {
        val maxVisual = 32000.0
        return (rms / maxVisual).toFloat().coerceIn(0f, 1f)
    }

    private fun fractionToThreshold(fraction: Float): Double {
        val clamped = fraction.coerceIn(0f, 1f)
        val raw = AudioCaptureService.MIN_THRESHOLD_RMS +
            clamped * (AudioCaptureService.MAX_THRESHOLD_RMS - AudioCaptureService.MIN_THRESHOLD_RMS)
        return (Math.round(raw / 500.0) * 500.0)
    }

    private fun thresholdToFraction(threshold: Double): Float {
        val range = AudioCaptureService.MAX_THRESHOLD_RMS - AudioCaptureService.MIN_THRESHOLD_RMS
        return ((threshold - AudioCaptureService.MIN_THRESHOLD_RMS) / range).toFloat().coerceIn(0f, 1f)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val pad = 42f
        val usableWidth = (width - pad * 2f).coerceAtLeast(1f)
        val fraction = ((event.x - pad) / usableWidth).coerceIn(0f, 1f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                isDraggingHandle = true
                val newThreshold = fractionToThreshold(fraction)
                thresholdRms = newThreshold
                onThresholdChanged?.invoke(newThreshold, false)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDraggingHandle) {
                    isDraggingHandle = false
                    val newThreshold = fractionToThreshold(fraction)
                    thresholdRms = newThreshold
                    onThresholdChanged?.invoke(newThreshold, true)
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pad = 42f
        val barTop = height * 0.42f
        val barBottom = height * 0.68f
        val barHeight = barBottom - barTop
        val usableWidth = (width - pad * 2f).coerceAtLeast(1f)

        val trackRect = RectF(pad, barTop, width - pad, barBottom)
        canvas.drawRoundRect(trackRect, barHeight / 2f, barHeight / 2f, trackPaint)

        val liveFraction = rmsToFraction(liveRms)
        val hitThreshold = liveRms >= thresholdRms
        barPaint.color = if (hitThreshold) Color.parseColor("#FF2A55") else Color.parseColor("#22C55E")

        val liveRight = pad + usableWidth * liveFraction
        if (liveRight > pad) {
            val fillRect = RectF(pad, barTop, liveRight, barBottom)
            canvas.drawRoundRect(fillRect, barHeight / 2f, barHeight / 2f, barPaint)
        }

        val thresholdX = pad + usableWidth * thresholdToFraction(thresholdRms)
        canvas.drawLine(thresholdX, barTop - 16f, thresholdX, barBottom + 16f, thresholdLinePaint)

        val handleRadius = 26f
        val handleY = barTop - 22f
        canvas.drawCircle(thresholdX, handleY, handleRadius, handlePaint)
        canvas.drawCircle(thresholdX, handleY, handleRadius, handleBorderPaint)

        val statusLabel = if (hitThreshold) "HIT!" else "LIVE: ${liveRms.toInt()}"
        canvas.drawText(statusLabel, pad, height * 0.94f, textPaint)
    }
}
