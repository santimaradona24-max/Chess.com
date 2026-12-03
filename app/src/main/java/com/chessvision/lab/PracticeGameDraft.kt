package com.chessvision.lab

import java.util.UUID

internal data class PracticeTurn(
    val uci:String, val position:String, val actor:String, val maia:String?,
    val stockfish:String?, val reason:String?
)

internal data class FinishedPractice(
    val id:String, val color:String, val result:String, val endReason:String, val moves:List<PracticeTurn>
)

internal class PracticeGameDraft(
    private val id:String=UUID.randomUUID().toString(),
    private val color:String
) {
    private val moves=mutableListOf<PracticeTurn>()
    private var finished=false

    init { require(color=="white" || color=="black") }

    fun record(uci:String, position:String, actor:String, maia:String?=null, stockfish:String?=null, reason:String?=null) {
        check(!finished)
        require(uciPattern.matches(uci) && position.isNotBlank() && (actor=="human" || actor=="hybrid"))
        require(maia==null || uciPattern.matches(maia))
        require(stockfish==null || uciPattern.matches(stockfish))
        moves.add(PracticeTurn(uci,position,actor,maia,stockfish,reason))
    }

    fun finish(result:String, reason:String):FinishedPractice? {
        if (finished || moves.isEmpty()) return null
        require(
            (result=="1/2-1/2" && reason=="draw") ||
            ((result=="1-0" || result=="0-1") && (reason=="checkmate" || reason=="resignation"))
        )
        finished=true
        return FinishedPractice(id,color,result,reason,moves.toList())
    }

    companion object { private val uciPattern=Regex("[a-h][1-8][a-h][1-8][qrbn]?") }
}
