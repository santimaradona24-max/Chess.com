package com.chessvision.lab

import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import fr.axl_lvy.stockfish_multiplatform.StockfishEngine
import fr.axl_lvy.stockfish_multiplatform.Score
import com.caverock.androidsvg.SVG
import org.json.JSONArray
import org.json.JSONObject
import fr.axl_lvy.stockfish_multiplatform.getStockfish
import kotlinx.coroutines.*
import kotlin.math.abs

class ManualActivity : Activity() {
    private var requested=false
    private var requestedSide:String?=null
    override fun onSaveInstanceState(out:Bundle){super.onSaveInstanceState(out);out.putBoolean("requested",requested);out.putString("side",requestedSide)}
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        requested=state?.getBoolean("requested")?:false;requestedSide=state?.getString("side")
        if(Build.VERSION.SDK_INT>=30) window.setDecorFitsSystemWindows(false)
        window.statusBarColor=ink;window.navigationBarColor=ink
        val page=LinearLayout(this).apply {orientation=LinearLayout.VERTICAL;setPadding(d(22),d(20),d(22),d(24));setBackgroundColor(ink)}
        val scroll=ScrollView(this).apply {
            isFillViewport=true;setBackgroundColor(ink);clipToPadding=false
            addView(page, ViewGroup.LayoutParams(-1,-2))
            setOnApplyWindowInsetsListener { v,insets ->
                if(Build.VERSION.SDK_INT>=30) {
                    val bars=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    v.setPadding(bars.left,bars.top,bars.right,bars.bottom)
                }
                insets
            }
        }
        fun gap(top:Int)=LinearLayout.LayoutParams(-1,-2).apply{topMargin=d(top)}
        val header=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
            addView(ImageView(this@ManualActivity).apply {
                setImageResource(R.drawable.human_icon);importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },LinearLayout.LayoutParams(d(44),d(44)))
            addView(copy("HUMAN SALA ÍNDIGO",11f,paper,"sans-serif-medium").apply{letterSpacing=.14f},
                LinearLayout.LayoutParams(0,-2,1f).apply{marginStart=d(11)})
            addView(copy("MOTOR LOCAL",9f,brass,"sans-serif-medium").apply{
                letterSpacing=.13f;setPadding(d(9),d(6),d(9),d(6));background=surface(0xff22263d.toInt(),0xff414560.toInt(),20)
            })
        }
        page.addView(header,gap(0))
        val hero=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL;setPadding(d(17),d(18),d(17),d(18))
            background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(0xff363a61.toInt(),0xff20243f.toInt())).apply {
                cornerRadius=d(22).toFloat();setStroke(d(1),0xff555982.toInt())
            }
            addView(copy("01   /   TABLERO MANUAL",10f,brass,"sans-serif-medium").apply{letterSpacing=.14f})
            addView(copy("Sala\nÍndigo",39f,paper,"serif").apply{
                setLineSpacing(0f,.91f);includeFontPadding=false
            },gap(12))
            addView(copy("Elegí tu lado o retomá tu última partida.",14f,muted),gap(11))
        }
        page.addView(hero,gap(23))
        page.addView(copy("NUEVA PARTIDA",10f,brass,"sans-serif-medium").apply{letterSpacing=.20f},gap(21))
        val stack=resources.configuration.fontScale>=1.35f || resources.configuration.screenWidthDp<340
        val sides=LinearLayout(this).apply{orientation=if(stack)LinearLayout.VERTICAL else LinearLayout.HORIZONTAL;setBaselineAligned(false)}
        val white=action("Blancas","♔",true){open("w")}.apply{minimumHeight=d(63)}
        val black=action("Negras","♚",false){open("b")}.apply{minimumHeight=d(63)}
        if(stack){sides.addView(white,gap(0));sides.addView(black,gap(7))}
        else {
            sides.addView(white,LinearLayout.LayoutParams(0,-2,1f).apply{marginEnd=d(5)})
            sides.addView(black,LinearLayout.LayoutParams(0,-2,1f).apply{marginStart=d(5)})
        }
        page.addView(sides,gap(8))
        page.addView(copy("SESIÓN",10f,brass,"sans-serif-medium").apply{letterSpacing=.20f},gap(19))
        page.addView(action("Continuar partida","↗",false){open(null)},gap(8))
        page.addView(action("Cerrar minitablero","×",false){stopService(Intent(this@ManualActivity,ManualBoardService::class.java))},gap(7))
        page.addView(action("Práctica Human","✦",false){startActivity(Intent(this@ManualActivity,HumanPracticeActivity::class.java))},gap(10))
        page.addView(copy("HUMAN   /   SALA ÍNDIGO",9f,muted,"sans-serif-medium").apply{letterSpacing=.15f},gap(19))
        setContentView(scroll);scroll.requestApplyInsets()
    }
    private val ink=0xff111526.toInt()
    private val paper=0xfff5efdd.toInt()
    private val muted=0xffc4c7df.toInt()
    private val brass=0xffe5a382.toInt()
    private fun d(v:Int)=(resources.displayMetrics.density*v+.5f).toInt()
    private fun copy(value:String,size:Float,color:Int,family:String="sans-serif")=TextView(this).apply{
        text=value;textSize=size;setTextColor(color);typeface=Typeface.create(family,Typeface.NORMAL)
    }
    private fun surface(fill:Int,line:Int,round:Int)=GradientDrawable().apply{
        setColor(fill);setStroke(d(1),line);cornerRadius=d(round).toFloat()
    }
    private fun action(title:String,symbol:String,primary:Boolean,run:()->Unit)=Button(this).apply{
        text="$symbol   $title";contentDescription=title;isAllCaps=false;minimumHeight=d(54)
        gravity=Gravity.START or Gravity.CENTER_VERTICAL;setPadding(d(12),d(8),d(9),d(8))
        textSize=14f;setTextColor(if(primary)ink else paper);typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
        backgroundTintList=null;stateListAnimator=null
        background=android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33e5a382),
            surface(if(primary)brass else 0xff252a48.toInt(),if(primary)brass else 0xff60658a.toInt(),15),null)
        setOnClickListener{run()}
    }
    private fun open(side:String?){
        requestedSide=side
        if(!Settings.canDrawOverlays(this)){
            requested=true
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+packageName)))
        } else launch()
    }
    override fun onResume(){super.onResume();if(requested){requested=false;if(Settings.canDrawOverlays(this))launch()}}
    private fun launch(){startForegroundService(Intent(this,ManualBoardService::class.java).apply { requestedSide?.let { putExtra("side",it) } });requestedSide=null;moveTaskToBack(true)}
}

class ManualBoardService : Service() {
    private lateinit var wm:WindowManager
    private lateinit var params:WindowManager.LayoutParams
    private var root:LinearLayout?=null
    private var boardView:MiniBoard?=null
    private var status:TextView?=null
    private var rivalRating:TextView?=null
    private var playerRating:TextView?=null
    private var toolbarPlay:View?=null
    private val artwork=HashMap<Char,Picture>()
    private var gameId=0L
    private var ratingJob:Job?=null
    private val reviewQueue=ArrayDeque<ReviewMove>()
    private val reviewed=mutableMapOf<Int,MoveQuality>()
    private val evalCache=object:LinkedHashMap<String,Int>(128,.75f,true){override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,Int>?):Boolean=size>128}
    private var analysisUnavailable=false
    private var strip:LinearLayout?=null
    private var board=Board()
    private var selected:Square?=null
    private var last:Move?=null
    private var promotions:List<Move> = emptyList()
    private var engineSide=Side.WHITE
    private var auto=false
    private var choosingSide=false
    private var colorChosen=false
    private var flipped=false
    private var collapsed=false
    private var epoch=0L
    private var busy=false
    private var error:String?=null
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
    private val engineLock=kotlinx.coroutines.sync.Mutex()
    private var engine:StockfishEngine?=null
    private var opening=OpeningChoice(Profile.CENTER)
    private var recordId=java.util.UUID.randomUUID().toString()
    private val history by lazy { PracticeHistorySync(applicationContext,BuildConfig.HISTORY_PUBLISHABLE_KEY) }
    private var sizeDp=184
    private val prefs by lazy { getSharedPreferences("manual_board",MODE_PRIVATE) }
    private val moves=mutableListOf<String>()
    private var initialFen=Board().fen
    private fun dp(v:Int)=(v*resources.displayMetrics.density+0.5f).toInt()
    override fun onBind(i:Intent?):IBinder?=null
    override fun onCreate(){
        super.onCreate();wm=getSystemService(WINDOW_SERVICE) as WindowManager
        restore()
        sizeDp=prefs.getInt("size_v2",184).coerceIn(160,288)
        for(ch in "KQRBNPkqrbnp"){
            val file=(if(ch.isUpperCase())"w" else "b")+ch.uppercaseChar()+".svg"
            runCatching { assets.open("pieces/"+file).use { artwork[ch]=SVG.getFromInputStream(it).renderToPicture() } }
        }
        enqueueHistory()
        val nm=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("manual","Tablero manual",NotificationManager.IMPORTANCE_LOW))
    }
    override fun onStartCommand(i:Intent?,flags:Int,id:Int):Int {
        if(i?.action=="close"){stopSelf();return START_NOT_STICKY}
        val close=PendingIntent.getService(this,1,Intent(this,ManualBoardService::class.java).setAction("close"),PendingIntent.FLAG_IMMUTABLE)
        val n=Notification.Builder(this,"manual").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("Human · tablero manual").addAction(Notification.Action.Builder(null,"Cerrar",close).build()).setOngoing(true).build()
        if(Build.VERSION.SDK_INT>=34)startForeground(301,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(301,n)
        if(!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY}
        val side=i?.getStringExtra("side")
        if(side=="w"||side=="b"){startNew(if(side=="b") Side.BLACK else Side.WHITE)}
        else if(!colorChosen){choosingSide=true;auto=false}
        else {auto=true;error=null;epoch++}
        if(root==null){
            params=WindowManager.LayoutParams(dp(sizeDp),-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT).apply {
                setTitle("HumanMiniBoard");gravity=Gravity.TOP or Gravity.START;x=prefs.getInt("x",dp(8));y=prefs.getInt("y",dp(60))
            }
            render()
        }else { collapsed=false;render() }
        maybeEngine();startReview()
        return START_NOT_STICKY
    }
    private val gold=0xffe5a382.toInt()
    private val ivory=0xfff3e5c6.toInt()
    private val forest=0xff171a2b.toInt()
    private fun panel(a:Int,b:Int,radius:Int=8,stroke:Int=0xff726180.toInt())=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(a,b)).apply {
        cornerRadius=dp(radius).toFloat();setStroke(dp(1),stroke)
    }
    private fun rounded(c:Int)=panel(c,0xff202541.toInt(),7)
    private fun pill()=panel(0xff363c63.toInt(),0xff252948.toInt(),12,0xff62577a.toInt())
    private fun primaryPill()=panel(0xffffefd0.toInt(),0xffd99472.toInt(),12,gold)
    private fun styledRating()=label("",10f).apply {
        gravity=Gravity.CENTER_VERTICAL or Gravity.START;setPadding(dp(6),0,dp(4),0)
        background=pill();maxLines=1;setTextColor(ivory);typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
    }
    private fun toolbarIcon(name:String,desc:String,action:()->Unit):LinearLayout=LinearLayout(this).apply{
        orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;contentDescription=desc
        isClickable=true;setOnClickListener{action()}
        addView(Emblem(name),LinearLayout.LayoutParams(dp(30),dp(23)))
        addView(label(desc,8f).apply{setTextColor(ivory);maxLines=1},LinearLayout.LayoutParams(-1,dp(11)))
    }
    private inner class Emblem(var kind:String):View(this@ManualBoardService){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas:Canvas){
            val d=minOf(width,height)/24f
            canvas.save();canvas.translate(width/2f-12*d,height/2f-12*d);canvas.scale(d,d)
            p.style=Paint.Style.STROKE;p.strokeWidth=1.6f;p.strokeCap=Paint.Cap.ROUND;p.strokeJoin=Paint.Join.ROUND;p.color=gold
            when(kind){
                "undo"->{canvas.drawArc(5f,5f,20f,20f,-145f,285f,false,p);canvas.drawLine(5f,8f,5f,3f,p);canvas.drawLine(5f,8f,11f,8f,p)}
                "new"->{canvas.drawLine(5f,12f,19f,12f,p);canvas.drawLine(12f,5f,12f,19f,p)}
                "resize"->{canvas.drawLine(5f,19f,19f,5f,p);canvas.drawLine(5f,19f,5f,13f,p);canvas.drawLine(5f,19f,11f,19f,p);canvas.drawLine(19f,5f,13f,5f,p);canvas.drawLine(19f,5f,19f,11f,p)}
                "pause"->{canvas.drawLine(9f,5f,9f,19f,p);canvas.drawLine(15f,5f,15f,19f,p)}
                "play"->{val t=Path().apply{moveTo(8f,5f);lineTo(19f,12f);lineTo(8f,19f);close()};p.style=Paint.Style.FILL;canvas.drawPath(t,p)}
                else->{artwork['N']?.let{canvas.drawPicture(it,RectF(1f,1f,23f,23f))}}
            }
            canvas.restore()
        }
    }
    private fun label(t:String,size:Float=12f)=TextView(this).apply{ text=t;textSize=size;setTextColor(ivory);gravity=Gravity.CENTER;includeFontPadding=false }
    private fun button(t:String,desc:String,action:()->Unit)=label(t,15f).apply{
        contentDescription=desc;isClickable=true;setOnClickListener{action()};background=rounded(0xff333a60.toInt());setTextColor(gold)
    }
    private fun row()=LinearLayout(this).apply {orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
    private fun add(r:LinearLayout,v:View,w:Int=0,h:Int=30){
        r.addView(v,LinearLayout.LayoutParams(if(w==0)0 else dp(w),dp(h),if(w==0)1f else 0f).apply{setMargins(dp(2),dp(2),dp(2),dp(2))})
    }
    private fun render(){
        root?.let{runCatching{wm.removeView(it)}}
        val r=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(5),dp(4),dp(5),dp(5));background=panel(0xff2c3359.toInt(),0xff111526.toInt(),14,gold);elevation=dp(8).toFloat()}
        val header=row()
        val title=label(if(collapsed)"♞" else "♞  Human",if(collapsed)23f else 13f).apply{typeface=Typeface.create("serif",Typeface.BOLD);setTextColor(gold);maxLines=1;gravity=if(collapsed)Gravity.CENTER else Gravity.CENTER_VERTICAL or Gravity.START;setPadding(dp(3),0,0,0);contentDescription=if(collapsed)"Restaurar minitablero" else if(engineSide==Side.WHITE)"Human, blancas abajo" else "Human, negras abajo"}
        add(header,title,0,26)
        var sx=0;var sy=0;var dx=0f;var dy=0f;var dragged=false
        title.setOnTouchListener{_,ev->
            when(ev.actionMasked){
                MotionEvent.ACTION_DOWN->{sx=params.x;sy=params.y;dx=ev.rawX;dy=ev.rawY;dragged=false;true}
                MotionEvent.ACTION_MOVE->{val a=ev.rawX-dx;val b=ev.rawY-dy;if(abs(a)+abs(b)>dp(5))dragged=true
                    if(dragged){params.x=sx+a.toInt();params.y=sy+b.toInt();clamp();runCatching{wm.updateViewLayout(r,params)}};true}
                MotionEvent.ACTION_UP->{prefs.edit().putInt("x",params.x).putInt("y",params.y).apply();if(!dragged&&collapsed){collapsed=false;render()};true}
                else->true
            }
        }
        if(!collapsed){
            add(header,button("−","Minimizar"){collapsed=true;render()},26,26)
            add(header,button("×","Cerrar"){stopSelf()},26,26)
        }
        r.addView(header)
        if(!collapsed){
            val top=styledRating()
            rivalRating=top;r.addView(top,LinearLayout.LayoutParams(-1,dp(21)).apply{bottomMargin=dp(3)})
            val bv=MiniBoard();boardView=bv;r.addView(bv,LinearLayout.LayoutParams(-1,dp(sizeDp-10)))
            val bottom=styledRating()
            playerRating=bottom;r.addView(bottom,LinearLayout.LayoutParams(-1,dp(21)).apply{topMargin=dp(3)})
            val st=label("",9f).apply{background=pill();setTextColor(gold);maxLines=1};status=st;r.addView(st,LinearLayout.LayoutParams(-1,dp(20)).apply{topMargin=dp(3);bottomMargin=dp(2)})
            val controls=row()
            add(controls,toolbarIcon("undo","Deshacer"){undo()},h=36)
            add(controls,toolbarIcon("new","Nueva"){choosingSide=true;auto=false;epoch++;selected=null;promotions=emptyList();refresh()},h=36)
            add(controls,toolbarIcon("resize","Tamaño"){sizeDp=when(sizeDp){160->184;184->216;216->248;248->288;else->160};prefs.edit().putInt("size_v2",sizeDp).apply();render()},h=36)
            val play=toolbarIcon(if(auto)"pause" else "play",if(auto)"Pausa" else "Iniciar"){if(!colorChosen){choosingSide=true;refresh()}else{choosingSide=false;auto=!auto;epoch++;error=null;save();render();maybeEngine()}};toolbarPlay=play;add(controls,play,h=36)
            r.addView(controls)
            val promo=row().apply{background=pill()};strip=promo;r.addView(promo)
        }else{boardView=null;status=null;strip=null;rivalRating=null;playerRating=null;toolbarPlay=null}
        root=r
        params.width=dp(if(collapsed)44 else sizeDp)
        params.setTitle(if(collapsed)"HumanMiniBoard-closed" else "HumanMiniBoard-open")
        try{wm.addView(r,params);r.post{clamp();runCatching{wm.updateViewLayout(r,params)}}}catch(e:Exception){stopSelf();return}
        refresh()
    }
    private fun clamp(){
        val bounds=resources.displayMetrics
        params.x=params.x.coerceIn(0,(bounds.widthPixels-params.width).coerceAtLeast(0))
        params.y=params.y.coerceIn(0,(bounds.heightPixels-(root?.height?:dp(54))-dp(24)).coerceAtLeast(0))
    }
    private fun startNew(side:Side){
        epoch++;gameId++;reviewQueue.clear();reviewed.clear();analysisUnavailable=false;board=Board();initialFen=board.fen;moves.clear();last=null
        selected=null;promotions=emptyList();error=null;engineSide=side
        opening=OpeningChoice(Profile.CENTER);recordId=java.util.UUID.randomUUID().toString()
        flipped=side==Side.BLACK;colorChosen=true;choosingSide=false;auto=true
        save()
    }
    private fun choose(side:Side){startNew(side);render();maybeEngine()}
    private fun tap(s:Square){
        if(!colorChosen||choosingSide||promotions.isNotEmpty()||(auto&&board.sideToMove==engineSide))return
        val origin=selected
        if(origin==null){if(board.legalMoves().any{it.from==s})selected=s;refresh();return}
        if(origin==s){selected=null;refresh();return}
        val legal=board.legalMoves().filter{it.from==origin&&it.to==s}
        if(legal.size>1){promotions=legal;refresh();return}
        if(legal.size==1){commit(legal.first());maybeEngine();return}
        selected=if(board.legalMoves().any{it.from==s})s else null;refresh()
    }
    private fun commit(m:Move){
        if(!board.legalMoves().contains(m))return
        val before=board.fen;val mover=board.sideToMove;val alternatives=board.legalMoves().size
        if(!board.doMove(m)){error="Movimiento inválido";refresh();return}
        moves.add(m.toString().lowercase());last=m;selected=null;promotions=emptyList();error=null;epoch++
        val idx=moves.lastIndex
        if(idx>=8&&alternatives>1)reviewQueue.addLast(ReviewMove(gameId,idx,mover,before,board.fen,moves.joinToString(" "),if(board.isMated)10000 else if(board.isDraw)0 else null))
        save();refresh();startReview()
        if(board.isMated||board.isDraw)saveCompletedGame()
    }
    private fun saveCompletedGame(){
        val draft=PracticeGameDraft(id=recordId,color=if(engineSide==Side.WHITE)"black" else "white")
        val replay=Board().apply{loadFromFen(initialFen)}
        moves.forEach { uci ->
            val actor=if(replay.sideToMove==engineSide)"hybrid" else "human"
            draft.record(uci,replay.fen,actor,reason=if(actor=="hybrid")"human-board" else null)
            check(replay.doMove(replay.legalMoves().first{it.toString().equals(uci,true)}))
        }
        val ended=if(board.isMated)draft.finish(if(board.sideToMove==Side.WHITE)"0-1" else "1-0","checkmate")
            else draft.finish("1/2-1/2","draw")
        ended?.let{history.enqueueIfConnected(it,"Human Android 0.2 / Minitablero") {}}
    }
    private fun undo(){
        epoch++;auto=false;error=null;selected=null;promotions=emptyList()
        if(moves.isNotEmpty()){board.undoMove();moves.removeAt(moves.lastIndex);last=board.backup.lastOrNull()?.move;reviewed.keys.removeAll{it>=moves.size};reviewQueue.removeAll{it.index>=moves.size}}
        save();render()
    }
    private fun refresh(){
        updateRatings()
        (toolbarPlay as? LinearLayout)?.let{v->(v.getChildAt(0) as? Emblem)?.apply{kind=if(auto)"pause" else "play";invalidate()};(v.getChildAt(1) as? TextView)?.text=if(auto)"Pausa" else "Iniciar"}
        val terminal=when{board.isMated->"Jaque mate";board.isDraw->"Tablas";else->null}
        val side=if(board.sideToMove==Side.WHITE)"Blancas" else "Negras"
        status?.text=if(choosingSide||!colorChosen)"Elegí color · nueva partida" else terminal?:error?:when{
            promotions.isNotEmpty()->"Elegí promoción"
            !auto->"Pausado · turno: "+side
            board.sideToMove==engineSide->"Calculando…"
            else->if(last!=null)"Rival · "+last.toString().uppercase() else "Mové la pieza del rival"
        }
        strip?.let{s->
            s.removeAllViews();s.visibility=if(promotions.isEmpty()&&!choosingSide&&colorChosen)View.GONE else View.VISIBLE
            if(choosingSide||!colorChosen){
                add(s,button("♔ Blancas","Juego con blancas"){choose(Side.WHITE)}.apply{if(engineSide==Side.WHITE){background=primaryPill();setTextColor(forest)};textSize=11f},h=28)
                add(s,button("♚ Negras","Juego con negras"){choose(Side.BLACK)}.apply{if(engineSide==Side.BLACK){background=primaryPill();setTextColor(forest)};textSize=11f},h=28)
                if(colorChosen)add(s,button("×","Cancelar nueva partida"){choosingSide=false;auto=true;epoch++;render();maybeEngine()},30)
                return@let
            }
            for(m in promotions){val u=m.toString().last().lowercaseChar();val symbol=mapOf('q' to "♛",'r' to "♜",'b' to "♝",'n' to "♞")[u]?:u.toString()
                add(s,button(symbol,"Promover a "+u){commit(m);maybeEngine()})}
            if(promotions.isNotEmpty())add(s,button("×","Cancelar promoción"){promotions=emptyList();selected=null;refresh()})
        }
        boardView?.invalidate()
    }
    private fun maybeEngine(){
        if(!colorChosen||choosingSide||!auto||busy||board.sideToMove!=engineSide||board.isMated||board.isDraw||promotions.isNotEmpty())return
        val token=epoch;val fen=board.fen;val start=initialFen;val path=moves.toList()
        val selector=OpeningChoice(Profile.CENTER,opening.spent);val legal=board.legalMoves();val check=board.isKingAttacked
        busy=true;refresh()
        scope.launch{
            val outcome=withContext(Dispatchers.IO){
                runCatching{
                    engineLock.lock()
                    try{
                        val e=localEngine()
                        selectHumanMove(e,fen,start,path,legal,check,selector)
                    }finally{engineLock.unlock()}
                }
            }
            busy=false
            if(token==epoch&&auto&&board.fen==fen){
                val move=outcome.getOrNull()?.let{uci->board.legalMoves().firstOrNull{it.toString().lowercase()==uci}}
                if(move!=null){opening=selector;commit(move)} else {auto=false;error="Motor: reintentá ▶";save();render()}
            }
            refresh();if(token!=epoch)maybeEngine();startReview()
        }
    }
    private data class ReviewMove(val game:Long,val index:Int,val side:Side,val before:String,val after:String,val prefix:String,val terminal:Int?)
    private data class MoveQuality(val side:Side,val loss:Int)
    private fun updateRatings(){
        fun describe(side:Side):String{
            val values=reviewed.values.filter{it.side==side}.map{it.loss}
            val est=PerformanceEstimate.of(values)
            return if(est==null) {
                if(analysisUnavailable && values.isEmpty()) "Análisis no disponible" else "Elo — ("+values.size+"/6)"
            }else "Elo ~"+est.elo+" · "+est.accuracy+"%"
        }
        val rival=if(engineSide==Side.WHITE)Side.BLACK else Side.WHITE
        rivalRating?.text=if(colorChosen)"Rival · "+describe(rival) else "Rival"
        playerRating?.text=if(colorChosen)"Tu lado · "+describe(engineSide) else "Tu lado"
        rivalRating?.contentDescription="Estimación orientativa no calibrada del rival. "+rivalRating?.text
        playerRating?.contentDescription="Estimación orientativa no calibrada de tu lado. "+playerRating?.text
    }
    private fun enqueueHistory(){
        val b=Board()
        runCatching{
            b.loadFromFen(initialFen)
            val prefix=mutableListOf<String>()
            for((idx,uci) in moves.withIndex()){
                val legal=b.legalMoves();val m=legal.first{it.toString().lowercase()==uci}
                val side=b.sideToMove;val before=b.fen;b.doMove(m);prefix.add(uci)
                if(idx>=8&&legal.size>1&&idx !in reviewed)reviewQueue.addLast(ReviewMove(gameId,idx,side,before,b.fen,prefix.joinToString(" "),if(b.isMated)10000 else if(b.isDraw)0 else null))
            }
        }
    }
    private suspend fun localEngine():StockfishEngine=engine?:getStockfish().also{
        it.setOption("Threads","1");it.setOption("Hash","32");it.setOption("MultiPV","1");engine=it
    }
    private suspend fun evaluate(fen:String):Int?=withContext(Dispatchers.IO){
        engineLock.lock()
        try{
            if(evalCache.containsKey(fen))return@withContext evalCache[fen]
            val e=localEngine();e.setOption("MultiPV","1");e.setPosition(fen=fen)
            val result=e.search(moveTime=350)
            val best=result.bestMove.toString().lowercase()
            val info=result.info.lastOrNull{it.score!=null&&it.pv?.firstOrNull()?.toString()?.lowercase()==best}
            val cp=when(val score=info?.score){
                is Score.Cp->score.centipawns.coerceIn(-10000,10000)
                is Score.Mate->if(score.moves>0)10000 else -10000
                null->null
            }
            if(cp!=null)evalCache[fen]=cp
            cp
        }finally{engineLock.unlock()}
    }
    private fun startReview(){
        if(ratingJob?.isActive==true||reviewQueue.isEmpty())return
        ratingJob=scope.launch{
            while(reviewQueue.isNotEmpty()){
                if(busy){delay(100);continue}
                val task=reviewQueue.removeFirst()
                if(task.game!=gameId||task.index>=moves.size||moves.take(task.index+1).joinToString(" ")!=task.prefix)continue
                try{
                    val before=evaluate(task.before)
                    while(busy)delay(100)
                    if(task.game!=gameId||task.index>=moves.size||moves.take(task.index+1).joinToString(" ")!=task.prefix)continue
                    val after=task.terminal?:evaluate(task.after)?.let{-it}
                    if(before!=null&&after!=null&&task.game==gameId&&task.index<moves.size&&moves.take(task.index+1).joinToString(" ")==task.prefix){
                        reviewed[task.index]=MoveQuality(task.side,PerformanceEstimate.loss(before,after))
                        analysisUnavailable=false;save();updateRatings()
                    }
                }catch(e:CancellationException){throw e}
                catch(e:Exception){if(task.game==gameId){analysisUnavailable=true;updateRatings()}}
                yield()
            }
        }
    }
    private fun save(){
        val scores=JSONArray()
        for((i,q) in reviewed){scores.put(JSONObject().put("i",i).put("side",q.side.name).put("loss",q.loss))}
        prefs.edit().putString("base",initialFen).putString("moves",moves.joinToString(" ")).putBoolean("black",engineSide==Side.BLACK).putBoolean("colorChosen",colorChosen).putString("quality",scores.toString()).putBoolean("openingSpent",opening.spent).putString("recordId",recordId).apply()
    }
    private fun restore(){
        try{
            initialFen=prefs.getString("base",Board().fen)!!;board.loadFromFen(initialFen)
            for(u in prefs.getString("moves","")!!.split(" ").filter{it.isNotBlank()}){
                val m=board.legalMoves().first{it.toString().lowercase()==u};board.doMove(m);moves.add(u);last=m
            }
        }catch(e:Exception){board=Board();initialFen=board.fen;moves.clear();last=null}
        opening=OpeningChoice(Profile.CENTER,prefs.getBoolean("openingSpent",false))
        recordId=prefs.getString("recordId",null)?:recordId
        engineSide=if(prefs.getBoolean("black",false))Side.BLACK else Side.WHITE;flipped=engineSide==Side.BLACK
        colorChosen=prefs.getBoolean("colorChosen",false);choosingSide=!colorChosen;auto=colorChosen
        runCatching{val arr=JSONArray(prefs.getString("quality","[]"));for(i in 0 until arr.length()){val o=arr.getJSONObject(i);val idx=o.getInt("i");if(idx in 8 until moves.size)reviewed[idx]=MoveQuality(Side.valueOf(o.getString("side")),o.getInt("loss").coerceIn(0,1000))}}
    }
    override fun onDestroy(){
        epoch++;gameId++;auto=false;root?.let{runCatching{wm.removeView(it)}};root=null
        scope.cancel()
        CoroutineScope(Dispatchers.IO).launch{engineLock.lock();try{runCatching{engine?.close()};engine=null}finally{engineLock.unlock()}}
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy()
    }
    inner class MiniBoard:View(this@ManualBoardService){
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        private val symbols=mapOf('K' to "♚",'Q' to "♛",'R' to "♜",'B' to "♝",'N' to "♞",'P' to "♟",'k' to "♚",'q' to "♛",'r' to "♜",'b' to "♝",'n' to "♞",'p' to "♟")
        private fun square(c:Int,r:Int):Square{val f=if(flipped)7-c else c;val rank=if(flipped)r+1 else 8-r;return Square.valueOf(('A'+f).toString()+rank)}
        override fun onDraw(canvas:Canvas){
            super.onDraw(canvas);val side=minOf(width,height).toFloat();val gutter=dp(10).toFloat();val edge=dp(1).toFloat();val cell=(side-gutter-edge*2)/8f
            val bx=gutter+edge;val by=edge;val span=cell*8
            if(cell<=0)return
            paint.style=Paint.Style.FILL;paint.color=gold;canvas.drawRoundRect(RectF(bx-edge,by-edge,bx+span+edge,by+span+edge),dp(3).toFloat(),dp(3).toFloat(),paint)
            canvas.save();val clip=Path().apply{addRoundRect(RectF(bx,by,bx+span,by+span),dp(3).toFloat(),dp(3).toFloat(),Path.Direction.CW)};canvas.clipPath(clip)
            val pieces=HashMap<Square,Char>()
            board.fen.substringBefore(" ").split("/").forEachIndexed{ri,line->var fi=0;for(ch in line){if(ch.isDigit())fi+=ch.digitToInt() else {pieces[Square.valueOf(('A'+fi).toString()+(8-ri))]=ch;fi++}}}
            val legal=selected?.let{origin->board.legalMoves().filter{it.from==origin}.map{it.to}.toSet()}?:emptySet()
            for(r in 0..7)for(c in 0..7){
                val sq=square(c,r);val x=bx+c*cell;val y=by+r*cell
                paint.color=when{sq==selected->0xffe7aa7f.toInt();sq==last?.from||sq==last?.to->0xffc68973.toInt();(r+c)%2==0->0xfff1e6c6.toInt();else->0xff6476a7.toInt()}
                paint.style=Paint.Style.FILL;val base=paint.color
                val dark=(r+c)%2!=0;val highlighted=sq==selected||sq==last?.from||sq==last?.to
                paint.shader=if(highlighted)null else LinearGradient(x,y,x+cell,y+cell,if(dark)0xff788ab8.toInt() else 0xfffff1d3.toInt(),base,Shader.TileMode.CLAMP)
                canvas.drawRect(x,y,x+cell,y+cell,paint);paint.shader=null
                pieces[sq]?.let{ch->
                    val picture=artwork[ch]
                    if(picture!=null){val inset=cell*.015f;paint.color=0x44000000;canvas.drawOval(RectF(x+cell*.24f,y+cell*.78f,x+cell*.80f,y+cell*.91f),paint);canvas.drawPicture(picture,RectF(x+inset,y+inset,x+cell-inset,y+cell-inset))}
                    else {
                    paint.textSize=cell*.82f;paint.textAlign=Paint.Align.CENTER;paint.typeface=Typeface.create("serif",Typeface.NORMAL)
                    val cy=y+cell/2-(paint.ascent()+paint.descent())/2
                    paint.style=Paint.Style.STROKE;paint.strokeWidth=cell*.035f;paint.color=if(ch.isUpperCase())0xff273334.toInt() else 0xffd4d8c9.toInt()
                    canvas.drawText(symbols[ch]!!,x+cell/2,cy,paint)
                    paint.style=Paint.Style.FILL;paint.color=if(ch.isUpperCase())0xfffff8e8.toInt() else 0xff202b30.toInt()
                    canvas.drawText(symbols[ch]!!,x+cell/2,cy,paint)
                    }
                }
                if(sq in legal){paint.color=0xaa35416d.toInt();canvas.drawCircle(x+cell*.5f,y+cell*.5f,cell*.11f,paint)}
                }
            canvas.restore()
            paint.color=gold;paint.textAlign=Paint.Align.CENTER;paint.textSize=dp(8).toFloat();paint.typeface=Typeface.create("serif",Typeface.BOLD)
            for(i in 0..7){canvas.drawText(square(0,i).name.last().toString(),gutter*.48f,by+(i+.5f)*cell-(paint.ascent()+paint.descent())*.5f,paint);canvas.drawText(square(i,7).name.first().lowercase(),bx+(i+.5f)*cell,by+span+gutter*.78f,paint)}
        }
        private var down:Square?=null
        override fun onTouchEvent(e:android.view.MotionEvent):Boolean{
            val gutter=dp(10).toFloat();val edge=dp(1).toFloat();val cell=(minOf(width,height)-gutter-edge*2)/8f
            val x=e.x-gutter-edge;val y=e.y-edge
            val sq=if(cell>0&&x>=0&&y>=0&&x<cell*8&&y<cell*8)square((x/cell).toInt(),(y/cell).toInt()) else null
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN -> down=sq
                MotionEvent.ACTION_CANCEL -> down=null
                MotionEvent.ACTION_UP -> {val from=down;down=null;if(sq!=null){if(colorChosen&&!choosingSide&&!(auto&&board.sideToMove==engineSide)&&from!=null&&from!=sq&&promotions.isEmpty()&&board.legalMoves().any{it.from==from}){selected=from;tap(sq)}else tap(sq)};performClick()}
            }
            return true
        }
        override fun performClick():Boolean{super.performClick();return true}
    }
}
