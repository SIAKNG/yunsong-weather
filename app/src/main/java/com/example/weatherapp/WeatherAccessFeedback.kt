package com.example.weatherapp

import android.content.Context

object WeatherAccessFeedback {
    const val MISSING_API = "尚未配置天气 API，请先填写个人接口"
    const val LOCATION_NEEDED = "刷新失败，请授予定位权限"
    const val SAVED_LOCATION_UNAVAILABLE = "暂未获取上次定位地址的天气，请稍后重试"
    fun needsApi(context: Context): Boolean = false // Open-Meteo is available without personal credentials.
    // Missing local configuration is not a network or remote authorization error.
    fun refreshResult(
        missingApi: Boolean, success: Boolean, deniedLocation: Boolean = false, hasSavedLocation: Boolean = false
    ): String = when {
        missingApi -> MISSING_API
        success -> "刷新成功"
        deniedLocation && hasSavedLocation -> SAVED_LOCATION_UNAVAILABLE
        deniedLocation -> LOCATION_NEEDED
        else -> "刷新失败，请检查网络或天气源状态"
    }
}
