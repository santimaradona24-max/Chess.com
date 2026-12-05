package com.chessvision.lab

import kotlin.math.abs
internal enum class Profile(val display:String) { CENTER("Iniciativa central"), DEVELOPMENT("Desarrollo") }
internal data class Line(val move:String,val cp:Int)
internal class OpeningChoice(private val profile:Profile, initiallySpent:Boolean=false) {
    var spent=initiallySpent
        private set
    fun choose(best:String,lines:List<Line>,ply:Int,inCheck:Boolean,motifs:Map<String,Profile>):String {
        if(spent || ply>16 || inCheck || motifs[best]==profile)return best
        val main=lines.firstOrNull{it.move==best}?:return best
        if(abs(main.cp)>100)return best
        val other=lines.firstOrNull{
            motifs[it.move]==profile && abs(it.cp)<=100 && main.cp-it.cp in 0..16
        }?:return best
        spent=true
        return other.move
    }
}
