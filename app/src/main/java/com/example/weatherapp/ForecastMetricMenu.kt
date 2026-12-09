package com.example.weatherapp

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.roundToInt

internal fun TextView.styleForecastMetricPicker() {
    val dp = resources.displayMetrics.density
    textSize = 12f
    gravity = Gravity.CENTER
    setTextColor(ContextCompat.getColor(context, R.color.text_primary))
    useCompactDetailCapsule()
    if (WeatherSettings.isDarkTheme(context)) {
        SettingsGlassStyle.decorate(this, radiusDp = DETAIL_CAPSULE_RADIUS_DP, action = true)
    } else {
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.WHITE, Color.rgb(245, 245, 245))
        ).apply {
            cornerRadius = DETAIL_CAPSULE_RADIUS_DP * dp
            setStroke(dp.roundToInt().coerceAtLeast(1), Color.WHITE)
        }
        elevation = 3f * dp
        outlineProvider = ViewOutlineProvider.BACKGROUND
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            outlineAmbientShadowColor = Color.argb(90, 48, 48, 48)
            outlineSpotShadowColor = Color.argb(62, 48, 48, 48)
        }
    }
}

internal fun TextView.bindForecastMetric(metric: DailyForecastMetric) {
    text = "${metric.title} ▾"
    contentDescription = "选择图表指标，当前为${metric.title}"
    val density = resources.displayMetrics.density
    val size = (14 * density).roundToInt()
    val icon = ContextCompat.getDrawable(context, metric.icon)?.mutate()?.apply {
        setTint(currentTextColor)
        setBounds(0, 0, size, size)
    }
    compoundDrawablePadding = (4 * density).roundToInt()
    setCompoundDrawablesRelative(icon, null, null, null)
}

internal fun showForecastMetricMenu(
    anchor: TextView,
    selectedMetric: DailyForecastMetric,
    rowTag: String,
    onDismissed: () -> Unit,
    onSelect: (DailyForecastMetric) -> Unit
): ForecastMetricMenu {
    return ForecastMetricMenu(anchor, selectedMetric, rowTag, onDismissed, onSelect).apply { open() }
}

/** The anchor keeps its layout slot while its material and label expand on the activity's own surface. */
internal class ForecastMetricMenu(
    private val anchor: TextView,
    selectedMetric: DailyForecastMetric,
    rowTag: String,
    private val onDismissed: () -> Unit,
    onSelect: (DailyForecastMetric) -> Unit
) {
    private val context = anchor.context
    private val density = context.resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).roundToInt()
    private val content = anchor.rootView.findViewById<FrameLayout>(android.R.id.content)
    private val backdrop = content.getChildAt(0)
    private val dark = WeatherSettings.isDarkTheme(context)
    private val primary = ContextCompat.getColor(context, R.color.text_primary)
    private val secondary = ContextCompat.getColor(context, R.color.text_secondary)
    private val chartGlassRadius = dp(14).toFloat()
    private val collapsed = Rect()
    private val expanded = Rect()
    private val current = Rect()
    private val anchorPosition = IntArray(2)
    private val contentPosition = IntArray(2)
    private val easing = PathInterpolator(.2f, .72f, .22f, 1f)
    private val capsule = (anchor.background.constantState?.newDrawable()?.mutate() as? GradientDrawable)
        ?: GradientDrawable().apply { setColor(ContextCompat.getColor(context, R.color.metric_detail_panel)) }
    private val capsuleEdge = if (dark) WeatherFrostedBorderDrawable(density, DETAIL_CAPSULE_RADIUS_DP, true) else null
    private val label = TextView(context).apply {
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, anchor.textSize)
        setTextColor(anchor.textColors)
        typeface = anchor.typeface
        letterSpacing = anchor.letterSpacing
        gravity = anchor.gravity
        includeFontPadding = anchor.includeFontPadding
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val options = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    internal val contentView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        isFocusable = true
        addView(options, FrameLayout.LayoutParams(-1, -2))
    }
    private val surface = object : FrameLayout(context) {
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            capsule.bounds = current
            capsule.cornerRadius = radius()
            capsule.draw(canvas)
            capsuleEdge?.let { edge ->
                edge.bounds = current
                edge.alpha = capsule.alpha
                edge.draw(canvas)
            }
        }
    }.apply {
        setWillNotDraw(false)
        addView(contentView, FrameLayout.LayoutParams(-1, -1))
        addView(label, FrameLayout.LayoutParams(-2, -2))
        isClickable = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(current, radius())
            }
        }
        clipToOutline = true
    }
    private val layer = object : FrameLayout(context) {
        override fun onInterceptTouchEvent(event: MotionEvent): Boolean =
            event.actionMasked == MotionEvent.ACTION_DOWN && (progress < 1f ||
                !current.contains(event.x.toInt() - surface.left, event.y.toInt() - surface.top))
    }.apply {
        clipChildren = false
        setOnClickListener { dismiss() }
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val back = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() { dismiss() }
    }
    private val layoutChange = View.OnLayoutChangeListener { _, left, top, right, bottom, oldL, oldT, oldR, oldB ->
        if (right - left != oldR - oldL || bottom - top != oldB - oldT) dismissImmediately()
    }
    private var priorBackdropAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
    private var animator: ValueAnimator? = null
    private var closing = false
    private var progress = 0f
    internal val morphBounds: Rect get() = Rect(current).apply {
        offset(expanded.left + contentPosition[0], expanded.top + contentPosition[1])
    }
    internal val width: Int get() = expanded.width()
    val isShowing: Boolean get() = layer.parent === content

    private val rowHeight = maxOf(dp(44), (context.resources.weatherSp(15f) * 1.4f).roundToInt() + dp(14))

    init {
        DailyForecastMetric.entries.forEach { item ->
            options.addView(TextView(context).apply {
                val selected = item == selectedMetric
                val ink = if (selected) primary else secondary
                text = item.title
                tag = rowTag + item.name
                textSize = 15f
                gravity = Gravity.CENTER_VERTICAL
                setPaddingRelative(dp(14), 0, dp(14), 0)
                setTextColor(ink)
                compoundDrawablePadding = dp(10)
                val icon = ContextCompat.getDrawable(context, item.icon)?.mutate()?.apply { setTint(ink) }
                setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, icon, null)
                if (selected) {
                    typeface = Typeface.DEFAULT_BOLD
                    background = GradientDrawable().apply {
                        setColor(ColorUtils.setAlphaComponent(primary, if (dark) 25 else 16))
                    cornerRadius = chartGlassRadius
                    }
                }
                isSelected = selected
                isFocusable = true
                setOnClickListener {
                    if (closing) return@setOnClickListener
                    onSelect(item)
                    dismiss()
                }
            }, LinearLayout.LayoutParams(-1, rowHeight))
        }
        DetailGlassSurface.install(contentView, chartGlassRadius, backdrop,
            popupMaterial = PopupGlassMaterial.CHART_MENU, capturePopupWindow = false)
        contentView.foreground = WeatherFrostedBorderDrawable(density, 14f, dark)
        contentView.elevation = 0f
        contentView.tag = "settings_glass_surface"
        label.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> positionLabel() }
    }

    fun open() {
        content.getLocationOnScreen(contentPosition)
        locateAnchor()
        val insets = ViewCompat.getRootWindowInsets(content)?.getInsets(WindowInsetsCompat.Type.systemBars())
        val safeTop = (insets?.top ?: 0) + dp(4)
        val safeBottom = content.height - (insets?.bottom ?: 0) - dp(4)
        val menuWidth = maxOf(anchor.width, minOf(dp(164), content.width - dp(16)))
        val menuHeight = minOf(rowHeight * DailyForecastMetric.entries.size, content.height / 2)
        val spaceBelow = safeBottom - collapsed.top
        val spaceAbove = collapsed.bottom - safeTop
        val opensDown = spaceBelow >= menuHeight || spaceBelow >= spaceAbove
        val height = minOf(menuHeight, if (opensDown) spaceBelow else spaceAbove).coerceAtLeast(anchor.height)
        val left = (if (collapsed.centerX() <= content.width / 2) collapsed.left else collapsed.right - menuWidth)
            .coerceIn(0, (content.width - menuWidth).coerceAtLeast(0))
        val top = if (opensDown) collapsed.top else collapsed.bottom - height
        expanded.set(left, top, left + menuWidth, top + height)
        updateLabel()
        layer.addView(surface, FrameLayout.LayoutParams(menuWidth, height).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            leftMargin = left
            topMargin = top
        })
        priorBackdropAccessibility = backdrop.importantForAccessibility
        backdrop.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        content.addView(layer, FrameLayout.LayoutParams(-1, -1))
        content.addOnLayoutChangeListener(layoutChange)
        anchor.findViewTreeOnBackPressedDispatcherOwner()?.onBackPressedDispatcher?.addCallback(back)
        anchor.alpha = 0f
        frame(0f)
        motion(1f, 325L) { contentView.requestFocus() }
    }

    private fun locateAnchor() {
        anchor.getLocationOnScreen(anchorPosition)
        val left = anchorPosition[0] - contentPosition[0]
        val top = anchorPosition[1] - contentPosition[1]
        collapsed.set(left, top, left + anchor.width, top + anchor.height)
    }

    private fun radius(): Float = lerp(collapsed.height() / 2f, chartGlassRadius, progress)

    private fun frame(amount: Float) {
        progress = amount
        locateAnchor()
        current.set(
            lerp(collapsed.left, expanded.left) - expanded.left,
            lerp(collapsed.top, expanded.top) - expanded.top,
            lerp(collapsed.right, expanded.right) - expanded.left,
            lerp(collapsed.bottom, expanded.bottom) - expanded.top
        )
        val reveal = ((amount - .20f) / .80f).coerceIn(0f, 1f)
        capsule.alpha = ((1f - reveal) * 255).roundToInt()
        contentView.alpha = reveal
        contentView.importantForAccessibility = if (amount == 1f) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        label.alpha = 1f - (amount / .47f).coerceIn(0f, 1f)
        positionLabel()
        surface.elevation = lerp(anchor.elevation, dp(9).toFloat(), amount)
        surface.invalidateOutline()
        surface.invalidate()
    }

    private fun positionLabel() {
        label.translationX = current.exactCenterX() - label.width / 2f
        label.translationY = current.exactCenterY() - label.height / 2f
    }

    private fun updateLabel() {
        label.text = anchor.text
        val original = anchor.compoundDrawablesRelative[0]
        val icon = original?.constantState?.newDrawable(anchor.resources)?.mutate()?.apply {
            setTint(anchor.currentTextColor)
            bounds = original.bounds
        }
        label.compoundDrawablePadding = anchor.compoundDrawablePadding
        label.setCompoundDrawablesRelative(icon, null, null, null)
    }

    private fun lerp(from: Int, to: Int): Int = lerp(from.toFloat(), to.toFloat(), progress).roundToInt()
    private fun lerp(from: Float, to: Float, amount: Float): Float = from + (to - from) * amount

    private fun motion(destination: Float, durationMs: Long, complete: () -> Unit) {
        animator?.removeAllListeners()
        animator?.cancel()
        animator = ValueAnimator.ofFloat(progress, destination).apply {
            duration = durationMs
            interpolator = easing
            addUpdateListener { frame(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    animator = null
                    complete()
                }
            })
            start()
        }
    }

    fun dismiss() {
        if (closing || !isShowing) return
        closing = true
        updateLabel()
        motion(0f, 269L, ::dismissImmediately)
    }

    fun dismissImmediately() {
        if (!isShowing) return
        animator?.removeAllListeners()
        animator?.cancel()
        animator = null
        anchor.alpha = 1f
        backdrop.importantForAccessibility = priorBackdropAccessibility
        back.remove()
        content.removeOnLayoutChangeListener(layoutChange)
        content.removeView(layer)
        onDismissed()
    }
}
