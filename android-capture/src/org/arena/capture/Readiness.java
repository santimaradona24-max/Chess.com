package org.arena.capture;

/** Keep observation state separate from whether a recommendation is verified. */
final class Readiness {
    private Readiness(){}
    static String shortCaption(String arena,boolean hud,int elixir,boolean candidate,boolean overlayPermitted){
        if(!overlayPermitted)return "Falta permiso del aro";
        if(arena==null)return "Buscando partida";
        if(!"castle".equals(arena)&&!"metal".equals(arena)&&!"starter".equals(arena))return "Arena sin cobertura";
        if(!hud)return "Buscando cartas";
        if(elixir<0)return "Leyendo elixir";
        if(candidate)return "Confirmando jugada";
        return "Leyendo · sin jugada";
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
