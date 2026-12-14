package com.example.myrecorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLoggerTest {

    @Before
    fun setUp() {
        AppLogger.clearLogs()
    }

    @Test
    fun testAppLogger_recordsLogsAndFormats() {
        AppLogger.i("TestTag", "Hello World")
        val logs = AppLogger.getLogs()

        assertEquals(1, logs.size)
        assertTrue(logs[0].contains("[INFO/TestTag] Hello World"))
        assertTrue(AppLogger.getFormattedLogs().contains("Hello World"))
    }

    @Test
    fun testAppLogger_listenersAndClear() {
        var addedCount = 0
        var clearedCount = 0

        val listener = object : AppLogger.Listener {
            override fun onLogAdded(logEntry: String) {
                addedCount++
            }

            override fun onLogsCleared() {
                clearedCount++
            }
        }

        AppLogger.addListener(listener)
        AppLogger.d("Tag1", "Message 1")
        AppLogger.w("Tag2", "Message 2")

        assertEquals(2, addedCount)
        assertEquals(2, AppLogger.getLogs().size)

        AppLogger.clearLogs()

        assertEquals(1, clearedCount)
        assertEquals(0, AppLogger.getLogs().size)

        AppLogger.removeListener(listener)
    }
}
