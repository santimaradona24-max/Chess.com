package org.arena.capture;

/** Keep observation state separate from whether a recommendation is verified. */
final class Readiness {
    private Readiness(){}
    static final String READING="Leyendo partida";
    static final String NO_PLAY="Sin jugada verificada";
    static final class Stabilizer {
        private int epoch=Integer.MIN_VALUE;
        private String shown=READING,pending="";
        private long since;
        String observe(String next,int frameEpoch,long now){
            if(epoch!=frameEpoch){
                epoch=frameEpoch;shown=READING;pending="";since=now;
            }
            if(!pending.equals(next)){pending=next;since=now;}
            if(now-since>=900)shown=pending;
            return shown;
        }
    }
    /** Explicit projection visibility is stronger than missing pixels. */
    static String captureCaption(boolean visible,long now,long started,long pixels,long checked){
        if(!visible)return "Volvé a Clash";
        if(pixels<started||pixels==0||now-pixels>2200)
            return now-started<2200?"Iniciando captura…":"No llegan imágenes";
        if(checked<started||checked==0||now-checked>2200)return "Llegan imágenes · leyendo";
        return null;
    }
    static String placement(String arena,CastleCoach.Advice advice){
        if("starter".equals(arena)){
            if("Caballero".equals(advice.label))return "Río ↓ 6 filas · Eje de tu rey ← 2 casillas";
            if(ReleaseChannel.ENABLE_FIXTURE&&("Gigante".equals(advice.label)||"Mosquetera".equals(advice.label)))
                return "Detrás de tu rey · →";
        }
        if("metal".equals(arena)){
            if("Minero".equals(advice.label))return "Carril ← · lado rival";
            if("Murciélagos".equals(advice.label))return "Debajo del puente ←";
        }
        if("castle".equals(arena)&&"Mago eléctrico".equals(advice.label))
            return "Entre el río y tu torre →";
        return "";
    }
    static String shortCaption(String arena,boolean hud,int elixir,boolean candidate,boolean overlayPermitted){
        if(!overlayPermitted)return "Falta permiso del aro";
        if(arena==null)return "Buscando partida";
        if(!"castle".equals(arena)&&!"metal".equals(arena)&&!"starter".equals(arena))return "Arena sin cobertura";
        if(!hud)return "Buscando cartas";
        if(elixir<0)return "Leyendo elixir";
        if(candidate)return "Confirmando jugada";
        return NO_PLAY;
    }
    static String caption(String arena,boolean hud,int elixir,boolean candidate,boolean overlayPermitted){
        if(!overlayPermitted)return "Captura activa, pero falta el permiso para mostrar el aro.";
        if(arena==null)return "Captura activa. Esta arena o su encuadre no se reconoce.";
        if(!"castle".equals(arena)&&!"metal".equals(arena)&&!"starter".equals(arena))
            return "Captura activa. Esta arena todavía no tiene sugerencias.";
        if(!hud)return "Arena reconocida. No se ve completa la barra de cartas.";
        if(elixir<0)return "Arena reconocida. No pude comprobar el elixir.";
        if(candidate)return "Jugada detectada. Confirmando la casilla.";
        return "Arena reconocida. No hay una jugada compatible para marcar.";
    }
}

