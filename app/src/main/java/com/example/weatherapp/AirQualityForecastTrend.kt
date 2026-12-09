package com.example.weatherapp

internal object AirQualityForecastTrend {
    private const val HOUR = 3_600_000L

    fun describe(points: List<AirQualityPoint>, now: Long): String {
        val forward = points.asSequence()
            .filter { it.timeMillis > now && it.timeMillis <= now + 24 * HOUR }
            .mapNotNull { point -> point.aqi?.takeIf { it.isFinite() && it >= 0.0 }?.let { point.timeMillis to it } }
            .distinctBy { it.first }
            .sortedBy { it.first }
            .toList()
        if (forward.size < 4 || forward.last().first - forward.first().first < 3 * HOUR) {
            return "未来空气质量趋势暂缺"
        }
        val values = forward.map { it.second }
        val window = (values.size / 4).coerceAtLeast(2)
        val early = values.take(window).average()
        val late = values.takeLast(window).average()
        val change = late - early
        val threshold = maxOf(8.0, early * .12)
        val description = when {
            change <= -threshold -> if (late >= 101) "整体好转，后段空气仍偏差" else "整体好转"
            change >= threshold -> if (late >= 101) "整体转差，后段空气偏差" else "整体略有转差"
            values.max() - values.min() >= maxOf(25.0, early * .35) -> "时段间有波动，留意污染较重的时段"
            late >= 101 -> "变化不大，空气仍偏差"
            else -> "整体平稳"
        }
        return "未来空气质量：$description"
    }
}
