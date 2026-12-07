package org.arena.capture;

import org.arena.capture.DeckDecision.Card;

/** Arena 10: cualquier mano del mazo da una orientación, sin inventar jugadas. */
final class FreePlayTest {
    private static final int NONE=0;
    private static int[] costs(Card[] hand){return java.util.Arrays.stream(hand).mapToInt(c->c==null?-1:c.cost).toArray();}

    public static void main(String[] args){
        Card[] all=Card.values();
        int hands=0,rings=0,texts=0;
        // Las 70 manos posibles de 4 cartas distintas, con campo quieto en todos los niveles de elixir.
        for(int a=0;a<8;a++)for(int b=a+1;b<8;b++)for(int c=b+1;c<8;c++)for(int d=c+1;d<8;d++){
            Card[] hand={all[a],all[b],all[c],all[d]};
            hands++;
            for(int elixir=0;elixir<=10;elixir++){
                FreePlay.Plan quiet=FreePlay.choose(hand,costs(hand),elixir,NONE,true,true);
                check(quiet!=null,"toda mano tiene respuesta con el campo quieto");
                if(quiet.ring()){
                    rings++;
                    check(hand[quiet.slot]==quiet.card,"el aro apunta a la carta que está en esa posición");
                    check(quiet.card.cost<=elixir,"nunca sugiere una carta que no alcanza");
                    check(quiet.card==Card.KNIGHT||quiet.card==Card.GIANT||quiet.card==Card.MUSKETEER,
                        "solo las cartas con casilla medida llevan aro");
                }else{
                    texts++;
                    check(!quiet.caption.isEmpty(),"sin aro siempre hay un texto");
                }
                for(int side:new int[]{FreePlay.OWN_LEFT,FreePlay.OWN_RIGHT,FreePlay.OWN_LEFT|FreePlay.OWN_RIGHT}){
                    FreePlay.Plan hot=FreePlay.choose(hand,costs(hand),elixir,side,false,false);
                    check(hot!=null&&!hot.ring(),"con movimiento en tu mitad no se coloca nada a ciegas");
                    check(hot.caption.equals("Campo sin confirmar")&&hot.card==null,"no elegir defensa a partir de movimiento");
                }
                FreePlay.Plan far=FreePlay.choose(hand,costs(hand),elixir,FreePlay.FOE_LEFT,false,false);
                check(far!=null&&!far.ring(),"movimiento solo del lado rival: no gastar");
            }
        }
        check(hands==70,"70 manos posibles");
        check(rings>0&&texts>0,"hay aros y hay textos");

        // Casos concretos.
        Card[] knightHand={Card.KNIGHT,Card.ARROWS,Card.GIANT,Card.MINI};
        FreePlay.Plan open=FreePlay.choose(knightHand,costs(knightHand),10,NONE,true,true);
        check(open.ring()&&open.card==Card.KNIGHT&&open.slot==0,"el Caballero abre antes que el Gigante");
        check(FreePlay.choose(knightHand,costs(knightHand),7,NONE,true,true).caption.equals("Juntando elixir"),"con 7 espera");
        check(!FreePlay.choose(knightHand,costs(knightHand),10,NONE,false,true).ring()||
              FreePlay.choose(knightHand,costs(knightHand),10,NONE,false,true).card!=Card.KNIGHT,"casilla ocupada: no sugiere ahí");
        Card[] giantHand={Card.GIANT,Card.MUSKETEER,Card.ARROWS,Card.FIREBALL};
        FreePlay.Plan giant=FreePlay.choose(giantHand,costs(giantHand),10,NONE,true,true);
        check(giant.ring()&&giant.card==Card.GIANT,"Gigante con apoyo y 10 de elixir");
        check(!FreePlay.choose(giantHand,costs(giantHand),9,NONE,true,true).ring(),"Gigante no con 9");
        Card[] spells={Card.ARROWS,Card.FIREBALL,Card.ARCHERS,Card.MINIONS};
        FreePlay.Plan hold=FreePlay.choose(spells,costs(spells),10,NONE,true,true);
        check(!hold.ring()&&hold.card==null,"no indicar un hechizo sin objetivo");
        FreePlay.Plan defend=FreePlay.choose(knightHand,costs(knightHand),6,FreePlay.OWN_RIGHT,false,false);
        check(defend.caption.equals("Campo sin confirmar")&&defend.place.equals("Sin objetivo verificado"),"actividad lateral no prueba amenaza");
        for(int bridge:new int[]{FreePlay.BRIDGE_LEFT,FreePlay.BRIDGE_RIGHT,FreePlay.BRIDGE_LEFT|FreePlay.BRIDGE_RIGHT}){
            check(!FreePlay.choose(knightHand,costs(knightHand),10,bridge,true,true).ring(),"un puente ocupado bloquea la apertura");
        }
        for(int bits=1;bits<64;bits++){
            FreePlay.Plan caution=FreePlay.noteForActivity(bits);
            check(!caution.ring()&&caution.card==null&&caution.caption.equals("Campo sin confirmar")
                &&caution.place.equals("Sin objetivo verificado"),"bit de textura no es un aviso lateral: "+bits);
        }
        String[] placement={"","Carril ←","Carril →","Carriles ← →"};
        for(int bits=1;bits<4;bits++){
            FreePlay.Plan visual=FreePlay.noteForBridge(bits);
            check(!visual.ring()&&visual.card==null&&visual.place.equals(placement[bits]),
                "placa rival en movimiento admite solo una ubicación general");
        }
        for(int invalid:new int[]{0,4,7,-1,32,Integer.MAX_VALUE})
            check(FreePlay.noteForBridge(invalid)==null,"marca de puente inválida: "+invalid);
        check(!FreePlay.choose(knightHand,new int[]{-1,-1,-1,-1},10,NONE,true,true).ring(),"fallback no propone carta sin costo comprobado");
        Card[] shifted={null,Card.MUSKETEER,null,Card.KNIGHT};
        FreePlay.Plan flipped=FreePlay.choose(shifted,costs(shifted),9,NONE,true,false);
        check(flipped!=null&&flipped.ring()&&flipped.slot==3,"la casilla no se confunde con el orden de mano");
        // Costo leído que contradice la carta: no hay aro.
        FreePlay.Plan wrong=FreePlay.choose(knightHand,new int[]{5,-1,-1,-1},10,NONE,true,true);
        check(!(wrong.ring()&&wrong.card==Card.KNIGHT),"un costo que no coincide anula la carta");
        check(FreePlay.choose(knightHand,costs(knightHand),10,-1,true,true)==null,"campo ilegible: no opina");
        System.out.println("FreePlay: "+hands+" manos, "+rings+" aros, "+texts+" textos. Nunca coloca a ciegas.");
    }
    private static void check(boolean ok,String what){
        if(!ok)throw new AssertionError(what);
    }
}
