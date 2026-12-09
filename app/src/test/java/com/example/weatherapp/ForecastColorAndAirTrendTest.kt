package com.example.weatherapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ForecastColorAndAirTrendTest {
    @Test fun temperatureColorsHaveFixedCelsiusStopsAndBlendBetweenThem() {
        assertEquals(0xFF4DA7F5.toInt(), ForecastTemperatureColors.color(-5.0))
        assertEquals(0xFF4DA7F5.toInt(), ForecastTemperatureColors.color(0.0))
        assertEquals(0xFF50C66A.toInt(), ForecastTemperatureColors.color(10.0))
        assertEquals(0xFFF5D44B.toInt(), ForecastTemperatureColors.color(20.0))
        assertEquals(0xFFFF963E.toInt(), ForecastTemperatureColors.color(30.0))
        assertEquals(0xFFEC544D.toInt(), ForecastTemperatureColors.color(35.0))
        assertEquals(0xFFEC544D.toInt(), ForecastTemperatureColors.color(40.0))
        assertEquals(0xFFA3CD5B.toInt(), ForecastTemperatureColors.color(15.0))
    }

    @Test fun futureAirQualityDescribesImprovementStabilityAndWorsening() {
        assertTrue(trend(130.0, 112.0, 85.0, 58.0).contains("好转"))
        assertTrue(trend(32.0, 34.0, 33.0, 34.0).contains("平稳"))
        assertTrue(trend(60.0, 66.0, 132.0, 155.0).contains("转差"))
        assertTrue(trend(130.0, 138.0, 130.0, 132.0).contains("仍偏差"))
    }

    @Test fun missingForecastAndIsolatedReadingsDoNotClaimATrend() {
        assertTrue(trend(20.0, Double.NaN, 32.0).contains("暂缺"))
        assertTrue(AirQualityForecastTrend.describe(listOf(AirQualityPoint(2000L, 12.0)), 3000L).contains("暂缺"))
    }

    private fun trend(vararg values: Double): String = AirQualityForecastTrend.describe(values.mapIndexed { index, value ->
        AirQualityPoint((index + 1) * 3_600_000L, value)
    }, 0L)
}
