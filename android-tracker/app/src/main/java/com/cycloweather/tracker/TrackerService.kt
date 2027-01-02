package com.cycloweather.tracker

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class TrackerService : Service() {

    companion object {
        const val PREFS_NAME = "cyclotracker_prefs"
        const val KEY_URL = "server_url"
        const val KEY_TOKEN = "admin_token"
        const val KEY_INTERVAL = "interval_min"
        const val KEY_RUNNING = "is_running"
        const val KEY_STATUS = "last_status"

        const val ACTION_START = "com.cycloweather.tracker.START"
        const val ACTION_STOP = "com.cycloweather.tracker.STOP"
        const val ACTION_TICK = "com.cycloweather.tracker.TICK"
        const val ACTION_STATUS_UPDATE = "com.cycloweather.tracker.STATUS_UPDATE"

        private const val CHANNEL_ID = "cyclotracker_channel"
        private const val NOTIF_ID = 1001
        private const val DEFAULT_URL = "https://cycloweather.frederic-jurie-d69.workers.dev"
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                    .putBoolean(KEY_RUNNING, false).apply()
                cancelAlarm()
                updateStatus("Stopped")
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, ACTION_TICK -> {
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                    .putBoolean(KEY_RUNNING, true).apply()
                startForeground(NOTIF_ID, buildNotification("Sending position..."))
                scheduleNextAlarm()
                sendCurrentLocation()
            }
        }
        return START_STICKY
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(
            CHANNEL_ID,
            "CycloTracker Background",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("CycloTracker active")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(text))
    }

    private fun scheduleNextAlarm() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val intervalMin = prefs.getInt(KEY_INTERVAL, 20).coerceAtLeast(5)
        val am = getSystemService(AlarmManager::class.java)
        val intent = Intent(this, AlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            this, 1, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = SystemClock.elapsedRealtime() + intervalMin * 60_000L
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
    }

    private fun cancelAlarm() {
        val am = getSystemService(AlarmManager::class.java)
        val intent = Intent(this, AlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            this, 1, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }

    private fun updateStatus(msg: String) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
            .putString(KEY_STATUS, msg).apply()
        sendBroadcast(Intent(ACTION_STATUS_UPDATE).setPackage(packageName))
    }

    private fun sendCurrentLocation() {
        val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            updateStatus("Missing location permission")
            return
        }

        val pm = getSystemService(PowerManager::class.java)
        val wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CycloTracker::LocLock")
        wakeLock.acquire(25_000L)

        val lm = getSystemService(LocationManager::class.java)
        val cancelSignal = CancellationSignal()
        var handled = false

        fun handleLocation(loc: Location?) {
            if (handled) return
            handled = true
            cancelSignal.cancel()
            if (loc == null) {
                updateStatus("${nowTime()} · No GPS/network fix")
                updateNotification("Last try ${nowTime()} (no fix)")
                if (wakeLock.isHeld) wakeLock.release()
                return
            }
            executor.execute {
                try {
                    postLocation(loc)
                } finally {
                    if (wakeLock.isHeld) wakeLock.release()
                }
            }
        }

        mainHandler.postDelayed({
            if (!handled) {
                val fallback = getBestLastKnown(lm)
                handleLocation(fallback)
            }
        }, 15_000L)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val req = LocationRequest.Builder(0)
                    .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                    .setDurationMillis(15_000L)
                    .setMaxUpdates(1)
                    .build()
                val provider = if (hasFine && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
                    LocationManager.FUSED_PROVIDER
                } else if (hasFine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    LocationManager.GPS_PROVIDER
                } else {
                    LocationManager.NETWORK_PROVIDER
                }
                lm.getCurrentLocation(provider, req, cancelSignal, executor) { loc ->
                    handleLocation(loc ?: getBestLastKnown(lm))
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val provider = if (hasFine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    LocationManager.GPS_PROVIDER
                } else {
                    LocationManager.NETWORK_PROVIDER
                }
                lm.getCurrentLocation(provider, cancelSignal, executor) { loc ->
                    handleLocation(loc ?: getBestLastKnown(lm))
                }
            } else {
                handleLocation(getBestLastKnown(lm))
            }
        } catch (e: SecurityException) {
            handleLocation(null)
        } catch (e: Exception) {
            handleLocation(getBestLastKnown(lm))
        }
    }

    @Suppress("MissingPermission")
    private fun getBestLastKnown(lm: LocationManager): Location? {
        val maxAgeMs = 10 * 60_000L
        val now = System.currentTimeMillis()
        val providers = listOfNotNull(
            LocationManager.GPS_PROVIDER,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        var best: Location? = null
        for (p in providers) {
            try {
                val l = lm.getLastKnownLocation(p) ?: continue
                if (now - l.time > maxAgeMs) continue
                if (best == null || l.accuracy < best.accuracy) {
                    best = l
                }
            } catch (_: Exception) {}
        }
        return best
    }

    private fun postLocation(loc: Location) {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val baseUrl = (prefs.getString(KEY_URL, DEFAULT_URL) ?: DEFAULT_URL).trim().trimEnd('/')
        val token = (prefs.getString(KEY_TOKEN, "") ?: "").trim()
        val intervalMin = prefs.getInt(KEY_INTERVAL, 20)

        var conn: HttpURLConnection? = null
        try {
            val url = URL("$baseUrl/api/track")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 10_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (token.isNotEmpty()) setRequestProperty("X-Admin-Token", token)
            }
            val body = JSONObject().apply {
                put("lat", loc.latitude)
                put("lon", loc.longitude)
                put("accuracy", loc.accuracy.toDouble())
            }.toString()

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            val code = conn.responseCode
            val resp = try {
                (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.readText() ?: ""
            } catch (_: Exception) { "" }

            val nextTime = SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(Date(System.currentTimeMillis() + intervalMin * 60_000L))

            if (code in 200..299) {
                val json = try { JSONObject(resp) } catch (_: Exception) { null }
                val kmText = if (json != null && !json.isNull("km")) " · km ${json.getInt("km")}" else ""
                val msg = "${nowTime()} · Sent$kmText (±${loc.accuracy.toInt()}m)"
                updateStatus(msg)
                updateNotification("$msg · Next $nextTime")
            } else {
                val msg = "${nowTime()} · HTTP $code"
                updateStatus(msg)
                updateNotification("Error HTTP $code · Next $nextTime")
            }
        } catch (e: Exception) {
            updateStatus("${nowTime()} · Net err: ${e.message}")
            updateNotification("Network error · retrying in ${intervalMin}m")
        } finally {
            conn?.disconnect()
        }
    }

    private fun nowTime(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}
