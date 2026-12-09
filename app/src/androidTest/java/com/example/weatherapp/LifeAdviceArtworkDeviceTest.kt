package com.example.weatherapp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class LifeAdviceArtworkDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val keys = (1..16).map { "q$it" } + listOf("mold", "unknown")

    @Test fun everyAdviceIconUsesDistinctMulticolorArtworkAndFitsItsCell() {
        assertEquals(keys.size, keys.map(LifeAdviceIcon::resource).distinct().size)
        keys.forEach { key ->
            val bitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
            LifeAdviceIcon.draw(Canvas(bitmap), context, key, 24f, 24f, 22f)
            val pixels = IntArray(48 * 48)
            bitmap.getPixels(pixels, 0, 48, 0, 0, 48, 48)
            assertTrue(key, pixels.asSequence().filter { Color.alpha(it) >= 240 }.distinct().take(3).count() == 3)
            assertEquals(key, Color.TRANSPARENT, bitmap.getPixel(0, 0))
            assertEquals(key, Color.TRANSPARENT, bitmap.getPixel(47, 47))
            bitmap.recycle()
        }
    }

    @Test fun adviceListDisplaysAllIconsAndReachesItsFinalRow() {
        val items = keys.mapIndexed { index, key -> LifeAdviceItem(key, "生活建议 ${index + 1}", "适宜", "根据天气安排活动。") }
        ActivityScenario.launch<LifeAdviceActivity>(LifeAdviceActivity.createIntent(context, items)).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val content = activity.findViewById<View>(R.id.lifeAdviceContent)
                fun icons(view: View): List<LifeAdviceIconView> = when (view) {
                    is LifeAdviceIconView -> listOf(view)
                    is ViewGroup -> (0 until view.childCount).flatMap { icons(view.getChildAt(it)) }
                    else -> emptyList()
                }
                val views = icons(content)
                assertEquals(keys.toSet(), views.map(LifeAdviceIconView::adviceKey).toSet())
                val scroller = activity.findViewById<android.widget.ScrollView>(R.id.lifeAdviceScroll)
                scroller.scrollTo(0, content.height)
                assertTrue(views.last().getGlobalVisibleRect(android.graphics.Rect()))
            }
        }
    }
}
