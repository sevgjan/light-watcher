package io.github.sevgjan.watcher

import io.github.sevgjan.watcher.engine.Ticker
import org.junit.Assert.assertEquals
import org.junit.Test

class TickerTest {
    @Test
    fun spacesTicksOut() {
        var t = 1000L
        val ticker = Ticker(minGapMs = 20) { t }
        val played = listOf(0L, 5L, 19L, 20L, 45L, 50L, 64L, 90L).map { t = 1000L + it; ticker.due() }
        assertEquals(listOf(true, false, false, true, true, false, false, true), played)
    }

    @Test
    fun firstStepAlwaysTicks() {
        assertEquals(true, Ticker(minGapMs = 20) { 0L }.due())
    }
}
