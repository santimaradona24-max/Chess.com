package com.chessvision.lab

import org.junit.Assert.assertEquals
import org.junit.Test

class EngineSearchPolicyTest {
    @Test
    fun assignsShortBudgetToForcedPositions() {
        assertEquals(1_200, EngineSearchPolicy.moveTimeMs(1))
        assertEquals(1_200, EngineSearchPolicy.moveTimeMs(3))
    }

    @Test
    fun scalesBudgetWithBranchingFactor() {
        assertEquals(1_800, EngineSearchPolicy.moveTimeMs(4))
        assertEquals(2_400, EngineSearchPolicy.moveTimeMs(9))
        assertEquals(3_200, EngineSearchPolicy.moveTimeMs(19))
    }

    @Test
    fun handlesEmptyAndVeryLargeMoveCounts() {
        assertEquals(1_200, EngineSearchPolicy.moveTimeMs(0))
        assertEquals(3_200, EngineSearchPolicy.moveTimeMs(200))
    }
}
