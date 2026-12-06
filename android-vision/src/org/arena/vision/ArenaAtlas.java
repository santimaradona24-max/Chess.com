package org.arena.vision;

import java.util.LinkedHashMap;
import java.util.Map;

/** Registered scene identity; disallows guesses if two templates match. */
public final class ArenaAtlas {
    private final Map<String,LocalAnchor> scenes;
    public ArenaAtlas(Map<String,LocalAnchor> scenes){
        if(scenes==null||scenes.isEmpty()||scenes.size()>8)throw new IllegalArgumentException();
        this.scenes=new LinkedHashMap<>(scenes);
        for(Map.Entry<String,LocalAnchor> scene:this.scenes.entrySet()){
            if(scene.getKey()==null||scene.getKey().isEmpty()||scene.getValue()==null)
                throw new IllegalArgumentException();
        }
    }
    public static final class Vote {
        public final String arena;
        public final int dx,dy;
        Vote(String arena,int dx,int dy){this.arena=arena;this.dx=dx;this.dy=dy;}
    }
    public Vote read(int[] pixels){
        Vote good=null;
        for(Map.Entry<String,LocalAnchor> scene:scenes.entrySet()){
            int[] displacement=scene.getValue().register(pixels);
            if(displacement==null)continue;
            if(good!=null)return null;
            good=new Vote(scene.getKey(),displacement[0],displacement[1]);
        }
        return good;
    }
    public static final class Tracker {
        private Vote prev;
        private long tick=-1;
        public Vote observe(Vote vote,long ms){
            if(ms<=tick)return null;
            long delay=ms-tick;tick=ms;
            Vote before=prev;
            prev=vote;
            if(vote==null||before==null||delay>1500||!vote.arena.equals(before.arena)
                    ||Math.abs(vote.dx-before.dx)>2||Math.abs(vote.dy-before.dy)>2)return null;
            return vote;
        }
    }
}
