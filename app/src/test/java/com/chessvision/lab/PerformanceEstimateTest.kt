package com.chessvision.lab
import org.junit.Assert.*
import org.junit.Test
class PerformanceEstimateTest {
 @Test fun minimumSample(){assertNull(PerformanceEstimate.of(List(5){0}));assertNotNull(PerformanceEstimate.of(List(6){0}))}
 @Test fun monotonic(){assertTrue(PerformanceEstimate.of(List(8){20})!!.elo>PerformanceEstimate.of(List(8){100})!!.elo)}
 @Test fun perspectiveAndBounds(){assertEquals(80,PerformanceEstimate.loss(100,20));assertEquals(0,PerformanceEstimate.loss(20,100));assertEquals(1000,PerformanceEstimate.loss(10000,-10000))}
 @Test fun range(){val p=PerformanceEstimate.of(List(10){1000})!!;assertTrue(p.elo in 300..2800);assertTrue(p.accuracy in 0..100)}
}
