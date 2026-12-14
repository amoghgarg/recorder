package com.example.myrecorder

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class LockscreenRecorderActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var btnDone: Button
    private lateinit var btnCancel: Button

    private var transcriber: VoiceTranscriber? = null
    private var isDonePressed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        setupLockscreenFlags()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_lockscreen_recorder)
        AppLogger.i("LockscreenActivity", "onCreate called")

        tvStatus = findViewById(R.id.tvLockscreenStatus)
        btnDone = findViewById(R.id.btnLockscreenDone)
        btnCancel = findViewById(R.id.btnLockscreenCancel)

        btnDone.setOnClickListener {
            if (!isDonePressed) {
                AppLogger.i("LockscreenActivity", "Done button pressed")
                isDonePressed = true
                tvStatus.text = "Processing task..."
                btnDone.isEnabled = false
                transcriber?.stopListening()
            }
        }

        btnCancel.setOnClickListener {
            AppLogger.i("LockscreenActivity", "Cancel button pressed")
            finishWithCleanup()
        }

        vibrateShort()
        startVoiceTranscription()
    }

    private fun setupLockscreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            try {
                val keyguardManager = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
                keyguardManager.requestDismissKeyguard(this, null)
            } catch (e: Exception) {
                AppLogger.w("LockscreenActivity", "Keyguard dismiss error: ${e.message}")
            }
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )
    }

    private fun startVoiceTranscription() {
        AppLogger.i("LockscreenActivity", "startVoiceTranscription starting VoiceTranscriber")
        transcriber = VoiceTranscriber(this)
        transcriber?.startListening(object : VoiceTranscriber.Callback {
            override fun onReadyForSpeech() {
                AppLogger.d("LockscreenActivity", "onReadyForSpeech")
                tvStatus.text = "Listening... Speak your task."
            }

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onPartialResults(partialText: String) {
                AppLogger.d("LockscreenActivity", "onPartialResults: \"$partialText\"")
                tvStatus.text = "Listening: \"$partialText\""
            }

            override fun onResults(transcribedText: String) {
                AppLogger.i("LockscreenActivity", "onResults: \"$transcribedText\"")
                vibrateDouble()
                TaskRepository.getInstance(applicationContext).addTask(transcribedText)
                Toast.makeText(applicationContext, "Task Saved: $transcribedText", Toast.LENGTH_LONG).show()
                finishWithCleanup()
            }

            override fun onError(errorDescription: String) {
                AppLogger.w("LockscreenActivity", "onError: $errorDescription")
                vibrateError()
                Toast.makeText(applicationContext, errorDescription, Toast.LENGTH_LONG).show()
                finishWithCleanup()
            }
        })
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

    private fun finishWithCleanup() {
        AppLogger.i("LockscreenActivity", "finishWithCleanup called")
        transcriber?.destroy()
        transcriber = null
        finish()
    }

    override fun onDestroy() {
        AppLogger.i("LockscreenActivity", "onDestroy called")
        transcriber?.destroy()
        transcriber = null
        super.onDestroy()
    }
}
