package com.example.weatherapp

import android.appwidget.AppWidgetManager
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.util.SizeF
import androidx.core.os.BundleCompat
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal object WeatherWidgetSizing {
    data class Size(val width: Int, val height: Int)

    data class Layout(val exact: List<SizeF>, val portrait: Size, val landscape: Size) {
        val variantCount get() = if (exact.isNotEmpty()) exact.size else if (portrait == landscape) 1 else 2
    }

    fun resolve(options: Bundle, kind: String): Layout {
        val reported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
        } else null
        val exact = reported.orEmpty().filter {
            it.width in 48f..1500f && it.height in 48f..1500f
        }.distinct().take(4)
        val (cols, rows) = WeatherWidgetPolicy.size(kind)
        val defaultWidth = cols * 72 - 16
        val defaultHeight = rows * 82 - 16
        val portrait = Size(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: defaultWidth,
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: defaultHeight
        )
        val landscape = Size(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).takeIf { it > 0 } ?: portrait.width,
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT).takeIf { it > 0 } ?: portrait.height
        )
        return Layout(exact, portrait, landscape)
    }

    fun renderSize(size: SizeF) = Size(size.width.roundToInt(), size.height.roundToInt())

    /** Android limits the total widget bitmap allocation across all size variants. */
    fun bitmapBudget(metrics: DisplayMetrics, variantCount: Int): Int =
        (metrics.widthPixels.toDouble() * metrics.heightPixels * 1.2 / variantCount)
            .toInt().coerceAtLeast(1)

    fun bitmapScale(width: Float, height: Float, density: Float, maxPixels: Int): Float =
        minOf(density, 900f / width, 1050f / height, sqrt(maxPixels.coerceAtLeast(1) / (width * height)))
            .coerceAtLeast(min(1f / width, 1f / height))
}
