package com.example.weatherapp

import android.content.Context
import android.graphics.LinearGradient
import android.graphics.Shader
import kotlin.math.roundToInt

/** One Celsius scale for every forecast surface, independent of the visible range and display unit. */
internal object ForecastTemperatureColors {
    private val stops = doubleArrayOf(0.0, 10.0, 20.0, 30.0, 35.0)
    private val colors = intArrayOf(0xFF4DA7F5.toInt(), 0xFF50C66A.toInt(), 0xFFF5D44B.toInt(),
        0xFFFF963E.toInt(), 0xFFEC544D.toInt())

    fun color(celsius: Double): Int {
        if (!celsius.isFinite() || celsius <= stops.first()) return colors.first()
        if (celsius >= stops.last()) return colors.last()
        val upper = stops.indexOfFirst { it >= celsius }
        val lower = upper - 1
        val fraction = (celsius - stops[lower]) / (stops[upper] - stops[lower])
        fun channel(shift: Int): Int {
            val from = (colors[lower] ushr shift) and 0xFF
            val to = (colors[upper] ushr shift) and 0xFF
            return (from + (to - from) * fraction).roundToInt() shl shift
        }
        return 0xFF000000.toInt() or channel(16) or channel(8) or channel(0)
    }

    fun fromDisplay(context: Context, value: Double): Double =
        if (WeatherSettings.tempUnit(context) == WeatherSettings.TEMP_F) (value - 32.0) / 1.8 else value

    fun gradient(x0: Float, y0: Float, x1: Float, y1: Float, low: Double, high: Double, alpha: Int = 255): Shader {
        val span = high - low
        val values = listOf(low) + stops.filter { it > low && it < high } + high
        return LinearGradient(x0, y0, x1, y1,
            values.map { (color(it) and 0x00FFFFFF) or (alpha shl 24) }.toIntArray(),
            if (span > 0.0) values.map { ((it - low) / span).toFloat() }.toFloatArray() else null,
            Shader.TileMode.CLAMP)
    }
}
