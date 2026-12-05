package com.chessvision.lab
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.Move
import fr.axl_lvy.stockfish_multiplatform.StockfishEngine
import fr.axl_lvy.stockfish_multiplatform.Score

internal suspend fun selectHumanMove(e:StockfishEngine,fen:String,startFen:String,moves:List<String>,legal:List<Move>,check:Boolean,pick:OpeningChoice):String {
    val ucis=legal.map{it.toString().lowercase()}
    if(ucis.size==1)return ucis.single()
    val mate=legal.firstOrNull { m-> Board().apply{loadFromFen(fen);doMove(m)}.isMated }
    if(mate!=null)return mate.toString().lowercase()
    e.setOption("Threads","1");e.setOption("Hash","16");e.setOption("MultiPV","4")
    e.setPosition(fen=startFen,moves=moves)
    val result=e.search(nodes=60000L,moveTime=750L)
    val best=result.bestMove.takeIf{it in ucis}?:error("No legal result")
    val depth=result.info.filter{it.pv.firstOrNull()==best&&it.bound==null}.maxOfOrNull{it.depth?:0}
    if(depth==null||depth==0)return best
    val info=result.info.filter{it.depth==depth&&it.bound==null&&it.pv.firstOrNull() in ucis}
    if(info.any{it.score is Score.Mate})return best
    val ranked=info.mapNotNull{line->
        (line.score as? Score.Cp)?.let{Line(line.pv.first(),it.centipawns)}
    }.distinctBy{it.move}
    val chosen=pick.choose(best,ranked,moves.size+1,check,ucis.mapNotNull {u->motif(fen,u)?.let{u to it}}.toMap())
    return if(chosen!=best && legal.firstOrNull{it.toString().equals(chosen,true)}?.let{candidate->
        val after=Board().apply{loadFromFen(fen);doMove(candidate)}
        val replyFen=after.fen
        after.legalMoves().any{r->Board().apply{loadFromFen(replyFen);doMove(r)}.isMated}
    }==true)best else chosen
}
private val center=setOf("d4","e4","d5","e5")
private val knights=setOf("b1","g1","b8","g8")
private val bishops=setOf("c1","f1","c8","f8")
private fun motif(fen:String,uci:String):Profile? {
        val field=fen.substringBefore(' ').split('/')
        val pieces=HashMap<String,Char>()
        field.forEachIndexed{r,t->var f=0;t.forEach{c->
            if(c.isDigit()) f+=c.digitToInt()
            else {pieces[('a'+f).toString()+(8-r)]=c;f++}
        }}
        val from=uci.substring(0,2);val to=uci.substring(2,4)
        return when(pieces[from]?.lowercaseChar()){
            'p'->if(to in center || (from in center && from[0]!=to[0]))Profile.CENTER else null
            'n'->if(from in knights)Profile.DEVELOPMENT else null
            'b'->if(from in bishops)Profile.DEVELOPMENT else null
            'k'->if(kotlin.math.abs(from[0]-to[0])==2)Profile.DEVELOPMENT else null
            else->null
        }
    }
