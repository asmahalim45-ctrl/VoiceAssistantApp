package com.voiceassistant.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import java.util.Locale

class VoiceForegroundService : Service(), TextToSpeech.OnInitListener {

    private var speechRecognizer: SpeechRecognizer? = null
    private var recognizerIntent: Intent? = null
    private var tts: TextToSpeech? = null
    private var commandProcessor: CommandProcessor? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private var isListening = false
    private var awaitingCommand = false

    private val wakeWords = listOf(
        "hey assistant",
        "hello phone",
        "hey phone",
        "assistant",
        "amar phone"
    )

    override fun onCreate() {
        super.onCreate()
        isRunning = true

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Listening in background..."))

        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VoiceAssistant::WakeLock").apply {
            acquire()
        }

        tts = TextToSpeech(this, this)
        commandProcessor = CommandProcessor(this) { reply ->
            speak(reply)
        }

        setupRecognizer()
        startListening()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
        }
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "assistant_reply")
    }

    private fun setupRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }

        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListening = false
            }

            override fun onError(error: Int) {
                isListening = false
                restartListening(delayMs = 500L)
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull()?.lowercase(Locale.ROOT)?.trim()
                if (!spoken.isNullOrEmpty()) {
                    handleSpeech(spoken)
                }
                restartListening(delayMs = 300L)
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun handleSpeech(spoken: String) {
        // Direct shortcut: "amar phone koi" works even without saying the wake word first
        if (spoken.contains("amar phone koi") || spoken.contains("where are you")) {
            val result = commandProcessor?.process(spoken) ?: ""
            broadcastLastCommand(spoken, result)
            return
        }

        if (awaitingCommand) {
            awaitingCommand = false
            val result = commandProcessor?.process(spoken) ?: ""
            broadcastLastCommand(spoken, result)
            return
        }

        val matchedWake = wakeWords.firstOrNull { spoken.contains(it) }
        if (matchedWake != null) {
            val remainder = spoken.substringAfter(matchedWake).trim()
            if (remainder.isNotEmpty()) {
                val result = commandProcessor?.process(remainder) ?: ""
                broadcastLastCommand(remainder, result)
            } else {
                awaitingCommand = true
                speak("Yes, I am listening.")
                broadcastLastCommand(spoken, "Awake - waiting for command")
            }
        }
    }

    private fun startListening() {
        handler.post {
            if (!isListening && speechRecognizer != null) {
                try {
                    isListening = true
                    speechRecognizer?.startListening(recognizerIntent)
                } catch (_: Exception) {
                    isListening = false
                    restartListening(delayMs = 1000L)
                }
            }
        }
    }

    private fun restartListening(delayMs: Long) {
        handler.postDelayed({ startListening() }, delayMs)
    }

    private fun broadcastLastCommand(heard: String, action: String) {
        val intent = Intent(ACTION_COMMAND_RESULT).apply {
            putExtra(EXTRA_HEARD, heard)
            putExtra(EXTRA_ACTION, action)
        }
        sendBroadcast(intent)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Voice Assistant Background Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Amar Voice Assistant")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        handler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        tts?.shutdown()
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "voice_assistant_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_COMMAND_RESULT = "com.voiceassistant.app.COMMAND_RESULT"
        const val EXTRA_HEARD = "heard"
        const val EXTRA_ACTION = "action"

        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
