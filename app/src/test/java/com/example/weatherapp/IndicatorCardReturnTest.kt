package com.example.weatherapp

import org.junit.Assert.*
import org.junit.Test

class IndicatorCardReturnTest {
    @Test fun onlyOpeningCardIsHeldUntilItLeavesViewAfterReturn() {
        val policy = IndicatorCardReturn()
        policy.opened(1)
        assertTrue(policy.suppressEntry(1, false)) // The transition may temporarily hide the source.
        assertTrue(policy.suppressEntry(1, true))
        assertFalse(policy.suppressEntry(2, true))
        assertTrue(policy.suppressEntry(1, true))
        assertTrue(policy.suppressEntry(1, false))
        assertFalse(policy.suppressEntry(1, true))
    }
}
