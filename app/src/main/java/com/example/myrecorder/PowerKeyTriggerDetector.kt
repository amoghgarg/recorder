package com.example.myrecorder

class PowerKeyTriggerDetector(
    private val minDeltaMs: Long = 100L,
    private val maxDeltaMs: Long = 1200L,
    private val debounceMs: Long = 1000L
) {

    private var lastScreenToggleTime = 0L
    private var lastTriggerTime = 0L

    @Synchronized
    fun onScreenToggle(currentTimeMs: Long): Boolean {
        if (lastScreenToggleTime != 0L) {
            val delta = currentTimeMs - lastScreenToggleTime
            if (delta in minDeltaMs..maxDeltaMs) {
                if (currentTimeMs - lastTriggerTime > debounceMs) {
                    lastScreenToggleTime = 0L
                    lastTriggerTime = currentTimeMs
                    return true
                }
            }
        }
        lastScreenToggleTime = currentTimeMs
        return false
    }

    @Synchronized
    fun reset() {
        lastScreenToggleTime = 0L
        lastTriggerTime = 0L
    }
}
