package com.sierra.launcher.data.weather

import com.sierra.launcher.data.prefs.TemperatureUnitPref
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WeatherParserAndMapperTest {

    @Test
    fun `parseForecastJson extracts rounded current high low and daily wmo code`() {
        val sampleJson = """
            {
              "latitude": 47.6,
              "longitude": -122.33,
              "current": {
                "time": "2026-12-04T09:00",
                "temperature_2m": 48.6
              },
              "daily": {
                "time": ["2026-12-04"],
                "weather_code": [61],
                "temperature_2m_max": [53.4],
                "temperature_2m_min": [41.2]
              }
            }
        """.trimIndent()

        val parsed = OpenMeteoParser.parseForecastJson(sampleJson)
        assertNotNull(parsed)
        assertEquals(49, parsed!!.currentTemp)
        assertEquals(53, parsed.highTemp)
        assertEquals(41, parsed.lowTemp)
        assertEquals(61, parsed.dailyWmoCode)
        assertEquals(WeatherCondition.RAINY, WmoWeatherMapper.mapCode(parsed.dailyWmoCode))
    }

    @Test
    fun `parseForecastJson returns null on malformed json`() {
        assertNull(OpenMeteoParser.parseForecastJson("{invalid"))
        assertNull(OpenMeteoParser.parseForecastJson("""{"current":{"temperature_2m":50}}"""))
    }

    @Test
    fun `parseGeocodingJson parses multiple cities and formats labels`() {
        val geoJson = """
            {
              "results": [
                {
                  "name": "Seattle",
                  "latitude": 47.6062,
                  "longitude": -122.3321,
                  "admin1": "Washington",
                  "country": "United States"
                },
                {
                  "name": "Tokyo",
                  "latitude": 35.6895,
                  "longitude": 139.6917,
                  "country": "Japan"
                }
              ]
            }
        """.trimIndent()

        val cities = OpenMeteoParser.parseGeocodingJson(geoJson)
        assertEquals(2, cities.size)
        assertEquals("Seattle, Washington, United States", cities[0].displayLabel)
        assertEquals("Tokyo, Japan", cities[1].displayLabel)
    }

    @Test
    fun `wmoWeatherMapper maps all forecasted weather categories accurately`() {
        assertEquals(WeatherCondition.SUNNY, WmoWeatherMapper.mapCode(0))
        assertEquals(WeatherCondition.SUNNY, WmoWeatherMapper.mapCode(1))
        assertEquals(WeatherCondition.PARTLY_CLOUDY, WmoWeatherMapper.mapCode(2))
        assertEquals(WeatherCondition.CLOUDY, WmoWeatherMapper.mapCode(3))
        assertEquals(WeatherCondition.FOGGY, WmoWeatherMapper.mapCode(45))
        assertEquals(WeatherCondition.FOGGY, WmoWeatherMapper.mapCode(48))
        assertEquals(WeatherCondition.RAINY, WmoWeatherMapper.mapCode(51))
        assertEquals(WeatherCondition.RAINY, WmoWeatherMapper.mapCode(63))
        assertEquals(WeatherCondition.RAINY, WmoWeatherMapper.mapCode(80))
        assertEquals(WeatherCondition.SNOWY, WmoWeatherMapper.mapCode(71))
        assertEquals(WeatherCondition.SNOWY, WmoWeatherMapper.mapCode(75))
        assertEquals(WeatherCondition.SNOWY, WmoWeatherMapper.mapCode(85))
        assertEquals(WeatherCondition.THUNDERSTORM, WmoWeatherMapper.mapCode(95))
        assertEquals(WeatherCondition.THUNDERSTORM, WmoWeatherMapper.mapCode(99))
    }

    @Test
    fun `cache staleness checks 30 minute ttl window`() {
        val t0 = 1_000_000L
        val ttl = 30L * 60L * 1000L
        assertTrue(OpenMeteoParser.isCacheStale(null, t0, ttl))
        assertFalse(OpenMeteoParser.isCacheStale(t0, t0 + 10 * 60_000L, ttl))
        assertTrue(OpenMeteoParser.isCacheStale(t0, t0 + ttl, ttl))
    }

    @Test
    fun `weatherUnitResolver auto detects locale and respects manual overrides`() {
        assertTrue(
            WeatherUnitResolver.resolveUseFahrenheit(
                TemperatureUnitPref.AUTO_LOCALE,
                Locale.US
            )
        )
        assertFalse(
            WeatherUnitResolver.resolveUseFahrenheit(
                TemperatureUnitPref.AUTO_LOCALE,
                Locale.GERMANY
            )
        )
        assertTrue(
            WeatherUnitResolver.resolveUseFahrenheit(
                TemperatureUnitPref.FAHRENHEIT,
                Locale.JAPAN
            )
        )
        assertFalse(
            WeatherUnitResolver.resolveUseFahrenheit(
                TemperatureUnitPref.CELSIUS,
                Locale.US
            )
        )
    }
}
