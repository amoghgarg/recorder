package com.example.myrecorder

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TaskRepositoryTest {

    private lateinit var repository: TaskRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        repository = TaskRepository.getInstance(context)
        repository.clearAllTasks()
    }

    @Test
    fun addTask_savesTaskToDatabase() {
        val task = repository.addTask("Buy milk and bread")
        assertEquals("Buy milk and bread", task.text)
        assertFalse(task.isCompleted)

        val allTasks = repository.getAllTasks()
        assertEquals(1, allTasks.size)
        assertEquals("Buy milk and bread", allTasks[0].text)
    }

    @Test
    fun toggleTaskCompletion_updatesDatabaseState() {
        val task = repository.addTask("Complete homework")
        assertFalse(repository.getAllTasks()[0].isCompleted)

        repository.toggleTaskCompletion(task.id, true)
        assertTrue(repository.getAllTasks()[0].isCompleted)

        repository.toggleTaskCompletion(task.id, false)
        assertFalse(repository.getAllTasks()[0].isCompleted)
    }

    @Test
    fun deleteTask_removesTaskFromDatabase() {
        val task1 = repository.addTask("Task 1")
        repository.addTask("Task 2")
        assertEquals(2, repository.getAllTasks().size)

        repository.deleteTask(task1.id)
        val remaining = repository.getAllTasks()
        assertEquals(1, remaining.size)
        assertEquals("Task 2", remaining[0].text)
    }

    @Test
    fun clearAllTasks_emptiesDatabase() {
        repository.addTask("Task A")
        repository.addTask("Task B")
        repository.addTask("Task C")
        assertEquals(3, repository.getAllTasks().size)

        repository.clearAllTasks()
        assertEquals(0, repository.getAllTasks().size)
    }

    @Test
    fun addTask_notifiesListener() {
        var notifiedTasks: List<TaskItem>? = null
        val listener = object : TaskRepository.OnTasksChangedListener {
            override fun onTasksChanged(tasks: List<TaskItem>) {
                notifiedTasks = tasks
            }
        }

        repository.addListener(listener)
        repository.addTask("Notifier task")

        // Allow main handler loop to process notification
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        assertEquals(1, notifiedTasks?.size)
        assertEquals("Notifier task", notifiedTasks?.get(0)?.text)

        repository.removeListener(listener)
    }
}
