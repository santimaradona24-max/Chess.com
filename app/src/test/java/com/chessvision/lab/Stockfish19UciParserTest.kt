package com.chessvision.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Stockfish19UciParserTest {
    @Test
    fun parsesCentipawnScoreAndDepth() {
        val parsed = Stockfish19UciParser.parseInfo("info depth 18 seldepth 27 multipv 1 score cp 42 nodes 123456 pv e2e4")
        assertEquals(18, parsed?.depth)
        assertEquals(42, parsed?.centipawns)
        assertNull(parsed?.mateIn)
        assertEquals(listOf("e2e4"), parsed?.pv)
    }

    @Test
    fun parsesMateScore() {
        val parsed = Stockfish19UciParser.parseInfo("info depth 31 score mate 3 nodes 456 pv h7h8q")
        assertEquals(31, parsed?.depth)
        assertEquals(3, parsed?.mateIn)
        assertNull(parsed?.centipawns)
        assertEquals(listOf("h7h8q"), parsed?.pv)
    }

    @Test
    fun rejectsInfoWithoutAnEvaluation() {
        assertNull(Stockfish19UciParser.parseInfo("info depth 12 nodes 5000 pv g1f3"))
        assertNull(Stockfish19UciParser.parseInfo("bestmove e2e4"))
    }
}
