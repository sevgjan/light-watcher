package io.github.sevgjan.watcher

import io.github.sevgjan.watcher.engine.DensityStep
import io.github.sevgjan.watcher.engine.densityStep
import io.github.sevgjan.watcher.engine.parseSizes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AutoDensityTest {
    private val sizes = mapOf("bank.teb" to 300, "bank.rzb" to 330)

    @Test
    fun appliesTheAppsSizeWhenItComesToTheFront() {
        assertEquals(DensityStep.Use(300), densityStep("bank.teb", sizes, applied = null))
        assertNull(densityStep("bank.teb", sizes, applied = 300))
    }

    @Test
    fun switchesStraightFromOneChosenAppToAnother() {
        assertEquals(DensityStep.Use(330), densityStep("bank.rzb", sizes, applied = 300))
    }

    @Test
    fun restoresOnlyWhatItChanged() {
        assertEquals(DensityStep.Restore, densityStep("other.app", sizes, applied = 300))
        assertEquals(DensityStep.Restore, densityStep(null, sizes, applied = 330))
        assertNull(densityStep("other.app", sizes, applied = null))
        assertNull(densityStep(null, emptyMap(), applied = null))
    }

    @Test
    fun readsSavedSizes() {
        assertEquals(mapOf("a.b" to 300, "c.d" to 270), parseSizes(setOf("a.b=300", "c.d=270", "broken", "e.f=")))
    }
}
