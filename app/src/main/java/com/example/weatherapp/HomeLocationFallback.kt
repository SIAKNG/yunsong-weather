package com.example.weatherapp

/** The default address is an in-memory weather page, never a saved device location. */
internal object HomeLocationFallback {
    val defaultCity = CityPage("北京市", 116.407, 39.904, isCurrentLocation = false)
    const val DEFAULT_NOTICE = "未授予定位权限，默认显示北京市。授权后可获取当前位置"
    private const val SAVED_NOTICE = "未授予定位权限，使用上次定位地址"
    private const val SAVED_UNAVAILABLE = "暂未获取当前位置，使用上次定位地址"
    private const val DEFAULT_UNAVAILABLE = "暂未获取当前位置，默认显示北京市"

    fun hasCoordinates(page: CityPage): Boolean =
        page.lat in -90.0..90.0 && page.lng in -180.0..180.0

    fun addressNotice(
        page: CityPage,
        isDefault: Boolean,
        hasPermission: Boolean,
        locationUnavailable: Boolean
    ): String? = when {
        isDefault && !hasPermission -> DEFAULT_NOTICE
        page.isCurrentLocation && !hasPermission -> SAVED_NOTICE
        isDefault && locationUnavailable -> DEFAULT_UNAVAILABLE
        page.isCurrentLocation && locationUnavailable -> SAVED_UNAVAILABLE
        else -> null
    }
}
