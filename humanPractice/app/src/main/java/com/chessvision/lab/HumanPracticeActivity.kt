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
import android.graphics.drawable.GradientDrawable
import android.text.InputType

class HumanPracticeActivity:Activity() {
    private var board=Board()
    private val uciHistory=mutableListOf<String>()
    private var initial=board.fen
    private var profile=Profile.CENTER
    private var planner=OpeningChoice(profile)
    private var draft:PracticeGameDraft?=null
    private var finished=false
    private lateinit var historySync: PracticeHistorySync
    private lateinit var historyStatus: TextView
    private lateinit var profileToggle:Button
    private lateinit var resign:Button
    private var selected:Square?=null
    private var last:Move?=null
    private var human=Side.WHITE
    private var generation=0L
    private var thinking=false
    private var ready=false
    private var active=false
    private var notice:String?=null
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private lateinit var boardView:PracticeBoard
    private lateinit var status:TextView
    private lateinit var white:Button
    private lateinit var black:Button
    private val ink=0xff111526.toInt()
    private val paper=0xfff8eddb.toInt()
    private val brass=0xffe5a382.toInt()
    private val artwork=HashMap<Char,Picture>()

    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        historySync=PracticeHistorySync(applicationContext,BuildConfig.HISTORY_PUBLISHABLE_KEY)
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
        root.addView(label("SALA ÍNDIGO   /   01",11f,brass).apply{letterSpacing=.20f})
        root.addView(label("Human",40f,paper).apply{typeface=Typeface.create("serif",Typeface.BOLD)})
        root.addView(label("Rival de práctica · motor local",15f,paper))
        profileToggle=button("Perfil: "+profile.display){
            if(!thinking && (!active || finished)){
                profile=if(profile==Profile.CENTER) Profile.DEVELOPMENT else Profile.CENTER
                refresh()
            }
        }
        root.addView(profileToggle)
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
        resign=button("Rendirse"){
            if(active&&!finished&&!thinking && uciHistory.isNotEmpty()){
                AlertDialog.Builder(this).setTitle("¿Dar por terminada la partida?")
                    .setNegativeButton("Seguir",null)
                    .setPositiveButton("Rendirse"){_,_->end(if(human==Side.WHITE)"0-1" else "1-0","resignation");refresh()}.show()
            }
        }
        root.addView(resign)
        root.addView(button("Cuenta e historial"){account()})
        historyStatus=label("",13f,brass).apply{setPadding(0,dp(4),0,dp(9))}
        root.addView(historyStatus)
        setContentView(scroll);scroll.requestApplyInsets()
        historyStatus.text=if(historySync.signedIn())"Historial privado activo" else "Iniciá sesión para guardar partidas online."
        refresh()
        scope.launch{
            val load=withContext(Dispatchers.IO){runCatching{
                guarded.withLock{ getStockfish().setOption("Threads","1") }
            }}
            ready=load.isSuccess
            load.exceptionOrNull()?.let{ Log.e("HumanPractice","Engine failed",it);notice="No pude preparar el motor local." }
            refresh()
        }
    }
    private fun account(){
        if(historySync.signedIn()){
            AlertDialog.Builder(this).setTitle("Historial privado activo")
                .setMessage("Las partidas que terminás con conexión se guardan automáticamente.")
                .setNeutralButton("Cerrar sesión"){_,_->historySync.signOut(::historyUpdate)}
                .setPositiveButton("Aceptar",null).show()
            return
        }
        if(BuildConfig.HISTORY_PUBLISHABLE_KEY.isBlank()){
            historyStatus.text="El historial no está configurado en esta instalación."
            return
        }
        val fields=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),dp(8))}
        val email=EditText(this).apply{hint="Correo";inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS}
        val password=EditText(this).apply{hint="Contraseña";inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD}
        fields.addView(email);fields.addView(password)
        val dialog=AlertDialog.Builder(this).setTitle("Conectar historial privado").setView(fields)
            .setNegativeButton("Cancelar",null).setNeutralButton("Crear cuenta",null).setPositiveButton("Ingresar",null).create()
        dialog.setOnShowListener {
            fun submit(create:Boolean){
                if(email.text.isNullOrBlank()||password.text.isNullOrBlank())return
                val e=email.text.toString().trim()
                val pw=password.text.toString()
                if(create && pw.length<8){password.error="Al menos 8 caracteres";return}
                historyStatus.text="Conectando la cuenta…"
                val result:(HistoryStatus)->Unit={s->
                    if(s==HistoryStatus.OFFLINE) historyStatus.text="Conectate a internet para iniciar sesión."
                    else historyUpdate(s)
                }
                if(create)historySync.signUp(e,pw,result) else historySync.signIn(e,pw,result)
                password.text.clear();dialog.dismiss()
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{submit(false)}
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{submit(true)}
        }
        dialog.show()
    }
    private fun historyUpdate(s:HistoryStatus){
        if(isDestroyed||isFinishing)return
        historyStatus.text=when(s){
            HistoryStatus.SIGNED_IN->"Historial privado activo"
            HistoryStatus.SIGNED_OUT->"Sesión cerrada. La práctica sigue disponible."
            HistoryStatus.SAVED->"Partida guardada en tu historial."
            HistoryStatus.QUEUED->"Guardado pendiente; se reintentará con conexión."
            HistoryStatus.OFFLINE->"Partida terminada sin conexión; no se subió."
            HistoryStatus.NEEDS_SIGN_IN->"Partida no guardada: iniciá sesión para activar el historial."
            HistoryStatus.CONFIRMATION_REQUIRED->"Confirmá tu correo y después ingresá desde acá."
            HistoryStatus.FAILED->"No se pudo conectar el historial. Revisá la cuenta o la conexión."
        }
    }
    private fun dp(v:Int)=(resources.displayMetrics.density*v+.5f).toInt()
    private fun label(s:String,size:Float,color:Int)=TextView(this).apply{text=s;textSize=size;setTextColor(color)}
    private fun button(s:String,act:()->Unit)=Button(this).apply{
        text=s;isAllCaps=false;minimumHeight=dp(48);setTextColor(paper)
        background=GradientDrawable().apply{setColor(0xff242d4c.toInt());cornerRadius=dp(9).toFloat();setStroke(dp(1),0xff4f5577.toInt())}
        setPadding(dp(9),dp(6),dp(9),dp(6))
        layoutParams=LinearLayout.LayoutParams(-1,-2).apply{setMargins(dp(2),dp(3),dp(2),dp(3))}
        setOnClickListener{act()}
    }
    private fun refresh(){
        white.isEnabled=ready&&!thinking;black.isEnabled=ready&&!thinking
        profileToggle.isEnabled=!thinking&&(!active||finished)
        profileToggle.text="Perfil: "+profile.display
        resign.isEnabled=active&&!finished&&!thinking&&uciHistory.isNotEmpty()
        status.text=notice?:when{
            !ready->"Preparando el motor local…"
            thinking->"Human está pensando…"
            !active->"Elegí blancas o negras para empezar."
            board.isMated->if(board.sideToMove==human)"Jaque mate. Ganó Human." else "Jaque mate. Ganaste."
            board.isDraw->"Tablas."
            board.sideToMove==human->"Tu turno"+(last?.let{" · "+it.toString().lowercase()}?:".")
            else->"Turno de Human."
        }
        boardView.invalidate()
    }
    private fun restart(side:Side){
        if(!ready||thinking)return
        if(active&&!finished&&uciHistory.isNotEmpty()){
            AlertDialog.Builder(this).setTitle("¿Empezar una partida nueva?")
                .setMessage("La anterior se guardará como rendición si hay conexión.")
                .setNegativeButton("Seguir",null)
                .setPositiveButton("Nueva partida"){_,_->end(if(human==Side.WHITE)"0-1" else "1-0","resignation");start(side)}.show()
        } else start(side)
    }
    private fun start(side:Side){
        generation++;human=side;board=Board();initial=board.fen;uciHistory.clear()
        draft=PracticeGameDraft(color=if(side==Side.WHITE)"white" else "black")
        planner=OpeningChoice(profile)
        active=true;finished=false;selected=null;last=null;notice=null;refresh();play()
    }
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
    private fun play(){
        if(!ready||!active||finished||thinking||board.sideToMove==human||board.isDraw||board.isMated)return
        val epoch=generation;val fen=board.fen;val moves=uciHistory.toList();val startFen=initial;val pick=planner
        val legal=board.legalMoves();val ucis=legal.map{it.toString().lowercase()}
        val check=board.isKingAttacked
        thinking=true;refresh()
        scope.launch {
            val result=withContext(Dispatchers.IO){runCatching{guarded.withLock{
                if(ucis.size==1)return@withLock ucis.single()
                val mate=legal.firstOrNull { m-> Board().apply{loadFromFen(fen);doMove(m)}.isMated }
                if(mate!=null)return@withLock mate.toString().lowercase()
                val e=getStockfish()
                e.setOption("Threads","1");e.setOption("Hash","16");e.setOption("MultiPV","4")
                e.setPosition(fen=startFen,moves=moves)
                val result=e.search(nodes=60000L,moveTime=750L)
                val best=result.bestMove.takeIf{it in ucis}?:error("No legal result")
                val depth=result.info.filter{it.pv.firstOrNull()==best&&it.bound==null}.maxOfOrNull{it.depth?:0}
                if(depth==null||depth==0)return@withLock best
                val info=result.info.filter{it.depth==depth&&it.bound==null&&it.pv.firstOrNull() in ucis}
                if(info.any{it.score is Score.Mate})return@withLock best
                val ranked=info.mapNotNull{line->
                    (line.score as? Score.Cp)?.let{Line(line.pv.first(),it.centipawns)}
                }.distinctBy{it.move}
                val chosen=pick.choose(best,ranked,moves.size+1,check,ucis.mapNotNull {u->motif(fen,u)?.let{u to it}}.toMap())
                if(chosen!=best && legal.firstOrNull{it.toString().equals(chosen,true)}?.let{candidate->
                    val after=Board().apply{loadFromFen(fen);doMove(candidate)}
                    val replyFen=after.fen
                    after.legalMoves().any{r->Board().apply{loadFromFen(replyFen);doMove(r)}.isMated}
                }==true)best else chosen
            }}}
            if(epoch!=generation||isFinishing)return@launch
            thinking=false
            val move=legal.firstOrNull{it.toString().equals(result.getOrNull(),true)}
            if(move==null){
                result.exceptionOrNull()?.let{Log.e("HumanPractice","Engine failed",it)}
                notice="No pude calcular una jugada. Podés reiniciar la partida."
            } else applyMove(move)
            refresh()
        }
    }
    private fun applyMove(move:Move){
        val before=board.fen
        val actor=if(board.sideToMove==human)"human" else "hybrid"
        if(board.doMove(move)){
            val uci=move.toString().lowercase()
            last=move;uciHistory.add(uci)
            draft?.record(uci,before,actor,reason=if(actor=="hybrid")"human-practice" else null)
            if(board.isMated)end(if(board.sideToMove==Side.WHITE)"0-1" else "1-0","checkmate")
            else if(board.isDraw)end("1/2-1/2","draw")
        }
        selected=null
    }
    private fun end(result:String,reason:String){
        if(finished)return
        finished=true
        if(reason=="resignation")notice="Partida terminada por rendición."
        draft?.finish(result,reason)?.let{ historySync.enqueueIfConnected(it,"Human Android 0.1 / "+profile.display,::historyUpdate) }
    }
    private fun tap(sq:Square){
        if(!active||finished||thinking||board.sideToMove!=human||board.isMated||board.isDraw)return
        val legal=board.legalMoves();val moves=legal.filter{it.from==selected&&it.to==sq}
        if(moves.size>1){
            val names=moves.map{when(it.toString().last()){'q'->"Dama";'r'->"Torre";'b'->"Alfil";else->"Caballo"}}
            AlertDialog.Builder(this).setTitle("Promover peón").setItems(names.toTypedArray()){_,i->applyMove(moves[i]);refresh();play()}.show()
        } else if(moves.size==1){applyMove(moves.single());refresh();play()}
        else {selected=sq.takeIf{from->legal.any{it.from==from}};refresh()}
    }
    private inner class PracticeBoard:View(this@HumanPracticeActivity){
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
                paint.color=when{at==selected->0xffedab87.toInt();at==last?.from||at==last?.to->0xffad93c6.toInt();(r+c)%2==0->0xffece0d5.toInt();else->0xff5a597d.toInt()}
                canvas.drawRect(x,y,x+cell,y+cell,paint)
                artwork[pcs[at]]?.let{canvas.drawPicture(it,RectF(x,y,x+cell,y+cell))}
                if(at in possible){paint.color=0xbb452452.toInt();canvas.drawCircle(x+cell/2,y+cell/2,cell*.10f,paint)}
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
    companion object {
        private val guarded=Mutex()
        private val center=setOf("d4","e4","d5","e5")
        private val knights=setOf("b1","g1","b8","g8")
        private val bishops=setOf("c1","f1","c8","f8")
    }
    override fun onDestroy(){
        generation++;scope.cancel();historySync.close()
        super.onDestroy()
    }
}
