package com.sierra.launcher.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.sierra.launcher.data.apps.InstalledApp
import com.sierra.launcher.data.prefs.LauncherPrefsState
import com.sierra.launcher.data.prefs.TemperatureUnitPref
import com.sierra.launcher.data.prefs.WeatherLocationMode
import com.sierra.launcher.data.weather.GeocodedCity
import com.sierra.launcher.data.weather.WeatherDisplayState
import com.sierra.launcher.ui.components.ZuneWeatherIcon
import com.sierra.launcher.ui.theme.ZuneTheme
import com.sierra.launcher.ui.theme.zuneCased
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherSheet(
    weather: WeatherDisplayState?,
    prefs: LauncherPrefsState,
    installedApps: List<InstalledApp>,
    statusMessage: String?,
    onSearchCities: suspend (String) -> Result<List<GeocodedCity>>,
    onSelectCity: (GeocodedCity) -> Unit,
    onSelectUseCurrentLocation: () -> Unit,
    onSelectTemperatureUnit: (TemperatureUnitPref) -> Unit,
    onSelectTargetWeatherApp: (String?) -> Unit,
    onRefreshNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = ZuneTheme.palette
    val scope = rememberCoroutineScope()

    var cityQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<GeocodedCity>>(emptyList()) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var showTargetAppPicker by remember { mutableStateOf(false) }

    fun executeCitySearch() {
        val q = cityQuery.trim()
        if (q.length < 2) return
        scope.launch {
            isSearching = true
            searchError = null
            val res = onSearchCities(q)
            isSearching = false
            res.onSuccess { list ->
                searchResults = list
                if (list.isEmpty()) searchError = "no matching cities found"
            }.onFailure { err ->
                searchError = err.message ?: "city lookup failed"
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.sheetSurface,
        contentColor = palette.primaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "weather".zuneCased(),
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryText
            )

            // Current Weather Card
            if (weather != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.cardSurface,
                    border = BorderStroke(1.dp, palette.borderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ZuneWeatherIcon(
                                condition = weather.dailyCondition,
                                tint = palette.primaryAccent,
                                size = 32.dp
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(
                                    text = "${weather.currentTemp}${weather.unitSymbol} · ${weather.dailyCondition.label}"
                                        .zuneCased(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.primaryText
                                )
                                Text(
                                    text = "${weather.locationLabel} · high ${weather.highTemp}° / low ${weather.lowTemp}°"
                                        .zuneCased(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.secondaryText
                                )
                            }
                        }

                        TextButton(onClick = onRefreshNow) {
                            Text("refresh".zuneCased(), color = palette.primaryAccent)
                        }
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage.zuneCased(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.primaryAccent
                )
            }

            // Location Setup: Current Location (JIT Coarse) OR Manual City Search (0 permissions)
            Text(
                text = "location".zuneCased(),
                style = MaterialTheme.typography.labelMedium,
                color = palette.secondaryText
            )

            OutlinedButton(
                onClick = onSelectUseCurrentLocation,
                border = BorderStroke(
                    1.dp,
                    if (prefs.weatherLocationMode == WeatherLocationMode.AUTO_COARSE_LOCATION) {
                        palette.primaryAccent
                    } else {
                        palette.borderHairline
                    }
                ),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.primaryText),
                modifier = Modifier.fillMaxWidth()
            ) {
                val activeTag =
                    if (prefs.weatherLocationMode == WeatherLocationMode.AUTO_COARSE_LOCATION) " (active)" else ""
                Text("use automatic coarse location$activeTag".zuneCased())
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = cityQuery,
                    onValueChange = { cityQuery = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = (prefs.weatherCityLabel ?: "search city (no permissions)...").zuneCased(),
                            color = palette.secondaryText
                        )
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { executeCitySearch() }),
                    modifier = Modifier.weight(1f)
                )

                OutlinedButton(
                    onClick = { executeCitySearch() },
                    enabled = !isSearching && cityQuery.trim().length >= 2
                ) {
                    Text((if (isSearching) "..." else "find").zuneCased())
                }
            }

            if (searchError != null) {
                Text(
                    text = searchError!!.zuneCased(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.secondaryAccent
                )
            }

            if (searchResults.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(searchResults) { city ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = palette.cardSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectCity(city)
                                    searchResults = emptyList()
                                    cityQuery = ""
                                }
                        ) {
                            Text(
                                text = city.displayLabel.zuneCased(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.primaryText,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            // Units
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "units:".zuneCased(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.secondaryText
                )
                listOf(
                    TemperatureUnitPref.AUTO_LOCALE to "auto",
                    TemperatureUnitPref.FAHRENHEIT to "°f",
                    TemperatureUnitPref.CELSIUS to "°c"
                ).forEach { (unitPref, label) ->
                    FilterChip(
                        selected = prefs.temperatureUnitPref == unitPref,
                        onClick = { onSelectTemperatureUnit(unitPref) },
                        label = { Text(label.zuneCased()) }
                    )
                }
            }

            // Target Weather App on Home Tap
            val selectedWeatherApp = remember(installedApps, prefs.weatherTargetAppPackage) {
                installedApps.firstOrNull { it.packageName == prefs.weatherTargetAppPackage }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "on home weather tap".zuneCased(),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.secondaryText
                    )
                    Text(
                        text = (selectedWeatherApp?.label ?: "open this weather sheet").zuneCased(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.primaryText
                    )
                }
                TextButton(onClick = { showTargetAppPicker = true }) {
                    Text("change".zuneCased(), color = palette.primaryAccent)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    if (showTargetAppPicker) {
        AppPickerDialog(
            title = "weather tap app",
            installedApps = installedApps,
            allowClearOption = true,
            clearOptionLabel = "none (open weather sheet)",
            onSelectApp = { app ->
                onSelectTargetWeatherApp(app?.packageName)
            },
            onDismiss = { showTargetAppPicker = false }
        )
    }
}
