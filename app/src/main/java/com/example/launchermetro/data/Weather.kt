package com.example.launchermetro.data

import androidx.compose.runtime.Immutable

enum class WeatherCondition { Clear, PartlyCloudy, Cloudy, Fog, Rain, Snow, Storm }

/** Current weather in [city] with today's high and low. Temperatures are whole degrees Celsius. */
@Immutable
data class WeatherInfo(
    val city: String,
    val temperatureC: Int,
    val highC: Int,
    val lowC: Int,
    val condition: WeatherCondition,
)

/** One day of the forecast in the city's local calendar. [epochDay] counts days since 1970-01-01. */
@Immutable
data class DailyForecast(
    val epochDay: Long,
    val highC: Int,
    val lowC: Int,
    val condition: WeatherCondition,
)

/** A city the user can pick. [region] and [country] tell apart cities with the same name. */
@Immutable
data class City(
    val name: String,
    val region: String?,
    val country: String?,
    val latitude: Double,
    val longitude: Double,
)
