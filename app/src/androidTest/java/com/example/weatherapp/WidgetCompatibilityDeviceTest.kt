package com.example.weatherapp

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class WidgetCompatibilityDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val c = instrumentation.targetContext

    @Test fun compatibilityAndIconPreview() {
        val city = CityPage("广州", 113.264, 23.129, false)
        val now = System.currentTimeMillis()
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
        val conditions = listOf("PARTLY_CLOUDY_DAY", "CLOUDY", "LIGHT_RAIN", "MODERATE_RAIN", "HEAVY_SNOW")
        val data = WidgetWeather(city, WeatherSettings.dataSource(c), now, now, 25.0, 26.0,
            conditions.first(), 52.0, 12.0, 32.0,
            List(8) { WidgetHour(now + it * 3_600_000L, 25.0 - it, conditions[it % conditions.size], 12.0) },
            List(8) { WidgetDay(format.format(Date(now + it * 86_400_000L)), 17.0 + it, 25.0 + it, conditions[it % conditions.size]) },
            night = false)
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 276)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 458)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 126)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 188)
        }
        val legacy = WeatherWidgetSizing.resolve(options, "weekly")
        assertEquals(WeatherWidgetSizing.Size(276, 188), legacy.portrait)
        assertEquals(WeatherWidgetSizing.Size(458, 126), legacy.landscape)
        if (Build.VERSION.SDK_INT >= 31) {
            options.putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(320f,197f), SizeF(412f,158f), SizeF(320f,197f), SizeF(0f,0f)))
            assertEquals(listOf(SizeF(320f,197f), SizeF(412f,158f)), WeatherWidgetSizing.resolve(options,"weekly").exact)
        }
        assertEquals(BuildConfig.HAS_PRIVATE_ICON_ASSETS, WeatherWidgetArtwork.isBundled(c))
        val demoWidths = mapOf("compact" to (164 to 76), "square" to (164 to 172), "air" to (164 to 172),
            "rain" to (164 to 172), "large" to (356 to 368), "daily_summary" to (356 to 368))
        ActivityScenario.launch(WeatherWidgetActivity::class.java).use {
            for (template in WeatherWidgetCatalog.all(c)) {
                val kind = template.kind
                val (w,h) = demoWidths[kind] ?: (320 to 197)
                val elements = mutableListOf<WeatherInfoWidgetRenderer.Element>()
                val bitmap = WeatherWidgetRenderer.renderWidget(c,kind,w,h,city,data,audit=elements,now=now)
                assertTrue("Invalid \"$kind\" bitmap", bitmap.width > 1 && bitmap.height > 1)
                assertEquals(0, Color.alpha(bitmap.getPixel(0,0)))
                if (kind == "weekly") {
                    assertEquals(6, elements.count { it.type == "icon" })
                    assertTrue(elements.any { it.label.endsWith("更新") })
                }
                save("$kind.png",bitmap)
                bitmap.recycle()
            }
            val night = data.copy(night = true)
            val nightAudit = mutableListOf<WeatherInfoWidgetRenderer.Element>()
            val nightBitmap = WeatherWidgetRenderer.renderWidget(c,"weekly",320,197,city,night,audit=nightAudit,now=now)
            assertEquals("PARTLY_CLOUDY_NIGHT", nightAudit.first { it.type == "icon" }.label)
            save("weekly-night.png",nightBitmap)
            nightBitmap.recycle()
            instrumentation.runOnMainSync {
                val widget = WeatherWidgets.compatibleViews(c,-1,"weekly", options)
                val hostWidth = (350 * c.resources.displayMetrics.density).roundToInt()
                val hostHeight = (196 * c.resources.displayMetrics.density).roundToInt()
                val view = widget.apply(c,FrameLayout(c))
                view.measure(View.MeasureSpec.makeMeasureSpec(hostWidth,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(hostHeight,View.MeasureSpec.EXACTLY))
                view.layout(0,0,hostWidth,hostHeight)
                val image = view.findViewById<ImageView>(R.id.widgetImage)
                assertEquals(ImageView.ScaleType.FIT_CENTER,image.scaleType)
                val values = FloatArray(9)
                image.imageMatrix.getValues(values)
                assertEquals(values[Matrix.MSCALE_X],values[Matrix.MSCALE_Y],.001f)
                // Verify the real renderer output in a host-shaped frame, with no source screenshot.
                val bitmap = WeatherWidgetRenderer.renderWidget(c,"weekly",320,197,city,data,now=now)
                val output = Bitmap.createBitmap(hostWidth,hostHeight,Bitmap.Config.ARGB_8888)
                val standalone = ImageView(c).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageBitmap(bitmap)
                    layout(0,0,hostWidth,hostHeight)
                }
                standalone.draw(Canvas(output))
                save("weekly-host-mismatch.png",output)
                output.recycle()
            }
        }
    }

    private fun save(name: String, bitmap: Bitmap) {
        val dir = File(c.getExternalFilesDir(null),"widget-compat-preview").apply { mkdirs() }
        File(dir,name).outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
    }
}