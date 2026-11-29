package com.chessvision.lab

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.axl_lvy.stockfish_multiplatform.getStockfish
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AmberDeviceTest {
    @Test fun nativeStockfishFindsFoolsMate() = runBlocking {
        val engine = getStockfish()
        try {
            engine.setOption("Threads", "1")
            engine.setPosition(fen = "rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq g3 0 2")
            assertEquals("d8h4", engine.search(moveTime = 700L).bestMove)
        } finally { engine.close() }
    }
    @Test fun launcherAndOverlayShowMoveWithoutOpeningPanel() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = inst.targetContext
        val activity = inst.startActivitySync(Intent(ctx,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as Activity
        fun hasText(v: View, value: String): Boolean {
            if (v is TextView && v.isShown && v.text.toString()==value) return true
            return v is ViewGroup && (0 until v.childCount).any { hasText(v.getChildAt(it),value) }
        }
        inst.runOnMainSync { assertTrue(hasText(activity.window.decorView,"Activar guía")) }
        val overlay = Intent(ctx,FloatingOverlayService::class.java)
        try {
            ctx.startForegroundService(overlay)
            val ui = inst.uiAutomation
            fun seen(label: String): Boolean = ui.windows.any { w -> w.root?.findAccessibilityNodeInfosByText(label)?.isNotEmpty() == true }
            val info = ui.serviceInfo
            info.flags = info.flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            ui.serviceInfo = info
            fun expect(label: String) {
                val deadline = SystemClock.elapsedRealtime() + 6000
                while (!seen(label) && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(80)
                assertTrue("Window text missing: $label", seen(label))
            }
            expect("Buscando…")
            val fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
            fun send(state: String, move: String = "") {
                val data = JSONObject().put("state",state).put("fen",fen).put("bestMove",move)
                ctx.sendBroadcast(Intent(ScreenCaptureService.ACTION_LIVE_UPDATE).setPackage(ctx.packageName)
                    .putExtra(ScreenCaptureService.EXTRA_PAYLOAD,data.toString()))
            }
            send("position"); send("analysis-ready","e2e4"); expect("e2 → e4")
            assertFalse(seen("Volver a la jugada"))
            send("waiting-player-turn"); expect("Turno rival")
        } finally { ctx.stopService(overlay); inst.runOnMainSync { activity.finish() } }
    }
}
