package com.example.weatherapp

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

internal const val DAILY_METRIC_PICKER_TAG = "daily_metric_picker"

internal fun LinearLayout.styleForecastChartCard(dark: Boolean) {
    val density = resources.displayMetrics.density
    val radius = 24f * density
    orientation = LinearLayout.VERTICAL
    setPadding((6 * density).roundToInt(), (14 * density).roundToInt(),
        (6 * density).roundToInt(), (10 * density).roundToInt())
    if (dark) {
        background = GradientDrawable().apply {
            setColor(Color.argb(28, 255, 255, 255))
            cornerRadius = radius
        }
    } else {
        DetailGlassSurface.install(this, radius, sampleBackdrop = false,
            lightTint = Color.rgb(234, 236, 240) to Color.rgb(225, 228, 233))
    }
    foreground = WeatherFrostedBorderDrawable(density, 24f, dark)
}

internal enum class DailyForecastMetric(
    val title: String,
    val kind: MetricKind,
    val colors: IntArray,
    @androidx.annotation.DrawableRes val icon: Int
) {
    TEMPERATURE("温度/体感", MetricKind.FEELS_LIKE, ForecastChartGradient.temperature, R.drawable.ic_forecast_metric_temperature),
    RAIN("降水", MetricKind.UV, ForecastChartGradient.rain, R.drawable.ic_forecast_metric_rain),
    WIND("风力", MetricKind.WIND, ForecastChartGradient.wind, R.drawable.ic_forecast_metric_wind),
    UV("紫外线", MetricKind.UV, ForecastChartGradient.uv, R.drawable.ic_forecast_metric_uv),
    HUMIDITY("湿度", MetricKind.HUMIDITY, ForecastChartGradient.humidity, R.drawable.ic_forecast_metric_humidity),
    PRESSURE("气压", MetricKind.PRESSURE, MetricKind.PRESSURE.lineColors, R.drawable.ic_forecast_metric_pressure),
    VISIBILITY("能见度", MetricKind.VISIBILITY, MetricKind.VISIBILITY.lineColors, R.drawable.ic_forecast_metric_visibility),
    AQI("空气", MetricKind.UV, ForecastChartGradient.air, R.drawable.ic_forecast_metric_air);

    fun value(point: ForecastHour): Double? = when(this) {
        TEMPERATURE -> point.feelsLike
        RAIN -> HourlyForecastDetailPolicy.percent(point.precipitationProbability)?.toDouble(); WIND -> point.wind; UV -> point.uv
        HUMIDITY -> point.humidity; PRESSURE -> point.pressureHpa; VISIBILITY -> point.visibilityKm; AQI -> point.aqi
    }?.takeIf(Double::isFinite)
    fun secondary(point: ForecastHour): Double? = when(this) {
        TEMPERATURE -> point.temperature; WIND -> point.gustKmh; else -> null
    }?.takeIf(Double::isFinite)
    fun text(context: Context, value: Double?): String = if(value == null || !value.isFinite()) "暂无数据" else when(this) {
        TEMPERATURE -> WeatherSettings.tempText(context, value)
        RAIN -> "${value.roundToInt()}%"
        AQI -> "${value.roundToInt()} AQI"
        else -> WeatherSettings.metricText(context, kind, value)
    }
}

/** Uses the actual six-metric chart renderer, including its fill, grid, gradient and focus marker. */
internal class DailyForecastMetricPanel(
    context: Context,
    private val day: ForecastDayPage,
    initialMetric: String? = null,
    private val onMetricChanged: ((String)->Unit)? = null,
    initialHourIndex: Int = -1,
    private val onHourSelected: ((Int)->Unit)? = null
) : LinearLayout(context) {
    private fun dp(v: Int) = (v*resources.displayMetrics.density).roundToInt()
    private val dark = WeatherSettings.isDarkTheme(context)
    private val primary = ContextCompat.getColor(context,R.color.text_primary)
    private val secondary = ContextCompat.getColor(context,R.color.text_secondary)
    private val textPalette = ForecastSelectionPalette(primary, primary, dark, ContextCompat.getColor(context,R.color.light_card_surface))
    private val slots = ForecastDayHistoryPolicy.slots(day.date,day.hours)
    private var metricPopup: ForecastMetricMenu? = null
    private val metricPicker = TextView(context)
    private val reading = TextView(context)
    private val meta = TextView(context)
    private val missing = TextView(context)
    val chart = HourlyMetricChartView(context)
    var selectedMetric: DailyForecastMetric = DailyForecastMetric.entries.firstOrNull { it.name == initialMetric } ?: DailyForecastMetric.TEMPERATURE
        private set
    private var selectedTime = slots.getOrNull(initialHourIndex)?.time
        ?: slots.minByOrNull { kotlin.math.abs(it.time-System.currentTimeMillis()/ForecastDetailData.HOUR*ForecastDetailData.HOUR) }?.time ?: 0L

    init {
        orientation = VERTICAL
        tag = "daily_metric_panel"
        val panel = LinearLayout(context).apply { styleForecastChartCard(dark) }
        reading.apply {tag="daily_metric_reading";textSize=22f;typeface=Typeface.DEFAULT_BOLD;setTextColor(primary);includeFontPadding=false;setPadding(dp(8),0,dp(8),0)}
        meta.apply {tag="daily_metric_meta";textSize=12f;setTextColor(secondary);setPadding(dp(8),dp(6),dp(8),dp(6));minLines=2}
        val header = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(6), 0)
        }
        header.addView(reading, LayoutParams(0, -2, 1f))
        metricPicker.apply {
            styleForecastMetricPicker()
            setOnClickListener { openMetricPicker() }
            tag = DAILY_METRIC_PICKER_TAG
        }
        header.addView(metricPicker, LayoutParams(-2, -2))
        header.keepDetailCapsuleTouchable(metricPicker)
        panel.addView(header, LayoutParams(-1, -2))
        panel.addView(meta, LayoutParams(-1, -2))
        missing.apply {
            tag = "daily_history_status"
            textSize = 11f
            setTextColor(secondary)
            setPadding(dp(8), 0, dp(8), dp(4))
        }
        panel.addView(missing, LayoutParams(-1, -2))
        chart.tag="daily_metric_chart";chart.setDarkTheme(dark)
        chart.onSelectionChanged={index,time,value,second ->
            selectedTime=time
            onHourSelected?.invoke(index)
            reading.text=if(selectedMetric==DailyForecastMetric.TEMPERATURE)
                "体感 ${selectedMetric.text(context,value)}  气温 ${selectedMetric.text(context,second)}"
            else "${selectedMetric.title} ${selectedMetric.text(context,value)}"
            reading.setTextColor(if(value==null) secondary else textPalette.selectedDataText(chart.forecastValueColor(value)))
            val timeText=SimpleDateFormat("HH:mm",Locale.CHINA).format(time)
            meta.text=when {
                selectedMetric==DailyForecastMetric.TEMPERATURE -> {
                    val comparison=when {
                        value==null -> "体感数据暂无，暂不能计算温差"
                        second==null -> "气温数据暂无，暂不能计算温差"
                        else -> MetricDisplayPolicy.feelsLikeComparison(
                            WeatherSettings.tempDisplay(context,second),WeatherSettings.tempDisplay(context,value),
                            WeatherSettings.metricUnit(context,MetricKind.FEELS_LIKE))
                    }
                    "$timeText · 彩线体感 / 灰线气温\n$comparison · ${MetricKind.FEELS_LIKE.level(value)}"
                }
                value==null -> "$timeText · 该时段暂无记录"
                selectedMetric==DailyForecastMetric.AQI -> "$timeText · ${AirQualityScale.level(value)}\n${AirQualityScale.advice(value)}"
                selectedMetric==DailyForecastMetric.RAIN -> "$timeText · 降水概率\n小时雨量 ${slots.firstOrNull {it.time==time}?.precipitationAmountMm?.let {String.format(Locale.US,"%.1f毫米",it)} ?: "暂无数据"}"
                else -> "$timeText · ${selectedMetric.kind.level(value,second)}\n${selectedMetric.kind.advice(value,second)}"
            }
        }
        panel.addView(chart, LayoutParams(-1, maxOf(dp(286), dp(247) + resources.weatherSp(39f).roundToInt())))
        addView(panel,LayoutParams(-1,-2))
        select(selectedMetric)
    }

    fun resetToCurrent() { chart.selectTime(System.currentTimeMillis()/ForecastDetailData.HOUR*ForecastDetailData.HOUR) }

    private fun select(metric: DailyForecastMetric) {
        selectedMetric=metric;onMetricChanged?.invoke(metric.name)
        metricPicker.bindForecastMetric(metric)
        val previousTime=selectedTime
        chart.setForecastSeries(metric,slots.map {it.time}.toLongArray(),slots.map {metric.value(it) ?: Double.NaN}.toDoubleArray(),slots.map {metric.secondary(it) ?: Double.NaN}.toDoubleArray())
        chart.selectTime(previousTime)
        missing.text = "当前天气源未提供当日${metric.title}数据"
        missing.visibility = if (slots.none { metric.value(it) != null || metric.secondary(it) != null }) View.VISIBLE else View.GONE
    }

    private fun openMetricPicker() {
        if (metricPopup?.isShowing == true) return
        metricPopup = showForecastMetricMenu(metricPicker, selectedMetric, "daily_metric:",
            onDismissed = { metricPopup = null }, onSelect = ::select)
    }

    override fun onDetachedFromWindow() {
        metricPopup?.dismissImmediately()
        super.onDetachedFromWindow()
    }
}
