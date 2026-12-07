package org.arena.capture;

/** One immutable card + threat + place observation for the Android panel. */
final class GuidanceFrame {
    static final GuidanceFrame EMPTY=new GuidanceFrame("","","",0);
    final String action,context,place;
    final long until;
    private GuidanceFrame(String action,String context,String place,long until){
        this.action=action;this.context=context;this.place=place;this.until=until;
    }
    static GuidanceFrame status(String caption){return new GuidanceFrame(caption,"","",0);}
    static GuidanceFrame note(String caption,String context,long until){
        return new GuidanceFrame(caption,context,"",until);
    }
    GuidanceFrame at(long now){
        return until>0&&now>=until?status("Leyendo partida"):this;
    }
    /** A repaint may be queued without hiding an identical, already painted caption.
     * Never renew the old deadline here; the next successful draw publishes the new lease. */
    static boolean keepPainted(GuidanceFrame previous,GuidanceFrame next,long now,long previousDeadline,
                                boolean samePaintedWindow,boolean sameAdvice,
                                float oldX,float oldY,float newX,float newY){
        return samePaintedWindow&&sameAdvice&&previous!=null&&next!=null
            &&previous.until==previousDeadline&&previous.until>now&&next.until>previous.until
            &&!previous.place.isEmpty()&&previous.action.equals(next.action)
            &&previous.context.equals(next.context)&&previous.place.equals(next.place)
            &&Math.abs(oldX-newX)<=.75f&&Math.abs(oldY-newY)<=.75f;
    }
    private static boolean matches(float actual,float expected){return Math.abs(actual-expected)<=1.5f;}
    /** Only explicit classifier-backed matchups may be published as defense. */
    static GuidanceFrame play(String arena,int dx,int dy,CastleCoach.Advice p,long until){
        if(p==null||p.slot<0||p.slot>3||until<=0||!Float.isFinite(p.x)||!Float.isFinite(p.y))return null;
        float x=p.x-dx,y=p.y-dy;
        String context="", place=null;
        if(p.offense){
            if("starter".equals(arena)&&"Caballero".equals(p.label)&&matches(x,162)&&matches(y,452))
                place="Río ↓ 6 filas · Eje de tu rey ← 2 casillas";
            if(ReleaseChannel.ENABLE_FIXTURE&&"starter".equals(arena)
                &&("Gigante".equals(p.label)||"Mosquetera".equals(p.label))&&matches(x,245)&&matches(y,549))
                place="Detrás de tu rey · →";
            if("metal".equals(arena)&&"Minero".equals(p.label)&&matches(x,77)&&matches(y,244))
                place="Carril ← · lado rival";
            context="Apertura";
        }else if("castle".equals(arena)&&p.threat==CastleCoach.Threat.ROYAL_GIANT
                &&"Mago eléctrico".equals(p.label)&&matches(x,284)&&matches(y,418)){
            context="Contra Gigante Noble";
            place="Entre el río y tu torre →";
        }else if("metal".equals(arena)&&p.threat==CastleCoach.Threat.SKELETON_BARREL
                &&"Murciélagos".equals(p.label)&&matches(x,57)&&matches(y,383)){
            context="Contra Barril de esqueletos";
            place="Debajo del puente ←";
        }
        return place==null?null:new GuidanceFrame("Jugá "+p.label,context,place,until);
    }
}

