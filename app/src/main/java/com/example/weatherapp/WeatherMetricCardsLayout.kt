package com.example.weatherapp

import android.content.Context
import android.util.AttributeSet
import android.util.TypedValue
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.min
import kotlin.math.roundToInt

/** Reserve the tallest row's height for every pair, including at large font scales. */
class WeatherMetricCardsLayout(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val rows = (0 until childCount).map(::getChildAt)
        val height = rows.maxOfOrNull { it.measuredHeight } ?: return
        if (rows.all { it.measuredHeight == height }) return
        val naturalHeights = rows.map { it.layoutParams.height }
        try {
            rows.forEach { it.layoutParams.height = height }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        } finally {
            rows.forEachIndexed { index, row -> row.layoutParams.height = naturalHeights[index] }
        }
    }
}

class WindCompassLayout(context: Context, attrs: AttributeSet) : FrameLayout(context, attrs) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val diameter = min(measuredWidth, measuredHeight)
        if (diameter <= 0) return
        val badge = findViewById<BlurCardView>(R.id.windLevelCard) ?: return
        val caption = findViewById<HomeWeatherTextView>(R.id.tvWindLevel) ?: return
        val side = (diameter * .37f).roundToInt().coerceAtLeast(1)
        val fontSize = minOf(resources.homeWeatherSp(15f), side * .39f)
        if (caption.textSize != fontSize) caption.setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize)
        badge.setCornerRadius(side / 2f)
        val exactSide = MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY)
        badge.measure(exactSide, exactSide)
    }
}
