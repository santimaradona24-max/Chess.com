package com.chessvision.lab

import kotlin.math.roundToInt

/**
 * Summarizes measured centipawn loss. This is deliberately not called Elo:
 * a reliable rating requires calibration against rated human games and time controls.
 */
internal data class PerformanceEstimate(
    val averageLossCp: Int,
    val excellent: Int,
    val good: Int,
    val inaccuracy: Int,
    val mistake: Int,
    val blunder: Int
) {
    val totalMoves: Int
        get() = excellent + good + inaccuracy + mistake + blunder

    val errors: Int
        get() = inaccuracy + mistake + blunder

    companion object {
        const val MIN_MOVES = 8

        fun loss(before: Int, after: Int): Int =
            (before.coerceIn(-1000, 1000) - after.coerceIn(-1000, 1000)).coerceIn(0, 1000)

        fun of(losses: List<Int>): PerformanceEstimate? {
            if (losses.size < MIN_MOVES) return null
            val bounded = losses.map { it.coerceIn(0, 1000) }
            return PerformanceEstimate(
                averageLossCp = bounded.average().roundToInt(),
                excellent = bounded.count { it <= 25 },
                good = bounded.count { it in 26..50 },
                inaccuracy = bounded.count { it in 51..100 },
                mistake = bounded.count { it in 101..200 },
                blunder = bounded.count { it > 200 }
            )
        }
    }
}
