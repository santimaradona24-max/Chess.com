package org.chessvision.diagnostics

import android.app.Activity
import android.os.Bundle
import android.webkit.*
import android.widget.LinearLayout
import android.widget.Button
import fr.axl_lvy.stockfish_multiplatform.getStockfish
import fr.axl_lvy.stockfish_multiplatform.StockfishEngine
import fr.axl_lvy.stockfish_multiplatform.Score
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

class TrainingActivity : Activity() {
 private lateinit var web: WebView
 private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
 private val requests=Channel<Pair<Long,String>>(Channel.CONFLATED)
 private val current=AtomicLong()
 @Volatile private var engine:StockfishEngine?=null
 @Volatile private var closed=false
 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  val layout=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
  layout.addView(Button(this).apply{text="Volver al diagnóstico";setOnClickListener{finish()}})
  web=WebView(this)
  layout.addView(web,LinearLayout.LayoutParams(-1,0,1f))
  setContentView(layout)
  web.settings.javaScriptEnabled=true
  web.settings.allowFileAccess=false
  web.settings.allowContentAccess=false
  web.settings.blockNetworkLoads=true
  web.webViewClient=object:WebViewClient(){
   override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest)=true
  }
  web.addJavascriptInterface(Bridge(),"Trainer")
  web.loadUrl("file:///android_asset/training.html")
  scope.launch {
   try{
    for((id,fen) in requests){
     try{
      val e=engine ?: getStockfish().also {
       engine=it
       it.setOption("Threads","1");it.setOption("Hash","32");it.setOption("MultiPV","1")
      }
      if(closed||id!=current.get())continue
      e.setPosition(fen=fen)
      val result=e.search(moveTime=650)
      val info=result.info.lastOrNull{it.score!=null}
      val evaluation=when(val score=info?.score){
       is Score.Cp -> java.lang.String.format(java.util.Locale.US,"%+.2f",score.centipawns/100.0)
       is Score.Mate -> "Mate en "+score.moves
       else -> "Sin evaluación"
      }
      send(id,JSONObject().put("move",result.bestMove).put("evaluation",evaluation).put("depth",info?.depth?:0))
     }catch(e:Exception){
      if(e is CancellationException)throw e
      send(id,JSONObject().put("error",e.message?:e.javaClass.simpleName))
     }
    }
   }finally{
    try{engine?.close()}catch(_:Exception){}
    engine=null
   }
  }
 }
 private fun send(id:Long,result:JSONObject){
  runOnUiThread{
   if(!closed&&id==current.get())web.evaluateJavascript("window.engineResult("+id+","+result.toString()+")",null)
  }
 }
 inner class Bridge{
  @JavascriptInterface fun analyze(id:Long,fen:String){
   if(closed||id<=0||fen.length>120||!fen.matches(Regex("[prnbqkPRNBQK1-8/]+ [wb] (?:-|[KQkq]+) (?:-|[a-h][36]) [0-9]+ [0-9]+")))return
   current.set(id);requests.trySend(id to fen)
  }
  @JavascriptInterface fun cancel(id:Long){current.set(id)}
 }
 override fun onDestroy(){
  closed=true;requests.close();scope.cancel()
  web.removeJavascriptInterface("Trainer");web.destroy()
  super.onDestroy()
 }
}
