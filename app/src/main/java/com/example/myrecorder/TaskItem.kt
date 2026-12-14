package com.example.myrecorder

data class TaskItem(
    val id: Long = 0,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isCompleted: Boolean = false,
    val audioPath: String? = null
)
