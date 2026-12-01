package com.chessvision.lab

import com.github.bhlangonijr.chesslib.Board
import org.junit.Test
import org.junit.Assert.*

class ManualBoardRulesTest {
    private fun Board.applyUci(uci:String) {
        val move=legalMoves().first{it.toString().lowercase()==uci}
        assertTrue(doMove(move))
    }
    @Test fun initialAndUndo(){
        val b=Board();val start=b.fen
        assertEquals(20,b.legalMoves().size)
        assertFalse(b.legalMoves().any{it.toString()=="e2e5"})
        b.applyUci("e2e4");b.applyUci("e7e5")
        b.undoMove();b.undoMove();assertEquals(start,b.fen)
    }
    @Test fun allFourPromotionsBothColors(){
        for(p in "qrbn"){
            val w=Board();w.loadFromFen("7k/P7/8/8/8/8/8/7K w - - 0 1")
            assertEquals(4,w.legalMoves().count{it.toString().startsWith("a7a8")})
            val before=w.fen;w.applyUci("a7a8"+p);assertTrue(w.fen.startsWith(p.uppercase()+"6k"))
            w.undoMove();assertEquals(before,w.fen)
            val b=Board();b.loadFromFen("7k/8/8/8/8/8/p7/7K b - - 0 1")
            b.applyUci("a2a1"+p);assertTrue(b.fen.substringBefore(" ").endsWith(p+"6K"))
        }
    }
    @Test fun castleAndEnPassant(){
        val b=Board();b.loadFromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        b.applyUci("e1g1");assertTrue(b.fen.substringBefore(" ").endsWith("R4RK1"))
        b.applyUci("e8c8");assertTrue(b.fen.startsWith("2kr3r/"))
        b.loadFromFen("7k/8/8/3pP3/8/8/8/7K w - d6 0 2")
        val old=b.fen;b.applyUci("e5d6");assertTrue(b.fen.startsWith("7k/8/3P4/8/"))
        b.undoMove();assertEquals(old,b.fen)
    }
    @Test fun checkmateAndReplay(){
        val b=Board();val moves=listOf("f2f3","e7e5","g2g4","d8h4")
        moves.forEach{b.applyUci(it)};assertTrue(b.isMated);assertTrue(b.legalMoves().isEmpty())
        val copy=Board();moves.forEach{copy.applyUci(it)};assertEquals(b.fen,copy.fen)
    }
}
