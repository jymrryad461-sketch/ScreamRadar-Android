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

    private lateinit var scrollView: ScrollView
    private lateinit var radarToggleButton: Button
    private lateinit var langButton: Button
    private lateinit var overlayPermButton: Button
    private lateinit var headerSubtitle: TextView
    private lateinit var statusText: TextView
    private lateinit var statusHint: TextView
    private lateinit var sensLabel: TextView
    private lateinit var thresholdValueText: TextView
    private lateinit var meterView: ScreamMeterView
    private lateinit var testBubbleButton: Button

    private var isRadarRunning = false
    private var currentLang = "AR"
    private var currentThreshold = AudioCaptureService.DEFAULT_THRESHOLD_RMS
    private var receiverRegistered = false

    private data class UiStrings(
        val subtitle: String,
        val startRadar: String,
        val stopRadar: String,
        val overlayEnabled: String,
        val overlayNeedPerm: String,
        val statusActive: String,
        val statusStopped: String,
        val statusHint: String,
        val meterLabel: String,
        val targetPrefix: String,
        val levelVeryHigh: String,
        val levelBalanced: String,
        val levelSensitive: String,
        val testBubble: String,
        val pickerTitle: String,
        val toastMicPerm: String,
        val toastOverlayPerm: String,
        val toastOverlayEnabled: String,
        val toastLangSet: String,
        val toastThresholdSet: String,
        val sampleAlert: String,
        val meterLive: String,
        val meterHit: String
    )

    private val stringsByLang = mapOf(
        "AR" to UiStrings(
            subtitle = "تحكم مباشر في الرادار، اللغة، وعدّاد الصراخ",
            startRadar = "تشغيل الرادار",
            stopRadar = "إيقاف الرادار",
            overlayEnabled = "الظهور مفعّل",
            overlayNeedPerm = "إذن الظهور",
            statusActive = "الحالة: نشط • العتبة %d",
            statusStopped = "الحالة: متوقف • العتبة %d",
            statusHint = "قرّب الأيقونة لالتقاط الصرخات الخفيفة، أو أبعدها للصرخات القوية فقط.",
            meterLabel = "عدّاد الصراخ ونقطة الاصطدام (اسحب الأيقونة)",
            targetPrefix = "العتبة",
            levelVeryHigh = "صراخ قوي جداً",
            levelBalanced = "يتجاهل الكلام العادي",
            levelSensitive = "قريب (يلتقط الخفيف)",
            testBubble = "اختبار الفقاعة العائمة",
            pickerTitle = "اختر لغة التطبيق والتفاعلات",
            toastMicPerm = "يرجى السماح بصلاحية الميكروفون أولاً",
            toastOverlayPerm = "يرجى تفعيل إذن الظهور فوق التطبيقات",
            toastOverlayEnabled = "إذن الظهور العائم مفعّل",
            toastLangSet = "اللغة: %s",
            toastThresholdSet = "العتبة: %d",
            sampleAlert = "اختبار تنبيه الصراخ!",
            meterLive = "مباشر",
            meterHit = "اصطدام!"
        ),
        "EN" to UiStrings(
            subtitle = "Direct control for radar, language, and scream meter",
            startRadar = "Start Radar",
            stopRadar = "Stop Radar",
            overlayEnabled = "Overlay ON",
            overlayNeedPerm = "Overlay Perm",
            statusActive = "Status: Active • Threshold %d",
            statusStopped = "Status: Stopped • Threshold %d",
            statusHint = "Drag the icon closer for soft screams, or farther for loud screams only.",
            meterLabel = "Scream Meter & Hit Point (Drag icon)",
            targetPrefix = "Target",
            levelVeryHigh = "Very loud scream",
            levelBalanced = "Ignores normal speech",
            levelSensitive = "Close (soft screams)",
            testBubble = "Test Floating Bubble",
            pickerTitle = "Select App & Reaction Language",
            toastMicPerm = "Please allow microphone permission first",
            toastOverlayPerm = "Please enable display over other apps",
            toastOverlayEnabled = "Overlay permission is enabled",
            toastLangSet = "Language: %s",
            toastThresholdSet = "Threshold: %d",
            sampleAlert = "Test scream alert!",
            meterLive = "LIVE",
            meterHit = "HIT!"
        ),
        "ZH" to UiStrings(
            subtitle = "直接控制雷达、语言与尖叫计量器",
            startRadar = "启动雷达",
            stopRadar = "停止雷达",
            overlayEnabled = "悬浮窗已开",
            overlayNeedPerm = "悬浮窗权限",
            statusActive = "状态：运行中 • 阈值 %d",
            statusStopped = "状态：已停止 • 阈值 %d",
            statusHint = "靠近图标可捕捉轻声尖叫，拉远则仅在强烈尖叫时触发。",
            meterLabel = "尖叫计量器与触发点（拖动图标）",
            targetPrefix = "阈值",
            levelVeryHigh = "极强尖叫",
            levelBalanced = "忽略普通说话",
            levelSensitive = "灵敏（轻声触发）",
            testBubble = "测试悬浮气泡",
            pickerTitle = "选择应用与反馈语言",
            toastMicPerm = "请先授予麦克风权限",
            toastOverlayPerm = "请开启悬浮窗权限",
            toastOverlayEnabled = "悬浮窗权限已启用",
            toastLangSet = "语言：%s",
            toastThresholdSet = "阈值：%d",
            sampleAlert = "测试尖叫提醒！",
            meterLive = "实时",
            meterHit = "触发！"
        ),
        "KO" to UiStrings(
            subtitle = "레이더, 언어, 비명 미터를 직접 제어",
            startRadar = "레이더 시작",
            stopRadar = "레이더 중지",
            overlayEnabled = "오버레이 켜짐",
            overlayNeedPerm = "오버레이 권한",
            statusActive = "상태: 활성 • 임계값 %d",
            statusStopped = "상태: 중지됨 • 임계값 %d",
            statusHint = "아이콘을 가까이 두면 약한 비명도 감지하고, 멀리 두면 큰 비명만 반응합니다.",
            meterLabel = "비명 미터 및 충돌 지점 (아이콘 드래그)",
            targetPrefix = "임계값",
            levelVeryHigh = "매우 큰 비명",
            levelBalanced = "일반 대화 무시",
            levelSensitive = "민감 (약한 비명)",
            testBubble = "플로팅 버블 테스트",
            pickerTitle = "앱 및 반응 언어 선택",
            toastMicPerm = "먼저 마이크 권한을 허용해 주세요",
            toastOverlayPerm = "다른 앱 위에 표시 권한을 켜 주세요",
            toastOverlayEnabled = "오버레이 권한이 활성화됨",
            toastLangSet = "언어: %s",
            toastThresholdSet = "임계값: %d",
            sampleAlert = "비명 알림 테스트!",
            meterLive = "실시간",
            meterHit = "감지!"
        ),
        "JA" to UiStrings(
            subtitle = "レーダー・言語・叫び声メーターを直接操作",
            startRadar = "レーダー開始",
            stopRadar = "レーダー停止",
            overlayEnabled = "表示オン",
            overlayNeedPerm = "表示権限",
            statusActive = "状態：稼働中 • しきい値 %d",
            statusStopped = "状態：停止中 • しきい値 %d",
            statusHint = "アイコンを近づけると弱い叫びにも反応し、離すと強い叫びのみ反応します。",
            meterLabel = "叫び声メーターと判定点（アイコンをドラッグ）",
            targetPrefix = "しきい値",
            levelVeryHigh = "かなり強い叫び",
            levelBalanced = "通常の会話は無視",
            levelSensitive = "高感度（弱めも反応）",
            testBubble = "フローティング通知テスト",
            pickerTitle = "アプリと反応の言語を選択",
            toastMicPerm = "先にマイク権限を許可してください",
            toastOverlayPerm = "他のアプリの上に表示を許可してください",
            toastOverlayEnabled = "オーバーレイ権限は有効です",
            toastLangSet = "言語：%s",
            toastThresholdSet = "しきい値：%d",
            sampleAlert = "叫び声テスト！",
            meterLive = "ライブ",
            meterHit = "反応！"
        ),
        "RU" to UiStrings(
            subtitle = "Прямое управление радаром, языком и шкалой",
            startRadar = "Запуск радара",
            stopRadar = "Стоп радар",
            overlayEnabled = "Поверх ВКЛ",
            overlayNeedPerm = "Разрешение",
            statusActive = "Статус: Активен • Порог %d",
            statusStopped = "Статус: Остановлен • Порог %d",
            statusHint = "Приблизьте значок для слабых криков или отодвиньте для сильных.",
            meterLabel = "Шкала крика и точка срабатывания",
            targetPrefix = "Порог",
            levelVeryHigh = "Очень громкий крик",
            levelBalanced = "Игнорирует речь",
            levelSensitive = "Близко (тихие крики)",
            testBubble = "Тест пузыря",
            pickerTitle = "Выберите язык приложения и реакций",
            toastMicPerm = "Сначала разрешите доступ к микрофону",
            toastOverlayPerm = "Включите показ поверх других окон",
            toastOverlayEnabled = "Разрешение наложения включено",
            toastLangSet = "Язык: %s",
            toastThresholdSet = "Порог: %d",
            sampleAlert = "Тест оповещения!",
            meterLive = "LIVE",
            meterHit = "HIT!"
        ),
        "HI" to UiStrings(
            subtitle = "रडार, भाषा और चीख मीटर का सीधा नियंत्रण",
            startRadar = "रडार शुरू करें",
            stopRadar = "रडार रोकें",
            overlayEnabled = "ओवरले चालू",
            overlayNeedPerm = "ओवरले अनुमति",
            statusActive = "स्थिति: सक्रिय • सीमा %d",
            statusStopped = "स्थिति: बंद • सीमा %d",
            statusHint = "हल्की चीख के लिए आइकन पास लाएं, तेज़ चीख के लिए दूर रखें।",
            meterLabel = "चीख मीटर और हिट पॉइंट (आइकन खींचें)",
            targetPrefix = "सीमा",
            levelVeryHigh = "बहुत तेज़ चीख",
            levelBalanced = "सामान्य बात अनदेखी",
            levelSensitive = "संवेदनशील (हल्की चीख)",
            testBubble = "फ़्लोटिंग बबल टेस्ट",
            pickerTitle = "ऐप और प्रतिक्रिया भाषा चुनें",
            toastMicPerm = "कृपया पहले माइक्रोफ़ोन की अनुमति दें",
            toastOverlayPerm = "कृपया अन्य ऐप्स के ऊपर दिखाने की अनुमति दें",
            toastOverlayEnabled = "ओवरले अनुमति सक्षम है",
            toastLangSet = "भाषा: %s",
            toastThresholdSet = "सीमा: %d",
            sampleAlert = "अलर्ट टेस्ट!",
            meterLive = "लाइव",
            meterHit = "हिट!"
        )
    )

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

    private fun strings(): UiStrings = stringsByLang[currentLang] ?: stringsByLang.getValue("AR")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        currentLang = AudioCaptureService.getSavedLanguage(this)
        currentThreshold = AudioCaptureService.getSavedThresholdRms(this)
        requestRequiredPermissionsIfNeeded()

        scrollView = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F0F14"))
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

        headerSubtitle = TextView(this).apply {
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
        }

        statusHint = TextView(this).apply {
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
            orientation = LinearLayout.VERTICAL
        }

        sensLabel = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        }

        thresholdValueText = TextView(this).apply {
            setTextColor(Color.parseColor("#FF3B5C"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(4), 0, dp(10))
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

        scrollView.addView(root)
        setContentView(scrollView)

        applyLocalizedUi()
        updateOverlayButtonState()
    }

    private fun showLanguagePickerDialog() {
        val codes = AudioCaptureService.SUPPORTED_LANGS
        val items = codes.map { code -> langLabels[code] ?: code }.toTypedArray()
        val currentIndex = codes.indexOf(currentLang).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(strings().pickerTitle)
            .setSingleChoiceItems(items, currentIndex) { dialog, which ->
                val selectedCode = codes[which]
                applyLanguage(selectedCode)
                dialog.dismiss()
            }
            .show()
    }

    private fun applyLocalizedUi() {
        val s = strings()
        val isRtl = currentLang == "AR"
        val dir = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        scrollView.layoutDirection = dir
        headerSubtitle.text = s.subtitle
        statusHint.text = s.statusHint
        sensLabel.text = s.meterLabel
        testBubbleButton.text = s.testBubble
        langButton.text = "🌐 $currentLang"

        meterView.liveLabel = s.meterLive
        meterView.hitLabel = s.meterHit
        meterView.invalidate()

        updateThresholdLabel(currentThreshold)
        refreshRadarStatusUi()
        updateOverlayButtonState()
    }

    private fun applyLanguage(lang: String) {
        val normalized = AudioCaptureService.normalizeLang(lang)
        currentLang = normalized
        AudioCaptureService.saveLanguage(this, normalized)
        applyLocalizedUi()

        val intent = Intent(this, AudioCaptureService::class.java).apply {
            action = AudioCaptureService.ACTION_SET_LANG
            putExtra(OverlayService.EXTRA_LANG, normalized)
        }
        try {
            startService(intent)
        } catch (_: Exception) {
        }

        val label = langLabels[normalized] ?: normalized
        Toast.makeText(this, String.format(strings().toastLangSet, label), Toast.LENGTH_SHORT).show()
    }

    private fun updateThresholdLabel(value: Double) {
        val s = strings()
        val levelName = when {
            value >= 16000.0 -> s.levelVeryHigh
            value >= 6500.0 -> s.levelBalanced
            else -> s.levelSensitive
        }
        thresholdValueText.text = "${s.targetPrefix}: ${value.toInt()} RMS  •  $levelName"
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
            Toast.makeText(
                this,
                String.format(strings().toastThresholdSet, clamped.toInt()),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun refreshRadarStatusUi() {
        val s = strings()
        val thresholdInt = currentThreshold.toInt()
        if (isRadarRunning) {
            radarToggleButton.text = s.stopRadar
            radarToggleButton.background = cardDrawable("#BE123C", "#FB7185", 10f)
            statusText.text = String.format(s.statusActive, thresholdInt)
        } else {
            radarToggleButton.text = s.startRadar
            radarToggleButton.background = cardDrawable("#E11D48", "#FB7185", 10f)
            statusText.text = String.format(s.statusStopped, thresholdInt)
        }
    }

    private fun startRadarService() {
        val s = strings()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestRequiredPermissionsIfNeeded()
            Toast.makeText(this, s.toastMicPerm, Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            requestOverlayPermissionIfNeeded()
            Toast.makeText(this, s.toastOverlayPerm, Toast.LENGTH_SHORT).show()
            return
        }

        val audioIntent = Intent(this, AudioCaptureService::class.java).apply {
            putExtra(OverlayService.EXTRA_LANG, currentLang)
            putExtra(AudioCaptureService.EXTRA_THRESHOLD_RMS, currentThreshold)
        }
        val overlayIntent = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_SHOW_BUBBLE
            putExtra(OverlayService.EXTRA_LANG, currentLang)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(audioIntent)
            startForegroundService(overlayIntent)
        } else {
            startService(audioIntent)
            startService(overlayIntent)
        }
        isRadarRunning = true
        refreshRadarStatusUi()
    }

    private fun stopRadarService() {
        val audioIntent = Intent(this, AudioCaptureService::class.java).apply {
            action = AudioCaptureService.ACTION_STOP
        }
        val overlayIntent = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_HIDE_BUBBLE
        }
        startService(audioIntent)
        startService(overlayIntent)
        isRadarRunning = false
        meterView.updateLiveRms(0.0)
        refreshRadarStatusUi()
    }

    private fun triggerTestBubble() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            requestOverlayPermissionIfNeeded()
            return
        }
        val intent = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_SHOW_BUBBLE
            putExtra(OverlayService.EXTRA_MESSAGE, strings().sampleAlert)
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
            Toast.makeText(this, strings().toastOverlayEnabled, Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateOverlayButtonState() {
        if (!::overlayPermButton.isInitialized) return
        val enabled = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
        overlayPermButton.text = if (enabled) strings().overlayEnabled else strings().overlayNeedPerm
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

class ScreamMeterView(context: Context) : View(context) {

    var thresholdRms: Double = AudioCaptureService.DEFAULT_THRESHOLD_RMS
        set(value) {
            field = value.coerceIn(
                AudioCaptureService.MIN_THRESHOLD_RMS,
                AudioCaptureService.MAX_THRESHOLD_RMS
            )
            invalidate()
        }

    var liveLabel: String = "LIVE"
    var hitLabel: String = "HIT!"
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

        val statusText = if (hitThreshold) hitLabel else "$liveLabel: ${liveRms.toInt()}"
        canvas.drawText(statusText, pad, height * 0.94f, textPaint)
    }
}
