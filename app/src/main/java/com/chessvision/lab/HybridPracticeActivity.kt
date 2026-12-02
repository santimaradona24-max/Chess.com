package com.chessvision.lab

import android.app.Activity
import android.app.AlertDialog
import android.graphics.*
import android.os.*
import android.util.Log
import android.view.*
import android.widget.*
import com.caverock.androidsvg.SVG
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import fr.axl_lvy.stockfish_multiplatform.Score
import fr.axl_lvy.stockfish_multiplatform.StockfishEngine
import fr.axl_lvy.stockfish_multiplatform.getStockfish
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.security.MessageDigest

class HybridPracticeActivity:Activity() {
    private var board=Board()
    private val history=mutableListOf(board.fen)
    private var selected:Square?=null
    private var last:Move?=null
    private var human=Side.WHITE
    private var generation=0L
    private var thinking=false
    private var ready=false
    private var active=false
    private var notice:String?=null
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val guarded=Mutex()
    private var model:MaiaRuntime?=null
    private lateinit var boardView:PracticeBoard
    private lateinit var status:TextView
    private lateinit var white:Button
    private lateinit var black:Button
    private val ink=0xff151a15.toInt()
    private val paper=0xfff5efdd.toInt()
    private val brass=0xffdfc88b.toInt()
    private val artwork=HashMap<Char,Picture>()

    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        if(Build.VERSION.SDK_INT>=30)window.setDecorFitsSystemWindows(false)
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),dp(16),dp(18),dp(22));setBackgroundColor(ink)}
        val scroll=ScrollView(this).apply{
            isFillViewport=true;setBackgroundColor(ink);addView(root,ViewGroup.LayoutParams(-1,-2))
            setOnApplyWindowInsetsListener{v,p->
                if(Build.VERSION.SDK_INT>=30){
                    val bars=p.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    v.setPadding(bars.left,bars.top,bars.right,bars.bottom)
                };p
            }
        }
        root.addView(button("‹  Chess Vision Studio"){finish()})
        root.addView(label("Práctica híbrida",32f,paper).apply{typeface=Typeface.create("serif",Typeface.NORMAL)})
        root.addView(label("MAIA + STOCKFISH   /   SIN CONEXIÓN",10f,brass).apply{letterSpacing=.12f})
        val sides=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;setBaselineAligned(false)}
        white=button("Jugar con blancas"){restart(Side.WHITE)}
        black=button("Jugar con negras"){restart(Side.BLACK)}
        sides.addView(white,LinearLayout.LayoutParams(0,-2,1f));sides.addView(black,LinearLayout.LayoutParams(0,-2,1f));root.addView(sides)
        status=label("",15f,paper).apply{minHeight=dp(50);gravity=Gravity.CENTER_VERTICAL};root.addView(status)
        for(ch in "KQRBNPkqrbnp"){
            val name=(if(ch.isUpperCase())"w" else "b")+ch.uppercaseChar()+".svg"
            runCatching{assets.open("pieces/"+name).use{artwork[ch]=SVG.getFromInputStream(it).renderToPicture()}}
        }
        boardView=PracticeBoard();root.addView(boardView,LinearLayout.LayoutParams(-1,-2))
        setContentView(scroll);scroll.requestApplyInsets();refresh()
        scope.launch{
            val load=withContext(Dispatchers.IO){
                runCatching{guarded.withLock{
                    val runtime=MaiaRuntime(provisionModel())
                    try {runtime.scores(history.toList(),listOf("e2e4"));model=runtime}
                    catch(t:Throwable){runtime.close();throw t}
                }}
            }
            ready=load.isSuccess
            load.exceptionOrNull()?.let{Log.e("ChessStudio","Modelo local no disponible",it);notice="No pude preparar Maia. Esta instalación no está completa."}
            refresh()
        }
    }
    private fun File.digest():String {
        val sha=MessageDigest.getInstance("SHA-256")
        inputStream().use{stream->val b=ByteArray(65536);while(true){val n=stream.read(b);if(n<0)break;sha.update(b,0,n)}}
        return sha.digest().joinToString(""){"%02x".format(it)}
    }
    private fun provisionModel():File {
        val name="maia3-5m.onnx"
        val sha=assets.open("$name.sha256").bufferedReader().use{it.readText()}.trim()
        require(sha.matches(Regex("[a-f0-9]{64}")))
        val target=File(filesDir,name)
        if(target.isFile&&target.digest()==sha)return target
        val scratch=File(filesDir,"$name.pending")
        try {
            assets.open(name).use{src->scratch.outputStream().use{src.copyTo(it)}}
            require(scratch.digest()==sha);check(scratch.renameTo(target));return target
        } finally {scratch.delete()}
    }
    private fun dp(v:Int)=(resources.displayMetrics.density*v+.5f).toInt()
    private fun label(s:String,size:Float,color:Int)=TextView(this).apply{text=s;textSize=size;setTextColor(color)}
    private fun button(s:String,act:()->Unit)=Button(this).apply{
        text=s;isAllCaps=false;minimumHeight=dp(48);setTextColor(paper)
        backgroundTintList=android.content.res.ColorStateList.valueOf(0xff343e2f.toInt());setOnClickListener{act()}
    }
    private fun refresh(){
        white.isEnabled=ready&&!thinking;black.isEnabled=ready&&!thinking
        status.text=notice?:when{
            !ready->"Preparando el motor local…"
            thinking->"El rival está pensando…"
            !active->"Elegí blancas o negras para empezar."
            board.isMated->if(board.sideToMove==human)"Jaque mate. Ganó el rival." else "Jaque mate. Ganaste."
            board.isDraw->"Tablas."
            board.sideToMove==human->"Tu turno"+(last?.let{" · "+it.toString().lowercase()}?:".")
            else->"Turno del rival."
        }
        boardView.invalidate()
    }
    private fun restart(side:Side){
        if(!ready||thinking)return
        generation++;human=side;board=Board();history.clear();history.add(board.fen)
        active=true;selected=null;last=null;notice=null;refresh();play()
    }
    private fun play(){
        if(!ready||!active||thinking||board.sideToMove==human||board.isDraw||board.isMated)return
        val epoch=generation
        val snapshots=history.toList();val fen=snapshots.last()
        val legal=board.legalMoves()
        val ucis=legal.map{it.toString().lowercase()}
        val mates=legal.filter { move -> Board().apply{loadFromFen(fen);doMove(move)}.isMated }.map{it.toString().lowercase()}
        thinking=true;refresh()
        scope.launch{
            val result=withContext(Dispatchers.IO){
                runCatching{guarded.withLock{
                    if(ucis.size==1)return@withLock ucis.single()
                    val e=getStockfish();e.setOption("Threads","1");e.setOption("Hash","32");e.setOption("MultiPV","1")
                    e.setPosition(fen=fen)
                    val ref=e.search(moveTime=650L)
                    val sf=ref.bestMove.orEmpty().takeIf{it in ucis}?:error("Stockfish no dio jugada legal")
                    val policy=requireNotNull(model).scores(snapshots,ucis)
                    fun rank(move:String)=policy[move]?.takeIf(Float::isFinite)?:Float.NEGATIVE_INFINITY
                    if(mates.isNotEmpty())return@withLock mates.maxBy(::rank)
                    if(ref.info.lastOrNull{it.score!=null}?.score is Score.Mate)return@withLock sf
                    val maia=ucis.maxBy(::rank)
                    if(maia==sf)return@withLock sf
                    val s=evaluate(e,fen,sf)?:return@withLock sf
                    val m=evaluate(e,fen,maia)?:return@withLock sf
                    if(HybridPolicy.accept(s,m))maia else sf
                }}
            }
            if(epoch!=generation||isFinishing)return@launch
            thinking=false
            val move=legal.firstOrNull{it.toString().equals(result.getOrNull(),true)}
            if(move==null){result.exceptionOrNull()?.let{Log.e("ChessStudio","Error del motor híbrido",it)}
                notice="No pude calcular una jugada. Podés reiniciar la partida."
            } else applyMove(move)
            refresh()
        }
    }
    private suspend fun evaluate(e:StockfishEngine,fen:String,move:String):Int? {
        e.setPosition(fen=fen,moves=listOf(move))
        return when(val s=e.search(nodes=12000L,moveTime=375L).info.lastOrNull{it.score!=null}?.score){
            is Score.Cp-> -s.centipawns
            is Score.Mate->if(s.moves>0)-100000+s.moves+1 else 100000+s.moves-1
            null->null
        }
    }
    private fun applyMove(move:Move){
        if(board.doMove(move)){last=move;history.add(board.fen);if(history.size>HybridPolicy.historySize)history.removeAt(0)}
        selected=null
    }
    private fun tap(sq:Square){
        if(!active||thinking||board.sideToMove!=human||board.isMated||board.isDraw)return
        val legal=board.legalMoves();val moves=legal.filter{it.from==selected&&it.to==sq}
        if(moves.size>1){
            val names=moves.map{when(it.toString().last()){'q'->"Dama";'r'->"Torre";'b'->"Alfil";else->"Caballo"}}
            AlertDialog.Builder(this).setTitle("Promover peón").setItems(names.toTypedArray()){_,i->applyMove(moves[i]);refresh();play()}.show()
        } else if(moves.size==1){applyMove(moves.single());refresh();play()}
        else {selected=sq.takeIf{from->legal.any{it.from==from}};refresh()}
    }
    private inner class PracticeBoard:View(this@HybridPracticeActivity){
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        init{contentDescription="Tablero de práctica local";isClickable=true}
        override fun onMeasure(w:Int,h:Int){val edge=MeasureSpec.getSize(w);setMeasuredDimension(edge,edge)}
        private fun sq(c:Int,r:Int):Square {
            val f=if(human==Side.WHITE)c else 7-c;val rank=if(human==Side.WHITE)8-r else r+1
            return Square.valueOf(('A'+f).toString()+rank)
        }
        override fun onDraw(canvas:Canvas){
            val gutter=dp(11).toFloat();val x0=gutter+dp(1);val y0=dp(1).toFloat()
            val cell=(minOf(width,height)-gutter-dp(2))/8;if(cell<=0)return
            paint.color=brass;canvas.drawRect(x0-dp(1),0f,x0+cell*8+dp(1),y0+cell*8+dp(1),paint)
            val pcs=HashMap<Square,Char>()
            board.fen.substringBefore(" ").split('/').forEachIndexed{r,t->
                var f=0;t.forEach{c->if(c.isDigit())f+=c.digitToInt() else{pcs[Square.valueOf(('A'+f).toString()+(8-r))]=c;f++}}
            }
            val possible=selected?.let{from->board.legalMoves().filter{it.from==from}.map{it.to}.toSet()}?:emptySet()
            for(r in 0..7)for(c in 0..7){
                val at=sq(c,r);val x=x0+c*cell;val y=y0+r*cell
                paint.color=when{at==selected->0xffd8b767.toInt();at==last?.from||at==last?.to->0xffaab55b.toInt();(r+c)%2==0->0xfff1e6c6.toInt();else->0xff617d43.toInt()}
                canvas.drawRect(x,y,x+cell,y+cell,paint)
                artwork[pcs[at]]?.let{canvas.drawPicture(it,RectF(x,y,x+cell,y+cell))}
                if(at in possible){paint.color=0xaa314b43.toInt();canvas.drawCircle(x+cell/2,y+cell/2,cell*.10f,paint)}
            }
            paint.color=brass;paint.textSize=dp(9).toFloat();paint.textAlign=Paint.Align.CENTER
            for(i in 0..7){
                canvas.drawText(sq(0,i).name.last().toString(),gutter*.43f,y0+(i+.5f)*cell+paint.textSize*.3f,paint)
                canvas.drawText(sq(i,7).name.first().lowercase(),x0+(i+.5f)*cell,y0+cell*8+gutter*.8f,paint)
            }
        }
        override fun onTouchEvent(e:MotionEvent):Boolean{
            if(e.actionMasked==MotionEvent.ACTION_UP){
                val gutter=dp(11);val cell=(minOf(width,height)-gutter-dp(2))/8f
                val x=e.x-gutter-dp(1);val y=e.y-dp(1)
                if(cell>0&&x>=0&&y>=0&&x<cell*8&&y<cell*8)tap(sq((x/cell).toInt(),(y/cell).toInt()))
                performClick()
            }
            return true
        }
        override fun performClick():Boolean{super.performClick();return true}
    }
    override fun onDestroy(){
        generation++;scope.cancel()
        CoroutineScope(Dispatchers.IO).launch{guarded.withLock{runCatching{model?.close()};model=null}}
        super.onDestroy()
    }
}
