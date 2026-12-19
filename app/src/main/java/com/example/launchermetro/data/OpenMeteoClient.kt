package com.example.launchermetro.data

import android.os.SystemClock
import android.util.Log
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

private const val GEOCODING_URL = "https://geocoding-api.open-meteo.com/v1/search"
private const val FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
private const val READ_BUFFER_BYTES = 8 * 1024

/** Replaces the Android default, which contains the device model and OS version. */
private const val GENERIC_USER_AGENT = "Mozilla/5.0"

private val PLAUSIBLE_TEMPERATURES = -100.0..100.0

/** Plus or minus 18 hours, the widest offset a time zone can have. */
private val PLAUSIBLE_UTC_OFFSETS = -64_800..64_800

/** One forecast response. [utcOffsetSeconds] tells which day it is in the city. */
internal class FetchedWeather(
    val info: WeatherInfo,
    val forecast: List<DailyForecast>,
    val utcOffsetSeconds: Int,
)

/**
 * Blocking Open-Meteo requests. Call off the main thread. Responses are untrusted: anything
 * missing or out of range counts as a failure. Failure logs never include the query or location.
 */
internal object OpenMeteoClient {

    /** Cities matching [query]. Null on failure, empty when nothing matches. */
    fun searchCities(query: String, language: String): List<City>? = requestOrNull {
        val name = URLEncoder.encode(query, "UTF-8")
        val lang = URLEncoder.encode(language, "UTF-8")
        val root = fetchJson("$GEOCODING_URL?name=$name&count=6&language=$lang&format=json")
        // The API leaves "results" out when nothing matches.
        if (!root.has("results")) return@requestOrNull emptyList()
        val results = root.getJSONArray("results")
        (0 until results.length()).mapNotNull { index ->
            results.optJSONObject(index)?.let(::cityFromJson)
        }
    }

    /** Current weather and forecast for [city], or null on failure. The forecast is never empty. */
    fun fetchWeather(city: City): FetchedWeather? = requestOrNull {
        val root = fetchJson(
            "$FORECAST_URL?latitude=${coordinate(city.latitude)}" +
                "&longitude=${coordinate(city.longitude)}" +
                "&current=temperature_2m,weather_code" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
                "&timezone=auto&forecast_days=$WEATHER_REQUESTED_DAYS",
        )
        val current = root.getJSONObject("current")
        val daily = root.getJSONObject("daily")
        val utcOffsetSeconds = root.getInt("utc_offset_seconds")
        if (utcOffsetSeconds !in PLAUSIBLE_UTC_OFFSETS) throw JSONException("Implausible UTC offset")
        val forecast = dailyForecast(daily)
        if (forecast.isEmpty()) throw JSONException("No usable forecast")
        val info = WeatherInfo(
            city = city.name,
            temperatureC = temperature(current.getDouble("temperature_2m")),
            highC = temperature(daily.getJSONArray("temperature_2m_max").getDouble(0)),
            lowC = temperature(daily.getJSONArray("temperature_2m_min").getDouble(0)),
            condition = conditionFromWmoCode(current.getInt("weather_code"))
                ?: throw JSONException("Unknown weather code"),
        )
        FetchedWeather(info, forecast, utcOffsetSeconds)
    }

    /** Skips days with missing or invalid values, so one bad day does not lose the rest. */
    private fun dailyForecast(daily: JSONObject): List<DailyForecast> {
        val dates = daily.getJSONArray("time")
        val codes = daily.getJSONArray("weather_code")
        val highs = daily.getJSONArray("temperature_2m_max")
        val lows = daily.getJSONArray("temperature_2m_min")
        // java.time needs API 26. UTC makes each date an exact number of days.
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }
        return (0 until minOf(dates.length(), WEATHER_REQUESTED_DAYS)).mapNotNull { index ->
            try {
                val date = dateFormat.parse(dates.getString(index)) ?: return@mapNotNull null
                DailyForecast(
                    epochDay = Math.floorDiv(date.time, DAY_MS),
                    highC = temperature(highs.getDouble(index)),
                    lowC = temperature(lows.getDouble(index)),
                    condition = conditionFromWmoCode(codes.getInt(index)) ?: return@mapNotNull null,
                )
            } catch (e: JSONException) {
                null
            } catch (e: ParseException) {
                null
            }
        }
    }

    private inline fun <T> requestOrNull(block: () -> T): T? = try {
        block()
    } catch (e: IOException) {
        logFailure(e)
    } catch (e: JSONException) {
        logFailure(e)
    } catch (e: RuntimeException) {
        // Some platform HTTP stacks throw unchecked exceptions on broken connections.
        logFailure(e)
    } catch (e: StackOverflowError) {
        // org.json parses recursively, so a deeply nested response can overflow the stack.
        logFailure(e)
    }

    /** Logs the type only: exception messages can contain the request URL. */
    private fun logFailure(e: Throwable): Nothing? {
        Log.w(WEATHER_LOG_TAG, "Request failed: ${e.javaClass.simpleName}")
        return null
    }

    private fun fetchJson(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = WEATHER_TIMEOUT_MS
            connection.readTimeout = WEATHER_TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", GENERIC_USER_AGENT)
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Unexpected HTTP status")
            }
            return JSONObject(readCapped(connection))
        } finally {
            connection.disconnect()
        }
    }

    /** The read timeout only covers one read, so the whole body gets a deadline too. */
    private fun readCapped(connection: HttpURLConnection): String {
        val deadline = SystemClock.elapsedRealtime() + WEATHER_TIMEOUT_MS
        val body = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(READ_BUFFER_BYTES)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (body.size() + count > WEATHER_MAX_RESPONSE_BYTES) throw IOException("Response too large")
                if (SystemClock.elapsedRealtime() > deadline) throw IOException("Response too slow")
                body.write(buffer, 0, count)
            }
        }
        return body.toString("UTF-8")
    }

    private fun coordinate(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun temperature(value: Double): Int {
        if (value !in PLAUSIBLE_TEMPERATURES) throw JSONException("Implausible temperature")
        return value.roundToInt()
    }

    /** WMO 4677 codes as used by Open-Meteo. Null for codes it does not document. */
    private fun conditionFromWmoCode(code: Int): WeatherCondition? = when (code) {
        0, 1 -> WeatherCondition.Clear
        2 -> WeatherCondition.PartlyCloudy
        3 -> WeatherCondition.Cloudy
        45, 48 -> WeatherCondition.Fog
        in 51..67, in 80..82 -> WeatherCondition.Rain
        in 71..77, 85, 86 -> WeatherCondition.Snow
        in 95..99 -> WeatherCondition.Storm
        else -> null
    }
}

/** Reads a city from an API result or from saved state. Null when a required field is invalid. */
internal fun cityFromJson(json: JSONObject): City? {
    val name = json.text("name") ?: return null
    val latitude = json.optDouble("latitude")
    val longitude = json.optDouble("longitude")
    // NaN (missing field) is outside both ranges.
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
    return City(name, json.text("admin1"), json.text("country"), latitude, longitude)
}

/** Inverse of [cityFromJson]. */
internal fun cityToJson(city: City): JSONObject = JSONObject()
    .put("name", city.name)
    .put("admin1", city.region)
    .put("country", city.country)
    .put("latitude", city.latitude)
    .put("longitude", city.longitude)

private fun JSONObject.text(key: String): String? =
    (opt(key) as? String)?.trim()?.take(WEATHER_MAX_TEXT_LENGTH)?.takeIf { it.isNotEmpty() }
