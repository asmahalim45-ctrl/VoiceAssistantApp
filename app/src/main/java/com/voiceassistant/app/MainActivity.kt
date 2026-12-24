package com.voiceassistant.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var toggleServiceBtn: Button
    private lateinit var enableAccessibilityBtn: Button
    private lateinit var batteryOptBtn: Button
    private lateinit var lastCommandText: TextView

    private val commandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val heard = intent?.getStringExtra(VoiceForegroundService.EXTRA_HEARD) ?: ""
            val action = intent?.getStringExtra(VoiceForegroundService.EXTRA_ACTION) ?: ""
            lastCommandText.text = "Last command: \"$heard\" -> $action"
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true
        if (micGranted) {
            startVoiceService()
        } else {
            Toast.makeText(this, "Microphone permission is required.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        toggleServiceBtn = findViewById(R.id.toggleServiceBtn)
        enableAccessibilityBtn = findViewById(R.id.enableAccessibilityBtn)
        batteryOptBtn = findViewById(R.id.batteryOptBtn)
        lastCommandText = findViewById(R.id.lastCommandText)

        toggleServiceBtn.setOnClickListener {
            if (VoiceForegroundService.isRunning) {
                stopVoiceService()
            } else {
                requestPermissionsAndStart()
            }
        }

        enableAccessibilityBtn.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        batteryOptBtn.setOnClickListener {
            requestIgnoreBatteryOptimization()
        }

        updateUi()
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(VoiceForegroundService.ACTION_COMMAND_RESULT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(commandReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(commandReceiver, filter)
        }
        updateUi()
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(commandReceiver)
    }

    private fun requestPermissionsAndStart() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isEmpty()) {
            startVoiceService()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun startVoiceService() {
        val intent = Intent(this, VoiceForegroundService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        statusText.text = "Status: Running in background"
        toggleServiceBtn.text = "Stop Background Assistant"
    }

    private fun stopVoiceService() {
        stopService(Intent(this, VoiceForegroundService::class.java))
        statusText.text = "Status: Stopped"
        toggleServiceBtn.text = "Start Background Assistant"
    }

    @SuppressLint("BatteryLife")
    private fun requestIgnoreBatteryOptimization() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        } else {
            Toast.makeText(this, "Battery optimization already disabled.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateUi() {
        if (VoiceForegroundService.isRunning) {
            statusText.text = "Status: Running in background"
            toggleServiceBtn.text = "Stop Background Assistant"
        } else {
            statusText.text = "Status: Stopped"
            toggleServiceBtn.text = "Start Background Assistant"
        }
    }
}
