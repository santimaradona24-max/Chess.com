package com.chessvision.lab

import org.junit.Assert.*
import org.junit.Test

class OpeningChoiceTest {
    private val ranked=listOf(Line("g1f3",14),Line("e2e4",10))
    @Test fun usesOnlyOneChoiceAndResetsByGame(){
        val p=OpeningChoice(Profile.CENTER)
        val motifs=mapOf("g1f3" to Profile.DEVELOPMENT,"e2e4" to Profile.CENTER)
        assertEquals("e2e4",p.choose("g1f3",ranked,5,false,motifs))
        assertEquals("g1f3",p.choose("g1f3",ranked,7,false,motifs))
        assertEquals("e2e4",OpeningChoice(Profile.CENTER).choose("g1f3",ranked,5,false,motifs))
    }
    @Test fun preservesBestWhenUrgentOrUnclear(){
        val p=OpeningChoice(Profile.CENTER)
        val motifs=mapOf("e2e4" to Profile.CENTER)
        assertEquals("g1f3",p.choose("g1f3",ranked,5,true,motifs))
        assertEquals("g1f3",p.choose("g1f3",ranked,17,false,motifs))
        assertEquals("g1f3",p.choose("g1f3",listOf(Line("g1f3",44),Line("e2e4",10)),5,false,motifs))
        assertFalse(p.spent)
    }
}
