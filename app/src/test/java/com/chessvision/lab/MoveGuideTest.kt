package com.chessvision.lab

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MoveGuideTest {
    private fun event(state: String, fen: String = "A") = JSONObject().put("state", state).put("fen", fen)
    private fun choice(fen: String, uci: String) = event("analysis-ready", fen).put("bestMove", uci)
    @Test fun staleResultsAndTemporaryReads() {
        val guide = MoveGuide()
        guide.accept(event("position")); guide.accept(choice("A","e2e4"))
        assertEquals("e2 → e4", guide.label)
        guide.accept(event("position")); assertNotNull(guide.move)
        guide.accept(event("position","B")); guide.accept(choice("A","e2e4")); assertNull(guide.move)
        guide.accept(choice("B","g1f3")); guide.accept(event("waiting-player-turn")); assertNull(guide.move)
        guide.accept(choice("B","g1f3")); assertNull(guide.move)
    }
    @Test fun promotionAndTerminalStates() {
        assertEquals("a7 → a8 =C", GuideMove.parse("a7a8n")?.label)
        for (bad in listOf("(none)", "0000", "b4b4", "a1h9", "a7a8k")) assertNull(GuideMove.parse(bad))
        val g = MoveGuide()
        g.accept(event("position")); g.accept(choice("A","d1h5"))
        g.accept(event("game-over").put("terminal","stalemate")); assertNull(g.move); assertEquals("Ahogado",g.label)
    }
    @Test fun capturedAppInsetsAndBothOrientations() {
        val display = PixelArea(0,0,720,1640); val app = PixelArea(0,46,720,1586)
        val sample = event("position").put("imageWidth",360).put("imageHeight",770)
            .put("sourceWidth",720).put("sourceHeight",1540).put("orientation","white")
            .put("corners",JSONObject().put("x0",0).put("x1",360).put("y0",180).put("y1",540))
        val white = GuideBoard.from(sample)!!
        assertEquals(app, white.viewport(listOf(display,app)))
        assertNull(white.viewport(listOf(display)))
        assertNull(white.viewport(listOf(app, PixelArea(0,44,720,1584))))
        assertEquals(405f,white.point("e2",app).x,.1f); assertEquals(991f,white.point("e2",app).y,.1f)
        val black = GuideBoard.from(sample.put("orientation","black"))!!
        assertEquals(315f,black.point("e2",app).x,.1f); assertEquals(541f,black.point("e2",app).y,.1f)
        assertNull(GuideBoard.from(sample.put("orientation","unknown")))
    }
}
