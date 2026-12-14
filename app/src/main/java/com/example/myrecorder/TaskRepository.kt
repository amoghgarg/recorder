package com.example.myrecorder

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArrayList

class TaskRepository private constructor(context: Context) {

    private val dbHelper = TaskDatabaseHelper(context.applicationContext)
    private val listeners = CopyOnWriteArrayList<OnTasksChangedListener>()
    private val mainHandler = Handler(Looper.getMainLooper())

    interface OnTasksChangedListener {
        fun onTasksChanged(tasks: List<TaskItem>)
    }

    companion object {
        @Volatile
        private var INSTANCE: TaskRepository? = null

        fun getInstance(context: Context): TaskRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: TaskRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    fun addListener(listener: OnTasksChangedListener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener)
        }
    }

    fun removeListener(listener: OnTasksChangedListener) {
        listeners.remove(listener)
    }

    fun addTask(text: String, audioPath: String? = null): TaskItem {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("Task text cannot be empty")
        }
        val id = dbHelper.insertTask(trimmed, audioPath)
        val newTask = TaskItem(id = id, text = trimmed, audioPath = audioPath)
        notifyTasksChanged()
        return newTask
    }

    fun getAllTasks(): List<TaskItem> {
        return dbHelper.getAllTasks()
    }

    fun toggleTaskCompletion(id: Long, isCompleted: Boolean) {
        dbHelper.updateTaskCompletion(id, isCompleted)
        notifyTasksChanged()
    }

    fun deleteTask(id: Long) {
        dbHelper.deleteTask(id)
        notifyTasksChanged()
    }

    fun clearAllTasks() {
        dbHelper.clearAllTasks()
        notifyTasksChanged()
    }

    private fun notifyTasksChanged() {
        val updatedTasks = getAllTasks()
        mainHandler.post {
            for (listener in listeners) {
                listener.onTasksChanged(updatedTasks)
            }
        }
    }
}
