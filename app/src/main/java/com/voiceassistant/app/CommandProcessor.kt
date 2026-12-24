package com.voiceassistant.app

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CommandProcessor(
    private val context: Context,
    private val onSpeak: (String) -> Unit
) {

    private val handler = Handler(Looper.getMainLooper())
    private var flashlightOn = false

    fun process(rawInput: String): String {
        val text = rawInput.lowercase(Locale.ROOT).trim()

        // 1. Find My Phone / "Amar phone koi"
        if (text.contains("koi") ||
            text.contains("where are you") ||
            text.contains("find phone") ||
            text.contains("find my phone") ||
            text.contains("kothay")
        ) {
            triggerFindMyPhone()
            return "Find my phone triggered"
        }

        // 2. Lock Screen
        if (text.contains("lock phone") ||
            text.contains("lock screen") ||
            text.contains("lock koro") ||
            text.contains("phone lock") ||
            text == "lock"
        ) {
            val service = VoiceAccessibilityService.instance
            return if (service != null && service.lockScreen()) {
                onSpeak("Phone locked.")
                "Locked screen"
            } else {
                onSpeak("Please enable Accessibility Service in the app first.")
                "Accessibility not enabled"
            }
        }

        // 3. Home / Back
        if (text.contains("go home") || text.contains("home screen")) {
            VoiceAccessibilityService.instance?.goHome()
            return "Went home"
        }
        if (text.contains("go back") || text == "back") {
            VoiceAccessibilityService.instance?.goBack()
            return "Went back"
        }

        // 4. Flashlight
        if (text.contains("flash on") || text.contains("torch on") || text.contains("light on")) {
            setFlashlight(true)
            onSpeak("Flashlight turned on.")
            return "Flashlight on"
        }
        if (text.contains("flash off") || text.contains("torch off") || text.contains("light off")) {
            setFlashlight(false)
            onSpeak("Flashlight turned off.")
            return "Flashlight off"
        }

        // 5. Battery status
        if (text.contains("battery") || text.contains("charge")) {
            val pct = getBatteryPercentage()
            onSpeak("Battery is at $pct percent.")
            return "Battery: $pct%"
        }

        // 6. Time
        if (text.contains("time") || text.contains("koita baje") || text.contains("shomoy")) {
            val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            onSpeak("The time is $timeStr.")
            return "Time: $timeStr"
        }

        // 7. Open App ("open youtube", "whatsapp kholo", etc.)
        val openTarget = extractAppName(text)
        if (openTarget != null) {
            val launched = launchAppByName(openTarget)
            return if (launched) {
                onSpeak("Opening $openTarget.")
                "Opened $openTarget"
            } else {
                onSpeak("Sorry, I could not find $openTarget.")
                "App not found: $openTarget"
            }
        }

        onSpeak("I heard $rawInput, but I do not know that command yet.")
        return "Unknown command: $rawInput"
    }

    private fun triggerFindMyPhone() {
        // Max out media & alarm volume
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxMusic = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxMusic, 0)

        // Turn on flashlight briefly so the user can see it in the dark
        setFlashlight(true)
        handler.postDelayed({ setFlashlight(false) }, 5000)

        // Play short ringtone alert
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(context, uri)
            ringtone?.play()
        } catch (_: Exception) {
        }

        onSpeak("Ami ekhane achi! Here is your phone!")
    }

    private fun setFlashlight(enable: Boolean) {
        try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull() ?: return
            cameraManager.setTorchMode(cameraId, enable)
            flashlightOn = enable
        } catch (_: Exception) {
        }
    }

    private fun getBatteryPercentage(): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) (level * 100) / scale else -1
    }

    private fun extractAppName(text: String): String? {
        return when {
            text.startsWith("open ") -> text.removePrefix("open ").trim()
            text.startsWith("launch ") -> text.removePrefix("launch ").trim()
            text.endsWith(" kholo") -> text.removeSuffix(" kholo").trim()
            text.endsWith(" open koro") -> text.removeSuffix(" open koro").trim()
            text.endsWith(" open") -> text.removeSuffix(" open").trim()
            else -> null
        }
    }

    private fun launchAppByName(query: String): Boolean {
        val pm: PackageManager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, 0)
        val match = apps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase(Locale.ROOT)
            label.contains(query) || info.activityInfo.packageName.lowercase(Locale.ROOT).contains(query)
        } ?: return false

        val launchIntent = pm.getLaunchIntentForPackage(match.activityInfo.packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return true
    }
}
