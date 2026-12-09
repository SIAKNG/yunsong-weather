package com.example.weatherapp

import org.junit.Assert.*
import org.junit.Test

class ReleaseIdentityTest {
    @Test fun userApiIsIdentifiedInVersionNotLauncherBrand() {
        assertEquals("1.7-userapi",BuildConfig.VERSION_NAME)
        assertEquals(15,BuildConfig.VERSION_CODE)
        assertEquals("com.example.weatherapp.userapi",BuildConfig.APPLICATION_ID)
    }
}
