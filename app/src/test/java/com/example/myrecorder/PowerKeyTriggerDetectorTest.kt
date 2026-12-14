package com.example.myrecorder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PowerKeyTriggerDetectorTest {

    private lateinit var detector: PowerKeyTriggerDetector

    @Before
    fun setUp() {
        detector = PowerKeyTriggerDetector(
            minDeltaMs = 100L,
            maxDeltaMs = 1200L,
            debounceMs = 1000L
        )
    }

    @Test
    fun singleScreenToggle_doesNotTrigger() {
        val triggered = detector.onScreenToggle(1000L)
        assertFalse(triggered)
    }

    @Test
    fun doubleScreenToggle_withinTimeWindow_triggersRecording() {
        // First screen toggle (power press)
        detector.onScreenToggle(1000L)

        // Second screen toggle 300ms later
        val triggered = detector.onScreenToggle(1300L)

        assertTrue(triggered)
    }

    @Test
    fun slowScreenToggles_exceedingMaxDelta_doNotTrigger() {
        detector.onScreenToggle(1000L)

        // Second screen toggle 2500ms later (> 1200ms)
        val triggered = detector.onScreenToggle(3500L)

        assertFalse(triggered)
    }

    @Test
    fun debounceInterval_preventsDuplicateTriggers() {
        // First double press
        detector.onScreenToggle(1000L)
        val firstTrigger = detector.onScreenToggle(1300L)
        assertTrue(firstTrigger)

        // Immediate subsequent click within 1000ms debounce window
        detector.onScreenToggle(1500L)
        val secondTrigger = detector.onScreenToggle(1700L)

        assertFalse(secondTrigger)
    }
}
