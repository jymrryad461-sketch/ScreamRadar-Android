package com.screamradar.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.sqrt

class AudioCaptureService : Service() {

    private var audioRecord: AudioRecord? = null
    private var captureThread: Thread? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var isRunning = false
    @Volatile private var currentThresholdRms = DEFAULT_THRESHOLD_RMS
    private var lastTriggerTime = 0L
    private var lastBroadcastTime = 0L

    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private val cooldownMs = 1500L

    private val reactionsByLang = mapOf(
        "AR" to listOf(
            "فجعتني يابايخ!",
            "أعصابك، هذا صوت ولا إنذار غارة؟",
            "اللعبة شافتك خفت وبدأت تضحك.",
            "حسّاس زيادة اليوم، خفّف الصرخة."
        ),
        "EN" to listOf(
            "Whoa, you startled me!",
            "Easy there, was that a scream or a siren?",
            "The game saw you jump and started laughing.",
            "Extra sensitive today, tone it down."
        ),
        "ZH" to listOf(
            "吓我一跳！你这是在尖叫吗？",
            "冷静点，这是游戏还是警报？",
            "游戏看到你吓到了，开始笑了。",
            "今天太敏感了，小声点！"
        ),
        "KO" to listOf(
            "깜짝이야! 비명 소리가 너무 커!",
            "진정해, 사이렌 울린 줄 알았어.",
            "게임이 네가 놀란 걸 보고 웃고 있어.",
            "오늘 너무 민감하네, 조금만 줄여줘."
        ),
        "JA" to listOf(
            "びっくりした！叫びすぎだよ！",
            "落ち着いて、サイレンかと思った。",
            "ゲームに怖がったのバレて笑われてるよ。",
            "今日は敏感すぎるから控えめにね。"
        ),
        "RU" to listOf(
            "Напугал! Это крик или сирена?",
            "Потише, игра уже смеётся над тобой.",
            "Слишком громко даже для радара!",
            "Сбавь обороты, уши заложило."
        ),
        "HI" to listOf(
            "अरे बाप रे! इतना ज़ोर से क्यों चिल्लाए?",
            "शांत हो जाओ, सायरन लगा था।",
            "गेम को पता चल गया कि तुम डर गए।",
            "आज राडार बहुत सेंसिटिव है, थोड़ा कम।"
        )
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        currentThresholdRms = getSavedThresholdRms(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(OverlayService.EXTRA_LANG)?.let { incomingLang ->
            saveLanguage(this, incomingLang)
        }
        if (intent?.hasExtra(EXTRA_THRESHOLD_RMS) == true) {
            val incomingThreshold = intent.getDoubleExtra(EXTRA_THRESHOLD_RMS, currentThresholdRms)
            val clamped = incomingThreshold.coerceIn(MIN_THRESHOLD_RMS, MAX_THRESHOLD_RMS)
            currentThresholdRms = clamped
            saveThresholdRms(this, clamped)
        }

        when (intent?.action) {
            ACTION_STOP -> {
                stopCapture()
                broadcastState(running = false, rms = 0.0)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SET_LANG -> {
                updateNotificationIfRunning()
                return START_STICKY
            }
            ACTION_SET_THRESHOLD -> {
                return START_STICKY
            }
            else -> {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                currentThresholdRms = getSavedThresholdRms(this)
                startForegroundWithType()
                ensureOverlayServiceRunning()
                startCapture()
                broadcastState(running = true, rms = 0.0)
                return START_STICKY
            }
        }
    }

    fun currentLang(): String = getSavedLanguage(this)

    fun pickReaction(lang: String): String {
        val list = reactionsByLang[normalizeLang(lang)] ?: reactionsByLang["AR"].orEmpty()
        return if (list.isNotEmpty()) list.random() else "Scream detected!"
    }

    private fun startForegroundWithType() {
        createNotificationChannel()
        val notification = buildNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotificationIfRunning() {
        if (!isRunning) return
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun canDrawOverlay(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)

    private fun ensureOverlayServiceRunning() {
        if (!canDrawOverlay()) return
        val overlayIntent = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_SHOW_BUBBLE
            putExtra(OverlayService.EXTRA_LANG, currentLang())
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(overlayIntent)
            } else {
                startService(overlayIntent)
            }
        } catch (_: Exception) {
        }
    }

    private fun startCapture() {
        if (isRunning) return

        val minBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBufferSize <= 0) {
            stopSelf()
            return
        }

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            channelConfig,
            audioFormat,
            minBufferSize * 2
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            stopSelf()
            return
        }

        audioRecord = recorder
        isRunning = true

        try {
            recorder.startRecording()
        } catch (_: IllegalStateException) {
            stopCapture()
            stopSelf()
            return
        }

        captureThread = Thread {
            val buffer = ShortArray(minBufferSize)
            while (isRunning) {
                val readCount = recorder.read(buffer, 0, buffer.size)
                if (readCount > 0) {
                    val rms = calculateRms(buffer, readCount)
                    val threshold = currentThresholdRms
                    val now = System.currentTimeMillis()

                    if (now - lastBroadcastTime >= 90L) {
                        lastBroadcastTime = now
                        broadcastState(running = true, rms = rms)
                    }

                    if (rms >= threshold && now - lastTriggerTime >= cooldownMs) {
                        lastTriggerTime = now
                        val lang = currentLang()
                        val message = pickReaction(lang)
                        mainHandler.post {
                            triggerOverlay(message, lang)
                        }
                    }
                }
            }
        }.apply { start() }
    }

    private fun broadcastState(running: Boolean, rms: Double) {
        val stateIntent = Intent(ACTION_METER_UPDATE).apply {
            setPackage(packageName)
            putExtra(EXTRA_IS_RUNNING, running)
            putExtra(EXTRA_RMS_LEVEL, rms)
        }
        try {
            sendBroadcast(stateIntent)
        } catch (_: Exception) {
        }
    }

    private fun calculateRms(buffer: ShortArray, readCount: Int): Double {
        var sum = 0.0
        for (i in 0 until readCount) {
            val sample = buffer[i].toDouble()
            sum += sample * sample
        }
        return sqrt(sum / readCount)
    }

    private fun triggerOverlay(message: String, lang: String) {
        if (!canDrawOverlay()) return
        val overlayIntent = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_SHOW_BUBBLE
            putExtra(OverlayService.EXTRA_MESSAGE, message)
            putExtra(OverlayService.EXTRA_LANG, lang)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(overlayIntent)
            } else {
                startService(overlayIntent)
            }
        } catch (_: Exception) {
            try {
                startService(overlayIntent)
            } catch (_: Exception) {
            }
        }
    }

    private fun stopCapture() {
        isRunning = false
        captureThread?.interrupt()
        captureThread = null

        audioRecord?.let { recorder ->
            try {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            } catch (_: Exception) {
            }
            recorder.release()
        }
        audioRecord = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ScreamRadar Audio Capture",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val lang = currentLang()
        val text = when (lang) {
            "EN" -> "Microphone monitoring active (EN)"
            "ZH" -> "麦克风正在监听尖叫 (ZH)"
            "KO" -> "비명 감지 마이크 활성화 (KO)"
            "JA" -> "叫び声検知マイク稼働中 (JA)"
            "RU" -> "Мониторинг микрофона активен (RU)"
            "HI" -> "माइक मॉनिटरिंग सक्रिय (HI)"
            else -> "مراقبة الميكروفون نشطة (AR)"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("ScreamRadar")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        stopCapture()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.screamradar.app.STOP_AUDIO_CAPTURE"
        const val ACTION_SET_LANG = "com.screamradar.app.SET_LANG"
        const val ACTION_SET_THRESHOLD = "com.screamradar.app.SET_THRESHOLD"
        const val ACTION_METER_UPDATE = "com.screamradar.app.METER_UPDATE"

        const val EXTRA_THRESHOLD_RMS = "extra_threshold_rms"
        const val EXTRA_IS_RUNNING = "extra_is_running"
        const val EXTRA_RMS_LEVEL = "extra_rms_level"

        const val MIN_THRESHOLD_RMS = 1500.0
        const val MAX_THRESHOLD_RMS = 28000.0
        const val DEFAULT_THRESHOLD_RMS = 4500.0

        val SUPPORTED_LANGS = listOf("AR", "EN", "ZH", "KO", "JA", "RU", "HI")

        private const val PREFS_NAME = "screamradar_prefs"
        private const val KEY_LANG = "app_lang"
        private const val KEY_THRESHOLD_RMS = "scream_threshold_rms"
        private const val CHANNEL_ID = "scream_radar_audio_channel"
        private const val NOTIFICATION_ID = 2001

        fun normalizeLang(lang: String?): String {
            val upper = lang?.trim()?.uppercase().orEmpty()
            return if (upper in SUPPORTED_LANGS) upper else "AR"
        }

        fun saveLanguage(context: Context, lang: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LANG, normalizeLang(lang))
                .apply()
        }

        fun getSavedLanguage(context: Context): String {
            val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LANG, "AR")
            return normalizeLang(saved)
        }

        fun saveThresholdRms(context: Context, threshold: Double) {
            val clamped = threshold.coerceIn(MIN_THRESHOLD_RMS, MAX_THRESHOLD_RMS)
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putFloat(KEY_THRESHOLD_RMS, clamped.toFloat())
                .apply()
        }

        fun getSavedThresholdRms(context: Context): Double {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.getFloat(KEY_THRESHOLD_RMS, DEFAULT_THRESHOLD_RMS.toFloat())
                .toDouble()
                .coerceIn(MIN_THRESHOLD_RMS, MAX_THRESHOLD_RMS)
        }
    }
}
