# Amar Voice Assistant (Android / Kotlin)

A standalone, hands-free background voice assistant app—no third-party assistant apps required.

## Features
- **Always-on Background Service:** Runs as a foreground microphone service (`VoiceForegroundService`) so you can use voice commands while doing anything else.
- **Auto-start on Reboot:** `BootReceiver` restarts the listener automatically when the phone boots.
- **Find My Phone:** Say `"amar phone koi"` or `"where are you"` (works even without the wake word!) — the phone maxes out volume, blinks the flashlight for 5 seconds, plays an alert, and speaks *"Ami ekhane achi! Here is your phone!"*.
- **Lock Screen:** Say `"hey assistant lock phone"` or `"hey assistant lock koro"` (uses `VoiceAccessibilityService`).
- **Open Any App:** Say `"hey assistant open youtube"` or `"hey assistant whatsapp kholo"`.
- **Utilities:** `"flash on"` / `"flash off"`, `"battery koto"`, `"time koto"`, `"go home"`, `"go back"`.

## How to Build & Install
1. Open the `/home/antigravity/VoiceAssistantApp` folder in **Android Studio**.
2. Sync Gradle and build/run on your Android phone (Android 8.0+ / API 26+).
3. On first launch:
   - Tap **Start Background Assistant** and allow Microphone (and Notification) permission.
   - Tap **Enable Lock Screen Control (Accessibility)** and turn on *Amar Voice Assistant*.
   - Tap **Disable Battery Optimization** so Android does not kill the background listener.

## Notes
- Android OS blocks third-party apps from silently unlocking a PIN/pattern/password lock screen for security reasons. Screen locking, Find My Phone, app launching, and system controls all work fully in the background.
