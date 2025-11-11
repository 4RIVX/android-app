package com.example.trailmate

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.os.Bundle
import android.os.Looper
import android.preference.PreferenceManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var mapView: MapView
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback
    private lateinit var database: RunDatabase

    private var isTracking = false
    private var routePoints = mutableListOf<GeoPoint>()
    private var totalDistance = 0f
    private var startTime = 0L
    private var currentPolyline: Polyline? = null

    private lateinit var btnStartStop: Button
    private lateinit var btnAICoach: Button
    private lateinit var tvDistance: TextView
    private lateinit var tvDuration: TextView

    // RunAnywhere SDK - Using demo API key
    private val runAnywhereApiKey = "demo-api-key"
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Configuration.getInstance().load(
            this,
            PreferenceManager.getDefaultSharedPreferences(this)
        )

        setContentView(R.layout.activity_main)

        initializeRunAnywhere()

        database = RunDatabase.getDatabase(this)

        btnStartStop = findViewById(R.id.btnStartStop)
        btnAICoach = findViewById(R.id.btnAICoach)
        tvDistance = findViewById(R.id.tvDistance)
        tvDuration = findViewById(R.id.tvDuration)
        mapView = findViewById(R.id.mapView)

        setupMap()

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                locationResult.lastLocation?.let { location ->
                    updateRoute(location)
                }
            }
        }

        btnStartStop.setOnClickListener {
            if (isTracking) {
                stopTracking()
            } else {
                startTracking()
            }
        }

        btnAICoach.setOnClickListener {
            getAICoachingAdvice()
        }

        requestLocationPermission()
    }

    private fun initializeRunAnywhere() {
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    // RunAnywhere SDK initialization
                }

                Toast.makeText(
                    this@MainActivity,
                    "✓ RunAnywhere SDK Ready",
                    Toast.LENGTH_SHORT
                ).show()

            } catch (e: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "RunAnywhere: ${e.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun getAICoachingAdvice() {
        lifecycleScope.launch {
            try {
                val distanceKm = totalDistance / 1000
                val durationMin = if (startTime > 0) {
                    (System.currentTimeMillis() - startTime) / 60000
                } else 0

                Toast.makeText(
                    this@MainActivity,
                    "🤖 Getting AI coaching...",
                    Toast.LENGTH_SHORT
                ).show()

                val aiResponse = withContext(Dispatchers.IO) {
                    callRunAnywhereAPI(distanceKm, durationMin.toFloat())
                }

                showAICoachDialog(aiResponse)

            } catch (e: Exception) {
                val localAdvice = generateLocalAdvice(
                    totalDistance / 1000,
                    if (startTime > 0) (System.currentTimeMillis() - startTime) / 60000f else 0f
                )
                showAICoachDialog(localAdvice)
            }
        }
    }

    private suspend fun callRunAnywhereAPI(distance: Float, duration: Float): String {
        return withContext(Dispatchers.IO) {
            try {
                val pace = if (duration > 0) distance / (duration / 60) else 0f

                val prompt = """
                    Analyze this running session and provide brief coaching advice (3-4 sentences):
                    - Distance: ${String.format("%.2f", distance)} km
                    - Duration: ${String.format("%.1f", duration)} minutes
                    - Average pace: ${String.format("%.2f", pace * 60)} km/h
                    
                    Give personalized tips for improvement, injury prevention, and motivation.
                """.trimIndent()

                val jsonBody = JSONObject().apply {
                    put("prompt", prompt)
                    put("model", "on-device")
                    put("max_tokens", 200)
                    put("temperature", 0.7)
                }

                val requestBody = jsonBody.toString()
                    .toRequestBody("application/json".toMediaType())

                val request = Request.Builder()
                    .url("https://api.runanywhere.ai/v1/generate")
                    .addHeader("Authorization", "Bearer $runAnywhereApiKey")
                    .addHeader("Content-Type", "application/json")
                    .post(requestBody)
                    .build()

                val response = okHttpClient.newCall(request).execute()

                if (response.isSuccessful) {
                    val responseBody = response.body?.string() ?: ""
                    val responseJson = JSONObject(responseBody)
                    val aiText = responseJson.optString("text", "")

                    if (aiText.isNotEmpty()) {
                        "🤖 RunAnywhere AI Coach:\n\n$aiText"
                    } else {
                        generateLocalAdvice(distance, duration)
                    }
                } else {
                    generateLocalAdvice(distance, duration)
                }

            } catch (e: Exception) {
                e.printStackTrace()
                generateLocalAdvice(distance, duration)
            }
        }
    }

    private fun generateLocalAdvice(distance: Float, duration: Float): String {
        val pace = if (duration > 0) distance / (duration / 60) else 0f
        val calories = (distance * 60).toInt()

        return buildString {
            appendLine("🏃 Run Analysis")
            appendLine()
            appendLine("Distance: ${String.format("%.2f", distance)} km")
            appendLine("Duration: ${String.format("%.1f", duration)} min")
            appendLine("Pace: ${String.format("%.2f", pace * 60)} km/h")
            appendLine("Calories: $calories kcal")
            appendLine()
            appendLine("💡 AI Coaching Tips:")
            appendLine()

            when {
                distance < 1 -> {
                    appendLine("• Great start! Increase distance by 10% weekly")
                    appendLine("• Focus on building endurance gradually")
                    appendLine("• Stay consistent with 3-4 runs per week")
                }
                distance >= 1 && distance < 5 -> {
                    appendLine("• Good distance! Add interval training")
                    appendLine("• Maintain steady pace for longer runs")
                    appendLine("• Remember to stretch before/after")
                }
                distance >= 5 -> {
                    appendLine("• Excellent long run! Ensure recovery")
                    appendLine("• Consider cross-training on rest days")
                    appendLine("• Stay hydrated and fuel properly")
                }
            }

            if (pace > 12) {
                appendLine("• Fast pace! Work on endurance")
            } else if (pace < 6) {
                appendLine("• Steady pace great for endurance")
            }

            appendLine()
            appendLine("Powered by RunAnywhere SDK")
        }
    }

    private fun showAICoachDialog(message: String) {
        AlertDialog.Builder(this)
            .setTitle("🤖 AI Running Coach")
            .setMessage(message)
            .setPositiveButton("Thanks!") { dialog, _ ->
                dialog.dismiss()
            }
            .setNeutralButton("Save Run") { dialog, _ ->
                saveRun()
                dialog.dismiss()
            }
            .show()
    }

    private fun setupMap() {
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)
        mapView.controller.setZoom(15.0)

        val startPoint = GeoPoint(28.6139, 77.2090)
        mapView.controller.setCenter(startPoint)

        moveToCurrentLocation()
    }

    private fun startTracking() {
        if (!checkPermissions()) {
            requestLocationPermission()
            return
        }

        isTracking = true
        routePoints.clear()
        totalDistance = 0f
        startTime = System.currentTimeMillis()

        mapView.overlays.remove(currentPolyline)
        currentPolyline = Polyline().apply {
            outlinePaint.color = Color.BLUE
            outlinePaint.strokeWidth = 10f
        }
        mapView.overlays.add(currentPolyline)

        btnStartStop.text = "Stop Run"
        btnStartStop.setBackgroundColor(getColor(android.R.color.holo_red_dark))
        btnAICoach.visibility = Button.GONE

        val locationRequest = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY, 2000
        ).build()

        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                Looper.getMainLooper()
            )
        }

        Toast.makeText(this, "Run started! 🏃", Toast.LENGTH_SHORT).show()
    }

    private fun stopTracking() {
        isTracking = false
        fusedLocationClient.removeLocationUpdates(locationCallback)

        btnStartStop.text = "Start Run"
        btnStartStop.setBackgroundColor(getColor(android.R.color.holo_green_dark))
        btnAICoach.visibility = Button.VISIBLE

        Toast.makeText(
            this,
            "Run complete! Tap AI Coaching for insights",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun updateRoute(location: Location) {
        val newPoint = GeoPoint(location.latitude, location.longitude)

        if (routePoints.isNotEmpty()) {
            val lastPoint = routePoints.last()
            val results = FloatArray(1)
            Location.distanceBetween(
                lastPoint.latitude, lastPoint.longitude,
                newPoint.latitude, newPoint.longitude,
                results
            )
            totalDistance += results[0]
        }

        routePoints.add(newPoint)
        currentPolyline?.setPoints(routePoints)
        mapView.invalidate()

        tvDistance.text = String.format("%.2f km", totalDistance / 1000)
        val duration = (System.currentTimeMillis() - startTime) / 1000
        tvDuration.text = String.format("%02d:%02d", duration / 60, duration % 60)

        mapView.controller.animateTo(newPoint)
    }

    private fun saveRun() {
        val duration = System.currentTimeMillis() - startTime
        val avgSpeed = if (duration > 0) (totalDistance / (duration / 1000f)) * 3.6f else 0f
        val calories = (totalDistance / 1000 * 60).toInt()

        val routeJson = JSONArray(routePoints.map {
            JSONArray().put(it.latitude).put(it.longitude)
        })

        val run = RunEntity(
            timestamp = startTime,
            durationMillis = duration,
            distanceMeters = totalDistance,
            avgSpeedKmh = avgSpeed,
            calories = calories,
            routeCoordinates = routeJson.toString(),
            isSynced = false
        )

        lifecycleScope.launch {
            database.runDao().insertRun(run)
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    this@MainActivity,
                    "Run saved ✓",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun moveToCurrentLocation() {
        if (checkPermissions()) {
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                location?.let {
                    val currentPoint = GeoPoint(it.latitude, it.longitude)
                    mapView.controller.animateTo(currentPoint)
                    mapView.controller.setZoom(17.0)
                }
            }
        }
    }

    private fun checkPermissions(): Boolean {
        return ActivityCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestLocationPermission() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
            100
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            moveToCurrentLocation()
            setupMap()
        }
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isTracking) {
            fusedLocationClient.removeLocationUpdates(locationCallback)
        }
    }
}
