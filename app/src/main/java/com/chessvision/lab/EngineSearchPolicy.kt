package com.chessvision.lab

/**
 * Bounded mobile search budget.
 *
 * Legal-move count is a cheap branching-factor proxy, not a tactical detector.
 * Stockfish still chooses moves by evaluation; checks are not blindly preferred.
 */
internal object EngineSearchPolicy {
    fun moveTimeMs(legalMoveCount: Int): Int = when {
        legalMoveCount <= 3 -> 1_200
        legalMoveCount <= 8 -> 1_800
        legalMoveCount <= 18 -> 2_400
        else -> 3_200
    }
}
