package org.arena.capture;

import org.arena.capture.DeckDecision.Card;

/**
 * Arena 10: orientación para cualquier mano del mazo fijo de ocho cartas en la
 * arena inicial. No identifica la amenaza ni inventa casillas: solo usa las dos
 * casillas ya medidas de la apertura y, cuando el rival mueve algo en tu mitad,
 * da una pista de texto con las cartas que de verdad tenés en la mano.
 */
final class FreePlay {
    private FreePlay(){}

    // Casillas medidas en el campo registrado (las mismas de StarterTactics).
    static final float CENTER_X=162,CENTER_Y=452,BACK_X=245,BACK_Y=549;
    // Actividad por mitad y lado; los bits los calcula StarterTactics.fieldActivity.
    static final int FOE_LEFT=1,FOE_RIGHT=2,OWN_LEFT=4,OWN_RIGHT=8, BRIDGE_LEFT=16, BRIDGE_RIGHT=32;

    static final class Plan {
        /** Posición de la carta en la mano, o -1 si solo hay texto. */
        final int slot;
        final Card card;
        final float x,y;
        final String caption,place;
        Plan(int slot,Card card,float x,float y,String caption,String place){
            this.slot=slot;this.card=card;this.x=x;this.y=y;this.caption=caption;this.place=place;
        }
        boolean ring(){return slot>=0;}
    }

    /**
     * @param hand cartas leídas; null si esa posición no se reconoció
     * @param cost costo leído de cada posición, -1 si no se pudo leer
     * @param activity máscara de bits FOE y OWN, o -1 si el campo no se pudo leer
     */
    static Plan choose(Card[] hand,int[] cost,int elixir,int activity,boolean centerClear,boolean backClear){
        if(hand==null||hand.length!=4||cost==null||cost.length!=4||activity<0)return null;
        if(elixir<0||elixir>10)return text("Leyendo elixir","");
        if(activity!=0)return noteForActivity(activity);

        // Campo quieto: solo aperturas con reserva, como la política original.
        int knight=slotOf(hand,cost,Card.KNIGHT);
        if(knight>=0&&elixir>=8&&centerClear)
            return new Plan(knight,Card.KNIGHT,CENTER_X,CENTER_Y,"","");
        int giant=slotOf(hand,cost,Card.GIANT);
        boolean support=has(hand,Card.MUSKETEER)||has(hand,Card.MINI);
        if(giant>=0&&elixir==10&&backClear&&support)
            return new Plan(giant,Card.GIANT,BACK_X,BACK_Y,"","");
        int musketeer=slotOf(hand,cost,Card.MUSKETEER);
        if(musketeer>=0&&elixir==10&&backClear)
            return new Plan(musketeer,Card.MUSKETEER,BACK_X,BACK_Y,"","");
        if(elixir<8)return text("Juntando elixir","");
        return text("Esperá una jugada","Sin casilla verificada");
    }

    static Plan waitForHand(){return text("Leyendo tu mano","Faltan cartas por confirmar");}

    static Plan noteForBridge(int mark){
        if(mark==0)return null;
        return text("Señal rival en el puente",direction(mark,BridgeContact.LEFT,BridgeContact.RIGHT));
    }

    /** Movement notes never require a guessed hand/cost or identify an enemy. */
    static Plan noteForActivity(int activity){
        if(activity<=0)return null;
        int own=activity&(OWN_LEFT|OWN_RIGHT);
        if(own!=0)return text("Amenaza sin confirmar",direction(own,OWN_LEFT,OWN_RIGHT));
        int bridges=activity&(BRIDGE_LEFT|BRIDGE_RIGHT);
        if(bridges!=0)return text("Movimiento en el puente",direction(bridges,BRIDGE_LEFT,BRIDGE_RIGHT));
        return text("Movimiento en campo rival","Sin objetivo verificado");
    }

    private static String direction(int mask,int left,int right){
        return mask==(left|right)?"Carriles ← →":mask==left?"Carril ←":"Carril →";
    }
    private static Plan text(String caption,String place){
        return new Plan(-1,null,0,0,caption,place);
    }
    private static boolean has(Card[] hand,Card card){
        for(Card c:hand)if(c==card)return true;
        return false;
    }
    /** Posición de la carta si el costo leído no la contradice; si no, -1. */
    private static int slotOf(Card[] hand,int[] cost,Card card){
        for(int i=0;i<4;i++)if(hand[i]==card&&(cost[i]==card.cost))return i;
        return -1;
    }
}
