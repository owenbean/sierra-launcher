package com.sierra.launcher.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sierraDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sierra_launcher_prefs"
)

enum class WeatherLocationMode {
    UNCONFIGURED,
    MANUAL_CITY,
    AUTO_COARSE_LOCATION
}

enum class TemperatureUnitPref(val displayName: String) {
    AUTO_LOCALE("Auto (System Locale)"),
    FAHRENHEIT("Fahrenheit (°F)"),
    CELSIUS("Celsius (°C)")
}

data class CachedWeatherSnapshot(
    val currentTemp: Int,
    val highTemp: Int,
    val lowTemp: Int,
    val dailyWmoCode: Int,
    val unitSymbol: String,
    val locationLabel: String,
    val updatedAtEpochMs: Long
)

data class LauncherPrefsState(
    val isDatabaseSeeded: Boolean = false,
    val manualOverrideProfileId: String? = null,
    val baselineAutoProfileId: String? = null,
    val showActiveProfileBadge: Boolean = false,
    val wrapAroundPivots: Boolean = true,
    val forceLowercaseLabels: Boolean = true,
    val showWeatherOnHome: Boolean = true,
    val showWeatherInSleepMode: Boolean = true,
    val weatherLocationMode: WeatherLocationMode = WeatherLocationMode.UNCONFIGURED,
    val weatherCityLabel: String? = null,
    val weatherLatitude: Double? = null,
    val weatherLongitude: Double? = null,
    val temperatureUnitPref: TemperatureUnitPref = TemperatureUnitPref.AUTO_LOCALE,
    val weatherTargetAppPackage: String? = null,
    val cachedWeather: CachedWeatherSnapshot? = null
)

class LauncherPreferences(context: Context) {

    private val dataStore = context.applicationContext.sierraDataStore

    val stateFlow: Flow<LauncherPrefsState> = dataStore.data.map { prefs ->
        val cachedEpoch = prefs[Keys.CACHED_WEATHER_EPOCH_MS]
        val cachedCurrent = prefs[Keys.CACHED_CURRENT_TEMP]
        val cachedHigh = prefs[Keys.CACHED_HIGH_TEMP]
        val cachedLow = prefs[Keys.CACHED_LOW_TEMP]
        val cachedCode = prefs[Keys.CACHED_DAILY_WMO_CODE]
        val cachedUnit = prefs[Keys.CACHED_WEATHER_UNIT]
        val cachedLoc = prefs[Keys.CACHED_WEATHER_LOCATION]

        val cachedSnapshot = if (
            cachedEpoch != null &&
            cachedCurrent != null &&
            cachedHigh != null &&
            cachedLow != null &&
            cachedCode != null
        ) {
            CachedWeatherSnapshot(
                currentTemp = cachedCurrent,
                highTemp = cachedHigh,
                lowTemp = cachedLow,
                dailyWmoCode = cachedCode,
                unitSymbol = cachedUnit ?: "°",
                locationLabel = cachedLoc ?: "",
                updatedAtEpochMs = cachedEpoch
            )
        } else {
            null
        }

        LauncherPrefsState(
            isDatabaseSeeded = prefs[Keys.IS_DB_SEEDED] ?: false,
            manualOverrideProfileId = prefs[Keys.MANUAL_OVERRIDE_PROFILE_ID],
            baselineAutoProfileId = prefs[Keys.BASELINE_AUTO_PROFILE_ID],
            showActiveProfileBadge = prefs[Keys.SHOW_ACTIVE_PROFILE_BADGE] ?: false,
            wrapAroundPivots = prefs[Keys.WRAP_AROUND_PIVOTS] ?: true,
            forceLowercaseLabels = prefs[Keys.FORCE_LOWERCASE_LABELS] ?: true,
            showWeatherOnHome = prefs[Keys.SHOW_WEATHER_ON_HOME] ?: true,
            showWeatherInSleepMode = prefs[Keys.SHOW_WEATHER_IN_SLEEP] ?: true,
            weatherLocationMode = prefs[Keys.WEATHER_LOCATION_MODE]
                ?.let { runCatching { WeatherLocationMode.valueOf(it) }.getOrNull() }
                ?: WeatherLocationMode.UNCONFIGURED,
            weatherCityLabel = prefs[Keys.WEATHER_CITY_LABEL],
            weatherLatitude = prefs[Keys.WEATHER_LATITUDE],
            weatherLongitude = prefs[Keys.WEATHER_LONGITUDE],
            temperatureUnitPref = prefs[Keys.TEMPERATURE_UNIT_PREF]
                ?.let { runCatching { TemperatureUnitPref.valueOf(it) }.getOrNull() }
                ?: TemperatureUnitPref.AUTO_LOCALE,
            weatherTargetAppPackage = prefs[Keys.WEATHER_TARGET_APP_PACKAGE],
            cachedWeather = cachedSnapshot
        )
    }

    suspend fun getSnapshot(): LauncherPrefsState = stateFlow.first()

    suspend fun markDatabaseSeeded() {
        dataStore.edit { it[Keys.IS_DB_SEEDED] = true }
    }

    suspend fun setManualOverride(overrideProfileId: String, currentAutoProfileId: String) {
        dataStore.edit { prefs ->
            prefs[Keys.MANUAL_OVERRIDE_PROFILE_ID] = overrideProfileId
            prefs[Keys.BASELINE_AUTO_PROFILE_ID] = currentAutoProfileId
        }
    }

    suspend fun clearManualOverride() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.MANUAL_OVERRIDE_PROFILE_ID)
            prefs.remove(Keys.BASELINE_AUTO_PROFILE_ID)
        }
    }

    suspend fun setShowActiveProfileBadge(enabled: Boolean) {
        dataStore.edit { it[Keys.SHOW_ACTIVE_PROFILE_BADGE] = enabled }
    }

    suspend fun setWrapAroundPivots(enabled: Boolean) {
        dataStore.edit { it[Keys.WRAP_AROUND_PIVOTS] = enabled }
    }

    suspend fun setForceLowercaseLabels(enabled: Boolean) {
        dataStore.edit { it[Keys.FORCE_LOWERCASE_LABELS] = enabled }
    }

    suspend fun setShowWeatherOnHome(enabled: Boolean) {
        dataStore.edit { it[Keys.SHOW_WEATHER_ON_HOME] = enabled }
    }

    suspend fun setShowWeatherInSleepMode(enabled: Boolean) {
        dataStore.edit { it[Keys.SHOW_WEATHER_IN_SLEEP] = enabled }
    }

    suspend fun setManualWeatherCity(cityLabel: String, latitude: Double, longitude: Double) {
        dataStore.edit { prefs ->
            prefs[Keys.WEATHER_LOCATION_MODE] = WeatherLocationMode.MANUAL_CITY.name
            prefs[Keys.WEATHER_CITY_LABEL] = cityLabel
            prefs[Keys.WEATHER_LATITUDE] = latitude
            prefs[Keys.WEATHER_LONGITUDE] = longitude
            // Force immediate refresh on new city
            prefs.remove(Keys.CACHED_WEATHER_EPOCH_MS)
        }
    }

    suspend fun setAutoWeatherLocationMode(
        cachedLatitude: Double? = null,
        cachedLongitude: Double? = null,
        label: String = "Current location"
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.WEATHER_LOCATION_MODE] = WeatherLocationMode.AUTO_COARSE_LOCATION.name
            prefs[Keys.WEATHER_CITY_LABEL] = label
            if (cachedLatitude != null && cachedLongitude != null) {
                prefs[Keys.WEATHER_LATITUDE] = cachedLatitude
                prefs[Keys.WEATHER_LONGITUDE] = cachedLongitude
            }
            prefs.remove(Keys.CACHED_WEATHER_EPOCH_MS)
        }
    }

    suspend fun updateAutoCoordinates(latitude: Double, longitude: Double) {
        dataStore.edit { prefs ->
            prefs[Keys.WEATHER_LATITUDE] = latitude
            prefs[Keys.WEATHER_LONGITUDE] = longitude
        }
    }

    suspend fun setTemperatureUnitPref(pref: TemperatureUnitPref) {
        dataStore.edit { prefs ->
            prefs[Keys.TEMPERATURE_UNIT_PREF] = pref.name
            prefs.remove(Keys.CACHED_WEATHER_EPOCH_MS)
        }
    }

    suspend fun setWeatherTargetAppPackage(packageName: String?) {
        dataStore.edit { prefs ->
            if (packageName.isNullOrBlank()) {
                prefs.remove(Keys.WEATHER_TARGET_APP_PACKAGE)
            } else {
                prefs[Keys.WEATHER_TARGET_APP_PACKAGE] = packageName
            }
        }
    }

    suspend fun saveCachedWeather(snapshot: CachedWeatherSnapshot) {
        dataStore.edit { prefs ->
            prefs[Keys.CACHED_CURRENT_TEMP] = snapshot.currentTemp
            prefs[Keys.CACHED_HIGH_TEMP] = snapshot.highTemp
            prefs[Keys.CACHED_LOW_TEMP] = snapshot.lowTemp
            prefs[Keys.CACHED_DAILY_WMO_CODE] = snapshot.dailyWmoCode
            prefs[Keys.CACHED_WEATHER_UNIT] = snapshot.unitSymbol
            prefs[Keys.CACHED_WEATHER_LOCATION] = snapshot.locationLabel
            prefs[Keys.CACHED_WEATHER_EPOCH_MS] = snapshot.updatedAtEpochMs
        }
    }

    private object Keys {
        val IS_DB_SEEDED = booleanPreferencesKey("is_db_seeded")
        val MANUAL_OVERRIDE_PROFILE_ID = stringPreferencesKey("manual_override_profile_id")
        val BASELINE_AUTO_PROFILE_ID = stringPreferencesKey("baseline_auto_profile_id")
        val SHOW_ACTIVE_PROFILE_BADGE = booleanPreferencesKey("show_active_profile_badge")
        val WRAP_AROUND_PIVOTS = booleanPreferencesKey("wrap_around_pivots")
        val FORCE_LOWERCASE_LABELS = booleanPreferencesKey("force_lowercase_labels")

        val SHOW_WEATHER_ON_HOME = booleanPreferencesKey("show_weather_on_home")
        val SHOW_WEATHER_IN_SLEEP = booleanPreferencesKey("show_weather_in_sleep")
        val WEATHER_LOCATION_MODE = stringPreferencesKey("weather_location_mode")
        val WEATHER_CITY_LABEL = stringPreferencesKey("weather_city_label")
        val WEATHER_LATITUDE = doublePreferencesKey("weather_latitude")
        val WEATHER_LONGITUDE = doublePreferencesKey("weather_longitude")
        val TEMPERATURE_UNIT_PREF = stringPreferencesKey("temperature_unit_pref")
        val WEATHER_TARGET_APP_PACKAGE = stringPreferencesKey("weather_target_app_package")

        val CACHED_CURRENT_TEMP = intPreferencesKey("cached_current_temp")
        val CACHED_HIGH_TEMP = intPreferencesKey("cached_high_temp")
        val CACHED_LOW_TEMP = intPreferencesKey("cached_low_temp")
        val CACHED_DAILY_WMO_CODE = intPreferencesKey("cached_daily_wmo_code")
        val CACHED_WEATHER_UNIT = stringPreferencesKey("cached_weather_unit")
        val CACHED_WEATHER_LOCATION = stringPreferencesKey("cached_weather_location")
        val CACHED_WEATHER_EPOCH_MS = longPreferencesKey("cached_weather_epoch_ms")
    }
}
