package com.example.weatherapp

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.roundToInt

class HomeWeatherFallbackDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test fun allMetricCardsAreEqualAndTheirContentsStayInside() {
        instrumentation.runOnMainSync {
            for (fontScale in listOf(1f, 1.2f)) {
                val config = Configuration(context.resources.configuration).apply { this.fontScale = fontScale }
                val themed = ContextThemeWrapper(context.createConfigurationContext(config), R.style.Theme_WeatherApp)
                val density = themed.resources.displayMetrics.density
                for (availableWidth in listOf(288, 360, 428)) {
                    val root = LayoutInflater.from(themed).inflate(R.layout.fragment_weather, null)
                    val grid = root.findViewById<WeatherMetricCardsLayout>(R.id.metricCards)
                    root.findViewById<TextView>(R.id.tvWindDesc).text = "西北偏北风 123.4 千米/小时"
                    root.findViewById<TextView>(R.id.tvWindLevel).text = "12级"
                    root.findViewById<TextView>(R.id.tvHumidityDew).text = "露点 -24°"
                    root.findViewById<TextView>(R.id.tvFeelsDesc).text = "受露点与风速影响，实际感受比当前气温更低"
                    val gauge = root.findViewById<PressureGaugeView>(R.id.pressureGauge)
                    gauge.setPressure(1080.0, "英寸汞柱", -1.2)
                    val compass = root.findViewById<WindCompassView>(R.id.windCompass)
                    compass.setData(0.0)
                    grid.measure(View.MeasureSpec.makeMeasureSpec((availableWidth * density).roundToInt(), View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                    grid.layout(0, 0, grid.measuredWidth, grid.measuredHeight)
                    val cards = listOf(R.id.cardVisibility, R.id.cardHumidity, R.id.cardPressure, R.id.cardWind, R.id.cardFeelsLike, R.id.cardUv)
                        .map { root.findViewById<ViewGroup>(it) }
                    assertEquals("height at ${availableWidth}dp / $fontScale", 1, cards.map { it.height }.distinct().size)
                    assertTrue(cards.maxOf { it.width } - cards.minOf { it.width } <= 1)
                    cards.forEach { card ->
                        for (index in 0 until card.childCount) {
                            val child = card.getChildAt(index)
                            assertTrue(child.top >= card.paddingTop)
                            assertTrue(child.bottom <= card.height - card.paddingBottom)
                            if (child is TextView && child.text.isNotEmpty()) assertTextFits(child)
                        }
                    }
                    val badge = root.findViewById<View>(R.id.windLevelCard)
                    val text = root.findViewById<TextView>(R.id.tvWindLevel)
                    assertTextFits(text)
                    assertEquals(1, text.lineCount)
                    val compassBounds = Rect(compass.left, compass.top, compass.right, compass.bottom)
                    assertTrue(compassBounds.contains(badge.left, badge.top, badge.right, badge.bottom))
                    assertTrue(gauge.height > 0 && compass.height > 0)
                    for (drawing in listOf(gauge, compass)) {
                        val bitmap = Bitmap.createBitmap(drawing.width, drawing.height, Bitmap.Config.ARGB_8888)
                        drawing.draw(Canvas(bitmap))
                        assertTrue((1 until bitmap.height - 1).any { y ->
                            (1 until bitmap.width - 1).any { x -> bitmap.getPixel(x, y) ushr 24 != 0 }
                        })
                        bitmap.recycle()
                    }
                }
            }
        }
    }

    @Test fun deniedPermissionKeepsTheDefaultAndStoredAddressesVisible() {
        assertFalse(WeatherPermissionCoordinator.hasForegroundLocation(context))
        val prefs = context.getSharedPreferences("weather_cities", Context.MODE_PRIVATE)
        val original = prefs.getString("cities", null)
        val guide = context.getSharedPreferences(FirstRunGuide.PREFS, Context.MODE_PRIVATE)
        val hadGuide = guide.getBoolean(FirstRunGuide.COMPLETION_KEY, false)
        guide.edit().putBoolean(FirstRunGuide.COMPLETION_KEY, true).commit()
        try {
            prefs.edit().remove("cities").commit()
            assertAddress("北京市", HomeLocationFallback.DEFAULT_NOTICE)
            assertFalse(WeatherCityStore.cities(context).any { it.isCurrentLocation })
            val stored = org.json.JSONArray().put(org.json.JSONObject().put("name", "广州")
                .put("lng", 113.264).put("lat", 23.129).put("isLoc", true).put("detail", "广州"))
            prefs.edit().putString("cities", stored.toString()).commit()
            assertAddress("广州", "未授予定位权限，使用上次定位地址")
        } finally {
            prefs.edit().putString("cities", original).commit()
            guide.edit().putBoolean(FirstRunGuide.COMPLETION_KEY, hadGuide).commit()
        }
    }

    private fun assertAddress(city: String, hint: String) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val until = android.os.SystemClock.elapsedRealtime() + 8_000L
            var ready = false
            while (!ready && android.os.SystemClock.elapsedRealtime() < until) {
                scenario.onActivity { activity ->
                    val title = activity.findViewById<TextView>(R.id.tvCity)
                    val detail = activity.findViewById<TextView>(R.id.tvLocationDetail)
                    ready = title?.text?.toString() == city && detail?.visibility == View.VISIBLE &&
                        detail.text.toString() == hint
                }
                if (!ready) android.os.SystemClock.sleep(160L)
            }
            assertTrue("Address or location hint was not displayed for $city", ready)
        }
    }

    private fun assertTextFits(view: TextView) {
        val layout = requireNotNull(view.layout)
        assertTrue(layout.height <= view.height - view.compoundPaddingTop - view.compoundPaddingBottom)
        for (i in 0 until layout.lineCount) assertEquals(0, layout.getEllipsisCount(i))
        assertEquals(view.text.length, layout.getLineEnd(layout.lineCount - 1))
    }
}
