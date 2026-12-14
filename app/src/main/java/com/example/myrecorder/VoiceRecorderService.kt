package com.example.myrecorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat

class VoiceRecorderService : Service() {

    companion object {
        private const val CHANNEL_ID = "voice_recorder_channel"
        private const val NOTIFICATION_ID = 1001
        private const val RESULT_NOTIFICATION_ID = 1002

        const val ACTION_START_RECORDING = "com.example.myrecorder.ACTION_START_RECORDING"
        const val ACTION_STOP_RECORDING = "com.example.myrecorder.ACTION_STOP_RECORDING"

        @Volatile
        var isRunning = false
            private set

        fun startRecording(context: Context) {
            AppLogger.i("VoiceRecorderService", "startRecording requested")
            val intent = Intent(context, VoiceRecorderService::class.java).apply {
                action = ACTION_START_RECORDING
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopRecording(context: Context) {
            AppLogger.i("VoiceRecorderService", "stopRecording requested")
            val intent = Intent(context, VoiceRecorderService::class.java).apply {
                action = ACTION_STOP_RECORDING
            }
            context.startService(intent)
        }
    }

    private var voiceTranscriber: VoiceTranscriber? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppLogger.d("VoiceRecorderService", "onCreate called")
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        AppLogger.i("VoiceRecorderService", "onStartCommand: action=$action, isRunning=$isRunning")

        if (action == ACTION_STOP_RECORDING) {
            updateNotification("Processing speech...")
            voiceTranscriber?.stopListening()
            return START_NOT_STICKY
        }

        if (isRunning) {
            AppLogger.w("VoiceRecorderService", "Service is already running; requesting stopListening()")
            updateNotification("Processing speech...")
            voiceTranscriber?.stopListening()
            return START_NOT_STICKY
        }

        startAsForeground()
        vibrateShort()
        beginTranscribing()

        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        isRunning = true
        AppLogger.i("VoiceRecorderService", "startAsForeground: isRunning set to true")
        acquireWakeLock()
        val notification = buildRecordingNotification("Listening for task...")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun beginTranscribing() {
        AppLogger.i("VoiceRecorderService", "beginTranscribing starting VoiceTranscriber")
        voiceTranscriber = VoiceTranscriber(this)
        voiceTranscriber?.startListening(object : VoiceTranscriber.Callback {
            override fun onReadyForSpeech() {
                AppLogger.d("VoiceRecorderService", "Transcriber: onReadyForSpeech")
                updateNotification("Listening... Speak your todo task.")
            }

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onPartialResults(partialText: String) {
                AppLogger.d("VoiceRecorderService", "Transcriber partial: \"$partialText\"")
                updateNotification("Listening: \"$partialText\"")
            }

            override fun onResults(transcribedText: String) {
                AppLogger.i("VoiceRecorderService", "Transcriber result: \"$transcribedText\"")
                vibrateDouble()
                TaskRepository.getInstance(applicationContext).addTask(transcribedText)
                showResultNotification("Task Saved", transcribedText)
                stopSelfWithCleanupImmediately()
            }

            override fun onError(errorDescription: String) {
                AppLogger.w("VoiceRecorderService", "Transcriber error: $errorDescription")
                vibrateError()
                showResultNotification("Recording Failed", errorDescription)
                stopSelfWithCleanupImmediately()
            }
        })
    }

    private fun updateNotification(message: String) {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, buildRecordingNotification(message))
    }

    private fun buildRecordingNotification(contentText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, VoiceRecorderService::class.java).apply {
            action = ACTION_STOP_RECORDING
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Voice Recorder Active")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
    }

    private fun showResultNotification(title: String, text: String) {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(RESULT_NOTIFICATION_ID, notification)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Voice Recorder"
            val descriptionText = "Notifications for background task recording and transcription"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun vibrateShort() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                val vibrator = vibratorManager.defaultVibrator
                vibrator.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                @Suppress("DEPRECATION")
                vibrator.vibrate(100)
            }
        } catch (_: Exception) {}
    }

    private fun vibrateDouble() {
        try {
            val timings = longArrayOf(0, 100, 100, 100)
            val amplitudes = intArrayOf(0, VibrationEffect.DEFAULT_AMPLITUDE, 0, VibrationEffect.DEFAULT_AMPLITUDE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                val vibrator = vibratorManager.defaultVibrator
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                @Suppress("DEPRECATION")
                vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
            }
        } catch (_: Exception) {}
    }

    private fun vibrateError() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                val vibrator = vibratorManager.defaultVibrator
                vibrator.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                @Suppress("DEPRECATION")
                vibrator.vibrate(300)
            }
        } catch (_: Exception) {}
    }

    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "MyRecorder:VoiceRecordingWakeLock"
            ).apply {
                setReferenceCounted(false)
                acquire(30000L)
            }
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {}
        wakeLock = null
    }

    private fun stopSelfWithCleanupImmediately() {
        AppLogger.i("VoiceRecorderService", "stopSelfWithCleanupImmediately: clearing state and stopping service")
        isRunning = false
        releaseWakeLock()
        voiceTranscriber?.destroy()
        voiceTranscriber = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        AppLogger.i("VoiceRecorderService", "onDestroy called")
        isRunning = false
        releaseWakeLock()
        voiceTranscriber?.destroy()
        voiceTranscriber = null
        super.onDestroy()
    }
}
