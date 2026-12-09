package com.example.weatherapp

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.roundToInt

class ForecastVisualRefinementDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    @Test fun homeAdviceUsesLargerIconsAndSeparatesTheStatusWithoutATile() {
        instrumentation.runOnMainSync {
            for ((widthDp, fontScale) in listOf(320 to 1f, 270 to 1.2f)) {
                val configuration = Configuration(context.resources.configuration).apply { this.fontScale = fontScale }
                val themedContext = context.createConfigurationContext(configuration)
                val density = themedContext.resources.displayMetrics.density
                fun dp(value: Int) = (value * density).roundToInt()
                val grid = LifeAdviceGridView(themedContext)
                val statuses = listOf("适宜", "舒适", "适中", "畅通", "适宜", "适宜", "不易发", "舒适", "较低")
                grid.setAdvice(HomeLifeAdvice.select(emptyList()).mapIndexed { index, item -> item.copy(level = statuses[index]) })
                grid.measure(View.MeasureSpec.makeMeasureSpec(dp(widthDp), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                grid.layout(0, 0, grid.measuredWidth, grid.measuredHeight)
                val bitmap = Bitmap.createBitmap(grid.width, grid.height, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(bitmap)
                    grid.draw(canvas)
                    val paintedRows = (0 until grid.height / 3).filter { y ->
                        (0 until grid.width / 3).any { x -> Color.alpha(bitmap.getPixel(x, y)) >= 32 }
                    }
                    val starts = paintedRows.filterIndexed { index, y -> index == 0 || y > paintedRows[index - 1] + 1 }
                    val ends = paintedRows.filterIndexed { index, y -> index == paintedRows.lastIndex || paintedRows[index + 1] > y + 1 }
                    assertEquals(3, starts.size)
                    assertTrue(ends[0] - starts[0] + 1 >= dp(23))
                    assertTrue(starts[2] - ends[1] >= starts[1] - ends[0] + dp(6))

                    if (fontScale == 1f) {
                        bitmap.eraseColor(0xFF314D74.toInt())
                        grid.draw(canvas)
                        val folder = File(context.getExternalFilesDir(null), "life-advice-open-test").apply { mkdirs() }
                        File(folder, "home-advice-grid.png").outputStream().use {
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                    }
                } finally { bitmap.recycle() }
            }
        }
    }

    @Test fun airQualityChartShowsTheForecastTrendInTheDetailPage() {
        val now = System.currentTimeMillis()
        val current = AirQualityPoint(now, 47.0)
        val future = listOf(38.0, 42.0, 91.0, 118.0, 132.0, 138.0)
            .mapIndexed { index, value -> AirQualityPoint(now + (index + 1) * 3_600_000L, value) }
        val intent = AirQualityDetailActivity.createIntent(context, "北京市", future, current)
        ActivityScenario.launch<AirQualityDetailActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val trend = activity.findViewById<TextView>(R.id.tvAqiFutureTrend)
                assertTrue(trend.text.toString().contains("整体转差"))
                assertTrue(trend.text.toString().contains("偏差"))
            }
        }
    }
}
