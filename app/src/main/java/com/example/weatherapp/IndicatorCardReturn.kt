package com.example.weatherapp

/** Hold one card steady on return. It can animate again after genuinely leaving view. */
internal class IndicatorCardReturn {
    private var openedCard: Int? = null
    private var seenOnReturn = false

    fun opened(card: Int) {
        openedCard = card
        seenOnReturn = false
    }

    fun suppressEntry(card: Int, visible: Boolean): Boolean {
        if (openedCard != card) return false
        if (visible) seenOnReturn = true
        else if (seenOnReturn) openedCard = null
        return true
    }
}
