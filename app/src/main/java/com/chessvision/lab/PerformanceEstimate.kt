package com.chessvision.lab

import kotlin.math.*

/** Provisional heuristic, not a validated rating model or account rating. */
internal data class PerformanceEstimate(val elo:Int,val accuracy:Int){
    companion object {
        fun loss(before:Int,after:Int):Int = (before.coerceIn(-1000,1000)-after.coerceIn(-1000,1000)).coerceIn(0,1000)
        fun of(losses:List<Int>):PerformanceEstimate? {
            if(losses.size<6)return null
            val bounded=losses.map{it.coerceIn(0,1000)}
            val mean=bounded.average()
            // Heuristic anchors: low loss => stronger performance; rounded to 100.
            // No population, time-control or account-rating calibration is claimed.
            val raw=2800.0-1050.0*ln(1.0+mean/20.0)
            val elo=((raw.coerceIn(300.0,2800.0)/100.0).roundToInt()*100)
            val accuracy=(100.0*bounded.map{exp(-it/180.0)}.average()).roundToInt()
            return PerformanceEstimate(elo,accuracy)
        }
    }
}
