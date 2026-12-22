package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddRoad
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.DrivingExpenseCategory
import com.example.engine.DrivingTelemetryEngine
import com.example.engine.DrivingTelemetryState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet
import java.util.Locale

@Composable
fun DrivingTelemetrySection(
    state: DrivingTelemetryState,
    onRequestLocationPermission: () -> Unit,
    onStartTrip: (String) -> Unit,
    onStopTrip: () -> Unit,
    onAddManualDistanceKm: (Double) -> Unit,
    onSaveFuelConfig: (Double, Double) -> Unit,
    onLogExpense: (DrivingExpenseCategory, Double, Double, Double, String) -> Unit,
    onDeleteExpense: (Long) -> Unit,
    onDeleteTrip: (Long) -> Unit,
    onGenerateReport: () -> String,
    onSpeakReport: (String) -> Unit,
    onOpenMapsPlaces: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var tripTitleInput by remember { mutableStateOf("") }
    var kmPerLiterInput by remember(state.vehicleKmPerLiter) {
        mutableStateOf(String.format(Locale.US, "%.1f", state.vehicleKmPerLiter))
    }
    var fuelPriceInput by remember(state.fuelPricePerLiter) {
        mutableStateOf(String.format(Locale.US, "%.0f", state.fuelPricePerLiter))
    }
    var selectedCategory by remember { mutableStateOf(DrivingExpenseCategory.FUEL) }
    var expenseAmountInput by remember { mutableStateOf("") }
    var expenseNotesInput by remember { mutableStateOf("") }
    var expenseOdometerInput by remember { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (state.isTripActive) EmeraldSuccess.copy(alpha = 0.7f) else ElectricCyan.copy(alpha = 0.35f),
                RoundedCornerShape(22.dp)
            )
            .testTag("driving_telemetry_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = if (state.isTripActive) EmeraldSuccess else ElectricCyan
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Driving Telemetry & Expenses",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = state.gpsStatusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isTripActive) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!state.hasLocationPermission) {
                    OutlinedButton(
                        onClick = onRequestLocationPermission,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("driving_grant_gps_button")
                    ) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Allow GPS")
                    }
                }
            }

            // Live Telemetry Readout Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryStatBox(
                    label = "Speed",
                    value = String.format(Locale.US, "%.1f km/h", state.currentSpeedKmh),
                    sub = String.format(Locale.US, "Max %.0f", state.maxSpeedKmh),
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                TelemetryStatBox(
                    label = "Distance",
                    value = String.format(Locale.US, "%.2f km", state.activeDistanceKm),
                    sub = DrivingTelemetryEngine.formatDurationClock(state.activeDurationSeconds),
                    accent = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
                TelemetryStatBox(
                    label = "Est. Fuel",
                    value = String.format(Locale.US, "%.2f L", state.activeEstimatedFuelLiters),
                    sub = String.format(Locale.US, "Cost %.0f", state.activeEstimatedFuelCost),
                    accent = NeonViolet,
                    modifier = Modifier.weight(1f)
                )
            }

            // Trip Title + Start / Stop Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = tripTitleInput,
                    onValueChange = { tripTitleInput = it },
                    label = { Text("Trip name (e.g. Office / Lahore)") },
                    singleLine = true,
                    enabled = !state.isTripActive,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("driving_trip_title_input")
                )
                Button(
                    onClick = {
                        if (state.isTripActive) {
                            onStopTrip()
                        } else {
                            onStartTrip(tripTitleInput)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isTripActive) LotusCoral else EmeraldSuccess,
                        contentColor = if (state.isTripActive) Color.White else MidnightIndigo
                    ),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("driving_start_stop_trip_button")
                ) {
                    Icon(
                        imageVector = if (state.isTripActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isTripActive) "Stop Trip" else "Start Trip"
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (state.isTripActive) "Stop" else "Start", fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = { onAddManualDistanceKm(1.0) },
                    modifier = Modifier.testTag("driving_add_1km_chip"),
                    label = { Text("+1 km Odometer") },
                    leadingIcon = { Icon(Icons.Rounded.AddRoad, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = false,
                    onClick = { onOpenMapsPlaces("petrol pump fuel station near me") },
                    modifier = Modifier.testTag("driving_nearby_fuel_chip"),
                    label = { Text("Nearby Fuel") },
                    leadingIcon = { Icon(Icons.Rounded.LocalGasStation, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = false,
                    onClick = { onOpenMapsPlaces("traffic and toll route") },
                    modifier = Modifier.testTag("driving_maps_route_chip"),
                    label = { Text("Live Maps") },
                    leadingIcon = { Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }

            // Mileage & Fuel Price Configuration
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = kmPerLiterInput,
                    onValueChange = { kmPerLiterInput = it },
                    label = { Text("Mileage (km/L)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("driving_km_per_liter_input")
                )
                OutlinedTextField(
                    value = fuelPriceInput,
                    onValueChange = { fuelPriceInput = it },
                    label = { Text("Fuel Price/L") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("driving_fuel_price_input")
                )
                OutlinedButton(
                    onClick = {
                        val kml = kmPerLiterInput.toDoubleOrNull() ?: state.vehicleKmPerLiter
                        val price = fuelPriceInput.toDoubleOrNull() ?: state.fuelPricePerLiter
                        onSaveFuelConfig(kml, price)
                    },
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("driving_save_fuel_config_button")
                ) {
                    Text("Save")
                }
            }

            // Expense Logger
            Text(
                text = "Log Driving Expense (Fuel, Toll Tax, Maintenance)",
                style = MaterialTheme.typography.labelLarge,
                color = ElectricCyan
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DrivingExpenseCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        modifier = Modifier.testTag("expense_cat_${cat.name}"),
                        label = { Text(cat.label) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = expenseAmountInput,
                    onValueChange = { expenseAmountInput = it },
                    label = { Text("Amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("driving_expense_amount_input")
                )
                OutlinedTextField(
                    value = expenseOdometerInput,
                    onValueChange = { expenseOdometerInput = it },
                    label = { Text("Odo km") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("driving_expense_odometer_input")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = expenseNotesInput,
                    onValueChange = { expenseNotesInput = it },
                    label = { Text("Notes (station, toll plaza, oil change)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("driving_expense_notes_input")
                )
                Button(
                    onClick = {
                        val amt = expenseAmountInput.toDoubleOrNull() ?: 0.0
                        val odo = expenseOdometerInput.toDoubleOrNull() ?: 0.0
                        if (amt > 0.0) {
                            onLogExpense(selectedCategory, amt, 0.0, odo, expenseNotesInput)
                            expenseAmountInput = ""
                            expenseNotesInput = ""
                            expenseOdometerInput = ""
                        }
                    },
                    enabled = (expenseAmountInput.toDoubleOrNull() ?: 0.0) > 0.0,
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("driving_log_expense_button")
                ) {
                    Text("Log")
                }
            }

            // Cumulative Summary & Report Actions
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val t = state.totals
                    Text(
                        text = String.format(
                            Locale.US,
                            "Total: %.1f km • Grand Expense: %.0f • Cost/km: %.2f • Avg: %.1f km/L",
                            t.totalDistanceKm,
                            t.totalExpense,
                            t.costPerKm,
                            t.calculatedMileageKmPerL
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "Fuel: %.0f (%.1f L) | Toll: %.0f | Maint: %.0f | Other: %.0f",
                            t.fuelCost,
                            t.fuelLiters,
                            t.tollCost,
                            t.maintenanceCost,
                            t.otherCost
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onGenerateReport() },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("driving_generate_report_button")
                ) {
                    Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Report")
                }
                Button(
                    onClick = {
                        val rep = onGenerateReport()
                        onSpeakReport(rep)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("driving_speak_report_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Speak Report")
                }
            }

            if (state.lastReportSummary.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF101936),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.lastReportSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (state.recentTrips.isNotEmpty()) {
                Text("Recent Trips", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                state.recentTrips.take(3).forEach { trip ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsCar,
                            contentDescription = null,
                            tint = if (trip.isActive) EmeraldSuccess else ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${trip.title} • ${String.format(Locale.US, "%.2f km", trip.distanceKm)} (${DrivingTelemetryEngine.formatDurationClock(trip.durationSeconds)})",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Avg %.1f km/h • Max %.1f • Fuel %.2f L (%.0f)",
                                    trip.avgSpeedKmh,
                                    trip.maxSpeedKmh,
                                    trip.estimatedFuelLiters,
                                    trip.estimatedFuelCost
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onDeleteTrip(trip.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete trip")
                        }
                    }
                }
            }

            if (state.recentExpenses.isNotEmpty()) {
                Text("Recent Expenses", style = MaterialTheme.typography.labelMedium, color = NeonViolet)
                state.recentExpenses.take(4).forEach { exp ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${exp.category}: ${String.format(Locale.US, "%.0f", exp.amount)}" +
                                    if (exp.fuelLiters > 0.0) String.format(Locale.US, " (%.2f L)", exp.fuelLiters) else "",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (exp.notes.isNotBlank() || exp.odometerKm > 0.0) {
                                Text(
                                    text = buildString {
                                        if (exp.notes.isNotBlank()) append(exp.notes)
                                        if (exp.odometerKm > 0.0) {
                                            if (isNotEmpty()) append(" • ")
                                            append(String.format(Locale.US, "Odo %.0f km", exp.odometerKm))
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDeleteExpense(exp.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete expense")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryStatBox(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF121633),
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = accent)
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFB8C0D9),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
