package com.example.weatherapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import java.io.Serializable
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 生活指数展示模型；和风数据保留原始名称、文字分类和建议文本。 */
data class LifeAdviceItem(
    val key: String,
    val title: String,
    val level: String,
    val detail: String
) : Serializable

object LifeAdviceFactory {
    fun fromQWeather(items: List<QLifeIndex>): List<LifeAdviceItem> = items.map {
        LifeAdviceItem(
            key = "q${it.type}",
            title = it.name,
            // `level` 是和风用于排序的数值等级。界面只需要分类文字（如“较好”），
            // 不再拼接“· 3”之类数字，同时原始建议文本仍完整保留在 detail。
            level = it.category,
            detail = it.text
        )
    }

    /** 彩云日生活指数直接保留原始等级和建议；键与和风同语义项一致，便于主源优先合并。 */
    fun fromCaiyun(index: DailyLifeIndex?): List<LifeAdviceItem> {
        fun first(
            items: List<DailyLifeIndexItem>?, key: String, title: String
        ): LifeAdviceItem? = items?.firstOrNull()?.let {
            LifeAdviceItem(key, title, it.index.orEmpty(), it.desc.orEmpty())
        }
        return listOfNotNull(
            first(index?.ultraviolet, "q5", "紫外线"),
            first(index?.comfort, "q8", "舒适度"),
            first(index?.carWashing, "q2", "洗车"),
            first(index?.coldRisk, "q9", "感冒"),
            first(index?.dressing, "q3", "穿衣")
        )
    }

    /** 保留彩云已有类别，再以和风扩展其余所有指数。 */
    fun mergePrimaryCaiyun(caiyun: List<LifeAdviceItem>, qweather: List<LifeAdviceItem>): List<LifeAdviceItem> {
        val primary = caiyun.associateBy { it.key }
        return primary.values.toList() + qweather.filterNot { primary.containsKey(it.key) }
    }
    fun create(
        temperature: Double?, uvText: String?, humidity: Double?, windKmh: Double?,
        visibilityKm: Double?, precipitationMm: Double?
    ): List<LifeAdviceItem> {
        val temp = temperature ?: 20.0
        val uv = uvText?.toDoubleOrNull() ?: 0.0
        val wet = humidity ?: 55.0
        val wind = windKmh ?: 0.0
        val visibility = visibilityKm ?: 10.0
        val rain = precipitationMm ?: 0.0
        fun item(key: String, title: String, level: String, detail: String) = LifeAdviceItem(key, title, level, detail)
        return listOf(
            item("dress", "穿衣", when { temp >= 28 -> "清凉"; temp >= 20 -> "轻薄"; temp >= 12 -> "外套"; else -> "保暖" }, when { temp >= 34 -> "炎热轻薄透气"; temp >= 28 -> "短袖保持透气"; temp >= 20 -> "轻装出行舒适"; temp >= 12 -> "早晚备件外套"; temp <= 5 -> "厚衣注意保暖"; else -> "注意添衣保暖" }),
            item("sun", "防晒", when { uv >= 8 -> "很强"; uv >= 5 -> "较强"; uv >= 3 -> "中等"; else -> "较弱" }, when { uv >= 8 -> "烈日避免久晒"; uv >= 5 -> "及时补涂防晒"; uv >= 3 -> "遮阳做好防护"; else -> "外出轻度防晒" }),
            item("cold", "感冒", when { temp <= 8 || wind >= 28 -> "易发"; temp <= 16 -> "注意"; else -> "较低" }, when { temp <= 8 -> "注意防寒保暖"; wind >= 28 -> "风大谨防受凉"; temp <= 16 -> "早晚适当添衣"; else -> "保持室内通风" }),
            item("wash", "洗车", when { rain >= 0.1 || wet >= 88 -> "不宜"; wet >= 75 -> "一般"; else -> "适宜" }, when { rain >= 2 -> "雨势明显暂缓"; rain >= 0.1 -> "可能有雨暂缓"; wet >= 88 -> "潮湿天气观望"; wet >= 75 -> "稍后再洗更好"; else -> "适合安排洗车" }),
            item("sport", "运动", when { rain >= 0.1 || wind >= 35 -> "不宜"; temp >= 32 || temp <= 4 -> "注意"; else -> "适宜" }, when { rain >= 0.1 -> "雨天改做室内"; wind >= 35 -> "强风减少户外"; temp >= 32 -> "高温避免暴晒"; temp <= 4 -> "寒冷减少户外"; else -> "适合适量运动" }),
            item("traffic", "交通", when { visibility < 1 || rain >= 8 -> "谨慎"; visibility < 5 || rain >= 0.1 -> "注意"; else -> "顺畅" }, when { visibility < 1 -> "减速保持车距"; visibility < 5 -> "开启灯光慢行"; rain >= 8 -> "暴雨尽量绕行"; rain >= 0.1 -> "路面湿滑慢行"; else -> "路况整体顺畅" }),
            item("fish", "钓鱼", when { rain >= 2 || wind >= 28 -> "不适宜"; wind >= 18 -> "一般"; else -> "适宜" }, when { rain >= 2 -> "雨天不宜垂钓"; wind >= 28 -> "风大注意安全"; wind >= 18 -> "风起垂钓一般"; else -> "适合休闲垂钓" }),
            item("allergy", "过敏", when { wind >= 25 && wet < 60 -> "易过敏"; wind >= 14 -> "注意"; else -> "较低" }, when { wind >= 25 && wet < 60 -> "减少接触花粉"; wind >= 14 -> "敏感人群留意"; wet < 35 -> "干燥注意保湿"; else -> "外出注意清洁" }),
            item("mold", "霉变", when { wet >= 86 -> "易霉变"; wet >= 72 -> "注意"; else -> "较低" }, when { wet >= 86 -> "及时做好除湿"; wet >= 72 -> "保持通风干燥"; rain >= 0.1 -> "潮湿留意霉变"; else -> "环境较为干爽" })
        )
    }

    /** 二级页将当前指标最相关的生活建议置于前排，剩余项目保持稳定顺序。 */
    fun forMetric(items: List<LifeAdviceItem>, kind: MetricKind): List<LifeAdviceItem> =
        prioritize(items, when (kind) {
            MetricKind.UV -> listOf("q5", "q16", "q12", "q3")
            MetricKind.FEELS_LIKE -> listOf("q8", "q3", "q1", "q9")
            MetricKind.WIND -> listOf("q15", "q1", "q4", "q6")
            MetricKind.PRESSURE -> listOf("q8", "q9", "q1", "q15")
            MetricKind.VISIBILITY -> listOf("q15", "q6", "q1", "q7")
            MetricKind.HUMIDITY -> listOf("q14", "q2", "q8", "q13")
        })

    fun forAirQuality(items: List<LifeAdviceItem>): List<LifeAdviceItem> =
        prioritize(items, listOf("q10", "q1", "q7", "q15"))

    fun forSun(items: List<LifeAdviceItem>): List<LifeAdviceItem> =
        prioritize(items, listOf("q5", "q16", "q12", "q3"))

    private fun prioritize(items: List<LifeAdviceItem>, keys: List<String>): List<LifeAdviceItem> {
        val ordered = keys.mapNotNull { key -> items.firstOrNull { it.key == key } }
        return ordered + items.filterNot { item -> keys.contains(item.key) }
    }
}

/**
 * 生活指数的等级词本身携带风险语义。二级页让图标、图标底框和等级文字共用同一
 * 绿色 / 黄色 / 橙色 / 红色等级色；化妆、太阳镜、空调等没有明确风险等级的工具
 * 型指数才使用中性色，避免把单纯用品建议误表达成天气风险。
 */
internal object LifeAdviceStatusStyle {
    enum class Tone { POSITIVE, CAUTION, WARNING, RISK, COOL, INFO }
    enum class Grade { GREEN, YELLOW, ORANGE, RED, NEUTRAL }

    fun toneFor(level: String): Tone {
        val value = level.trim().replace(" ", "")
        if (value.isEmpty() || value == "暂无等级") return Tone.INFO
        return when {
            value.containsAny("不宜", "不适", "易发", "易过敏", "易霉变", "严重", "危险", "极强", "很强", "高风险") -> Tone.RISK
            value.containsAny("炎热", "酷热", "谨慎", "注意", "较强", "较高", "偏高", "一般", "中等", "中") -> Tone.WARNING
            value.containsAny("冷", "寒", "保暖", "凉") -> Tone.COOL
            value.containsAny("舒适", "适宜", "优", "良", "较好", "顺畅", "最弱", "较弱", "较低", "低", "清凉", "轻薄") -> Tone.POSITIVE
            value.containsAny("外套", "清爽", "平稳") -> Tone.CAUTION
            else -> Tone.INFO
        }
    }

    // 保留这一入口给历史调用方；实际显示以 gradeFor() 收敛为四级颜色。
    fun colorFor(level: String, dark: Boolean): Int = colorForGrade(gradeFor(level), dark)

    /** 具备明确好坏含义的等级只使用绿、黄、橙、红四级颜色。 */
    fun gradeFor(level: String): Grade {
        val value = level.trim().replace(" ", "")
        if (value.isEmpty() || value == "暂无等级") return Grade.NEUTRAL
        return when {
            value.containsAny("不宜", "不适", "易发", "易过敏", "易霉变", "严重", "危险", "极强", "很强", "高风险") -> Grade.RED
            value.containsAny("较差", "炎热", "酷热", "谨慎", "注意", "较强", "较高", "偏高") -> Grade.ORANGE
            value.containsAny("中等", "中", "一般", "外套", "清爽", "平稳", "冷", "寒", "保暖", "凉") -> Grade.YELLOW
            value.containsAny("舒适", "适宜", "优", "良", "较好", "顺畅", "最弱", "较弱", "较低", "低", "清凉", "轻薄", "少发") -> Grade.GREEN
            else -> Grade.YELLOW
        }
    }

    /**
     * 二级卡片用这一重载保证状态文字、图标线稿和图标底框取同一色彩。少数没有
     * 强提示含义的用品型指数保留中性提示色，避免“太阳镜”本身被误读为风险等级。
     */
    fun colorFor(item: LifeAdviceItem, dark: Boolean): Int =
        if (usesNeutralIndicatorColor(item)) neutralColor(dark) else colorFor(item.level, dark)

    fun usesNeutralIndicatorColor(item: LifeAdviceItem): Boolean =
        item.key in setOf("q11", "q12", "q13") ||
            item.title.containsAny("空调", "太阳镜", "化妆")

    private fun colorForGrade(grade: Grade, dark: Boolean): Int = when (grade) {
        // 使用 ARGB 常量而非 Color.rgb，保证等级映射也能在本地 JVM 单测中运行。
        Grade.GREEN -> if (dark) 0xFF64DA8F.toInt() else 0xFF18894E.toInt()
        Grade.YELLOW -> if (dark) 0xFFFFD266.toInt() else 0xFF9E6800.toInt()
        Grade.ORANGE -> if (dark) 0xFFFFAB70.toInt() else 0xFFC25212.toInt()
        Grade.RED -> if (dark) 0xFFFF7B7B.toInt() else 0xFFBE2D36.toInt()
        Grade.NEUTRAL -> neutralColor(dark)
    }

    private fun neutralColor(dark: Boolean): Int =
        if (dark) 0xFFB7CDEF.toInt() else 0xFF416591.toInt()

    private fun String.containsAny(vararg words: String): Boolean = words.any(::contains)
}

/** 主页卡片的 3×3 建议图标网格。 */
class LifeAdviceGridView @JvmOverloads constructor(
    context: android.content.Context,
    attrs: android.util.AttributeSet? = null
) : View(context, attrs) {
    private var items: List<LifeAdviceItem> = emptyList()
    private val advicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(188, 255, 255, 255)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val labelMetrics = Paint.FontMetrics()
    private val iconSize get() = dp(36f)
    private val titleGap get() = dp(1f)
    private val statusGap get() = dp(15f)
    private val verticalPadding get() = dp(3f)

    fun setAdvice(value: List<LifeAdviceItem>) { items = value.distinctBy { it.key }; requestLayout(); invalidate() }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val rows = ((items.size + 2) / 3).coerceAtLeast(1)
        advicePaint.textSize = resources.homeWeatherSp(11.5f)
        advicePaint.getFontMetrics(labelMetrics)
        val textHeight = labelMetrics.descent - labelMetrics.ascent
        val rowHeight = iconSize + titleGap + statusGap + 2f * (textHeight + verticalPadding)
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(ceil(rowHeight * rows).toInt(), heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (items.isEmpty()) return
        val col = width / 3f
        val row = height / ((items.size + 2) / 3).coerceAtLeast(1).toFloat()
        val textSize = resources.homeWeatherSp(11.5f)
        advicePaint.textSize = textSize
        advicePaint.getFontMetrics(labelMetrics)
        val textHeight = labelMetrics.descent - labelMetrics.ascent
        val textBlockHeight = 2f * textHeight + titleGap + statusGap
        val labelWidth = (col - dp(10f)).coerceAtLeast(1f)
        val iconDiameter = minOf(iconSize, labelWidth, row - textBlockHeight - 2f * verticalPadding)
        if (iconDiameter <= 0f) return
        val rowInset = (row - iconDiameter - textBlockHeight) / 2f

        fun drawLabel(label: String, x: Float, top: Float) {
            advicePaint.textSize = textSize
            val measured = advicePaint.measureText(label)
            if (measured > labelWidth) advicePaint.textSize = textSize * labelWidth / measured
            val scale = advicePaint.textSize / textSize
            val baseline = top + textHeight * (1f - scale) / 2f - labelMetrics.ascent * scale
            canvas.drawText(label, x, baseline, advicePaint)
        }
        items.forEachIndexed { index, item ->
            val cx = col * (index % 3 + .5f)
            val contentTop = row * (index / 3) + rowInset
            val titleTop = contentTop + iconDiameter + titleGap
            LifeAdviceIcon.draw(canvas, context, item.key, cx, contentTop + iconDiameter / 2f, iconDiameter / 2f)
            advicePaint.color = Color.WHITE
            drawLabel(item.title, cx, titleTop)

            advicePaint.color = Color.argb(188, 255, 255, 255)
            drawLabel(item.level, cx, titleTop + textHeight + statusGap)
        }
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density
}

/** Advice tiles expand with the system font and stack on narrow or large-text layouts. */
class LifeAdviceStripView @JvmOverloads constructor(
    context: android.content.Context,
    attrs: android.util.AttributeSet? = null
) : android.widget.LinearLayout(context, attrs) {
    fun setAdvice(value: List<LifeAdviceItem>, dark: Boolean) {
        removeAllViews()
        setPadding(dp(9), dp(8), dp(9), dp(8))
        val stacked = resources.configuration.fontScale > 1.3f || resources.configuration.screenWidthDp < 340
        orientation = if (stacked) VERTICAL else HORIZONTAL
        val free = WeatherSettings.dataSource(context) == "open_meteo"
        if (value.isEmpty()) {
            if (free) addView(label("当前不支持", 14f, androidx.core.content.ContextCompat.getColor(context, R.color.text_secondary)),
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            return
        }
        for (item in value.take(3)) {
            val status = item.level.ifBlank { if (free) "当前不支持" else item.title }
            val statusColor = LifeAdviceStatusStyle.colorFor(item, dark)
            val tile = android.widget.LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                setPadding(dp(4), dp(5), dp(4), dp(5))
            }
            val badge = LifeAdviceIconView(context).apply {
                adviceKey = item.key
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(statusColor, if (dark) 48 else 32))
                    cornerRadius = dp(10).toFloat()
                }
                foreground = WeatherFrostedBorderDrawable(resources.displayMetrics.density, 10f, dark)
            }
            tile.addView(badge, LayoutParams(dp(31), dp(31)))
            tile.addView(label(item.title, 10f, androidx.core.content.ContextCompat.getColor(context, R.color.text_primary)))
            tile.addView(label(status, 10.5f, statusColor))
            addView(tile, if (stacked) LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
                else LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun label(value: String, size: Float, color: Int) = android.widget.TextView(context).apply {
        text = value
        textSize = size
        setTextColor(color)
        gravity = android.view.Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(2), 0, 0)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
}

/** Original, layered artwork shared by the home card, advice list and detail strips. */
internal object LifeAdviceIcon {
    private val artwork = android.util.LruCache<Int, android.graphics.Bitmap>(18)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    @androidx.annotation.DrawableRes
    internal fun resource(key: String): Int = when (key) {
        "q1", "sport" -> R.drawable.advice_art_sport
        "q2", "wash" -> R.drawable.advice_art_wash
        "q3", "dress" -> R.drawable.advice_art_shirt
        "q4", "fish" -> R.drawable.advice_art_fish
        "q5", "sun" -> R.drawable.advice_art_sun
        "q6", "travel" -> R.drawable.advice_art_trip
        "q7", "allergy" -> R.drawable.advice_art_pollen
        "q8", "comfort" -> R.drawable.advice_art_comfort
        "q9", "cold" -> R.drawable.advice_art_cold
        "q10" -> R.drawable.advice_art_air
        "q11" -> R.drawable.advice_art_cooler
        "q12" -> R.drawable.advice_art_glasses
        "q13" -> R.drawable.advice_art_makeup
        "q14" -> R.drawable.advice_art_drying
        "q15", "traffic" -> R.drawable.advice_art_traffic
        "q16" -> R.drawable.advice_art_sunscreen
        "mold" -> R.drawable.advice_art_mold
        else -> R.drawable.advice_art_general
    }

    fun draw(canvas: Canvas, context: Context, key: String, cx: Float, cy: Float, radius: Float) {
        if (radius <= 0f) return
        val id = resource(key)
        val image = artwork.get(id) ?: android.graphics.BitmapFactory.decodeResource(context.resources, id)
            ?.also { artwork.put(id, it) } ?: return
        canvas.drawBitmap(image, null, android.graphics.RectF(cx - radius, cy - radius, cx + radius, cy + radius), paint)
    }
}

class LifeAdviceIconView @JvmOverloads constructor(
    context: Context,
    attrs: android.util.AttributeSet? = null
) : View(context, attrs) {
    var adviceKey: String = ""
        set(value) { field = value; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        LifeAdviceIcon.draw(
            canvas, context, adviceKey, width / 2f, height / 2f,
            kotlin.math.min(width, height) * .42f
        )
    }
}
