package com.screamradar.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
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
    private var lastTriggerTime = 0L

    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private val screamThresholdRms = 6500.0
    private val cooldownMs = 3500L

    private val reactions = listOf(
        "فجعتني يابايخ!",
        "أعصابك، هذا صوت ولا إنذار غارة؟",
        "اللعبة شافتك خفت وبدأت تضحك.",
        "حسّاس زيادة اليوم، خفّف الصرخة."
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCapture()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundWithType()
                startCapture()
                return START_STICKY
            }
        }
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
                    val now = System.currentTimeMillis()
                    if (rms >= screamThresholdRms && now - lastTriggerTime > cooldownMs) {
                        lastTriggerTime = now
                        triggerOverlay(reactions.random())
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

    private fun triggerOverlay(message: String) {
        val overlayIntent = Intent(this, OverlayService::class.java).apply {
            putExtra(OverlayService.EXTRA_MESSAGE, message)
            putExtra(OverlayService.EXTRA_LANG, "AR")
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
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("ScreamRadar")
            .setContentText("مراقبة الميكروفون نشطة لالتقاط الصرخات")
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
        private const val CHANNEL_ID = "scream_radar_audio_channel"
        private const val NOTIFICATION_ID = 2001
    }
}
