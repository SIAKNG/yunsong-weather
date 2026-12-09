package com.example.weatherapp

import android.content.Context
import java.io.IOException

internal object WeatherWidgetArtwork {
    fun isBundled(context: Context): Boolean = try {
        context.assets.open("weather/duoyun.svg").use { true }
    } catch (_: IOException) {
        false
    }
}
