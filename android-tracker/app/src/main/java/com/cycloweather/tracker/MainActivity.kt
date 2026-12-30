package com.cycloweather.tracker

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : android.app.Activity() {

    private val intervals = listOf(10, 15, 20, 30, 60)
    private lateinit var urlInput: EditText
    private lateinit var tokenInput: EditText
    private lateinit var intervalSpinner: Spinner
    private lateinit var statusText: TextView
    private lateinit var toggleBtn: Button

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshUiState()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(TrackerService.PREFS_NAME, MODE_PRIVATE)
        val dp = resources.displayMetrics.density
        fun pad(v: Int) = (v * dp).toInt()

        val root = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F172A"))
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad(20), pad(36), pad(20), pad(24))
        }
        root.addView(col)

        val title = TextView(this).apply {
            text = "🚴 CycloTracker"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#34D399"))
        }
        val subtitle = TextView(this).apply {
            text = "Low-power background GPS for CycloWeather Live"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, pad(4), 0, pad(16))
        }
        col.addView(title)
        col.addView(subtitle)

        fun addLabel(text: String) {
            col.addView(TextView(this).apply {
                this.text = text
                textSize = 12f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, pad(12), 0, pad(4))
            })
        }

        addLabel("SERVER URL")
        urlInput = EditText(this).apply {
            setText(prefs.getString(TrackerService.KEY_URL, "https://cycloweather.frederic-jurie-d69.workers.dev"))
            setTextColor(Color.parseColor("#F1F5F9"))
            setBackgroundColor(Color.parseColor("#1E293B"))
            setPadding(pad(12), pad(10), pad(12), pad(10))
            inputType = InputType.TYPE_TEXT_VARIATION_URI
        }
        col.addView(urlInput)

        addLabel("ADMIN TOKEN (optional)")
        tokenInput = EditText(this).apply {
            setText(prefs.getString(TrackerService.KEY_TOKEN, ""))
            hint = "Leave empty if not set"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.parseColor("#F1F5F9"))
            setBackgroundColor(Color.parseColor("#1E293B"))
            setPadding(pad(12), pad(10), pad(12), pad(10))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        col.addView(tokenInput)

        addLabel("SEND INTERVAL")
        intervalSpinner = Spinner(this).apply {
            setBackgroundColor(Color.parseColor("#1E293B"))
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                intervals.map { "$it min" }
            )
            val savedInterval = prefs.getInt(TrackerService.KEY_INTERVAL, 20)
            val idx = intervals.indexOf(savedInterval).takeIf { it >= 0 } ?: 2
            setSelection(idx)
        }
        col.addView(intervalSpinner)

        statusText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, pad(18), 0, pad(12))
        }
        col.addView(statusText)

        fun makeButton(label: String, bgHex: String, onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor(bgHex))
                gravity = Gravity.CENTER
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = pad(10) }
                layoutParams = lp
                setPadding(pad(12), pad(14), pad(12), pad(14))
                setOnClickListener { onClick() }
            }
        }

        toggleBtn = makeButton("Start Tracking", "#10B981") { onToggleTracking() }
        col.addView(toggleBtn)

        col.addView(makeButton("⚡ Allow Unrestricted Battery (Pixel)", "#334155") {
            requestBatteryExemption()
        })

        col.addView(makeButton("🗺️ Open CycloWeather Map", "#0284C7") {
            saveInputs()
            val url = urlInput.text.toString().trim().trimEnd('/') + "/?admin=1"
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        })

        setContentView(root)
        refreshUiState()
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(TrackerService.ACTION_STATUS_UPDATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(statusReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(statusReceiver, filter)
        }
        refreshUiState()
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(statusReceiver)
        saveInputs()
    }

    private fun saveInputs() {
        val prefs = getSharedPreferences(TrackerService.PREFS_NAME, MODE_PRIVATE)
        val interval = intervals.getOrElse(intervalSpinner.selectedItemPosition) { 20 }
        prefs.edit()
            .putString(TrackerService.KEY_URL, urlInput.text.toString().trim())
            .putString(TrackerService.KEY_TOKEN, tokenInput.text.toString().trim())
            .putInt(TrackerService.KEY_INTERVAL, interval)
            .apply()
    }

    private fun refreshUiState() {
        val prefs = getSharedPreferences(TrackerService.PREFS_NAME, MODE_PRIVATE)
        val running = prefs.getBoolean(TrackerService.KEY_RUNNING, false)
        val status = prefs.getString(TrackerService.KEY_STATUS, "Idle") ?: "Idle"
        statusText.text = "Status: $status"
        if (running) {
            toggleBtn.text = "⏹ Stop Tracking"
            toggleBtn.setBackgroundColor(Color.parseColor("#DC2626"))
        } else {
            toggleBtn.text = "▶ Start Tracking"
            toggleBtn.setBackgroundColor(Color.parseColor("#10B981"))
        }
    }

    private fun onToggleTracking() {
        saveInputs()
        val prefs = getSharedPreferences(TrackerService.PREFS_NAME, MODE_PRIVATE)
        val running = prefs.getBoolean(TrackerService.KEY_RUNNING, false)
        if (running) {
            startService(Intent(this, TrackerService::class.java).setAction(TrackerService.ACTION_STOP))
        } else {
            if (!ensurePermissions()) return
            startForegroundService(Intent(this, TrackerService::class.java).setAction(TrackerService.ACTION_START))
        }
    }

    private fun ensurePermissions(): Boolean {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
            needed.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), 101)
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Select 'Allow all the time' for background tracking", Toast.LENGTH_LONG).show()
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 102)
            return false
        }
        return true
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            if (ensurePermissions()) {
                startForegroundService(Intent(this, TrackerService::class.java).setAction(TrackerService.ACTION_START))
            }
        } else if (requestCode == 102 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startForegroundService(Intent(this, TrackerService::class.java).setAction(TrackerService.ACTION_START))
        }
    }

    private fun requestBatteryExemption() {
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            Toast.makeText(this, "Battery already unrestricted!", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
        startActivity(intent)
    }
}
