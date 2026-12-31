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
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.sqrt
import kotlin.random.Random

class AudioCaptureService : Service() {

    @Volatile private var running = false
    private var recordingThread: Thread? = null
    private var loudStartMs = 0L
    private var lastTriggerMs = 0L
    private var lastCommentIndex = -1

    companion object {
        const val CHANNEL_ID = "screamradar_audio_channel"
        const val NOTIFICATION_ID = 2025
        const val SAMPLE_RATE = 16000
        const val COOLDOWN_MS = 5000L
        const val MIN_DURATION_MS = 300L
        const val THRESHOLD_RMS = 2000.0
        const val LANG = "AR"

        val COMMENTS: Map<String, List<String>> = mapOf(
            "AR" to listOf(
                "يا إلهي، ما هذه الصرخة!",
                "انتبه يا صديقي، الصوت عالٍ جداً",
                "هدوء قليلاً، الرادار اهتز!",
                "صرخة قوية، هل كل شيء بخير؟",
                "تم رصد صرخة، استعد للمعركة",
                "أوه، هذا الصوت وصل إلى السماء"
            ),
            "EN" to listOf(
                "Whoa, that scream was loud!",
                "Easy there, you almost broke the radar!",
                "Did something just happen?",
                "That was a legendary scream!",
                "Radar detected a serious scream!",
                "Take a breath, the battle is still on!"
            ),
            "ZH" to listOf(
                "哇，这声尖叫太响了！",
                "小心点，雷达都被你吓到了！",
                "刚才发生什么事了？",
                "这声尖叫很有气势！",
                "雷达检测到强烈尖叫！",
                "深呼吸，比赛还没结束！"
            ),
            "KO" to listOf(
                "와, 비명이 엄청 크네요!",
                "진정하세요, 레이더가 놀랐어요!",
                "무슨 일이 있었나요?",
                "전설적인 비명이었어요!",
                "강한 비명이 감지되었습니다!",
                "숨을 고르세요, 아직 끝나지 않았어요!"
            ),
            "JA" to listOf(
                "わあ、すごい叫び声！",
                "落ち着いて、レーダーが驚いています！",
                "何があったの？",
                "伝説級の叫びでしたね！",
                "強い叫び声を検出しました！",
                "深呼吸して、まだ終わっていません！"
            ),
            "RU" to listOf(
                "Ого, какой громкий крик!",
                "Тише, радар испугался!",
                "Что случилось?",
                "Это был легендарный крик!",
                "Радар засёк сильный крик!",
                "Вдохни, бой ещё не окончен!"
            ),
            "HI" to listOf(
                "वाह, क्या ज़ोरदार चीख थी!",
                "आराम से, रडार डर गया!",
                "क्या हुआ?",
                "यह तो महाकाव्य चीख थी!",
                "रडार ने तेज़ चीख पकड़ी!",
                "गहरी सांस लो, खेल अभी बाकी है!"
            )
        )
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (running) return START_STICKY

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, buildNotification())
        }

        running = true
        startRecording()
        return START_STICKY
    }

    private fun startRecording() {
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) {
            stopSelf()
            return
        }

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuffer * 2
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            stopSelf()
            return
        }

        recorder.startRecording()
        val buffer = ShortArray(minBuffer / 2)

        recordingThread = Thread {
            try {
                while (running) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) processAudio(buffer, read)
                }
            } finally {
                try {
                    recorder.stop()
                } catch (e: Exception) {
                }
                recorder.release()
            }
        }.also { it.start() }
    }

    private fun processAudio(buffer: ShortArray, count: Int) {
        var sum = 0.0
        for (i in 0 until count) {
            val s = buffer[i].toDouble()
            sum += s * s
        }
        val rms = sqrt(sum / count)
        val now = SystemClock.elapsedRealtime()

        if (rms >= THRESHOLD_RMS) {
            if (loudStartMs == 0L) loudStartMs = now
            val loudEnough = now - loudStartMs >= MIN_DURATION_MS
            val cooledDown = now - lastTriggerMs >= COOLDOWN_MS
            if (loudEnough && cooledDown) {
                lastTriggerMs = now
                loudStartMs = 0L
                triggerOverlay()
            }
        } else {
            loudStartMs = 0L
        }
    }

    private fun triggerOverlay() {
        val comments = COMMENTS[LANG] ?: return
        var index: Int
        do {
            index = Random.nextInt(comments.size)
        } while (comments.size > 1 && index == lastCommentIndex)
        lastCommentIndex = index

        val intent = Intent(this, OverlayService::class.java)
            .putExtra(OverlayService.EXTRA_MESSAGE, comments[index])
            .putExtra(OverlayService.EXTRA_LANG, LANG)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ScreamRadar Audio",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("ScreamRadar يعمل")
            .setContentText("يستمع الآن إلى الصراخ")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
