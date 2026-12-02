package com.chessvision.lab
import org.junit.Assert.*
import org.junit.Test
class HybridPolicyTest {
    @Test fun colorMirroringAndPromotion() {
        assertEquals(12*64+28,HybridPolicy.index("e7e5",true))
        assertEquals(4103,HybridPolicy.index("a2b1n",true))
        assertEquals(4100,HybridPolicy.index("a7b8q",false))
    }
    @Test fun guardNeverThrowsAwayForcedMate() {
        assertFalse(HybridPolicy.accept(99998,99997))
        assertFalse(HybridPolicy.accept(90,54))
        assertTrue(HybridPolicy.accept(90,55))
        assertFalse(HybridPolicy.accept(3,-99999))
    }
    @Test fun encodesPaddedHistoryInMaiaOrder(){
        val a="4k3/8/8/8/8/8/4P3/4K3 w - - 0 1"
        val b="4k3/8/8/4p3/8/8/8/4K3 b - - 0 1"
        val enc=HybridPolicy.encode(listOf(a,b))
        assertEquals(6144,enc.size)
        assertEquals(1f,enc[12*96+72],0f)
        assertEquals(1f,enc[28*96+84],0f)
        assertEquals(24f,enc.sum(),0f)
    }
}
