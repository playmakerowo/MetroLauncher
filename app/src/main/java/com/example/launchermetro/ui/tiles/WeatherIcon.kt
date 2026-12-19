package com.example.launchermetro.ui.tiles

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.example.launchermetro.R
import com.example.launchermetro.data.WeatherCondition

/** Hoisted, so the icons do not allocate a filter on every recomposition. */
private val WeatherIconTint: ColorFilter = ColorFilter.tint(Color.White)

/**
 * White icon of a weather [condition], shared by the clock and weekly tiles. The drawables are Material Symbols with
 * their own margins, so the visible shape is smaller than the size given by [modifier].
 * [contentDescription] is null when the condition is also written as text next to it.
 */
@Composable
internal fun WeatherIcon(condition: WeatherCondition, contentDescription: String?, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(weatherDrawable(condition)),
        contentDescription = contentDescription,
        colorFilter = WeatherIconTint,
        modifier = modifier,
    )
}

@DrawableRes
private fun weatherDrawable(condition: WeatherCondition): Int = when (condition) {
    WeatherCondition.Clear -> R.drawable.ic_weather_clear
    WeatherCondition.PartlyCloudy -> R.drawable.ic_weather_partly_cloudy
    WeatherCondition.Cloudy -> R.drawable.ic_weather_cloudy
    WeatherCondition.Fog -> R.drawable.ic_weather_fog
    WeatherCondition.Rain -> R.drawable.ic_weather_rain
    WeatherCondition.Snow -> R.drawable.ic_weather_snow
    WeatherCondition.Storm -> R.drawable.ic_weather_storm
}

/** Condition name in the current language. Short, and ellipsized where it is shown beside other text. */
@Composable
internal fun conditionLabel(condition: WeatherCondition): String = stringResource(
    when (condition) {
        WeatherCondition.Clear -> R.string.weather_clear
        WeatherCondition.PartlyCloudy -> R.string.weather_partly_cloudy
        WeatherCondition.Cloudy -> R.string.weather_cloudy
        WeatherCondition.Fog -> R.string.weather_fog
        WeatherCondition.Rain -> R.string.weather_rain
        WeatherCondition.Snow -> R.string.weather_snow
        WeatherCondition.Storm -> R.string.weather_storm
    },
)
