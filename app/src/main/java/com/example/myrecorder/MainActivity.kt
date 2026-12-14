package com.example.myrecorder

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.floatingactionbutton.FloatingActionButton

class MainActivity : AppCompatActivity(), TaskRepository.OnTasksChangedListener {

    private lateinit var repository: TaskRepository
    private lateinit var adapter: TaskAdapter

    private lateinit var cardPowerTrigger: MaterialCardView
    private lateinit var tvPowerTriggerStatus: TextView
    private lateinit var btnTogglePowerTrigger: Button
    private lateinit var ivPowerTriggerIcon: ImageView

    private lateinit var btnOpenLogs: Button

    private lateinit var cardRecordingStatus: MaterialCardView
    private lateinit var tvRecordingStatus: TextView
    private lateinit var btnStopRecordingBanner: Button

    private lateinit var layoutEmptyState: LinearLayout
    private lateinit var recyclerViewTasks: RecyclerView
    private lateinit var fabRecordVoice: FloatingActionButton
    private lateinit var fabAddTask: FloatingActionButton

    private var inAppTranscriber: VoiceTranscriber? = null
    private var isRecordingInApp = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val recordAudioGranted = permissions[Manifest.permission.RECORD_AUDIO] ?: false
        if (recordAudioGranted) {
            AppLogger.i("MainActivity", "Microphone permission granted by user")
            Toast.makeText(this, "Microphone permission granted", Toast.LENGTH_SHORT).show()
        } else {
            AppLogger.w("MainActivity", "Microphone permission denied by user")
            Toast.makeText(this, "Microphone permission is required for voice recording", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        AppLogger.i("MainActivity", "onCreate called")
        repository = TaskRepository.getInstance(this)

        initViews()
        setupRecyclerView()
        checkAndRequestPermissions()

        // Auto-start PowerButtonTriggerService by default for seamless double-press detection
        if (!PowerButtonTriggerService.isRunning) {
            PowerButtonTriggerService.startService(this)
        }
    }

    private fun initViews() {
        cardPowerTrigger = findViewById(R.id.cardPowerTrigger)
        tvPowerTriggerStatus = findViewById(R.id.tvPowerTriggerStatus)
        btnTogglePowerTrigger = findViewById(R.id.btnTogglePowerTrigger)
        ivPowerTriggerIcon = findViewById(R.id.ivPowerTriggerIcon)

        btnOpenLogs = findViewById(R.id.btnOpenLogs)

        cardRecordingStatus = findViewById(R.id.cardRecordingStatus)
        tvRecordingStatus = findViewById(R.id.tvRecordingStatus)
        btnStopRecordingBanner = findViewById(R.id.btnStopRecordingBanner)

        layoutEmptyState = findViewById(R.id.layoutEmptyState)
        recyclerViewTasks = findViewById(R.id.recyclerViewTasks)
        fabRecordVoice = findViewById(R.id.fabRecordVoice)
        fabAddTask = findViewById(R.id.fabAddTask)

        btnTogglePowerTrigger.setOnClickListener {
            togglePowerTriggerService()
        }

        btnOpenLogs.setOnClickListener {
            showLogViewerDialog()
        }

        btnStopRecordingBanner.setOnClickListener {
            stopInAppRecording()
        }

        fabRecordVoice.setOnClickListener {
            if (isRecordingInApp) {
                stopInAppRecording()
            } else {
                startInAppRecording()
            }
        }

        fabAddTask.setOnClickListener {
            showAddTaskDialog()
        }
    }

    private fun setupRecyclerView() {
        adapter = TaskAdapter(
            onTaskCheckChanged = { task, isCompleted ->
                AppLogger.d("MainActivity", "Task completion toggled: id=${task.id}, isCompleted=$isCompleted")
                repository.toggleTaskCompletion(task.id, isCompleted)
            },
            onTaskDeleted = { task ->
                AppLogger.d("MainActivity", "Task deleted: id=${task.id}")
                repository.deleteTask(task.id)
                Toast.makeText(this, "Task deleted", Toast.LENGTH_SHORT).show()
            }
        )
        recyclerViewTasks.layoutManager = LinearLayoutManager(this)
        recyclerViewTasks.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        AppLogger.d("MainActivity", "onResume called")
        repository.addListener(this)
        updateTaskList(repository.getAllTasks())
        updatePowerTriggerCardStatus()
    }

    override fun onPause() {
        super.onPause()
        AppLogger.d("MainActivity", "onPause called")
        repository.removeListener(this)
        if (isRecordingInApp) {
            cancelInAppRecording()
        }
    }

    override fun onTasksChanged(tasks: List<TaskItem>) {
        updateTaskList(tasks)
    }

    private fun updateTaskList(tasks: List<TaskItem>) {
        adapter.submitList(tasks)
        if (tasks.isEmpty()) {
            layoutEmptyState.visibility = View.VISIBLE
            recyclerViewTasks.visibility = View.GONE
        } else {
            layoutEmptyState.visibility = View.GONE
            recyclerViewTasks.visibility = View.VISIBLE
        }
    }

    private fun updatePowerTriggerCardStatus() {
        val isRunning = PowerButtonTriggerService.isRunning
        AppLogger.d("MainActivity", "PowerButtonTriggerService isRunning: $isRunning")
        if (isRunning) {
            tvPowerTriggerStatus.setText(R.string.power_trigger_on_desc)
            btnTogglePowerTrigger.setText(R.string.disable)
            ivPowerTriggerIcon.setImageResource(android.R.drawable.ic_dialog_info)
            cardPowerTrigger.setStrokeColor(ContextCompat.getColor(this, R.color.teal_700))
        } else {
            tvPowerTriggerStatus.setText(R.string.power_trigger_off_desc)
            btnTogglePowerTrigger.setText(R.string.enable)
            ivPowerTriggerIcon.setImageResource(android.R.drawable.ic_dialog_alert)
            cardPowerTrigger.setStrokeColor(ContextCompat.getColor(this, android.R.color.holo_orange_dark))
        }
    }

    private fun togglePowerTriggerService() {
        if (PowerButtonTriggerService.isRunning) {
            AppLogger.i("MainActivity", "Stopping PowerButtonTriggerService")
            PowerButtonTriggerService.stopService(this)
            Toast.makeText(this, "Power Button Trigger Disabled", Toast.LENGTH_SHORT).show()
        } else {
            AppLogger.i("MainActivity", "Starting PowerButtonTriggerService")
            PowerButtonTriggerService.startService(this)
            Toast.makeText(this, "Power Button Trigger Enabled", Toast.LENGTH_SHORT).show()
        }
        updatePowerTriggerCardStatus()
    }

    private fun startInAppRecording() {
        AppLogger.i("MainActivity", "startInAppRecording requested")
        if (!hasAudioPermission()) {
            AppLogger.w("MainActivity", "No audio permission; requesting permissions")
            checkAndRequestPermissions()
            return
        }

        isRecordingInApp = true
        btnStopRecordingBanner.isEnabled = true
        cardRecordingStatus.visibility = View.VISIBLE
        tvRecordingStatus.text = getString(R.string.listening_speak_now)
        fabRecordVoice.setImageResource(android.R.drawable.ic_media_pause)

        inAppTranscriber = VoiceTranscriber(this)
        inAppTranscriber?.startListening(object : VoiceTranscriber.Callback {
            override fun onReadyForSpeech() {
                AppLogger.d("MainActivity", "inAppTranscriber: onReadyForSpeech")
                tvRecordingStatus.text = getString(R.string.listening_speak_now)
            }

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onPartialResults(partialText: String) {
                AppLogger.d("MainActivity", "inAppTranscriber partial: \"$partialText\"")
                tvRecordingStatus.text = getString(R.string.listening_partial, partialText)
            }

            override fun onResults(transcribedText: String) {
                AppLogger.i("MainActivity", "inAppTranscriber result: \"$transcribedText\"")
                repository.addTask(transcribedText)
                Toast.makeText(this@MainActivity, "Task recorded!", Toast.LENGTH_SHORT).show()
                resetRecordingUi()
            }

            override fun onError(errorDescription: String) {
                AppLogger.w("MainActivity", "inAppTranscriber error: $errorDescription")
                Toast.makeText(this@MainActivity, errorDescription, Toast.LENGTH_LONG).show()
                resetRecordingUi()
            }
        })
    }

    private fun stopInAppRecording() {
        AppLogger.i("MainActivity", "stopInAppRecording requested")
        if (isRecordingInApp) {
            tvRecordingStatus.text = "Processing speech..."
            btnStopRecordingBanner.isEnabled = false
            inAppTranscriber?.stopListening()
        } else {
            resetRecordingUi()
        }
    }

    private fun cancelInAppRecording() {
        AppLogger.i("MainActivity", "cancelInAppRecording requested")
        inAppTranscriber?.destroy()
        inAppTranscriber = null
        resetRecordingUi()
    }

    private fun resetRecordingUi() {
        isRecordingInApp = false
        btnStopRecordingBanner.isEnabled = true
        cardRecordingStatus.visibility = View.GONE
        fabRecordVoice.setImageResource(android.R.drawable.ic_btn_speak_now)
        inAppTranscriber = null
    }

    private fun showAddTaskDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_task, null)
        val etInput = dialogView.findViewById<EditText>(R.id.etTaskInput)

        AlertDialog.Builder(this)
            .setView(dialogView)
            .setPositiveButton(R.string.add) { _, _ ->
                val text = etInput.text.toString().trim()
                if (text.isNotEmpty()) {
                    AppLogger.i("MainActivity", "Manually added task: \"$text\"")
                    repository.addTask(text)
                    Toast.makeText(this, "Task added", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Task cannot be empty", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showLogViewerDialog() {
        AppLogger.i("MainActivity", "Opening Log Viewer dialog")
        val dialogView = layoutInflater.inflate(R.layout.dialog_log_viewer, null)
        val tvLogContent = dialogView.findViewById<TextView>(R.id.tvLogContent)
        val btnCopyLogs = dialogView.findViewById<Button>(R.id.btnCopyLogs)
        val btnClearLogs = dialogView.findViewById<Button>(R.id.btnClearLogs)
        val btnCloseLogs = dialogView.findViewById<Button>(R.id.btnCloseLogs)
        val scrollViewLogs = dialogView.findViewById<ScrollView>(R.id.scrollViewLogs)

        fun refreshLogText() {
            val logs = AppLogger.getFormattedLogs()
            if (logs.isEmpty()) {
                tvLogContent.text = getString(R.string.no_logs_recorded)
            } else {
                tvLogContent.text = logs
            }
            scrollViewLogs.post {
                scrollViewLogs.fullScroll(ScrollView.FOCUS_DOWN)
            }
        }

        refreshLogText()

        val logListener = object : AppLogger.Listener {
            override fun onLogAdded(logEntry: String) {
                refreshLogText()
            }

            override fun onLogsCleared() {
                refreshLogText()
            }
        }

        AppLogger.addListener(logListener)

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setOnDismissListener {
                AppLogger.removeListener(logListener)
            }
            .create()

        btnCopyLogs.setOnClickListener {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("MyRecorder Logs", AppLogger.getFormattedLogs())
            clipboard.setPrimaryClip(clip)
            Toast.makeText(this, "Logs copied to clipboard", Toast.LENGTH_SHORT).show()
        }

        btnClearLogs.setOnClickListener {
            AppLogger.clearLogs()
            Toast.makeText(this, "Logs cleared", Toast.LENGTH_SHORT).show()
        }

        btnCloseLogs.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun checkAndRequestPermissions() {
        val permissionsToRequest = mutableListOf<String>()
        if (!hasAudioPermission()) {
            permissionsToRequest.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (permissionsToRequest.isNotEmpty()) {
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }
}
