package com.example.weatherapp

import org.junit.Assert.*
import org.junit.Test

class HomeLocationFallbackTest {
    private val sample = HomeLocationFallback.defaultCity
    private val located = CityPage("广州", 113.264, 23.129, true, "广州")

    @Test fun aDeniedLocationUsesBeijingOnlyForTheDefaultPage() {
        assertEquals("北京市", sample.name)
        assertFalse(sample.isCurrentLocation)
        assertEquals(HomeLocationFallback.DEFAULT_NOTICE,
            HomeLocationFallback.addressNotice(sample, true, false, false))
        assertNull(HomeLocationFallback.addressNotice(located.copy(isCurrentLocation = false), false, false, false))
    }

    @Test fun aSavedFixAndAnUnavailableLiveFixHaveDifferentNotices() {
        assertEquals("未授予定位权限，使用上次定位地址",
            HomeLocationFallback.addressNotice(located, false, false, false))
        assertEquals("暂未获取当前位置，使用上次定位地址",
            HomeLocationFallback.addressNotice(located, false, true, true))
        assertNull(HomeLocationFallback.addressNotice(located, false, true, false))
    }

    @Test fun aCorruptStoredPositionCannotBecomeTheWeatherFallback() {
        assertTrue(HomeLocationFallback.hasCoordinates(located))
        assertFalse(HomeLocationFallback.hasCoordinates(located.copy(lat = Double.NaN)))
        assertFalse(HomeLocationFallback.hasCoordinates(located.copy(lng = 181.0)))
    }
}
