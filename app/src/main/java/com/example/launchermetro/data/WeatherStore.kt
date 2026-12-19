package com.example.launchermetro.data

import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Weather for the city the user picked, from Open-Meteo. The last result is cached in
 * SharedPreferences. [AppRepository] runs [load] and [runRefreshLoop] while it is started.
 */
class WeatherStore(context: Context) {

    private val appContext = context.applicationContext
    private val deviceCityFinder = DeviceCityFinder(appContext)

    private val prefs by lazy {
        appContext.getSharedPreferences(WEATHER_PREFS_NAME, Context.MODE_PRIVATE)
    }

    /** Guards every field below and the saved state. Never held during a request. */
    private val mutex = Mutex()
    private var loaded = false
    private var cached: CachedWeather? = null

    /** Earliest next attempt after a failure, in [SystemClock.elapsedRealtime] time. */
    private var retryAt = 0L

    /** Incremented by [setCity] to restart the refresh loop, even when the same city is picked. */
    private val refreshRequests = MutableStateFlow(0)

    private val _weather = MutableStateFlow<WeatherInfo?>(null)

    /** Last known weather, or null when there is none newer than [WEATHER_MAX_AGE_MS]. */
    val weather: StateFlow<WeatherInfo?> = _weather.asStateFlow()

    private val _forecast = MutableStateFlow<List<DailyForecast>>(emptyList())

    /** Up to 7 days from today in the city, or empty when unknown. Same age limit as [weather]. */
    val forecast: StateFlow<List<DailyForecast>> = _forecast.asStateFlow()

    private val _city = MutableStateFlow<City?>(null)

    /** The user's city, or null until they pick one. */
    val city: StateFlow<City?> = _city.asStateFlow()

    /** Cities matching [query]. Null on a network error, empty when nothing matches. */
    suspend fun searchCities(query: String): List<City>? {
        val trimmed = query.trim().take(WEATHER_MAX_TEXT_LENGTH)
        if (trimmed.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            OpenMeteoClient.searchCities(trimmed, AppLanguage.apiLanguage(appContext))
        }
    }

    /**
     * The city the device is in. Does not save it: pass it to [setCity]. The caller must ask for
     * ACCESS_COARSE_LOCATION first. Can take about 25 s; cancelling it stops the location request.
     */
    suspend fun cityFromDevice(): DeviceCityResult = deviceCityFinder.find()

    /**
     * Saves [city], drops the previous weather, and asks the refresh loop to fetch at once. Returns
     * before the new weather arrives; observe [weather] for it.
     */
    suspend fun setCity(city: City): Unit = exclusiveOnIo {
        prefs.edit {
            putString(WEATHER_KEY_CITY, cityToJson(city).toString())
            remove(WEATHER_KEY_CACHE)
        }
        cached = null
        retryAt = 0L
        publishCached()
        _city.value = city
        refreshRequests.update { it + 1 }
    }

    /** Publishes the saved city and weather, and hides what is too old. No network. */
    internal suspend fun load(): Unit = exclusiveOnIo { publishCurrent() }

    /** Keeps the weather fresh until cancelled. Does nothing while no city is set. */
    internal suspend fun runRefreshLoop() {
        refreshRequests.collectLatest {
            while (true) {
                val city = exclusiveOnIo { _city.value } ?: return@collectLatest
                val waitMs = exclusiveOnIo {
                    publishCurrent()
                    nextWaitMs()
                }
                if (waitMs > 0) delay(waitMs) else refresh(city)
            }
        }
    }

    private suspend fun refresh(city: City) {
        // If cancelled during the request, withContext throws here and nothing is saved.
        val fetched = withContext(Dispatchers.IO) { OpenMeteoClient.fetchWeather(city) }
        exclusiveOnIo<Unit> {
            // The user picked another city during the request.
            if (_city.value != city) return@exclusiveOnIo
            if (fetched == null) {
                retryAt = SystemClock.elapsedRealtime() + WEATHER_RETRY_MS
                return@exclusiveOnIo
            }
            val fresh = CachedWeather(
                fetched.info,
                fetched.forecast,
                fetched.utcOffsetSeconds,
                System.currentTimeMillis(),
            )
            prefs.edit { putString(WEATHER_KEY_CACHE, encodeCache(fresh)) }
            cached = fresh
            retryAt = 0L
            publishCached()
        }
    }

    /**
     * Time until the next fetch is due, or until the published data must change (the weather
     * expires, or a day ends in the city) if that comes first. Zero or less means fetch now.
     * Expects [publishCurrent] to have run.
     */
    private fun nextWaitMs(): Long {
        val untilRetry = retryAt - SystemClock.elapsedRealtime()
        val cache = cached ?: return untilRetry
        val age = cache.ageMs()
        if (cache.forecast.isNotEmpty() && age < WEATHER_REFRESH_MS) {
            return minOf(WEATHER_REFRESH_MS - age, cache.untilNextDayMs())
        }
        if (untilRetry <= 0) return untilRetry
        return minOf(untilRetry, WEATHER_MAX_AGE_MS - age, cache.untilNextDayMs()).coerceAtLeast(1)
    }

    /** Drops the cache if it is too old, then publishes what is left without past days. */
    private fun publishCurrent() {
        val age = cached?.ageMs()
        // A negative age means the device clock was set back, so the real age is unknown.
        if (age != null && age !in 0 until WEATHER_MAX_AGE_MS) cached = null
        publishCached()
    }

    private fun publishCached() {
        _weather.value = cached?.info
        _forecast.value = cached?.upcomingDays().orEmpty()
    }

    private suspend fun <T> exclusiveOnIo(block: () -> T): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoaded()
            block()
        }
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val savedCity = prefs.getString(WEATHER_KEY_CITY, null)?.let(::decodeCity) ?: return
        cached = prefs.getString(WEATHER_KEY_CACHE, null)?.let { decodeCache(it, savedCity) }
        _city.value = savedCity
        publishCurrent()
    }

    private class CachedWeather(
        val info: WeatherInfo,
        val forecast: List<DailyForecast>,
        val utcOffsetSeconds: Int,
        val fetchedAt: Long,
    ) {
        fun ageMs(): Long = System.currentTimeMillis() - fetchedAt

        /** Up to [WEATHER_FORECAST_DAYS] days that are not over yet in the city. */
        fun upcomingDays(): List<DailyForecast> {
            val today = Math.floorDiv(cityTimeMs(), DAY_MS)
            return forecast.filter { it.epochDay >= today }.take(WEATHER_FORECAST_DAYS)
        }

        fun untilNextDayMs(): Long = DAY_MS - Math.floorMod(cityTimeMs(), DAY_MS)

        private fun cityTimeMs(): Long = System.currentTimeMillis() + utcOffsetSeconds * 1000L
    }

    private fun decodeCity(raw: String): City? = try {
        cityFromJson(JSONObject(raw))
    } catch (e: JSONException) {
        null
    }

    private fun encodeCache(cache: CachedWeather): String = JSONObject()
        .put("fetchedAt", cache.fetchedAt)
        .put("temperature", cache.info.temperatureC)
        .put("high", cache.info.highC)
        .put("low", cache.info.lowC)
        .put("condition", cache.info.condition.name)
        .put("utcOffset", cache.utcOffsetSeconds)
        .put("forecast", JSONArray().apply { cache.forecast.forEach { put(encodeDay(it)) } })
        .toString()

    private fun encodeDay(day: DailyForecast): JSONObject = JSONObject()
        .put("day", day.epochDay)
        .put("high", day.highC)
        .put("low", day.lowC)
        .put("condition", day.condition.name)

    private fun decodeDay(json: JSONObject): DailyForecast? {
        val condition = conditionNamed(json.getString("condition")) ?: return null
        return DailyForecast(json.getLong("day"), json.getInt("high"), json.getInt("low"), condition)
    }

    private fun conditionNamed(name: String): WeatherCondition? =
        WeatherCondition.entries.firstOrNull { it.name == name }

    private fun decodeCache(raw: String, city: City): CachedWeather? = try {
        val json = JSONObject(raw)
        // Caches saved by older versions have no forecast. nextWaitMs() fetches again for those.
        val days = json.optJSONArray("forecast") ?: JSONArray()
        conditionNamed(json.getString("condition"))?.let { condition ->
            CachedWeather(
                info = WeatherInfo(
                    city = city.name,
                    temperatureC = json.getInt("temperature"),
                    highC = json.getInt("high"),
                    lowC = json.getInt("low"),
                    condition = condition,
                ),
                forecast = (0 until days.length()).mapNotNull { decodeDay(days.getJSONObject(it)) },
                utcOffsetSeconds = json.optInt("utcOffset"),
                fetchedAt = json.getLong("fetchedAt"),
            )
        }
    } catch (e: JSONException) {
        null
    }
}
