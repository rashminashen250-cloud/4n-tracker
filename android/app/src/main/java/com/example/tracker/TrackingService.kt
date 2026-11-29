// language: Kotlin, file: android/app/src/main/java/com/example/tracker/TrackingService.kt
// *posts to GitHub Contents API — owner/repo/token/deviceId below*
package com.example.tracker

import android.app.*
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.*
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64
import java.util.concurrent.TimeUnit

class TrackingService : Service() {
    private lateinit var fused: FusedLocationProviderClient
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    // ---- change these ----
    private val owner = "rashminashen250-cloud"
    private val repo  = "4n-tracker"
    private val token = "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"
    private val deviceId = "phone1"
    // ----------------------

    private val api = "https://api.github.com/repos/$owner/$repo/contents"
    private val json = "application/json".toMediaType()

    private val cb = object : LocationCallback() {
        override fun onLocationResult(r: LocationResult) {
            r.lastLocation?.let { push(it) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        fused = LocationServices.getFusedLocationProviderClient(this)
        startForeground(1, notif("tracking"))
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 30_000)
            .setMinUpdateIntervalMillis(15_000).build()
        if (Shim.hasFine(this))
            fused.requestLocationUpdates(req, cb, Looper.getMainLooper())
    }

    private fun push(l: Location) {
        Thread {
            try {
                val now = System.currentTimeMillis() / 1000.0
                val (body, sha) = getFile("data/positions.json")
                val arr = if (body.isNullOrBlank()) JSONArray() else JSONArray(body)
                val rec = JSONObject()
                    .put("device", deviceId)
                    .put("lat", l.latitude).put("lon", l.longitude)
                    .put("acc", l.accuracy).put("speed", l.speed)
                    .put("bearing", l.bearing).put("battery", batteryPct())
                    .put("ts", now)
                val capped = JSONArray().put(rec)
                for (i in 0 until minOf(arr.length(), 499)) capped.put(arr.get(i))
                putFile("data/positions.json", capped.toString(), sha, "pos: $deviceId $now")

                val (lb, lsha) = getFile("data/latest.json")
                val latest = if (lb.isNullOrBlank()) JSONObject() else JSONObject(lb)
                latest.put(deviceId, rec)
                putFile("data/latest.json", latest.toString(), lsha, "latest: $deviceId")
            } catch (_: Exception) {}
        }.start()
    }

    private fun getFile(path: String): Pair<String?, String?> {
        val req = Request.Builder().url("$api/$path")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json").get().build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return null to null
            val o = JSONObject(r.body!!.string())
            val content = o.getString("content").replace("\n", "")
            val decoded = String(Base64.getDecoder().decode(content))
            return decoded to o.getString("sha")
        }
    }

    private fun putFile(path: String, content: String, sha: String?, msg: String) {
        val payload = JSONObject()
            .put("message", msg)
            .put("content", Base64.getEncoder().encodeToString(content.toByteArray()))
            .put("branch", "main")
        if (sha != null) payload.put("sha", sha)
        val req = Request.Builder().url("$api/$path")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .put(payload.toString().toRequestBody(json)).build()
        client.newCall(req).execute().use { it.close() }
    }

    private fun batteryPct(): Double {
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).toDouble()
    }

    private fun notif(t: String): Notification {
        val ch = NotificationChannel("t", "Tracking", NotificationManager.IMPORTANCE_LOW)
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        return NotificationCompat.Builder(this, "t")
            .setContentTitle("Location").setContentText(t)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation).setOngoing(true).build()
    }

    override fun onStartCommand(i: Intent?, f: Int, s: Int) = START_STICKY
    override fun onBind(i: Intent?) = null
}

object Shim {
    fun hasFine(ctx: Context): Boolean =
        androidx.core.content.ContextCompat.checkSelfPermission(
            ctx, android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
}
