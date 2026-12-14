package com.example.myrecorder

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat

class PowerButtonTriggerService : Service() {

    companion object {
        private const val CHANNEL_ID = "power_trigger_channel"
        private const val NOTIFICATION_ID = 2001
        private const val LAUNCH_CHANNEL_ID = "power_trigger_launch_channel"
        private const val LAUNCH_NOTIFICATION_ID = 3001

        @Volatile
        var isRunning = false
            private set

        fun startService(context: Context) {
            AppLogger.i("PowerButtonService", "startService requested")
            val intent = Intent(context, PowerButtonTriggerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            AppLogger.i("PowerButtonService", "stopService requested")
            val intent = Intent(context, PowerButtonTriggerService::class.java)
            context.stopService(intent)
        }
    }

    private val powerDetector = PowerKeyTriggerDetector()
    private var screenStateReceiver: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppLogger.i("PowerButtonService", "onCreate called")
        isRunning = true
        createNotificationChannel()
        startAsForeground()
        registerScreenStateReceiver()
    }

    private fun registerScreenStateReceiver() {
        if (screenStateReceiver != null) return

        screenStateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                AppLogger.d("PowerButtonService", "Broadcast received: $action")

                if (action == Intent.ACTION_SCREEN_OFF || action == Intent.ACTION_SCREEN_ON) {
                    val now = SystemClock.elapsedRealtime()
                    val triggered = powerDetector.onScreenToggle(now)
                    if (triggered) {
                        AppLogger.i("PowerButtonService", "Power button double-press detected via $action!")
                        handlePowerTrigger()
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenStateReceiver, filter)
        AppLogger.i("PowerButtonService", "Screen state BroadcastReceiver registered")
    }

    private fun handlePowerTrigger() {
        val keyguardManager = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager

        val isLocked = keyguardManager.isKeyguardLocked || !powerManager.isInteractive
        AppLogger.i("PowerButtonService", "handlePowerTrigger: isLocked=$isLocked")

        wakeUpScreen()

        if (isLocked) {
            launchLockscreenRecorder()
        } else {
            launchQuickRecorder()
        }
    }

    private fun wakeUpScreen() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!powerManager.isInteractive) {
                @Suppress("DEPRECATION")
                val wakeLock = powerManager.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                            PowerManager.ACQUIRE_CAUSES_WAKEUP or
                            PowerManager.ON_AFTER_RELEASE,
                    "MyRecorder:PowerWakeUpScreen"
                )
                wakeLock.acquire(3000L)
            }
        } catch (e: Exception) {
            AppLogger.w("PowerButtonService", "Error waking screen: ${e.message}")
        }
    }

    private fun launchLockscreenRecorder() {
        AppLogger.i("PowerButtonService", "Launching LockscreenRecorderActivity via Full-Screen Intent")
        val launchIntent = Intent(this, LockscreenRecorderActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            LAUNCH_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                LAUNCH_CHANNEL_ID,
                "Power Trigger Lockscreen Launch",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                setSound(null, null)
                enableVibration(false)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, LAUNCH_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Voice Task Recorder")
            .setContentText("Recording task...")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setFullScreenIntent(pendingIntent, true)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(LAUNCH_NOTIFICATION_ID, notification)

        try {
            startActivity(launchIntent)
        } catch (e: Exception) {
            AppLogger.e("PowerButtonService", "Direct startActivity error: ${e.message}", e)
        }
    }

    private fun launchQuickRecorder() {
        AppLogger.i("PowerButtonService", "Launching QuickRecorderActivity")
        val intent = Intent(this, QuickRecorderActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            AppLogger.e("PowerButtonService", "Failed to startActivity QuickRecorderActivity: ${e.message}", e)
        }
    }

    private fun startAsForeground() {
        val notification = buildForegroundNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildForegroundNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Power Button Trigger Active")
            .setContentText("Double-press Power button anytime to record a task.")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Power Button Trigger Service"
            val descriptionText = "Listens for power button double-press to record voice tasks"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        AppLogger.i("PowerButtonService", "onDestroy called")
        isRunning = false
        if (screenStateReceiver != null) {
            try {
                unregisterReceiver(screenStateReceiver)
            } catch (_: Exception) {}
            screenStateReceiver = null
        }
        super.onDestroy()
    }
}
