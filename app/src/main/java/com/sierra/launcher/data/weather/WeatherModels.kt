package com.sierra.launcher.data.weather

import com.sierra.launcher.data.prefs.CachedWeatherSnapshot
import com.sierra.launcher.data.prefs.TemperatureUnitPref
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

enum class WeatherCondition(val label: String) {
    SUNNY("sunny"),
    PARTLY_CLOUDY("partly cloudy"),
    CLOUDY("cloudy"),
    FOGGY("foggy"),
    RAINY("rainy"),
    SNOWY("snowy"),
    THUNDERSTORM("thunderstorm")
}

data class WeatherDisplayState(
    val currentTemp: Int,
    val highTemp: Int,
    val lowTemp: Int,
    val dailyCondition: WeatherCondition,
    val unitSymbol: String,
    val locationLabel: String,
    val updatedAtEpochMs: Long
) {
    companion object {
        fun fromCache(cache: CachedWeatherSnapshot): WeatherDisplayState {
            return WeatherDisplayState(
                currentTemp = cache.currentTemp,
                highTemp = cache.highTemp,
                lowTemp = cache.lowTemp,
                dailyCondition = WmoWeatherMapper.mapCode(cache.dailyWmoCode),
                unitSymbol = cache.unitSymbol,
                locationLabel = cache.locationLabel,
                updatedAtEpochMs = cache.updatedAtEpochMs
            )
        }
    }
}

data class GeocodedCity(
    val name: String,
    val admin1: String?,
    val country: String?,
    val latitude: Double,
    val longitude: Double
) {
    val displayLabel: String
        get() = listOfNotNull(
            name.takeIf { it.isNotBlank() },
            admin1?.takeIf { it.isNotBlank() },
            country?.takeIf { it.isNotBlank() }
        ).joinToString(", ")
}

data class ParsedForecast(
    val currentTemp: Int,
    val highTemp: Int,
    val lowTemp: Int,
    val dailyWmoCode: Int
)

object WmoWeatherMapper {
    /**
     * Maps Open-Meteo WMO weather interpretation codes (0..99) to Zune WeatherCondition.
     */
    fun mapCode(wmoCode: Int): WeatherCondition = when (wmoCode) {
        0, 1 -> WeatherCondition.SUNNY
        2 -> WeatherCondition.PARTLY_CLOUDY
        3 -> WeatherCondition.CLOUDY
        45, 48 -> WeatherCondition.FOGGY
        in 51..67, in 80..82 -> WeatherCondition.RAINY
        in 71..77, 85, 86 -> WeatherCondition.SNOWY
        in 95..99 -> WeatherCondition.THUNDERSTORM
        else -> WeatherCondition.CLOUDY
    }
}

object WeatherUnitResolver {
    private val FAHRENHEIT_COUNTRIES = setOf("US", "BS", "KY", "LR", "PW", "FM", "MH")

    fun resolveUseFahrenheit(
        pref: TemperatureUnitPref,
        locale: Locale = Locale.getDefault()
    ): Boolean {
        return when (pref) {
            TemperatureUnitPref.FAHRENHEIT -> true
            TemperatureUnitPref.CELSIUS -> false
            TemperatureUnitPref.AUTO_LOCALE -> {
                // Check Unicode locale extension (-u-mu-fahrenhe / -u-mu-celsius) first if present
                val muExt = locale.getUnicodeLocaleType("mu")?.lowercase()
                when {
                    muExt != null && muExt.startsWith("fahren") -> true
                    muExt != null && muExt.startsWith("celsi") -> false
                    else -> locale.country.uppercase(Locale.ROOT) in FAHRENHEIT_COUNTRIES
                }
            }
        }
    }

    fun apiUnitParam(useFahrenheit: Boolean): String =
        if (useFahrenheit) "fahrenheit" else "celsius"

    fun unitSymbol(useFahrenheit: Boolean): String =
        if (useFahrenheit) "°F" else "°C"
}

object OpenMeteoParser {

    fun parseForecastJson(rawJson: String): ParsedForecast? {
        return runCatching {
            val root = JSONObject(rawJson)
            val currentObj = root.getJSONObject("current")
            val dailyObj = root.getJSONObject("daily")

            val currentTemp = currentObj.getDouble("temperature_2m").roundToInt()
            val maxArr = dailyObj.getJSONArray("temperature_2m_max")
            val minArr = dailyObj.getJSONArray("temperature_2m_min")
            val codeArr = dailyObj.getJSONArray("weather_code")

            if (maxArr.length() == 0 || minArr.length() == 0 || codeArr.length() == 0) {
                return null
            }

            ParsedForecast(
                currentTemp = currentTemp,
                highTemp = maxArr.getDouble(0).roundToInt(),
                lowTemp = minArr.getDouble(0).roundToInt(),
                dailyWmoCode = codeArr.getInt(0)
            )
        }.getOrNull()
    }

    fun parseGeocodingJson(rawJson: String): List<GeocodedCity> {
        return runCatching {
            val root = JSONObject(rawJson)
            val results = root.optJSONArray("results") ?: return emptyList()
            val list = mutableListOf<GeocodedCity>()
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val name = item.optString("name", "").trim()
                if (name.isEmpty()) continue
                val lat = item.optDouble("latitude", Double.NaN)
                val lon = item.optDouble("longitude", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue
                list.add(
                    GeocodedCity(
                        name = name,
                        admin1 = item.optString("admin1", "").takeIf { it.isNotBlank() },
                        country = item.optString("country", "").takeIf { it.isNotBlank() },
                        latitude = lat,
                        longitude = lon
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    fun isCacheStale(
        cachedAtEpochMs: Long?,
        nowEpochMs: Long,
        ttlMillis: Long = 30L * 60L * 1000L
    ): Boolean {
        if (cachedAtEpochMs == null || cachedAtEpochMs <= 0L) return true
        return (nowEpochMs - cachedAtEpochMs) >= ttlMillis
    }
}
