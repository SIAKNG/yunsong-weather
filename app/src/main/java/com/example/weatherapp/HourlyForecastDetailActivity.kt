package com.example.weatherapp

import android.content.Context
import android.content.ContextWrapper
import android.app.Activity
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ComposeShader
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

internal const val HOURLY_METRIC_PICKER_TAG = "forecast_hour_metric_picker"

/** The 48-hour activity and each daily page render the same summary and chart components. */
class HourlyForecastDetailActivity : WeatherActivity() {
    private var metricName: String? = null
    private var chartScrollX = 0
    private lateinit var palette: HourlyForecastDetailPalette
    private fun dp(value: Int)=(value*resources.displayMetrics.density).roundToInt()
    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        DetailCardEdges.apply(findViewById(android.R.id.content))
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        metricName = savedInstanceState?.getString("forecast_metric")
        chartScrollX = savedInstanceState?.getInt("forecast_chart_x") ?: 0
        val dark=WeatherSettings.isDarkTheme(this)
        palette=HourlyForecastDetailPalette.from(this,dark)
        val bars=if(dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT,Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle=bars,navigationBarStyle=bars)
        if(android.os.Build.VERSION.SDK_INT>=29) window.isNavigationBarContrastEnforced=false
        val root=LinearLayout(this).apply {orientation=LinearLayout.VERTICAL;setBackgroundColor(palette.background)}
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) {v,i ->
            val b=i.getInsets(WindowInsetsCompat.Type.systemBars());v.setPadding(b.left,b.top,b.right,b.bottom);i
        }
        root.addView(buildTitleBar())
        @Suppress("DEPRECATION")
        val rows=(intent.getSerializableExtra(EXTRA_HOURS) as? ArrayList<ForecastHour>).orEmpty()
        if(rows.isEmpty()) {
            root.addView(TextView(this).apply {text="暂无逐小时预报数据，请返回主页刷新后重试。";textSize=14f;setTextColor(palette.secondary);setPadding(dp(24),dp(32),dp(24),0)})
        } else root.addView(ForecastWeatherPage(this, HourlyForecastDetailPolicy.window(rows),
            currentTemperatureCelsius = intent.getDoubleExtra(EXTRA_CURRENT_TEMPERATURE, Double.NaN).takeIf(Double::isFinite),
            initialScrollX = chartScrollX, initialMetric = metricName,
            onScrollPosition = { chartScrollX = it }, onMetricChanged = { metricName = it }).view,
            LinearLayout.LayoutParams(-1, 0, 1f))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("forecast_metric", metricName)
        outState.putInt("forecast_chart_x", chartScrollX)
    }

    private fun buildTitleBar(): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(7), dp(12), dp(5))
        addView(ImageView(this@HourlyForecastDetailActivity).apply {
            setImageResource(R.drawable.ic_back_arrow)
            setColorFilter(palette.primary)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            contentDescription = "返回"
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        addView(LinearLayout(this@HourlyForecastDetailActivity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(TextView(this@HourlyForecastDetailActivity).apply {
                WeatherAddressFormatter.bindDetail(this, intent.getStringExtra(EXTRA_CITY).orEmpty())
                textSize = 19f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.primary)
            }, LinearLayout.LayoutParams(-1, -2))
            addView(TextView(this@HourlyForecastDetailActivity).apply {
                text = "48小时天气"
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(palette.secondary)
            })
        }, LinearLayout.LayoutParams(0, -2, 1f))
        // 保留等宽占位，确保双行标题始终几何居中。
        addView(View(this@HourlyForecastDetailActivity), LinearLayout.LayoutParams(dp(44), 1))
    }

    companion object {
        private const val EXTRA_CITY = "city"
        private const val EXTRA_HOURS = "hours"
        private const val EXTRA_CURRENT_TEMPERATURE = "current_temperature_celsius"

        fun createIntent(
            context: Context,
            city: String,
            rows: List<ForecastHour>,
            currentTemperatureCelsius: Double? = null
        ): Intent =
            Intent(context, HourlyForecastDetailActivity::class.java).apply {
                putExtra(EXTRA_CITY, city)
                putExtra(EXTRA_HOURS, ArrayList(rows))
                currentTemperatureCelsius?.takeIf(Double::isFinite)?.let {
                    putExtra(EXTRA_CURRENT_TEMPERATURE, it)
                }
            }
    }
}

/** A reusable vertically scrolling forecast body. Every instance owns exactly one immutable day/window. */
internal class ForecastWeatherPage(
    activity: Activity,
    private val points: List<ForecastHour>,
    private val day: ForecastDayPage? = null,
    private val currentTemperatureCelsius: Double? = null,
    private val initialScrollX: Int = 0,
    private val currentDay: String = DailyForecastDetailPolicy.dateKey(System.currentTimeMillis()),
    private val onScrollPosition: ((Int)->Unit)? = null,
    private val onReturnToCurrent: (()->Unit)? = null,
    private val initialMetric: String? = null,
    private val onMetricChanged: ((String)->Unit)? = null,
    initialScrollY: Int = 0,
    onVerticalScroll: ((Int) -> Unit)? = null
) : ContextWrapper(activity) {
    private fun dp(value: Int)=(value*resources.displayMetrics.density).roundToInt()
    private val dark = WeatherSettings.isDarkTheme(this)
    private val palette = HourlyForecastDetailPalette.from(this, dark)
    private val readingPalette = ForecastSelectionPalette(palette.primary, palette.primary, dark,
        ContextCompat.getColor(this, R.color.light_card_surface))
    private var selectedIndex=HourlyForecastDetailPolicy.initialIndex(points)
    private val currentIndex=selectedIndex
    private lateinit var chart: HourlyForecastChartView
    private lateinit var hourlyScroll: HorizontalScrollView
    private lateinit var returnCurrentButton: TextView
    private var returnCurrentState: Boolean?=null
    private var pendingScrollX=0
    private var selectionPosted=false
    private var dailyPanel: DailyForecastMetricPanel? = null
    private var hourlyMetric = DailyForecastMetric.entries.firstOrNull { it.name == initialMetric }
        ?: DailyForecastMetric.TEMPERATURE
    private var hourlyMetricPopup: ForecastMetricMenu? = null
    private var hourlyReading: TextView? = null
    private var hourlyMeta: TextView? = null
    val selectedMetric: String? get() = dailyPanel?.selectedMetric?.name ?: hourlyMetric.name
    private val periodLabel get()=if(day==null) "未来48小时" else "当日"
    val summaryMetrics=buildSummaryMetrics()
    private val body = DetailViewportColumn(this).apply {
        orientation=LinearLayout.VERTICAL;tag="forecast_page:${day?.date ?: "48h"}"
        setPadding(dp(20),dp(4),dp(20),dp(12))
        addSummary(this);addChartSection(this)
    }
    val view = DetailScrollView(this).apply {
        addView(body, FrameLayout.LayoutParams(-1, -2))
        overScrollMode = View.OVER_SCROLL_NEVER
        setOnScrollChangeListener { _, _, y, _, _ -> onVerticalScroll?.invoke(y) }
        if (initialScrollY > 0) post { scrollTo(0, initialScrollY) }
    }
    init { DetailCardEdges.apply(body) }
    fun resetToCurrent() {
        dailyPanel?.resetToCurrent()
        if(::hourlyScroll.isInitialized) hourlyScroll.smoothScrollTo(0,0)
    }
    private fun addSummary(parent: LinearLayout) {
        if (day == null) {
            val row = LinearLayout(this).apply {
                tag = "hourly_summary_header"
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(sectionTitle("信息摘要"), LinearLayout.LayoutParams(0, -2, 1f))
            if (points.isNotEmpty()) {
                returnCurrentButton = FrostedActionButton(this).apply {
                    tag = "forecast_return_current"
                    text = "回到当前"
                    textSize = 11f
                    gravity = Gravity.CENTER
                    useCompactDetailCapsule()
                    setOnClickListener { resetToCurrent() }
                }
                row.addView(returnCurrentButton, LinearLayout.LayoutParams(-2, -2))
                row.keepDetailCapsuleTouchable(returnCurrentButton)
            }
            parent.addView(row, LinearLayout.LayoutParams(-1, -2))
        } else {
            val today=DailyForecastDetailPolicy.dateKey(System.currentTimeMillis())
            val atToday=day.date==today
            val unavailable=currentDay!=today
            val row=LinearLayout(this).apply {tag="daily_summary_header";gravity=Gravity.CENTER_VERTICAL}
            row.addView(sectionTitle("信息摘要"),LinearLayout.LayoutParams(0,-2,1f))
            val todayButton=FrostedActionButton(this).apply {
                tag="forecast_return_today";text="返回今日";textSize=11f;gravity=Gravity.CENTER
                useCompactDetailCapsule()
                setOnClickListener {onReturnToCurrent?.invoke() ?: resetToCurrent()}
            }
            DetailReturnCurrentButtonStyle.apply(todayButton,atToday || unavailable,palette.primary,palette.secondary,
                ColorUtils.setAlphaComponent(palette.primary,28),resources.displayMetrics.density)
            todayButton.contentDescription=when {unavailable -> "暂无今日预报";atToday -> "已位于今日";else -> "返回今日天气"}
            ViewCompat.setStateDescription(todayButton,if(atToday || unavailable) "不可点击" else "可点击")
            row.addView(todayButton,LinearLayout.LayoutParams(-2,-2))
            row.keepDetailCapsuleTouchable(todayButton)
            parent.addView(row,LinearLayout.LayoutParams(-1,-2))
        }
        parent.addView(
            HourlyForecastSummaryView(
                context = this,
                panelColor = palette.card,
                pageBackgroundColor = palette.background,
                primary = palette.primary,
                secondary = palette.secondary,
                divider = palette.grid,
                metrics = summaryMetrics,
                compactTemperature = true,
                dailyWeather = day?.let { page ->
                    val skycon = page.daily?.skycon?.takeIf { WeatherIconCache.skyconToIcon(it) != null }
                        ?: page.hours.mapNotNull { hour ->
                            hour.skycon?.replace("_NIGHT", "_DAY")?.takeIf { WeatherIconCache.skyconToIcon(it) != null }
                        }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
                    DailySummaryWeather(skycon)
                }
            ),
            LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        )
    }

    /**
     * 摘要以五项可扫读的信息图呈现：数值、时间/状态与建议分层保留，避免把原来
     * 五段说明性长文再次做成一张“文字卡片”。所有峰值仅取实际非历史逐小时数据。
     */
    private fun buildSummaryMetrics(): List<HourlyForecastSummaryMetric> {
        val futurePoints = if (day != null) points else points.filterNot { it.isHistorical }.ifEmpty { points }
        val temperatures = day?.let { DailyForecastDetailPolicy.temperatureRange(it)?.let {range -> listOf(range.first,range.second)} }.orEmpty().ifEmpty {futurePoints.mapNotNull { it.temperature?.takeIf(Double::isFinite) }}
        val temperature = if (temperatures.isEmpty()) {
            HourlyForecastSummaryMetric(
                kind = HourlyForecastSummaryKind.TEMPERATURE,
                label = "气温范围",
                value = "—",
                detail = "温度待补充",
                advice = "请下拉刷新后再查看",
                progress = 0f,
                color = palette.temperature
            )
        } else {
            val low = temperatures.minOrNull()!!
            val high = temperatures.maxOrNull()!!
            val displayedSpread = (WeatherSettings.tempDisplay(this, high) ?: high) -
                (WeatherSettings.tempDisplay(this, low) ?: low)
            val realtimeTemperature = if (day == null || day.date == DailyForecastDetailPolicy.dateKey(System.currentTimeMillis())) {
                currentTemperatureCelsius?.takeIf(Double::isFinite)
                    ?: points.firstOrNull { !it.isHistorical && it.temperature?.isFinite() == true }?.temperature
            } else null
            val displayedLow = WeatherSettings.tempDisplay(this, low) ?: low
            val displayedHigh = WeatherSettings.tempDisplay(this, high) ?: high
            val displayedCurrent = realtimeTemperature?.let { WeatherSettings.tempDisplay(this, it) }
            val currentPosition = displayedCurrent?.let { current ->
                if (displayedHigh <= displayedLow) .5f
                else ((current - displayedLow) / (displayedHigh - displayedLow)).toFloat().coerceIn(0f, 1f)
            }
            val outlook = if(day == null) twoDayTemperatureOutlook(futurePoints) else
                "当日温差${((high-low)*if(WeatherSettings.tempUnit(this)=="f") 1.8 else 1.0).roundToInt()}°" to DailyForecastDetailPolicy.temperatureAdvice(low,high)
            HourlyForecastSummaryMetric(
                kind = HourlyForecastSummaryKind.TEMPERATURE,
                label = "气温范围",
                value = "${WeatherSettings.tempText(this, low)}–${WeatherSettings.tempText(this, high)}",
                detail = outlook.first,
                advice = outlook.second,
                progress = (displayedSpread / 14.0).toFloat().coerceIn(0f, 1f),
                color = palette.temperature,
                currentValue = realtimeTemperature?.let { WeatherSettings.tempText(this, it) },
                currentProgress = currentPosition,
                minimumTemperatureCelsius = low,
                maximumTemperatureCelsius = high
            )
        }

        val rain = futurePoints.mapNotNull { point ->
            HourlyForecastDetailPolicy.percent(point.precipitationProbability)?.let { point to it }
        }
        val dailyRain=day?.daily?.rainPercent
        val rainMetric = when {
            dailyRain != null -> HourlyForecastSummaryMetric(
                HourlyForecastSummaryKind.RAIN,"降水概率",if(dailyRain==0) "无雨" else "$dailyRain%",periodLabel,
                ForecastSummaryAdvice.dailyRain(dailyRain),dailyRain/100f,palette.rain)
            rain.isEmpty() -> HourlyForecastSummaryMetric(
                HourlyForecastSummaryKind.RAIN, "降水概率", "—", "概率待补充", "出门前留意实时天气", 0f, palette.rain
            )
            rain.size == futurePoints.size && rain.all { it.second == 0 } -> HourlyForecastSummaryMetric(
                HourlyForecastSummaryKind.RAIN, "降水概率", "无雨", if(day != null && futurePoints.size<24) "已提供时段" else periodLabel, if(day==null) "可放心安排出行" else "出行留意天气变化", 0f, palette.rain
            )
            else -> {
                val (point, value) = rain.maxByOrNull { it.second }!!
                HourlyForecastSummaryMetric(
                    kind = HourlyForecastSummaryKind.RAIN,
                    label = "降水概率",
                    value = "$value%",
                    detail = compactTime(point.time),
                    advice = ForecastSummaryAdvice.hourlyRain(value),
                    progress = value / 100f,
                    color = palette.rain
                )
            }
        }

        val winds = futurePoints.mapNotNull { it.wind?.takeIf(Double::isFinite) }
        val windMetric = if (winds.isNotEmpty()) {
            val low = winds.minOrNull()!!
            val high = winds.maxOrNull()!!
            val unit = WeatherSettings.metricUnit(this, MetricKind.WIND)
            val lowText = WeatherSettings.windSpeedValue(this, low, null).removeSuffix(unit)
            val highText = WeatherSettings.windSpeedValue(this, high, null)
            HourlyForecastSummaryMetric(
                kind = HourlyForecastSummaryKind.WIND,
                label = "风力范围",
                value = "$lowText–$highText",
                detail = periodLabel,
                advice = ForecastSummaryAdvice.wind(high),
                progress = (high / 45.0).toFloat().coerceIn(0f, 1f),
                color = palette.wind
            )
        } else HourlyForecastSummaryMetric(
            HourlyForecastSummaryKind.WIND, "风力范围", "—", "风力待补充", "请下拉刷新后再查看", 0f, palette.wind
        )

        val uvPeak = futurePoints.mapNotNull { point ->
            point.uv?.takeIf(Double::isFinite)?.let { point to it }
        }.maxByOrNull { it.second }
        val uvMetric = uvPeak?.let { (point, value) ->
            HourlyForecastSummaryMetric(
                kind = HourlyForecastSummaryKind.UV,
                label = "紫外线峰值",
                value = "${value.roundToInt()}级",
                detail = "${ForecastMetricSemanticLabel.uv(value)} · ${compactTime(point.time)}",
                advice = ForecastSummaryAdvice.ultraviolet(value),
                progress = (value / 11.0).toFloat().coerceIn(0f, 1f),
                color = palette.ultraviolet
            )
        } ?: HourlyForecastSummaryMetric(
            HourlyForecastSummaryKind.UV, "紫外线峰值", "—", "紫外线待补充", "白天外出注意防晒", 0f, palette.ultraviolet
        )

        val aqi = futurePoints.mapNotNull { point ->
            point.aqi?.takeIf(Double::isFinite)?.let { point to it }
        }
        val aqiMetric = if (aqi.isEmpty()) {
            HourlyForecastSummaryMetric(
                HourlyForecastSummaryKind.AQI, "空气质量", "—", "AQI 待补充", "出门前留意实时空气质量", 0f, palette.aqi
            )
        } else {
            val worstValue = aqi.maxOf { it.second }
            val bestValue = aqi.minOf { it.second }
            val average = aqi.map { it.second }.average()
            HourlyForecastSummaryMetric(
                kind = HourlyForecastSummaryKind.AQI,
                label = "空气质量",
                value = "AQI ${bestValue.roundToInt()}–${worstValue.roundToInt()}",
                detail = airQualityRangeSummary(bestValue, worstValue, average),
                advice = compactAirTravelAdvice(worstValue),
                progress = (worstValue / 200.0).toFloat().coerceIn(0f, 1f),
                color = palette.aqi
            )
        }

        return listOf(temperature, rainMetric, windMetric, uvMetric, aqiMetric).map {
            if(day != null && it.value=="—") it.copy(detail="当日数据暂缺",advice="以已提供的数据为准") else it
        }
    }

    private fun twoDayTemperatureOutlook(rows: List<ForecastHour>): Pair<String, String> {
        val now = System.currentTimeMillis()
        fun dayOffset(time: Long): Int {
            fun dayStart(value: Long): Long = Calendar.getInstance().run {
                timeInMillis = value
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                timeInMillis
            }
            return ((dayStart(time) - dayStart(now)) / (24L * 60 * 60 * 1000)).toInt()
        }
        val daily = rows.mapNotNull { point ->
            point.temperature?.takeIf(Double::isFinite)?.let { Triple(dayOffset(point.time), point.time, it) }
        }.groupBy { it.first }.toSortedMap()
        val preferred = listOfNotNull(daily[1], daily[2]).ifEmpty { daily.values.take(2) }
        if (preferred.isEmpty()) return "未来两日待补充" to "请下拉刷新后再查看"
        val ranges = preferred.map { values ->
            val offset = values.first().first
            val label = when (offset) {
                0 -> "今天"
                1 -> "明日"
                2 -> "后日"
                else -> SimpleDateFormat("M月d日", Locale.CHINA).format(Date(values.first().second))
            }
            val low = values.minOf { it.third }
            val high = values.maxOf { it.third }
            Triple(label, low, high)
        }
        val detail = ranges.joinToString(" / ") { (label, low, high) ->
            "$label${WeatherSettings.tempText(this, low)}–${WeatherSettings.tempText(this, high)}"
        }
        val advice = if (ranges.size >= 2) {
            val firstMean = (ranges[0].second + ranges[0].third) / 2.0
            val secondMean = (ranges[1].second + ranges[1].third) / 2.0
            when {
                secondMean - firstMean >= 3.0 -> "后日升温，可适当减衣"
                secondMean - firstMean <= -3.0 -> "后日降温，及时添衣"
                ranges.maxOf { it.third - it.second } >= 8.0 -> "昼夜温差较大，建议分层穿衣"
                else -> "气温变化平稳，保持当前着装"
            }
        } else if (ranges.first().third - ranges.first().second >= 8.0) {
            "昼夜温差较大，建议分层穿衣"
        } else "气温变化平稳，保持当前着装"
        return detail to advice
    }

    private fun compactTime(time: Long): String =
        if(day == null) HourlyForecastDetailPolicy.relativeTimeLabel(time).removeSuffix("左右") else SimpleDateFormat("H点",Locale.CHINA).format(Date(time))

    private fun compactAirTravelAdvice(value: Double): String = ForecastSummaryAdvice.air(value)

    private fun airQualityRangeSummary(best: Double, worst: Double, average: Double): String {
        val bestLevel = AirQualityScale.level(best)
        val worstLevel = AirQualityScale.level(worst)
        val overall = when (AirQualityScale.level(average)) {
            "优" -> "整体良好"
            "良" -> "整体尚可"
            "轻度污染" -> "整体轻度污染"
            "中度污染" -> "整体中度污染"
            "重度污染" -> "整体重度污染"
            "严重污染" -> "整体严重污染"
            else -> "整体空气质量平稳"
        }
        return if (bestLevel == worstLevel) overall else "$overall，短时$worstLevel"
    }

    private fun addChartSection(parent: DetailViewportColumn) {
        if (day != null) {
            dailyPanel=DailyForecastMetricPanel(this,day,initialMetric,onMetricChanged,initialScrollX,onScrollPosition)
                .also {
                    parent.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
                    parent.fitChart(it.chart, 182)
                }
            return
        }
        if(points.isEmpty()) {
            parent.addView(TextView(this).apply {
                tag="forecast_empty_hours";text="当日逐小时数据暂未提供";gravity=Gravity.CENTER
                textSize=14f;setTextColor(palette.secondary)
            },LinearLayout.LayoutParams(-1,-2))
            return
        }

        val host = FrameLayout(this)
        hourlyScroll = HorizontalScrollView(this).apply {
            tag = "forecast_hour_scroll"
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        chart = HourlyForecastChartView(this, palette).apply {
            tag = "forecast_hour_chart"
            setPoints(points)
            setSelectedIndex(selectedIndex)
            setMetric(hourlyMetric)
        }
        val card = LinearLayout(this).apply {
            tag = "forecast_hour_chart_card"
            styleForecastChartCard(dark)
            addView(buildHourlyControls(), LinearLayout.LayoutParams(-1, -2))
        }
        hourlyScroll.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) { hourlyMetricPopup?.dismissImmediately() }
        })
        // The time axis scrolls horizontally inside a chart with its own measured height.
        hourlyScroll.addView(chart, ViewGroup.LayoutParams(chart.totalWidth, ViewGroup.LayoutParams.MATCH_PARENT))
        host.addView(hourlyScroll, FrameLayout.LayoutParams(-1, -1))
        val textExtra = (resources.weatherSp(15f) - dp(15)).coerceAtLeast(0f)
        card.addView(host, LinearLayout.LayoutParams(-1, dp(250) + (textExtra * 4f).roundToInt()))
        parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        parent.fitChart(host, 190)

        hourlyScroll.setOnScrollChangeListener { _, scrollX, _, _, _ ->
            onScrollPosition?.invoke(scrollX)
            chart.setViewportWindow(scrollX, hourlyScroll.width)
            pendingScrollX = scrollX
            if (selectionPosted) return@setOnScrollChangeListener
            selectionPosted = true
            hourlyScroll.postOnAnimation {
                selectionPosted = false
                val contentX = chart.selectionContentX(pendingScrollX, hourlyScroll.width)
                chart.setSelectionContentX(contentX)
                val index = chart.indexAtContent(contentX)
                selectedIndex = index
                updateHourlyReading()
                updateReturnCurrentButton()
            }
        }
        hourlyScroll.post {
            chart.layoutParams=chart.layoutParams.apply {width=maxOf(chart.totalWidth,hourlyScroll.width)}
            val restored=initialScrollX.coerceIn(0,(chart.totalWidth-hourlyScroll.width).coerceAtLeast(0))
            hourlyScroll.scrollTo(restored, 0)
            chart.setViewportWindow(restored, hourlyScroll.width)
            chart.setSelectionContentX(chart.selectionContentX(restored, hourlyScroll.width))
            selectedIndex=chart.indexAtContent(chart.selectionContentX(restored,hourlyScroll.width))
            updateHourlyReading()
            updateReturnCurrentButton()
        }
    }

    private fun updateHourlyReading() {
        val point = points.getOrNull(selectedIndex) ?: return
        val time = HourlyForecastDetailPolicy.timeAxisLabel(point.time)
        val value = if (hourlyMetric == DailyForecastMetric.TEMPERATURE) {
            "气温 ${hourlyMetric.text(this, point.temperature)} · 体感 ${hourlyMetric.text(this, point.feelsLike)}"
        } else "${hourlyMetric.title} ${hourlyMetric.text(this, hourlyMetric.value(point))}"
        val accent = chart.readingAccent(selectedIndex)
        hourlyReading?.apply {
            text = value
            setTextColor(if (hourlyMetric.value(point) == null && hourlyMetric.secondary(point) == null)
                palette.secondary else readingPalette.selectedDataText(accent))
        }
        val legend = if (hourlyMetric == DailyForecastMetric.TEMPERATURE) " · 实线气温 / 虚线体感" else ""
        hourlyMeta?.text = "$time$legend"
    }

    private fun buildHourlyControls(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val row = LinearLayout(this@ForecastWeatherPage).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(6), 0)
        }
        val picker = TextView(this@ForecastWeatherPage).apply {
            styleForecastMetricPicker()
            tag = HOURLY_METRIC_PICKER_TAG
        }
        val reading = TextView(this@ForecastWeatherPage).apply {
            tag = "forecast_hour_metric_reading"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
            setTextColor(palette.primary)
            setPadding(dp(8), 0, dp(8), 0)
        }
        hourlyReading = reading
        val meta = TextView(this@ForecastWeatherPage).apply {
            tag = "forecast_hour_metric_meta"
            textSize = 12f
            setTextColor(palette.secondary)
            setPadding(dp(8), dp(3), dp(8), 0)
        }
        hourlyMeta = meta
        row.addView(LinearLayout(this@ForecastWeatherPage).apply {
            orientation = LinearLayout.VERTICAL
            addView(reading, LinearLayout.LayoutParams(-1, -2))
            addView(meta, LinearLayout.LayoutParams(-1, -2))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(picker, LinearLayout.LayoutParams(-2, -2))
        row.keepDetailCapsuleTouchable(picker)
        addView(row, LinearLayout.LayoutParams(-1, -2))
        fun applyMetric(metric: DailyForecastMetric) {
            hourlyMetric = metric
            picker.bindForecastMetric(metric)
            hourlyScroll.contentDescription = "48小时${metric.title}逐小时图表，可左右滑动"
            chart.setMetric(metric)
            updateHourlyReading()
        }
        picker.setOnClickListener {
            if (hourlyMetricPopup?.isShowing != true) {
                hourlyMetricPopup = showForecastMetricMenu(picker, hourlyMetric, "forecast_hour_metric:",
                    onDismissed = { hourlyMetricPopup = null; picker.setTag(R.id.forecast_metric_popup, null) }, onSelect = { metric ->
                        applyMetric(metric)
                        onMetricChanged?.invoke(metric.name)
                    })
                picker.setTag(R.id.forecast_metric_popup, hourlyMetricPopup)
            }
        }
        applyMetric(hourlyMetric)
        updateReturnCurrentButton()
    }

    private fun updateReturnCurrentButton() {
        if (!::returnCurrentButton.isInitialized) return
        val atCurrent = (day == null || day.date == currentDay) && selectedIndex == currentIndex
        if (returnCurrentState == atCurrent) return
        returnCurrentState = atCurrent
        DetailReturnCurrentButtonStyle.apply(
            button = returnCurrentButton,
            atCurrent = atCurrent,
            primary = palette.primary,
            secondary = palette.secondary,
            activeFill = ColorUtils.setAlphaComponent(palette.primary, 28),
            density = resources.displayMetrics.density
        )
    }

    private fun sectionTitle(value: String): TextView = TextView(this).apply {
        text = value
        textSize = 20f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(palette.primary)
    }

}

private data class HourlyForecastDetailPalette(
    @ColorInt val background: Int,
    @ColorInt val card: Int,
    @ColorInt val primary: Int,
    @ColorInt val secondary: Int,
    @ColorInt val faint: Int,
    @ColorInt val grid: Int,
    @ColorInt val temperature: Int,
    @ColorInt val rain: Int,
    @ColorInt val wind: Int,
    @ColorInt val ultraviolet: Int,
    @ColorInt val aqi: Int,
    @ColorInt val barTrack: Int
) {
    companion object {
        fun from(context: Context, dark: Boolean): HourlyForecastDetailPalette {
            val primary = ContextCompat.getColor(context, R.color.text_primary)
            val secondary = ContextCompat.getColor(context, R.color.text_secondary)
            return HourlyForecastDetailPalette(
                background = ContextCompat.getColor(context, R.color.page_bg),
                card = ContextCompat.getColor(context, R.color.metric_detail_panel),
                primary = primary,
                secondary = secondary,
                faint = ContextCompat.getColor(context, R.color.text_tertiary),
                grid = ColorUtils.setAlphaComponent(secondary, if (dark) 66 else 44),
                temperature = if (dark) Color.rgb(244, 247, 251) else Color.rgb(41, 51, 64),
                rain = if (dark) Color.rgb(113, 203, 255) else Color.rgb(28, 129, 211),
                wind = if (dark) Color.rgb(79, 210, 186) else Color.rgb(0, 132, 121),
                ultraviolet = if (dark) Color.rgb(186, 145, 244) else Color.rgb(142, 88, 204),
                aqi = if (dark) Color.rgb(114, 202, 98) else Color.rgb(48, 150, 76),
                barTrack = ColorUtils.setAlphaComponent(secondary, if (dark) 64 else 46)
            )
        }
    }
}

/** One metric at a time, with a shared horizontal window and continuous selection. */
private class HourlyForecastChartView(
    context: Context,
    private val palette: HourlyForecastDetailPalette
) : View(context) {
    private data class Point(val x: Float, val y: Float)

    private var points: List<ForecastHour> = emptyList()
    private var selectedIndex = 0
    private var viewportWidth = 0
    private var viewportScrollX = 0
    /** 内容坐标而不是整数列号；高亮点随手指连续移动，不等松手后跳格。 */
    private var selectionContentX = 0f
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(.8f)
        color = ColorUtils.setAlphaComponent(palette.secondary, 42)
    }
    private val verticalGuidePaint = Paint(gridPaint).apply {
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(5f)), 0f)
    }
    private val historyDash = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val gradientCache = ForecastChartGradient.Cache()
    private val readableColors=android.util.SparseIntArray()
    private val segmentPath=Path()
    private var cachedHeight=-1
    private var metric = DailyForecastMetric.TEMPERATURE
    private var primaryValues: List<Double?> = emptyList()
    private var referenceValues: List<Double?> = emptyList()
    private var primaryPositions: List<Point?> = emptyList()
    private var referencePositions: List<Point?> = emptyList()
    private var axis = 0.0..1.0
    private val forecastFill = Path()
    private val historyFill = Path()
    private var areaShader: Shader? = null
    private var airCeiling = 50.0
    private var labels: List<String> = emptyList()
    private val referenceColors = intArrayOf(palette.secondary, palette.secondary)
    private val isBar get() = metric == DailyForecastMetric.RAIN || metric == DailyForecastMetric.AQI

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.secondary
        textAlign = Paint.Align.CENTER
        textSize = sp(11f)
    }

    /** 360dp 常见窄屏内，12 个小时列（11 个间隔）与两侧内边距可完整同屏。 */
    private val chartFontScale get() = maxOf(1f, sp(11f) / dp(11f))
    val hourStepPx: Float get() = dp(HourlyForecastDetailPolicy.HOUR_STEP_DP) * chartFontScale
    private val edgeInsetPx: Float get() = dp(HourlyForecastDetailPolicy.EDGE_INSET_DP) * chartFontScale
    private val initialSelectionIndex: Int
        get() = points.indexOfFirst { !it.isHistorical }.takeIf { it >= 0 } ?: 0
    private val initialSelectionX: Float get() = xAt(initialSelectionIndex)
    val totalWidth: Int
        get() = (edgeInsetPx * 2f + hourStepPx * (points.size - 1).coerceAtLeast(0)).roundToInt().coerceAtLeast(1)

    fun setPoints(value: List<ForecastHour>) {
        points = value
        selectedIndex = selectedIndex.coerceIn(0, max(0, points.lastIndex))
        selectionContentX = xAt(selectedIndex)
        setMetric(metric)
        requestLayout()
    }

    fun setMetric(value: DailyForecastMetric) {
        metric = value
        primaryValues = points.map { if (metric == DailyForecastMetric.TEMPERATURE) it.temperature else metric.value(it) }
        referenceValues = if (metric == DailyForecastMetric.TEMPERATURE) points.map { it.feelsLike } else emptyList()
        airCeiling = if (metric == DailyForecastMetric.AQI) primaryValues.filterNotNull().maxOrNull()?.coerceAtLeast(50.0) ?: 50.0 else 50.0
        val finite = (primaryValues + referenceValues).filterNotNull().filter(Double::isFinite)
        val low = finite.minOrNull() ?: 0.0
        val high = finite.maxOrNull() ?: 1.0
        axis = when (metric) {
            DailyForecastMetric.TEMPERATURE, DailyForecastMetric.PRESSURE -> {
                val minimumSpan = if (metric == DailyForecastMetric.TEMPERATURE) 5.0 else 4.0
                val inset = maxOf((minimumSpan - (high - low)) / 2.0, (high - low) * .08)
                (low - inset)..(high + inset)
            }
            else -> 0.0..(high * 1.08).coerceAtLeast(1.0)
        }
        labels = primaryValues.map { reading ->
            if (reading == null || !reading.isFinite()) "—" else when (metric) {
                DailyForecastMetric.AQI -> reading.roundToInt().toString()
                DailyForecastMetric.WIND -> WeatherSettings.windSpeedValue(context, reading, null)
                else -> metric.text(context, reading)
            }
        }
        cachedHeight = -1
        invalidate()
    }

    fun readingAccent(index: Int): Int = when (metric) {
        DailyForecastMetric.TEMPERATURE -> primaryValues.getOrNull(index)?.let(ForecastTemperatureColors::color) ?: palette.secondary
        DailyForecastMetric.AQI -> AirQualityScale.color(primaryValues.getOrNull(index))
        DailyForecastMetric.RAIN -> palette.rain
        else -> primaryValues.getOrNull(index)?.let {
            val y = HourlyForecastDetailPolicy.metricY(it, axis.start, axis.endInclusive, 0f, 1f)
            ForecastChartGradient.colorAt(metric.colors, y, 0f, 1f)
        } ?: palette.secondary
    }

    fun setSelectedIndex(value: Int) {
        selectedIndex = value.coerceIn(0, max(0, points.lastIndex))
        selectionContentX = xAt(selectedIndex)
        invalidate()
    }

    /**
     * 图表本身比可视窗口宽。保存窗口位置后，时间轴只绘制完整落入窗口的标签，
     * 避免紧凑 12 小时布局在右边缘留下被裁掉的半个数字。
     */
    fun setViewportWindow(scrollX: Int, width: Int) {
        val safeScrollX = scrollX.coerceAtLeast(0)
        val safeWidth = width.coerceAtLeast(0)
        if (viewportScrollX == safeScrollX && viewportWidth == safeWidth) return
        viewportScrollX = safeScrollX
        viewportWidth = safeWidth
        invalidate()
    }

    /** 与多日详情相同：首列从左内边距开始，末列停在右内边距，高亮引导线随滚动向右移动。 */
    fun selectionViewportX(scrollX: Int, viewport: Int): Float {
        val maxScroll = (totalWidth - viewport).coerceAtLeast(0)
        return HourlyForecastDetailPolicy.movingSelectionViewportX(
            scrollX = scrollX,
            maxScroll = maxScroll,
            initialX = initialSelectionX,
            viewportWidth = viewport,
            edgeInset = edgeInsetPx
        )
    }

    fun selectionContentX(scrollX: Int, viewport: Int): Float =
        (scrollX + selectionViewportX(scrollX, viewport)).coerceIn(xAt(0), xAt(points.lastIndex))

    fun indexAtContent(contentX: Float): Int =
        ((contentX - edgeInsetPx) / hourStepPx).roundToInt().coerceIn(points.indices)

    fun setSelectionContentX(contentX: Float) {
        if (points.isEmpty()) return
        val clamped = contentX.coerceIn(xAt(0), xAt(points.lastIndex))
        val next = indexAtContent(clamped)
        if (selectedIndex == next && kotlin.math.abs(selectionContentX - clamped) < .25f) return
        selectedIndex = next
        selectionContentX = clamped
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val extraLabelHeight = (sp(15f) - dp(15f)).coerceAtLeast(0f)
        val desired = (dp(250f) + 4f * extraLabelHeight).roundToInt()
        setMeasuredDimension(maxOf(totalWidth, MeasureSpec.getSize(widthMeasureSpec)), resolveSize(desired, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (points.isEmpty()) return
        val headerBaseline = maxOf(dp(18f), sp(14f))
        val valueBaseline = headerBaseline + maxOf(dp(20f), sp(20f))
        val graphTop = valueBaseline + dp(10f)
        val graphBottom = height - dp(9f)
        if (graphBottom <= graphTop) return

        for (i in 0..4) {
            val y = graphTop + (graphBottom - graphTop) * i / 4f
            canvas.drawLine(0f, y, width.toFloat(), y, gridPaint)
        }
        points.indices.filter(HourlyForecastDetailPolicy::shouldShowTimeLabel).forEach { index ->
            verticalGuidePaint.color = colorForIndex(palette.grid, index)
            canvas.drawLine(xAt(index), graphTop, xAt(index), graphBottom, verticalGuidePaint)
        }

        val colors = metric.colors
        if (isBar) {
            val maximum = if (metric == DailyForecastMetric.AQI) airCeiling else 100.0
            drawBars(canvas, primaryValues, graphTop, graphBottom,
                if (metric == DailyForecastMetric.AQI) palette.aqi else palette.rain) {
                (it / maximum).toFloat().coerceIn(0f, 1f)
            }
        } else {
            if (cachedHeight != height) {
                cachedHeight = height
                primaryPositions = positions(primaryValues, graphTop, graphBottom)
                referencePositions = positions(referenceValues, graphTop, graphBottom)
                buildAreaPaths(graphBottom)
                val fade = LinearGradient(0f, graphTop, 0f, graphBottom,
                    Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                areaShader = ComposeShader(seriesGradient(colors, graphTop, graphBottom), fade, PorterDuff.Mode.DST_IN)
            }
            fillPaint.color = Color.WHITE
            fillPaint.shader = areaShader
            fillPaint.alpha = 86
            canvas.drawPath(forecastFill, fillPaint)
            fillPaint.alpha = 32
            canvas.drawPath(historyFill, fillPaint)
            fillPaint.shader = null
            fillPaint.alpha = 255
            if (referencePositions.isNotEmpty()) {
                drawSeries(canvas, referencePositions, referenceColors, graphTop, graphBottom, dp(1.7f), true)
            }
            drawSeries(canvas, primaryPositions, colors, graphTop, graphBottom, dp(2.5f))
            val historical = points[selectedIndex].isHistorical
            pointAtSelection(primaryPositions)?.let { point ->
                drawSelectedPoint(canvas, point, seriesColor(colors, point.y, graphTop, graphBottom), historical)
            }
            if (referencePositions.isNotEmpty()) {
                drawSelectedPoint(canvas, pointAtSelection(referencePositions), palette.secondary, historical)
            }
        }

        val first = if (viewportWidth > 0) kotlin.math.floor((viewportScrollX - edgeInsetPx) / hourStepPx).toInt() - 2 else 0
        val last = if (viewportWidth > 0) kotlin.math.ceil((viewportScrollX + viewportWidth - edgeInsetPx) / hourStepPx).toInt() + 2 else points.lastIndex
        for (index in first.coerceAtLeast(0)..last.coerceAtMost(points.lastIndex)) {
            val emphasis = selectionEmphasisForIndex(index)
            drawTimeLabel(canvas, index, headerBaseline, emphasis)
            drawMetricLabel(canvas, labels[index], xAt(index), valueBaseline, readingAccent(index), emphasis, index,
                alwaysAccent = metric == DailyForecastMetric.TEMPERATURE)
        }
    }

    private fun buildAreaPaths(bottom: Float) {
        forecastFill.reset()
        historyFill.reset()
        for (index in 0 until primaryPositions.lastIndex) {
            val left = primaryPositions[index] ?: continue
            val right = primaryPositions[index + 1] ?: continue
            val path = if (points[index].isHistorical) historyFill else forecastFill
            path.moveTo(left.x, bottom)
            path.lineTo(left.x, left.y)
            path.lineTo(right.x, right.y)
            path.lineTo(right.x, bottom)
            path.close()
        }
    }

    /** 降水与空气质量均使用有底框的柱形：无数据/零值仍保留低对比灰蓝槽位。 */
    private fun drawBars(
        canvas: Canvas,
        values: List<Double?>,
        graphTop: Float,
        graphBottom: Float,
        @ColorInt baseColor: Int,
        normalize: (Double) -> Float
    ) {
        values.forEachIndexed { index, rawValue ->
            val emphasis = selectionEmphasisForIndex(index)
            val barWidth = dp(HourlyForecastDetailPolicy.barWidthDp(emphasis))
            val left = xAt(index) - barWidth / 2f
            val right = xAt(index) + barWidth / 2f
            // 常规窄柱可保持柔和圆端；焦点放大到 24dp 时半径封顶为 5dp，
            // 让它自然过渡成圆角矩形，而不是被拉宽的胶囊形。
            val radius = minOf(barWidth / 2f, dp(5f))
            val visibleLeft = viewportScrollX.toFloat()
            val visibleRight = visibleLeft + viewportWidth
            // 边缘只保留完整数据列，避免 12 小时紧凑视图露出下一列的一半灰色底框。
            if (viewportWidth > 0 && (left < visibleLeft || right > visibleRight)) return@forEachIndexed
            fillPaint.shader = null
            fillPaint.color = colorForIndex(palette.barTrack, index)
            canvas.drawRoundRect(
                left, graphTop, right, graphBottom, radius, radius,
                fillPaint
            )
            val value = rawValue?.takeIf(Double::isFinite) ?: return@forEachIndexed
            val ratio = normalize(value)
            if (ratio <= 0f) return@forEachIndexed
            val filledTop = (graphBottom - (graphBottom - graphTop) * ratio)
                .coerceAtMost(graphBottom - dp(2f))
            val colors = if (baseColor == palette.aqi) ForecastChartGradient.air else ForecastChartGradient.rain
            // Paint 先用于半透明的灰色底轨；Shader 会继承 Paint 颜色的 alpha。
            // 必须在绘制彩色填充前还原不透明白色，否则绿色/蓝色会被底轨透明度稀释。
            fillPaint.color = Color.WHITE
            fillPaint.alpha = if (points[index].isHistorical) 122 else 255
            fillPaint.shader = if (baseColor == palette.aqi) null else gradientCache.shader(colors, graphTop, graphBottom)
            if (baseColor == palette.aqi) {
                fillPaint.color = AirQualityScale.color(value)
                fillPaint.alpha = if (points[index].isHistorical) 122 else 255
            }
            canvas.drawRoundRect(left, filledTop, right, graphBottom, radius, radius, fillPaint)
        }
        fillPaint.shader = null
    }

    /** 历史小时到当前小时的唯一连接段采用虚线，且历史点、柱、时间一起降低透明度。 */
    private fun drawSeries(canvas: Canvas, positions: List<Point?>, colors: IntArray, top: Float, bottom: Float, stroke: Float, dashed: Boolean = false) {
        linePaint.strokeWidth = stroke
        linePaint.shader = seriesGradient(colors, top, bottom)
        for (index in 0 until positions.lastIndex) {
            val from = positions[index] ?: continue
            val to = positions[index + 1] ?: continue
            if(viewportWidth>0 && (to.x<viewportScrollX-hourStepPx*2 || from.x>viewportScrollX+viewportWidth+hourStepPx*2)) continue
            linePaint.color = Color.WHITE
            linePaint.alpha = if (points[index].isHistorical) 122 else 255
            linePaint.pathEffect = if (points[index].isHistorical || dashed) historyDash else null
            // 与多日图相同的水平控制柄贝塞尔段；连续滑动的焦点由同一曲线函数取点。
            segmentPath.reset();segmentPath.moveTo(from.x,from.y)
            segmentPath.cubicTo((from.x+to.x)/2f,from.y,(from.x+to.x)/2f,to.y,to.x,to.y)
            canvas.drawPath(segmentPath, linePaint)
        }
        linePaint.pathEffect = null
        linePaint.shader = null
        linePaint.alpha = 255
        // 数据点只在当前高亮位置绘制，非选中小时保留连续折线，避免压缩到 12 列后变成密集锯齿点阵。
    }

    private fun seriesGradient(colors: IntArray, top: Float, bottom: Float): Shader =
        if (colors === ForecastChartGradient.temperature) gradientCache.temperatureShader(axis.start, axis.endInclusive, top, bottom)
        else gradientCache.shader(colors, top, bottom)

    private fun seriesColor(colors: IntArray, y: Float, top: Float, bottom: Float): Int =
        if (colors === ForecastChartGradient.temperature) {
            val fraction = ((bottom - y) / (bottom - top)).coerceIn(0f, 1f)
            ForecastTemperatureColors.color(axis.start + (axis.endInclusive - axis.start) * fraction)
        } else ForecastChartGradient.colorAt(colors, y, top, bottom)

    private fun selectionEmphasisForIndex(index: Int): Float =
        HourlyForecastDetailPolicy.selectionEmphasis((xAt(index) - selectionContentX) / hourStepPx)

    /** 与多日页一致：同一文本从普通态连续过渡到轨道色、粗字和放大态。 */
    private fun drawMetricLabel(
        canvas: Canvas,
        value: String,
        x: Float,
        baseline: Float,
        @ColorInt accent: Int,
        emphasis: Float,
        index: Int,
        alwaysAccent: Boolean = false,
        trailingSpace: Float = 0f
    ): Float? {
        val focus = emphasis.coerceIn(0f, 1f)
        textPaint.style = Paint.Style.FILL
        textPaint.pathEffect = null
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = sp(10f * HourlyForecastDetailPolicy.metricLabelScale(focus))
        textPaint.typeface = if (focus >= .48f) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val cachedColorIndex=readableColors.indexOfKey(accent)
        val readableAccent=if(cachedColorIndex>=0) readableColors.valueAt(cachedColorIndex) else {
            var candidate=accent
            repeat(8) {if(ColorUtils.calculateContrast(candidate,palette.background)<4.5) candidate=ColorUtils.blendARGB(candidate,palette.primary,.18f)}
            if(readableColors.size()>=4096) readableColors.clear()
            readableColors.put(accent,candidate);candidate
        }
        textPaint.color = ColorUtils.blendARGB(
            colorForIndex(palette.secondary, index),
            colorForIndex(readableAccent, index),
            if (alwaysAccent) 1f else focus
        )
        // Keep the focused reading within its own hour even when it is bold or has a percent sign.
        val gap = dp(1.5f)
        val cellLeft = if (index == 0) gap else x - hourStepPx / 2f + gap
        val cellRight = if (index == points.lastIndex) width - gap else x + hourStepPx / 2f - gap
        val available = (cellRight - cellLeft - trailingSpace).coerceAtLeast(1f)
        val measured = textPaint.measureText(value)
        if (measured > available) textPaint.textSize *= available / measured
        val halfWidth = minOf(available, textPaint.measureText(value)) / 2f
        val safeX = (x - trailingSpace / 2f).coerceIn(cellLeft + halfWidth,
            (cellRight - trailingSpace - halfWidth).coerceAtLeast(cellLeft + halfWidth))
        val right = safeX + halfWidth
        val visibleLeft = viewportScrollX.toFloat()
        val visibleRight = visibleLeft + viewportWidth
        if (viewportWidth > 0 && (safeX - halfWidth < visibleLeft || right + trailingSpace > visibleRight)) return null
        canvas.drawText(value, safeX, baseline, textPaint)
        return right
    }

    /**
     * 顶部时间轴以六小时为基础刻度；当前连续高亮列额外显示其具体时刻并随焦点放大。
     * 紧邻的常规刻度暂避让，防止 26dp 列距内两个时间标签彼此挤压。
     */
    private fun drawTimeLabel(canvas: Canvas, index: Int, baseline: Float, emphasis: Float) {
        val regularTick = HourlyForecastDetailPolicy.shouldShowTimeLabel(index)
        val highlightedIndex = indexAtContent(selectionContentX)
        val isHighlighted = index == highlightedIndex
        if (!regularTick && !isHighlighted) return
        if (regularTick && !isHighlighted && kotlin.math.abs(index - highlightedIndex) <= 1) return
        // 连续焦点位于两列之间时只让最近的一列承载时间文字，避免两份“明日 xx时”
        // 同时放大后重叠；跨过中点时两侧字号权重相同，切换不会产生尺寸跳变。
        val focus = if (isHighlighted) emphasis.coerceAtLeast(.5f) else 0f
        val label = HourlyForecastDetailPolicy.timeAxisLabel(points[index].time)
        textPaint.style = Paint.Style.FILL
        textPaint.pathEffect = null
        textPaint.textSize = sp(9.5f * (1f + .36f * focus))
        textPaint.typeface = if (focus >= .48f) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        textPaint.color = ColorUtils.blendARGB(
            colorForIndex(palette.secondary, index),
            colorForIndex(palette.primary, index),
            focus
        )
        val labelWidth = textPaint.measureText(label)
        val isFirst = index == 0
        val isLast = index == points.lastIndex
        val drawX: Float
        val labelLeft: Float
        val labelRight: Float
        when {
            isFirst -> {
                textPaint.textAlign = Paint.Align.LEFT
                drawX = 0f
                labelLeft = 0f
                labelRight = labelWidth
            }
            isLast -> {
                textPaint.textAlign = Paint.Align.RIGHT
                drawX = width.toFloat()
                labelLeft = width - labelWidth
                labelRight = width.toFloat()
            }
            else -> {
                textPaint.textAlign = Paint.Align.CENTER
                drawX = xAt(index)
                labelLeft = drawX - labelWidth / 2f
                labelRight = drawX + labelWidth / 2f
            }
        }
        // HorizontalScrollView 会裁剪内容，但这里先跳过“半个字”的标签，避免滚动边界
        // 留下被截断的时间数字。
        val visibleLeft = viewportScrollX.toFloat()
        val visibleRight = visibleLeft + viewportWidth
        if (viewportWidth > 0 && (labelLeft < visibleLeft || labelRight > visibleRight)) return
        canvas.drawText(label, drawX, baseline, textPaint)
    }

    private fun drawSelectedPoint(
        canvas: Canvas,
        point: Point?,
        @ColorInt color: Int,
        historical: Boolean = false
    ) {
        point ?: return
        val displayColor = if (historical) historicalColor(color) else color
        ChartSelectionMarker.draw(
            canvas, point.x, point.y, displayColor,
            WeatherSettings.isDarkTheme(context), resources.displayMetrics.density
        )
    }

    private fun pointAtSelection(positions: List<Point?>): Point? {
        val raw = ((selectionContentX - edgeInsetPx) / hourStepPx).coerceIn(0f, points.lastIndex.toFloat())
        val left = kotlin.math.floor(raw).toInt()
        val right = (left + 1).coerceAtMost(points.lastIndex)
        val fraction = raw - left
        val from = positions[left] ?: return positions[right]
        val to = positions[right] ?: return from
        val curveFraction = ForecastCurveInterpolator.easingAtContentFraction(fraction)
        return Point(selectionContentX, from.y + (to.y - from.y) * curveFraction)
    }

    private fun positions(
        values: List<Double?>,
        graphTop: Float,
        graphBottom: Float
    ): List<Point?> {
        return values.mapIndexed { index, value ->
            value?.takeIf(Double::isFinite)?.let {
                Point(
                    xAt(index),
                    HourlyForecastDetailPolicy.metricY(it, axis.start, axis.endInclusive, graphTop, graphBottom)
                )
            }
        }
    }

    private fun xAt(index: Int): Float = edgeInsetPx + hourStepPx * index.coerceIn(0, max(0, points.lastIndex))
    private fun historicalColor(@ColorInt color: Int): Int =
        ColorUtils.setAlphaComponent(color, (Color.alpha(color) * .48f).roundToInt())
    private fun colorForIndex(@ColorInt color: Int, index: Int): Int =
        if (points.getOrNull(index)?.isHistorical == true) historicalColor(color) else color
    private fun dp(value: Float): Float = value * resources.displayMetrics.density
    private fun sp(value: Float): Float = resources.weatherSp(value)
}
