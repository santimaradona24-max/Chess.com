package com.chessvision.lab

import org.junit.Assert.*
import org.junit.Test

class PracticeGameDraftTest {
    @Test fun allTurnsArePreservedAndOnlyOneTerminalSnapshotIsReturned() {
        val draft=PracticeGameDraft("a", "white")
        val moves=listOf("e2e4","e7e5","g1f3","b8c6","f1b5","a7a6","b5a4","g8f6","e1g1","f8e7","f1e1","b7b5")
        moves.forEachIndexed { i, move ->
            draft.record(move, "fen-$i", if(i%2==0) "human" else "hybrid")
        }
        val finished=draft.finish("1-0", "resignation")!!
        assertEquals("a",finished.id)
        assertEquals(moves,finished.moves.map{it.uci})
        assertEquals("fen-0",finished.moves.first().position)
        assertEquals("hybrid",finished.moves.last().actor)
        assertNull(draft.finish("1-0","resignation"))
    }
    @Test fun emptyPracticeAndInvalidOutcomeAreNotRecorded() {
        val draft=PracticeGameDraft("b","black")
        assertNull(draft.finish("0-1","checkmate"))
        draft.record("e2e4","position","hybrid")
        assertThrows(IllegalArgumentException::class.java){draft.finish("1/2-1/2","checkmate")}
        assertNotNull(draft.finish("1/2-1/2","draw"))
    }
    @Test fun forcedMoveCanBeStoredWithoutFakeEngineCandidates() {
        val draft=PracticeGameDraft("c","white")
        draft.record("e7e8q","position","hybrid", reason="forced")
        val move=draft.finish("0-1","checkmate")!!.moves.single()
        assertEquals("e7e8q",move.uci)
        assertEquals("forced",move.reason)
        assertNull(move.maia)
        assertNull(move.stockfish)
    }
}
