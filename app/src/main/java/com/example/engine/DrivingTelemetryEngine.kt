package com.example.engine

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.DrivingExpenseEntity
import com.example.data.DrivingTripEntity
import com.example.data.RaniRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAG = "DrivingTelemetryEngine"

enum class DrivingExpenseCategory(val label: String) {
    FUEL("Fuel"),
    TOLL_TAX("Toll Tax"),
    MAINTENANCE("Maintenance"),
    PARKING_OTHER("Parking / Other");

    companion object {
        fun fromInput(raw: String): DrivingExpenseCategory {
            val norm = raw.trim().lowercase(Locale.ROOT)
            return when {
                "fuel" in norm || "petrol" in norm || "diesel" in norm || "gas" in norm || "ایندھن" in norm || "پٹرول" in norm -> FUEL
                "toll" in norm || "tax" in norm || "ٹول" in norm -> TOLL_TAX
                "maint" in norm || "service" in norm || "oil" in norm || "repair" in norm || "tyre" in norm || "مرمت" in norm -> MAINTENANCE
                else -> PARKING_OTHER
            }
        }
    }
}

data class DrivingExpenseTotals(
    val fuelCost: Double = 0.0,
    val fuelLiters: Double = 0.0,
    val tollCost: Double = 0.0,
    val maintenanceCost: Double = 0.0,
    val otherCost: Double = 0.0,
    val totalExpense: Double = 0.0,
    val totalDistanceKm: Double = 0.0,
    val totalDurationSeconds: Long = 0L,
    val calculatedMileageKmPerL: Double = 0.0,
    val costPerKm: Double = 0.0
)

data class DrivingTelemetryState(
    val isTripActive: Boolean = false,
    val activeTripId: Long? = null,
    val activeTripTitle: String = "Current Trip",
    val gpsStatusLabel: String = "GPS Ready",
    val hasLocationPermission: Boolean = false,
    val currentSpeedKmh: Double = 0.0,
    val avgSpeedKmh: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val activeDistanceKm: Double = 0.0,
    val activeDurationSeconds: Long = 0L,
    val activeEstimatedFuelLiters: Double = 0.0,
    val activeEstimatedFuelCost: Double = 0.0,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val vehicleKmPerLiter: Double = 14.0,
    val fuelPricePerLiter: Double = 265.0,
    val totals: DrivingExpenseTotals = DrivingExpenseTotals(),
    val recentTrips: List<DrivingTripEntity> = emptyList(),
    val recentExpenses: List<DrivingExpenseEntity> = emptyList(),
    val lastReportSummary: String = ""
)

/**
 * Driving Telemetry & Expense Engine:
 * - Real-time GPS & Maps tracking for distance, duration, speed, average & max speed
 * - Automatic mileage, fuel consumption & fuel cost computation
 * - Persistent Room tracking of Trips, Fuel, Toll Tax, Maintenance & Parking expenses + Reports
 */
class DrivingTelemetryEngine(
    context: Context,
    private val repository: RaniRepository,
    private val orchestrator: RaniOrchestratorEngine,
    private val onBanner: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(
        DrivingTelemetryState(hasLocationPermission = checkLocationPermission())
    )
    val state: StateFlow<DrivingTelemetryState> = _state.asStateFlow()

    private var timerJob: Job? = null
    private var lastFixLocation: Location? = null
    private var lastFixTimestampMs: Long = 0L
    private var activeTripStartedAtMs: Long = 0L
    private var lastPersistedElapsedSec: Long = 0L

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleLocationFix(location)
        }

        override fun onProviderEnabled(provider: String) {
            _state.value = _state.value.copy(gpsStatusLabel = "GPS Active ($provider)")
        }

        override fun onProviderDisabled(provider: String) {
            if (_state.value.isTripActive) {
                _state.value = _state.value.copy(gpsStatusLabel = "Waiting for GPS ($provider disabled)")
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    fun checkLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun refreshPermissionState() {
        val granted = checkLocationPermission()
        val prev = _state.value
        if (prev.hasLocationPermission != granted) {
            _state.value = prev.copy(
                hasLocationPermission = granted,
                gpsStatusLabel = if (granted) {
                    if (prev.isTripActive) "GPS Tracking Live" else "GPS Ready"
                } else {
                    "Location permission needed for live GPS"
                }
            )
        }
    }

    fun syncFuelConfigAndData(
        kmPerLiter: Double,
        fuelPricePerLiter: Double,
        trips: List<DrivingTripEntity>,
        expenses: List<DrivingExpenseEntity>
    ) {
        val safeKmL = kmPerLiter.coerceIn(1.0, 100.0)
        val safePrice = fuelPricePerLiter.coerceAtLeast(1.0)
        val totals = aggregateTotals(trips, expenses, safeKmL)
        val cur = _state.value
        val activeFuelL = computeFuelUsedLiters(cur.activeDistanceKm, safeKmL)
        val activeFuelCost = computeFuelCost(activeFuelL, safePrice)
        _state.value = cur.copy(
            vehicleKmPerLiter = safeKmL,
            fuelPricePerLiter = safePrice,
            recentTrips = trips,
            recentExpenses = expenses,
            totals = totals,
            activeEstimatedFuelLiters = activeFuelL,
            activeEstimatedFuelCost = activeFuelCost
        )
    }

    fun updateFuelConfig(kmPerLiter: Double, fuelPricePerLiter: Double) {
        scope.launch {
            repository.setDrivingFuelConfig(kmPerLiter, fuelPricePerLiter)
            onBanner(
                String.format(
                    Locale.US,
                    "Saved vehicle mileage %.1f km/L & fuel price %.0f/L",
                    kmPerLiter.coerceIn(1.0, 100.0),
                    fuelPricePerLiter.coerceAtLeast(1.0)
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startTrip(title: String = "") {
        if (_state.value.isTripActive) return
        val hasPerm = checkLocationPermission()
        val cleanTitle = title.trim().ifBlank { "Drive Trip" }
        val kmL = _state.value.vehicleKmPerLiter
        val price = _state.value.fuelPricePerLiter
        val startedMs = System.currentTimeMillis()
        activeTripStartedAtMs = startedMs
        lastPersistedElapsedSec = 0L
        lastFixLocation = null
        lastFixTimestampMs = 0L

        scope.launch {
            val id = repository.insertDrivingTrip(
                DrivingTripEntity(
                    title = cleanTitle,
                    startedAtMs = startedMs,
                    fuelEconomyKmPerL = kmL,
                    fuelPricePerL = price,
                    isActive = true
                )
            )
            _state.value = _state.value.copy(
                isTripActive = true,
                activeTripId = id,
                activeTripTitle = cleanTitle,
                hasLocationPermission = hasPerm,
                gpsStatusLabel = if (hasPerm) "Acquiring GPS lock…" else "Timer Active (Grant GPS for live speed)",
                currentSpeedKmh = 0.0,
                avgSpeedKmh = 0.0,
                maxSpeedKmh = 0.0,
                activeDistanceKm = 0.0,
                activeDurationSeconds = 0L,
                activeEstimatedFuelLiters = 0.0,
                activeEstimatedFuelCost = 0.0
            )
            startTripTicker()
            if (hasPerm) {
                registerLocationListeners()
            }
            orchestrator.recordDelegation(
                targetEngine = RaniEngineId.MOBILE_AUTOMATION,
                instruction = "Start Driving Telemetry Trip: $cleanTitle",
                outcomeSummary = "Tracking GPS distance, speed & fuel",
                succeeded = true
            )
            onBanner("Driving Telemetry started: $cleanTitle")
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerLocationListeners() {
        val lm = locationManager ?: return
        try {
            val mainLooper = Looper.getMainLooper()
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2_000L, 4f, locationListener, mainLooper)
                lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { seed ->
                    lastFixLocation = seed
                    lastFixTimestampMs = System.currentTimeMillis()
                    _state.value = _state.value.copy(
                        gpsStatusLabel = "GPS Active",
                        lastLatitude = seed.latitude,
                        lastLongitude = seed.longitude
                    )
                }
            }
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 4_000L, 10f, locationListener, mainLooper)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start GPS location updates", e)
            _state.value = _state.value.copy(gpsStatusLabel = "GPS unavailable: ${e.localizedMessage ?: "error"}")
        }
    }

    private fun unregisterLocationListeners() {
        try {
            locationManager?.removeUpdates(locationListener)
        } catch (_: Exception) {
        }
    }

    private fun startTripTicker() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && _state.value.isTripActive) {
                delay(1_000L)
                val elapsed = ((System.currentTimeMillis() - activeTripStartedAtMs) / 1_000L).coerceAtLeast(0L)
                val cur = _state.value
                val avgSpd = if (elapsed > 0L) (cur.activeDistanceKm / (elapsed / 3600.0)) else 0.0
                _state.value = cur.copy(
                    activeDurationSeconds = elapsed,
                    avgSpeedKmh = avgSpd
                )
                if (elapsed - lastPersistedElapsedSec >= 15L) {
                    lastPersistedElapsedSec = elapsed
                    persistCurrentTripSnapshot(isActive = true)
                }
            }
        }
    }

    private fun handleLocationFix(location: Location) {
        val cur = _state.value
        if (!cur.isTripActive) return

        val now = System.currentTimeMillis()
        val prev = lastFixLocation
        var deltaKm = 0.0
        if (prev != null) {
            val d = computeHaversineKm(prev.latitude, prev.longitude, location.latitude, location.longitude)
            val dtHours = ((now - lastFixTimestampMs).coerceAtLeast(500L)) / 3_600_000.0
            val impliedSpeed = if (dtHours > 0.0) d / dtHours else 0.0
            // Ignore GPS static jitter (< 4m) and unrealistic teleport spikes (> 240 km/h)
            if (d >= 0.004 && impliedSpeed <= 240.0) {
                deltaKm = d
                lastFixLocation = location
                lastFixTimestampMs = now
            }
        } else {
            lastFixLocation = location
            lastFixTimestampMs = now
        }

        val liveSpeedKmh = if (location.hasSpeed() && location.speed >= 0f) {
            (location.speed * 3.6).coerceIn(0.0, 240.0)
        } else if (deltaKm > 0.0 && lastFixTimestampMs > 0L) {
            val dtHours = ((now - lastFixTimestampMs).coerceAtLeast(1_000L)) / 3_600_000.0
            (deltaKm / dtHours).coerceIn(0.0, 240.0)
        } else {
            0.0
        }

        val updatedDist = cur.activeDistanceKm + deltaKm
        val fuelL = computeFuelUsedLiters(updatedDist, cur.vehicleKmPerLiter)
        val fuelCost = computeFuelCost(fuelL, cur.fuelPricePerLiter)
        val elapsed = ((now - activeTripStartedAtMs) / 1_000L).coerceAtLeast(1L)
        val avgSpd = updatedDist / (elapsed / 3600.0)

        _state.value = cur.copy(
            gpsStatusLabel = "GPS Live (${location.provider ?: "gps"})",
            currentSpeedKmh = liveSpeedKmh,
            avgSpeedKmh = avgSpd,
            maxSpeedKmh = maxOf(cur.maxSpeedKmh, liveSpeedKmh),
            activeDistanceKm = updatedDist,
            activeDurationSeconds = elapsed,
            activeEstimatedFuelLiters = fuelL,
            activeEstimatedFuelCost = fuelCost,
            lastLatitude = location.latitude,
            lastLongitude = location.longitude
        )
    }

    /**
     * Allows odometer/manual distance adjustment when GPS signal is stationary indoors or tested.
     */
    fun addManualDistanceKm(deltaKm: Double, simulatedSpeedKmh: Double? = null) {
        if (deltaKm <= 0.0) return
        val cur = _state.value
        val updatedDist = cur.activeDistanceKm + deltaKm
        val fuelL = computeFuelUsedLiters(updatedDist, cur.vehicleKmPerLiter)
        val fuelCost = computeFuelCost(fuelL, cur.fuelPricePerLiter)
        val elapsed = if (cur.isTripActive) {
            ((System.currentTimeMillis() - activeTripStartedAtMs) / 1_000L).coerceAtLeast(1L)
        } else {
            cur.activeDurationSeconds.coerceAtLeast(1L)
        }
        val speed = simulatedSpeedKmh ?: (updatedDist / (elapsed / 3600.0)).coerceIn(0.0, 180.0)
        _state.value = cur.copy(
            activeDistanceKm = updatedDist,
            currentSpeedKmh = speed,
            maxSpeedKmh = maxOf(cur.maxSpeedKmh, speed),
            avgSpeedKmh = updatedDist / (elapsed / 3600.0),
            activeEstimatedFuelLiters = fuelL,
            activeEstimatedFuelCost = fuelCost
        )
        if (cur.isTripActive) {
            scope.launch { persistCurrentTripSnapshot(isActive = true) }
        }
    }

    fun stopTrip() {
        val cur = _state.value
        if (!cur.isTripActive) return
        timerJob?.cancel()
        timerJob = null
        unregisterLocationListeners()

        val finalElapsed = ((System.currentTimeMillis() - activeTripStartedAtMs) / 1_000L).coerceAtLeast(1L)
        val avgSpd = cur.activeDistanceKm / (finalElapsed / 3600.0)
        val fuelL = computeFuelUsedLiters(cur.activeDistanceKm, cur.vehicleKmPerLiter)
        val fuelCost = computeFuelCost(fuelL, cur.fuelPricePerLiter)

        _state.value = cur.copy(
            isTripActive = false,
            gpsStatusLabel = "Trip Saved",
            currentSpeedKmh = 0.0,
            avgSpeedKmh = avgSpd,
            activeDurationSeconds = finalElapsed,
            activeEstimatedFuelLiters = fuelL,
            activeEstimatedFuelCost = fuelCost
        )

        scope.launch {
            persistCurrentTripSnapshot(isActive = false, finalDurationSec = finalElapsed)
            val summary = String.format(
                Locale.US,
                "Trip '%s' finished: %.2f km in %s, %.2f L fuel (%.0f cost).",
                cur.activeTripTitle,
                cur.activeDistanceKm,
                formatDurationClock(finalElapsed),
                fuelL,
                fuelCost
            )
            _state.value = _state.value.copy(lastReportSummary = summary)
            onBanner(summary)
        }
    }

    private suspend fun persistCurrentTripSnapshot(
        isActive: Boolean,
        finalDurationSec: Long? = null
    ) {
        val cur = _state.value
        val tripId = cur.activeTripId ?: return
        val duration = finalDurationSec ?: cur.activeDurationSeconds
        val avgSpd = if (duration > 0L) cur.activeDistanceKm / (duration / 3600.0) else 0.0
        val fuelL = computeFuelUsedLiters(cur.activeDistanceKm, cur.vehicleKmPerLiter)
        val fuelCost = computeFuelCost(fuelL, cur.fuelPricePerLiter)
        repository.updateDrivingTrip(
            DrivingTripEntity(
                id = tripId,
                title = cur.activeTripTitle,
                startedAtMs = activeTripStartedAtMs,
                endedAtMs = if (isActive) 0L else System.currentTimeMillis(),
                durationSeconds = duration,
                distanceKm = cur.activeDistanceKm,
                avgSpeedKmh = avgSpd,
                maxSpeedKmh = cur.maxSpeedKmh,
                fuelEconomyKmPerL = cur.vehicleKmPerLiter,
                fuelPricePerL = cur.fuelPricePerLiter,
                estimatedFuelLiters = fuelL,
                estimatedFuelCost = fuelCost,
                routeSummary = if (cur.lastLatitude != null && cur.lastLongitude != null) {
                    String.format(Locale.US, "Last GPS %.4f, %.4f", cur.lastLatitude, cur.lastLongitude)
                } else {
                    ""
                },
                isActive = isActive
            )
        )
    }

    fun logExpense(
        category: DrivingExpenseCategory,
        amount: Double,
        fuelLiters: Double = 0.0,
        odometerKm: Double = 0.0,
        notes: String = ""
    ) {
        if (amount <= 0.0) {
            onBanner("Enter a valid expense amount.")
            return
        }
        val effectiveLiters = if (category == DrivingExpenseCategory.FUEL && fuelLiters <= 0.0 && _state.value.fuelPricePerLiter > 0.0) {
            amount / _state.value.fuelPricePerLiter
        } else {
            fuelLiters.coerceAtLeast(0.0)
        }
        scope.launch {
            repository.insertDrivingExpense(
                DrivingExpenseEntity(
                    tripId = _state.value.activeTripId,
                    category = category.label,
                    amount = amount,
                    fuelLiters = effectiveLiters,
                    odometerKm = odometerKm.coerceAtLeast(0.0),
                    notes = notes.trim()
                )
            )
            onBanner(String.format(Locale.US, "Logged %s expense: %.0f", category.label, amount))
        }
    }

    fun deleteExpense(id: Long) {
        scope.launch { repository.deleteDrivingExpense(id) }
    }

    fun deleteTrip(id: Long) {
        scope.launch { repository.deleteDrivingTrip(id) }
    }

    fun generateReportSummary(): String {
        val st = _state.value
        val t = st.totals
        val report = buildString {
            appendLine("=== Rani AI Driving & Expense Report ===")
            if (st.isTripActive) {
                appendLine(
                    String.format(
                        Locale.US,
                        "Active Trip (%s): %.2f km | Speed %.1f km/h (Max %.1f) | Time %s | Est. Fuel %.2f L (%.0f)",
                        st.activeTripTitle,
                        st.activeDistanceKm,
                        st.currentSpeedKmh,
                        st.maxSpeedKmh,
                        formatDurationClock(st.activeDurationSeconds),
                        st.activeEstimatedFuelLiters,
                        st.activeEstimatedFuelCost
                    )
                )
            }
            appendLine(
                String.format(
                    Locale.US,
                    "Total Distance: %.2f km (%d trips, %s total drive time)",
                    t.totalDistanceKm,
                    st.recentTrips.size,
                    formatDurationClock(t.totalDurationSeconds)
                )
            )
            appendLine(
                String.format(
                    Locale.US,
                    "Fuel: %.0f (%.2f L) | Toll Tax: %.0f | Maintenance: %.0f | Other: %.0f",
                    t.fuelCost,
                    t.fuelLiters,
                    t.tollCost,
                    t.maintenanceCost,
                    t.otherCost
                )
            )
            appendLine(
                String.format(
                    Locale.US,
                    "Grand Total Expense: %.0f | Cost/km: %.2f | Avg Mileage: %.1f km/L",
                    t.totalExpense,
                    t.costPerKm,
                    t.calculatedMileageKmPerL
                )
            )
        }.trim()
        _state.value = st.copy(lastReportSummary = report)
        return report
    }

    fun release() {
        timerJob?.cancel()
        unregisterLocationListeners()
        scope.cancel()
    }

    companion object {
        fun computeHaversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val earthRadiusKm = 6371.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
            val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
            return earthRadiusKm * c
        }

        fun computeFuelUsedLiters(distanceKm: Double, kmPerLiter: Double): Double {
            val safeKmL = kmPerLiter.coerceAtLeast(0.5)
            return (distanceKm.coerceAtLeast(0.0) / safeKmL)
        }

        fun computeFuelCost(fuelLiters: Double, pricePerLiter: Double): Double =
            fuelLiters.coerceAtLeast(0.0) * pricePerLiter.coerceAtLeast(0.0)

        fun aggregateTotals(
            trips: List<DrivingTripEntity>,
            expenses: List<DrivingExpenseEntity>,
            defaultKmPerL: Double
        ): DrivingExpenseTotals {
            val totalDist = trips.sumOf { it.distanceKm }
            val totalDur = trips.sumOf { it.durationSeconds }
            var fuelCost = 0.0
            var fuelLiters = 0.0
            var tollCost = 0.0
            var maintenanceCost = 0.0
            var otherCost = 0.0

            expenses.forEach { exp ->
                when (DrivingExpenseCategory.fromInput(exp.category)) {
                    DrivingExpenseCategory.FUEL -> {
                        fuelCost += exp.amount
                        fuelLiters += exp.fuelLiters
                    }
                    DrivingExpenseCategory.TOLL_TAX -> tollCost += exp.amount
                    DrivingExpenseCategory.MAINTENANCE -> maintenanceCost += exp.amount
                    DrivingExpenseCategory.PARKING_OTHER -> otherCost += exp.amount
                }
            }
            val totalExp = fuelCost + tollCost + maintenanceCost + otherCost
            val calcMileage = if (fuelLiters > 0.01 && totalDist > 0.0) {
                totalDist / fuelLiters
            } else {
                defaultKmPerL
            }
            val costPerKm = if (totalDist > 0.05) totalExp / totalDist else 0.0

            return DrivingExpenseTotals(
                fuelCost = fuelCost,
                fuelLiters = fuelLiters,
                tollCost = tollCost,
                maintenanceCost = maintenanceCost,
                otherCost = otherCost,
                totalExpense = totalExp,
                totalDistanceKm = totalDist,
                totalDurationSeconds = totalDur,
                calculatedMileageKmPerL = calcMileage,
                costPerKm = costPerKm
            )
        }

        fun formatDurationClock(seconds: Long): String {
            val s = seconds.coerceAtLeast(0L)
            val hrs = s / 3600L
            val mins = (s % 3600L) / 60L
            val secs = s % 60L
            return if (hrs > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
            } else {
                String.format(Locale.US, "%02d:%02d", mins, secs)
            }
        }
    }
}
