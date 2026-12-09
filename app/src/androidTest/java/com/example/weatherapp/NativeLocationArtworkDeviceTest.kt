package com.example.weatherapp

import android.content.Context
import android.os.SystemClock
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class NativeLocationArtworkDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test fun weatherArtworkLoadsThroughTheSharedWeatherCache() {
        val conditions = """
            CLEAR_DAY CLEAR_NIGHT PARTLY_CLOUDY_DAY PARTLY_CLOUDY_NIGHT CLOUDY LIGHT_HAZE HEAVY_HAZE
            LIGHT_RAIN MODERATE_RAIN HEAVY_RAIN STORM_RAIN LIGHT_THUNDER FOG LIGHT_SNOW MODERATE_SNOW
            HEAVY_SNOW STORM_SNOW RAIN_SNOW DUST SAND WIND
        """.trimIndent().split(Regex("\\s+"))
        for (condition in conditions) {
            val filename = requireNotNull(WeatherIconCache.skyconToIcon(condition))
            if (BuildConfig.HAS_PRIVATE_ICON_ASSETS) {
                assertTrue(context.assets.open("weather/$filename").use { it.read() != -1 })
            } else {
                assertFalse(context.assets.list("weather").orEmpty().contains(filename))
            }
            for (size in listOf(18f, 36f, 76f)) {
                val bitmap = requireNotNull(WeatherIconCache.load(context, condition, size))
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                assertTrue(condition, pixels.any { it ushr 24 > 8 })
            }
        }
        assertNotNull(SunIconAssets.load(context, true, 36, 24))
        assertNotNull(SunIconAssets.load(context, false, 36, 24))
    }

    @Test fun bundledArtworkTakesPrecedenceOverPublicFallback() {
        org.junit.Assume.assumeTrue(BuildConfig.HAS_PRIVATE_ICON_ASSETS)
        val filename = requireNotNull(WeatherIconCache.skyconToIcon("PARTLY_CLOUDY_DAY"))
        val size = 64
        val raw = requireNotNull(WeatherSvgRasterCache.load(context, filename, size))
        val original = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val fallback = PublicWeatherIconRenderer.render(filename, size, size)
        val svg = com.caverock.androidsvg.SVG.getFromAsset(context.assets, "weather/$filename")
        svg.setDocumentWidth(size.toFloat())
        svg.setDocumentHeight(size.toFloat())
        android.graphics.Canvas(original).drawPicture(svg.renderToPicture())
        assertTrue("Expected the packaged SVG pixels", raw.sameAs(original))
        assertFalse("The fallback must not be used when the SVG is bundled", raw.sameAs(fallback))
        original.recycle()
        fallback.recycle()
    }

    @Test fun addressHintCanRequestNativeLocationPermission() {
        assertFalse(WeatherPermissionCoordinator.hasForegroundLocation(context))
        val guide = context.getSharedPreferences(FirstRunGuide.PREFS, Context.MODE_PRIVATE)
        val permissions = context.getSharedPreferences("weather_permission_state", Context.MODE_PRIVATE)
        val originalGuide = guide.getBoolean(FirstRunGuide.COMPLETION_KEY, false)
        guide.edit().putBoolean(FirstRunGuide.COMPLETION_KEY, true).commit()
        permissions.edit().clear().commit()
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val until = SystemClock.elapsedRealtime() + 5_000
                var clicked = false
                while (!clicked && SystemClock.elapsedRealtime() < until) {
                    scenario.onActivity {
                        val hint = it.findViewById<TextView>(R.id.tvLocationDetail)
                        if (hint?.isClickable == true) clicked = hint.performClick()
                    }
                    if (!clicked) SystemClock.sleep(100)
                }
                assertTrue("The address notice should provide the permission entry", clicked)
                // Keep the isolated test window open so the adb check can identify the system dialog.
                SystemClock.sleep(5_000)
            }
        } finally {
            guide.edit().putBoolean(FirstRunGuide.COMPLETION_KEY, originalGuide).commit()
        }
    }
}
