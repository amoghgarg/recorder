# MyRecorder - Voice Todo & Speech Transcription Android App

An Android application that allows users to record voice notes, automatically transcribes speech to text, and saves them as Todo list items.

---

## Features

1. **Power Button Double-Click Hardware Trigger**:
   - Double-click the Power Button anytime (screen locked or unlocked) to instantly start voice task recording without needing any Accessibility Service permissions.
2. **Speech-to-Text Transcription**:
   - Transcribes spoken audio into text automatically using Android's system `SpeechRecognizer`.
3. **Todo Task Management**:
   - Saves transcribed tasks in SQLite database (`TaskRepository`).
   - Supports marking tasks complete, deleting tasks, and manual task entry.
4. **In-App Diagnostic Log Viewer**:
   - Real-time in-app log viewer (`AppLogger`) allowing users to inspect diagnostic logs, speech engine error codes, key triggers, copy logs to clipboard, or clear log history.

---

## Ways to Record Voice Tasks

There are **3 ways** voice task recording can be triggered:

1. **Power Button Hardware Double-Click (Screen Locked / Screen Off)**:
   - Double-pressing the Power Button when the screen is locked/off triggers `PowerButtonTriggerService` -> launches `LockscreenRecorderActivity` via a High-Priority Full-Screen Notification Intent.
2. **Power Button Hardware Double-Click (Screen Unlocked)**:
   - Double-pressing the Power Button when the screen is unlocked triggers `PowerButtonTriggerService` -> launches `QuickRecorderActivity` (a translucent floating recording overlay).
3. **In-App Recording (`MainActivity`)**:
   - Open `MainActivity` and tap the microphone FAB (`fabRecordVoice`) to record directly in-app.

---

## Technical Summary of Issues & Resolved Solutions

### Issue 1: Speech Recording Service Errors on Subsequent Tries
- **Cause**:
  - `SpeechRecognizer.destroy()` was called without `cancel()`, leaving Android's system IPC binder in a busy state (`ERROR_RECOGNIZER_BUSY` Code 8).
  - `VoiceTranscriber` forced `EXTRA_PREFER_OFFLINE = true`. Devices lacking pre-downloaded offline speech packs threw `ERROR_CLIENT` (5).
  - Android 11–15 restricts headless background services (`VoiceRecorderService`) from using microphone overlays without a visible Activity window.
- **Fix**:
  - Removed forced offline mode (`EXTRA_PREFER_OFFLINE = true`) to let `SpeechRecognizer` automatically handle on-device or online resolution.
  - Ensured `cancel()` precedes `destroy()` with `ApplicationContext` binding.
  - Switched background triggers to launch `LockscreenRecorderActivity` or `QuickRecorderActivity` (visible Activity context), bypassing background microphone restrictions.

### Issue 2: Removing Accessibility Service Requirement
- **Feedback**: Accessibility Service volume key trigger was causing issues for users.
- **Fix**:
  - Completely deleted `VoiceRecordAccessibilityService`, `VolumeKeyTriggerDetector`, and accessibility XML configs.
  - Implemented `PowerButtonTriggerService` & `PowerKeyTriggerDetector` using system `ACTION_SCREEN_OFF` and `ACTION_SCREEN_ON` broadcast events.
  - Added `STILL_IMAGE_CAMERA_SECURE` camera gesture intent filters for hardware gesture support.

### Issue 3: Inconsistent Power Button Double-Click Launching on Lockscreen
- **Cause**: Android 10+ (API 29–35) Background Activity Launch (BAL) restrictions block background Services from invoking `startActivity()` directly while the screen is locked or turning off.
- **Fix**:
  - `PowerButtonTriggerService` uses a High-Priority Notification with `setFullScreenIntent(pendingIntent, true)`.
  - Android OS treats `setFullScreenIntent` as a high-priority event (similar to incoming phone calls), guaranteeing that `LockscreenRecorderActivity` opens full-screen over the lockscreen 100% of the time.
  - Enhanced window flags in `LockscreenRecorderActivity` (`setShowWhenLocked`, `setTurnScreenOn`, `FLAG_DISMISS_KEYGUARD`, `FLAG_KEEP_SCREEN_ON`).
  - Expanded detection window to `30ms..1500ms` for fast and slow power button presses.

---

## Key Components

| Class | Description |
|---|---|
| `MainActivity.kt` | Main UI listing todo items, floating record button, power trigger toggle, and log viewer modal. |
| `PowerButtonTriggerService.kt` | Foreground Service listening to `ACTION_SCREEN_OFF` / `ACTION_SCREEN_ON` broadcasts to detect power double-presses. |
| `PowerKeyTriggerDetector.kt` | Logic detecting rapid screen toggles within a 30ms–1500ms time window. |
| `LockscreenRecorderActivity.kt` | Lockscreen recording activity launched over locked keyguard via Full-Screen Notification Intent. |
| `QuickRecorderActivity.kt` | Translucent overlay recording activity for screen-unlocked power triggers. |
| `VoiceTranscriber.kt` | Clean wrapper around Android's `SpeechRecognizer`. |
| `AppLogger.kt` | Singleton in-memory logging buffer powering the in-app log viewer. |
| `TaskRepository.kt` | Repository managing task storage in SQLite database. |

---

## Building and Testing

### Run Unit Tests
```bash
./gradlew :app:testDebugUnitTest
```

### Build Debug APK
```bash
./gradlew :app:assembleDebug
```
