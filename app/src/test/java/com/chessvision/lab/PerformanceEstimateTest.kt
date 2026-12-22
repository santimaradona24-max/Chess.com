package com.chessvision.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class PerformanceEstimateTest {
    @Test
    fun requiresEightMeasuredMoves() {
        assertNull(PerformanceEstimate.of(List(7) { 0 }))
        assertNotNull(PerformanceEstimate.of(List(8) { 0 }))
    }

    @Test
    fun classifiesCentipawnLossIntoTransparentBands() {
        val result = PerformanceEstimate.of(listOf(0, 10, 25, 26, 50, 51, 100, 101, 200, 201))
        assertEquals(3, result?.excellent)
        assertEquals(2, result?.good)
        assertEquals(2, result?.inaccuracy)
        assertEquals(2, result?.mistake)
        assertEquals(1, result?.blunder)
        assertEquals(5, result?.errors)
        assertEquals(10, result?.totalMoves)
    }

    @Test
    fun computesAverageLossAndErrorCount() {
        val result = PerformanceEstimate.of(listOf(10, 20, 30, 40, 60, 80, 120, 240))
        assertEquals(75, result?.averageLossCp)
        assertEquals(4, result?.errors)
    }

    @Test
    fun perspectiveAndBounds() {
        assertEquals(80, PerformanceEstimate.loss(100, 20))
        assertEquals(0, PerformanceEstimate.loss(20, 100))
        assertEquals(1000, PerformanceEstimate.loss(10000, -10000))
    }
}
