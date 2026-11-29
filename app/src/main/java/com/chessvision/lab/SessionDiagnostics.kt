package com.chessvision.lab

import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.SystemClock
import android.webkit.WebView
import org.json.JSONObject
import org.json.JSONArray
import java.util.ArrayDeque

/** Bounded, thread-safe session telemetry. Never stores screen pixels or account identifiers. */
object SessionDiagnostics {
    private val counts=linkedMapOf<String,Long>()
    private val events=ArrayDeque<JSONObject>()
    private val lastStates=linkedMapOf<String,JSONObject>()
    private var started=0L
    private var lastFrame=0L
    private var previousFrame=0L
    private var frameInterval=0.0
    private var lastScanStart=0L
    private var scanMs=0L
    private var sourceW=0
    private var sourceH=0
    private var processedW=0
    private var processedH=0
    private var latestState="idle"
    private var lastPersist=0L
    private var active=false
    private var visible=true
    private var webViewVersion="unknown"
    @Synchronized fun reset(context:Context) {
        counts.clear(); events.clear(); lastStates.clear()
        started=SystemClock.elapsedRealtime(); lastFrame=0;previousFrame=0;frameInterval=0.0
        lastScanStart=0;scanMs=0;sourceW=0;sourceH=0;processedW=0;processedH=0
        latestState="starting";lastPersist=0;active=true;visible=true
        webViewVersion=try { WebView.getCurrentWebViewPackage()?.versionName ?: "unknown" } catch(_:Exception) {"unknown"}
        event(JSONObject().put("state","session-start"))
        persist(context,true)
    }
    @Synchronized fun count(name:String) {counts[name]=(counts[name]?:0L)+1L}
    @Synchronized fun frame(w:Int,h:Int) {
        count("frames_received"); val now=SystemClock.elapsedRealtime()
        previousFrame=lastFrame;lastFrame=now;sourceW=w;sourceH=h
        if(previousFrame>0) {val dt=(now-previousFrame).coerceAtLeast(1).toDouble();frameInterval=if(frameInterval==0.0)dt else frameInterval*0.85+dt*0.15}
    }
    @Synchronized fun submitted(w:Int,h:Int) {count("frames_submitted");processedW=w;processedH=h;lastScanStart=SystemClock.elapsedRealtime()}
    @Synchronized fun finished() {count("frames_finished");scanMs=(SystemClock.elapsedRealtime()-lastScanStart).coerceAtLeast(0)}
    @Synchronized fun visibility(v:Boolean) {visible=v;event(JSONObject().put("state","visibility").put("visible",v))}
    @Synchronized fun end() {active=false}
    @Synchronized fun event(data:JSONObject) {
        val state=data.optString("state","unknown")
        count("event_"+state)
        val copy=JSONObject(data.toString())
        copy.remove("legalMoves")
        copy.put("elapsed_ms",(SystemClock.elapsedRealtime()-started).coerceAtLeast(0))
        latestState=state;lastStates[state]=copy
        val previous=events.peekLast()
        // Keep changes, errors, and periodic observations without flooding the ring.
        if(previous==null || previous.optString("state")!=state || previous.optString("details")!=copy.optString("details") || previous.optString("fen")!=copy.optString("fen") || copy.optLong("elapsed_ms")-previous.optLong("elapsed_ms")>=5000L){
            if(events.size>=120)events.removeFirst()
            events.addLast(copy)
        }
    }
    @Synchronized fun snapshot():JSONObject {
        val now=SystemClock.elapsedRealtime()
        val runtime=Runtime.getRuntime()
        val mem=Debug.MemoryInfo();Debug.getMemoryInfo(mem)
        val states=JSONObject();lastStates.forEach{(k,v)->states.put(k,v)}
        val history=JSONArray();events.forEach{history.put(it)}
        val counters=JSONObject();counts.forEach{(k,v)->counters.put(k,v)}
        return JSONObject().put("schema",4).put("device",Build.MANUFACTURER+" "+Build.MODEL)
            .put("android",Build.VERSION.RELEASE).put("sdk",Build.VERSION.SDK_INT)
            .put("abi",Build.SUPPORTED_ABIS.joinToString(",")).put("webview",webViewVersion)
            .put("capture_active",active).put("content_visible",visible).put("latest_state",latestState)
            .put("source","Android MediaProjection; selected package not exposed by API")
            .put("elapsed_ms",if(started==0L)0L else now-started)
            .put("frame_age_ms",if(lastFrame==0L)-1L else now-lastFrame)
            .put("source_width",sourceW).put("source_height",sourceH)
            .put("processed_width",processedW).put("processed_height",processedH)
            .put("recent_frame_fps",if(frameInterval>0&&now-lastFrame<3000)1000.0/frameInterval else 0.0)
            .put("last_pipeline_ms",scanMs).put("java_heap_mb",(runtime.totalMemory()-runtime.freeMemory())/1048576)
            .put("native_heap_mb",Debug.getNativeHeapAllocatedSize()/1048576)
            .put("process_pss_mb",mem.totalPss/1024).put("counters",counters)
            .put("last_states",states).put("events",history)
    }
    @Synchronized fun persist(context:Context,force:Boolean=false) {
        val now=SystemClock.elapsedRealtime()
        if(!force&&now-lastPersist<1500L)return
        lastPersist=now
        context.getSharedPreferences("vision_diagnostics",Context.MODE_PRIVATE).edit().putString("report",snapshot().toString(2)).apply()
    }
    fun read(context:Context):String {
        val saved=context.getSharedPreferences("vision_diagnostics",Context.MODE_PRIVATE).getString("report",null)
        return synchronized(this){if(started>0L)snapshot().toString(2) else saved?:"Sin sesiones registradas."}
    }
}
