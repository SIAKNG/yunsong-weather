package com.example.weatherapp

import android.os.SystemClock
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class HourlyMetricPickerDeviceTest {
    @Test fun switchingMetricsKeepsTheLastHourAndRestoresTheSelection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val now = System.currentTimeMillis() / ForecastDetailData.HOUR * ForecastDetailData.HOUR
        val rows = (-1..50).map { index ->
            val temperature = 20.0 + 4.0 * kotlin.math.sin(index * Math.PI / 12.0)
            ForecastHour(now + index * ForecastDetailData.HOUR, "CLEAR_DAY", temperature, temperature - 1.0, 12.0,
                3.0, 65.0, 49.0, isHistorical = index < 0, precipitationProbability = 0.2,
                pressureHpa = 1000.0 + index)
        }
        val intent = HourlyForecastDetailActivity.createIntent(context, "北京市", rows)
        ActivityScenario.launch<HourlyForecastDetailActivity>(intent).use { scenario ->
            SystemClock.sleep(350)
            var endScroll = 0
            scenario.onActivity { activity ->
                val root = activity.findViewById<View>(android.R.id.content)
                val scroll = root.findViewWithTag<HorizontalScrollView>("forecast_hour_scroll")
                assertTrue(scroll.canScrollHorizontally(1))
                scroll.scrollTo(scroll.getChildAt(0).width, 0)
                endScroll = scroll.scrollX
                assertTrue(endScroll > 0)
            }
            SystemClock.sleep(150)
            capture(scenario, "hourly-chart-card.png")
            scenario.onActivity { activity ->
                val root = activity.findViewById<View>(android.R.id.content)
                val page = root.findViewWithTag<View>("forecast_page:48h")
                val picker = page.findViewWithTag<TextView>("forecast_hour_metric_picker")
                picker.performClick()
                val popup = picker.getTag(R.id.forecast_metric_popup) as ForecastMetricMenu
                assertTrue(popup.isShowing)
                val location = IntArray(2).also(picker::getLocationOnScreen)
                assertEquals(android.graphics.Rect(location[0], location[1], location[0] + picker.width,
                    location[1] + picker.height), popup.morphBounds)
                assertEquals(0f, picker.alpha, .01f)
                val card = page.findViewWithTag<View>("forecast_hour_chart_card")
                assertTrue(card.foreground is WeatherFrostedBorderDrawable)
                val reading = card.findViewWithTag<TextView>("forecast_hour_metric_reading")
                assertEquals(activity.resources.weatherSp(22f), reading.textSize, 1f)
                val reset = page.findViewWithTag<TextView>("forecast_return_current")
                assertEquals("hourly_summary_header", (reset.parent as View).tag)
                assertEquals(android.view.Gravity.CENTER, reset.gravity)
                val metadata = card.findViewWithTag<View>("forecast_hour_metric_meta")
                assertSame(reading.parent, metadata.parent)
                assertTrue((reading.parent as View).right <= picker.left)
                assertEquals(picker.windowToken, popup.contentView.windowToken)
                assertTrue(popup.contentView.findViewWithTag<View>("forecast_hour_metric:TEMPERATURE").isSelected)
            }
            SystemClock.sleep(380)
            capture(scenario, "hourly-metric-expanded.png")
            scenario.onActivity { activity ->
                val root = activity.findViewById<View>(android.R.id.content)
                val picker = root.findViewWithTag<TextView>("forecast_hour_metric_picker")
                val popup = picker.getTag(R.id.forecast_metric_popup) as ForecastMetricMenu
                assertEquals(1f, popup.contentView.alpha, .02f)
                assertTrue(popup.morphBounds.height() > picker.height * 3)
                val first = popup.contentView.findViewWithTag<View>("forecast_hour_metric:TEMPERATURE")
                assertEquals(0, popup.contentView.paddingTop + first.top)
                assertEquals(14f * activity.resources.displayMetrics.density,
                    (first.background as android.graphics.drawable.GradientDrawable).cornerRadius, 1f)
                popup.contentView.findViewWithTag<View>("forecast_hour_metric:PRESSURE").performClick()
                assertTrue(popup.isShowing)
                assertEquals(endScroll, root.findViewWithTag<HorizontalScrollView>("forecast_hour_scroll").scrollX)
                val label = root.findViewWithTag<TextView>("forecast_hour_metric_reading").text.toString()
                assertTrue(label, label.contains(WeatherSettings.metricText(activity, MetricKind.PRESSURE, 1047.0)))
            }
            SystemClock.sleep(340)
            scenario.onActivity { activity ->
                val root = activity.findViewById<View>(android.R.id.content)
                val picker = root.findViewWithTag<TextView>("forecast_hour_metric_picker")
                assertNull(picker.getTag(R.id.forecast_metric_popup))
                assertEquals(1f, picker.alpha, .01f)
                assertNotNull(picker.compoundDrawablesRelative[0])
            }
            scenario.recreate()
            SystemClock.sleep(350)
            scenario.onActivity { activity ->
                val root = activity.findViewById<View>(android.R.id.content)
                assertEquals(endScroll, root.findViewWithTag<HorizontalScrollView>("forecast_hour_scroll").scrollX)
                assertTrue(root.findViewWithTag<TextView>("forecast_hour_metric_picker").text.toString().contains("气压"))
                assertTrue(root.findViewWithTag<View>("forecast_return_current").isEnabled)
            }
        }
    }

    private fun capture(scenario: ActivityScenario<HourlyForecastDetailActivity>, filename: String) {
        val done = CountDownLatch(1)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        lateinit var frame: Bitmap
        var result = -1
        scenario.onActivity { activity ->
            val decor = activity.window.decorView
            frame = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(activity.window, frame, { code -> result = code; done.countDown() }, Handler(Looper.getMainLooper()))
        }
        try {
            assertTrue(done.await(5, TimeUnit.SECONDS))
            assertEquals(PixelCopy.SUCCESS, result)
            val folder = File(instrumentation.targetContext.getExternalFilesDir(null), "forecast-card-morph-test").apply { mkdirs() }
            File(folder, filename).outputStream().use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally { frame.recycle() }
    }
}
