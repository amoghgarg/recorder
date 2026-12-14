package com.example.myrecorder

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class TaskDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "tasks_db"
        private const val DATABASE_VERSION = 1

        const val TABLE_TASKS = "tasks"
        const val COLUMN_ID = "id"
        const val COLUMN_TEXT = "text"
        const val COLUMN_TIMESTAMP = "timestamp"
        const val COLUMN_IS_COMPLETED = "is_completed"
        const val COLUMN_AUDIO_PATH = "audio_path"
    }

    override fun onCreate(db: SQLiteDatabase) {
        val createTableQuery = """
            CREATE TABLE $TABLE_TASKS (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_TEXT TEXT NOT NULL,
                $COLUMN_TIMESTAMP INTEGER NOT NULL,
                $COLUMN_IS_COMPLETED INTEGER NOT NULL DEFAULT 0,
                $COLUMN_AUDIO_PATH TEXT
            )
        """.trimIndent()
        db.execSQL(createTableQuery)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_TASKS")
        onCreate(db)
    }

    fun insertTask(text: String, audioPath: String? = null): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COLUMN_TEXT, text)
            put(COLUMN_TIMESTAMP, System.currentTimeMillis())
            put(COLUMN_IS_COMPLETED, 0)
            put(COLUMN_AUDIO_PATH, audioPath)
        }
        return db.insert(TABLE_TASKS, null, values)
    }

    fun getAllTasks(): List<TaskItem> {
        val tasks = mutableListOf<TaskItem>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_TASKS,
            null,
            null,
            null,
            null,
            null,
            "$COLUMN_TIMESTAMP DESC"
        )

        cursor.use { c ->
            val idIndex = c.getColumnIndexOrThrow(COLUMN_ID)
            val textIndex = c.getColumnIndexOrThrow(COLUMN_TEXT)
            val timeIndex = c.getColumnIndexOrThrow(COLUMN_TIMESTAMP)
            val completedIndex = c.getColumnIndexOrThrow(COLUMN_IS_COMPLETED)
            val audioIndex = c.getColumnIndexOrThrow(COLUMN_AUDIO_PATH)

            while (c.moveToNext()) {
                val item = TaskItem(
                    id = c.getLong(idIndex),
                    text = c.getString(textIndex),
                    timestamp = c.getLong(timeIndex),
                    isCompleted = c.getInt(completedIndex) == 1,
                    audioPath = c.getString(audioIndex)
                )
                tasks.add(item)
            }
        }
        return tasks
    }

    fun updateTaskCompletion(id: Long, isCompleted: Boolean) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COLUMN_IS_COMPLETED, if (isCompleted) 1 else 0)
        }
        db.update(TABLE_TASKS, values, "$COLUMN_ID = ?", arrayOf(id.toString()))
    }

    fun deleteTask(id: Long) {
        val db = writableDatabase
        db.delete(TABLE_TASKS, "$COLUMN_ID = ?", arrayOf(id.toString()))
    }

    fun clearAllTasks() {
        val db = writableDatabase
        db.delete(TABLE_TASKS, null, null)
    }
}
