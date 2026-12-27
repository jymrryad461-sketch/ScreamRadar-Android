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
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.sqrt

class AudioCaptureService : Service() {

    private var audioRecord: AudioRecord? = null
    private var captureThread: Thread? = null
    @Volatile private var isRunning = false
    @Volatile private var currentThresholdRms = DEFAULT_THRESHOLD_RMS
    private var lastTriggerTime = 0L

    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private val cooldownMs = 3500L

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
            val clamped = incomingThreshold.coerceIn(7000.0, 28000.0)
            currentThresholdRms = clamped
            saveThresholdRms(this, clamped)
        }

        when (intent?.action) {
            ACTION_STOP -> {
                stopCapture()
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
                startCapture()
                return START_STICKY
            }
        }
    }

    private fun currentLang(): String = getSavedLanguage(this)

    private fun pickReaction(lang: String): String {
        val list = reactionsByLang[lang] ?: reactionsByLang["AR"].orEmpty()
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
                    if (rms >= threshold && now - lastTriggerTime > cooldownMs) {
                        lastTriggerTime = now
                        val lang = currentLang()
                        triggerOverlay(pickReaction(lang), lang)
                    }
                }
            }
        }.apply { start() }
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
        val overlayIntent = Intent(this, OverlayService::class.java).apply {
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
        val isEn = currentLang() == "EN"
        val title = "ScreamRadar"
        val text = if (isEn) {
            "Microphone monitoring is active for scream detection"
        } else {
            "مراقبة الميكروفون نشطة لالتقاط الصرخات"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        stopCapture()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.screamradar.app.STOP_AUDIO_CAPTURE"
        const val ACTION_SET_LANG = "com.screamradar.app.SET_LANG"
        const val ACTION_SET_THRESHOLD = "com.screamradar.app.SET_THRESHOLD"
        const val EXTRA_THRESHOLD_RMS = "extra_threshold_rms"
        const val DEFAULT_THRESHOLD_RMS = 14000.0

        private const val PREFS_NAME = "screamradar_prefs"
        private const val KEY_LANG = "app_lang"
        private const val KEY_THRESHOLD_RMS = "scream_threshold_rms"
        private const val CHANNEL_ID = "scream_radar_audio_channel"
        private const val NOTIFICATION_ID = 2001

        fun saveLanguage(context: Context, lang: String) {
            val normalized = if (lang.equals("EN", ignoreCase = true)) "EN" else "AR"
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LANG, normalized)
                .apply()
        }

        fun getSavedLanguage(context: Context): String {
            val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LANG, "AR") ?: "AR"
            return if (saved.equals("EN", ignoreCase = true)) "EN" else "AR"
        }

        fun saveThresholdRms(context: Context, threshold: Double) {
            val clamped = threshold.coerceIn(7000.0, 28000.0)
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putFloat(KEY_THRESHOLD_RMS, clamped.toFloat())
                .apply()
        }

        fun getSavedThresholdRms(context: Context): Double {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.getFloat(KEY_THRESHOLD_RMS, DEFAULT_THRESHOLD_RMS.toFloat()).toDouble()
        }
    }
}
