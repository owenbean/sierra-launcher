package com.sierra.launcher.data.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.sierra.launcher.data.prefs.CachedWeatherSnapshot
import com.sierra.launcher.data.prefs.LauncherPreferences
import com.sierra.launcher.data.prefs.WeatherLocationMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume

class WeatherRepository(
    context: Context,
    private val preferences: LauncherPreferences
) {
    private val appContext = context.applicationContext

    fun hasCoarseLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun searchCities(query: String): Result<List<GeocodedCity>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())
        runCatching {
            val encoded = URLEncoder.encode(trimmed, Charsets.UTF_8.name())
            val url =
                "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=8&language=en&format=json"
            val body = httpGet(url)
            OpenMeteoParser.parseGeocodingJson(body)
        }
    }

    suspend fun refreshIfNeeded(force: Boolean = false): Result<WeatherDisplayState?> =
        withContext(Dispatchers.IO) {
            val prefs = preferences.getSnapshot()
            if (!prefs.showWeatherOnHome) {
                return@withContext Result.success(prefs.cachedWeather?.let(WeatherDisplayState::fromCache))
            }
            if (prefs.weatherLocationMode == WeatherLocationMode.UNCONFIGURED) {
                return@withContext Result.success(null)
            }

            val now = System.currentTimeMillis()
            if (!force && !OpenMeteoParser.isCacheStale(prefs.cachedWeather?.updatedAtEpochMs, now)) {
                return@withContext Result.success(prefs.cachedWeather?.let(WeatherDisplayState::fromCache))
            }

            val coords: Pair<Double, Double>? = when (prefs.weatherLocationMode) {
                WeatherLocationMode.MANUAL_CITY -> {
                    val lat = prefs.weatherLatitude
                    val lon = prefs.weatherLongitude
                    if (lat != null && lon != null) lat to lon else null
                }

                WeatherLocationMode.AUTO_COARSE_LOCATION -> {
                    val fresh = resolveCoarseDeviceCoordinates()
                    if (fresh != null) {
                        preferences.updateAutoCoordinates(fresh.first, fresh.second)
                        fresh
                    } else if (prefs.weatherLatitude != null && prefs.weatherLongitude != null) {
                        prefs.weatherLatitude to prefs.weatherLongitude
                    } else {
                        null
                    }
                }

                WeatherLocationMode.UNCONFIGURED -> null
            }

            if (coords == null) {
                return@withContext Result.failure(
                    IllegalStateException("Location unavailable for weather lookup")
                )
            }

            val useFahrenheit = WeatherUnitResolver.resolveUseFahrenheit(prefs.temperatureUnitPref)
            val unitParam = WeatherUnitResolver.apiUnitParam(useFahrenheit)
            val unitSymbol = WeatherUnitResolver.unitSymbol(useFahrenheit)
            val locationLabel = prefs.weatherCityLabel?.takeIf { it.isNotBlank() } ?: "current location"

            runCatching {
                val url = "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=${coords.first}" +
                    "&longitude=${coords.second}" +
                    "&current=temperature_2m" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
                    "&temperature_unit=$unitParam" +
                    "&timezone=auto" +
                    "&forecast_days=1"

                val json = httpGet(url)
                val parsed = OpenMeteoParser.parseForecastJson(json)
                    ?: error("Malformed forecast payload")

                val snapshot = CachedWeatherSnapshot(
                    currentTemp = parsed.currentTemp,
                    highTemp = parsed.highTemp,
                    lowTemp = parsed.lowTemp,
                    dailyWmoCode = parsed.dailyWmoCode,
                    unitSymbol = unitSymbol,
                    locationLabel = locationLabel,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
                preferences.saveCachedWeather(snapshot)
                WeatherDisplayState.fromCache(snapshot)
            }
        }

    @SuppressLint("MissingPermission")
    suspend fun resolveCoarseDeviceCoordinates(): Pair<Double, Double>? {
        if (!hasCoarseLocationPermission()) return null
        val lm = appContext.getSystemService(LocationManager::class.java) ?: return null

        val candidateProviders = listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).filter { provider ->
            runCatching { lm.allProviders.contains(provider) }.getOrDefault(false)
        }

        val now = System.currentTimeMillis()
        var bestCached: Location? = null
        for (provider in candidateProviders) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
            if (loc != null && (bestCached == null || loc.time > bestCached.time)) {
                bestCached = loc
            }
        }
        // Use cached location directly if less than 60 minutes old
        if (bestCached != null && (now - bestCached.time) < 60L * 60L * 1000L) {
            return bestCached.latitude to bestCached.longitude
        }

        val activeProvider = candidateProviders.firstOrNull { provider ->
            runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
        }

        if (activeProvider != null) {
            val live = withTimeoutOrNull(6_000L) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val cancelSignal = CancellationSignal()
                    cont.invokeOnCancellation { cancelSignal.cancel() }
                    runCatching {
                        lm.getCurrentLocation(
                            activeProvider,
                            cancelSignal,
                            appContext.mainExecutor
                        ) { location ->
                            if (cont.isActive) cont.resume(location)
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
            if (live != null) {
                return live.latitude to live.longitude
            }
        }

        return bestCached?.let { it.latitude to it.longitude }
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SierraLauncher/1.0")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("HTTP $code from weather service")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
