package com.chessvision.lab
internal object HybridPolicy {
    const val historySize=8
    const val width=96
    const val logitsSize=4352
    private const val pieces="PNBRQKpnbrqk"
    private const val promotions="qrbn"
    fun encode(history:List<String>):FloatArray {
        require(history.isNotEmpty())
        val recent=history.takeLast(historySize)
        val result=FloatArray(64*width)
        for(h in 0 until historySize){
            val parts=recent[(h-historySize+recent.size).coerceAtLeast(0)].split(' ')
            val black=parts[1]=="b";val ranks=parts.first().split('/');require(ranks.size==8)
            ranks.forEachIndexed{row,rank ->
                var f=0
                for(p in rank){
                    if(p in '1'..'8')f+=p-'0'
                    else {
                        val pc=pieces.indexOf(p);require(pc>=0 && f<8)
                        val sq=(if(black)row else 7-row)*8+f
                        result[sq*width+h*12+(if(black)(pc+6)%12 else pc)]=1f;f++
                    }
                }
                require(f==8)
            }
        }
        return result
    }
    fun index(uci:String,black:Boolean):Int {
        require(uci.length in 4..5)
        val f=uci[0]-'a';val r0=uci[1]-'1';val tf=uci[2]-'a';val tr0=uci[3]-'1'
        require(listOf(f,r0,tf,tr0).all{it in 0..7})
        val r=if(black)7-r0 else r0;val tr=if(black)7-tr0 else tr0
        if(uci.length==4)return (r*8+f)*64+tr*8+tf
        val p=promotions.indexOf(uci[4]);require(p>=0&&r==6&&tr==7)
        return 4096+f*32+tf*4+p
    }
    fun accept(reference:Int,proposed:Int):Boolean =
        if(reference>=99000 || proposed<=-99000)proposed>=reference else proposed>=reference-35
}
