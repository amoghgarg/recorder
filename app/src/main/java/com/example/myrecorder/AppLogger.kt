package com.example.myrecorder

import android.os.Handler
import android.os.Looper
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {

    interface Listener {
        fun onLogAdded(logEntry: String)
        fun onLogsCleared()
    }

    private const val MAX_LOGS = 500
    private val logsList = mutableListOf<String>()
    private val listeners = mutableListOf<Listener>()
    private val dateFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Synchronized
    fun d(tag: String, message: String) {
        Log.d(tag, message)
        appendLog("DEBUG", tag, message)
    }

    @Synchronized
    fun i(tag: String, message: String) {
        Log.i(tag, message)
        appendLog("INFO", tag, message)
    }

    @Synchronized
    fun w(tag: String, message: String) {
        Log.w(tag, message)
        appendLog("WARN", tag, message)
    }

    @Synchronized
    fun e(tag: String, message: String, throwable: Throwable? = null) {
        val fullMsg = if (throwable != null) "$message\n${throwable.stackTraceToString()}" else message
        Log.e(tag, fullMsg, throwable)
        appendLog("ERROR", tag, fullMsg)
    }

    private fun appendLog(level: String, tag: String, message: String) {
        val timestamp = dateFormat.format(Date())
        val entry = "[$timestamp] [$level/$tag] $message"
        
        synchronized(this) {
            logsList.add(entry)
            if (logsList.size > MAX_LOGS) {
                logsList.removeAt(0)
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            notifyLogAdded(entry)
        } else {
            mainHandler.post {
                notifyLogAdded(entry)
            }
        }
    }

    private fun notifyLogAdded(entry: String) {
        val targets = synchronized(this) { listeners.toList() }
        targets.forEach { it.onLogAdded(entry) }
    }

    private fun notifyLogsCleared() {
        val targets = synchronized(this) { listeners.toList() }
        targets.forEach { it.onLogsCleared() }
    }

    @Synchronized
    fun getLogs(): List<String> {
        return logsList.toList()
    }

    @Synchronized
    fun getFormattedLogs(): String {
        return logsList.joinToString("\n")
    }

    @Synchronized
    fun clearLogs() {
        logsList.clear()
        if (Looper.myLooper() == Looper.getMainLooper()) {
            notifyLogsCleared()
        } else {
            mainHandler.post {
                notifyLogsCleared()
            }
        }
    }

    @Synchronized
    fun addListener(listener: Listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener)
        }
    }

    @Synchronized
    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }
}
