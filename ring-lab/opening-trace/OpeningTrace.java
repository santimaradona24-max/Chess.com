package org.arena.capture;

import android.util.Log;
import android.os.SystemClock;
import java.util.ArrayDeque;

final class OpeningTrace {
    private static final ArrayDeque<String> recent=new ArrayDeque<>();
    private static long t0=SystemClock.elapsedRealtime();
    private static int n;
    static synchronized void reset(){
        recent.clear();n=0;t0=SystemClock.elapsedRealtime();
        write("sesión",0,"compilación de diagnóstico, no Arena");
    }
    static synchronized void write(String stage,long frame,String info){
        String row=(SystemClock.elapsedRealtime()-t0)+"ms f="+(frame<=0?"-":Long.toString(frame-t0))+" "+stage+" "+info;
        if(recent.size()==140)recent.removeFirst();
        ++n;recent.addLast(row);Log.i("ArenaOpeningTrace",row);
    }
    static synchronized String snapshot(){
        StringBuilder s=new StringBuilder("Arena 8 · diagnóstico externo\n");
        if(n==0)return s.append("Todavía no hay eventos. Activá la captura desde el botón y volvé al terminar.").toString();
        if(n>recent.size())s.append("Últimos ").append(recent.size()).append(" de ").append(n).append(" eventos.\n");
        for(String l:recent)s.append(l).append('\n');
        return s.toString();
    }
}
