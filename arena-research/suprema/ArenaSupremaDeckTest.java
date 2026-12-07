package org.crforge.env;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;
import java.util.TreeSet;
import org.crforge.core.battle.GameData;
import org.crforge.core.battle.match.MatchCard;
import org.junit.jupiter.api.Test;

class ArenaSupremaDeckTest {
  record Deck(String id, String group, List<String> cards, int[] flags){}
  static Deck read(String line) {
    var x=line.split("\t",-1);
    var cards=new ArrayList<String>();
    int[] flags=new int[8];
    String[] tagged=x[2].split(",");
    for(int i=0;i<8;i++){
      var c=tagged[i].split(":");
      cards.add(c[0]);
      flags[i]=c.length<2?0:c[1].equals("E")?Schema.SLOT_EVOLUTION:Schema.SLOT_HERO;
    }
    return new Deck(x[0],x[1],cards,flags);
  }
  static boolean available(Deck d,Vocabulary v){
    if(d.cards().size()!=8||d.cards().stream().distinct().count()!=8)return false;
    try{
      for(int i=0;i<8;i++){
        String c=d.cards().get(i);
        if(!v.isDeckCard(c))return false;
        var card=GameData.records().matchCard(c);
        if(d.flags()[i]==Schema.SLOT_EVOLUTION&&card.formRow(MatchCard.EVO_FORM).name().equals(c))return false;
        if(d.flags()[i]==Schema.SLOT_HERO&&card.formRow(MatchCard.HERO_FORM).name().equals(c))return false;
      }
    }catch(RuntimeException e){return false;}
    return true;
  }
  static int[] observe(LadderEnv e,int side){
    int[] a=new int[Schema.SEAT_INTS];e.copyObservation(side,a,0);return a;
  }
  static int ownHp(int[] a){int k=Schema.H_TOWERS;return a[k]+a[k+2]+a[k+4];}
  static int enemyHp(int[] a){int k=Schema.H_TOWERS+6;return a[k]+a[k+2]+a[k+4];}
  static boolean open(LadderEnv e,int side,int h){
    for(int t=0;t<Schema.TILES;t++)if(e.open(side,1+h*Schema.TILES+t))return true;
    return false;
  }
  static int near(LadderEnv e,int side,int h,int targetX,int targetY){
    int best=0,dist=Integer.MAX_VALUE;
    for(int t=0;t<Schema.TILES;t++){
      int a=1+h*Schema.TILES+t;
      int gap=Math.abs(t%18-targetX)+Math.abs(t/18-targetY);
      if(gap<dist&&e.open(side,a)){best=a;dist=gap;}
    }
    return best;
  }
  static int policy(LadderEnv e,int side,Vocabulary v,int tempo,int lane,int offered,boolean counter){
    var obs=observe(e,side);
    int budget=obs[Schema.H_ELIXIR]-obs[Schema.H_ELIXIR_RESERVED];
    boolean attacked=ownHp(obs)<offered;
    if(budget<(counter&&attacked?45000:tempo))return Schema.WAIT;
    int x=lane==0?4:13;
    if(counter&&attacked){
      int b=Schema.H_TOWERS;
      x=obs[b+2]<obs[b+4]?4:13;
    }
    int[] pref={0,1,2,3};
    for(int i=1;i<4;i++){
      int h=pref[i], p=i;
      while(p>0&&obs[Schema.H_HAND_COST+pref[p-1]]>obs[Schema.H_HAND_COST+h]){
        pref[p]=pref[p-1];p--;
      }
      pref[p]=h;
    }
    for(int h:pref){
      int id=obs[Schema.H_HAND_CARD+h];
      if(id<0||id>=v.size()||!open(e,side,h))continue;
      String n=v.names().get(id);
      int y=switch(n){
        case "Poison","Fireball","Lightning","Graveyard","GoblinBarrel","Rocket","Earthquake","Freeze" -> 25;
        case "Cannon","Tesla","GoblinHut","FirespiritHut","InfernoTower","BombTower" -> 10;
        case "Mortar","Xbow" -> 13;
        default -> counter&&attacked?10:14;
      };
      int a=near(e,side,h,x,y);
      if(a!=0)return a;
    }
    return Schema.WAIT;
  }
  static String pair(VectorEnv vector,Vocabulary v,Deck a,Deck b,int seed,int scenario){
    LadderEnv e=(LadderEnv)vector.env(0);
    vector.reset(new int[]{seed},a.cards(),b.cards(),a.flags(),b.flags());
    if(vector.fault(0)!=null)return "reset-fault,0,0,0,0,0";
    int[] x=observe(e,0);
    int startHp=ownHp(x),started=0,sc=seed&1;
    int p0=0,p1=0;
    try{
      for(int step=0;step<180&&!e.done();step++){
        int r0=0,r1=0;
        // Different postures are explicitly paired; scripts don't read the other hand.
        if(step%5==0){
          r0=policy(e,0,v,scenario==0?88000:76000,sc,startHp,scenario==1);
          r1=policy(e,1,v,scenario==0?88000:76000,scenario==0?sc:1-sc,startHp,scenario==1);
        }
        e.step(r0,r1);
        if(r0!=0)p0++;
        if(r1!=0)p1++;
      }
      var z=observe(e,0);
      return "simulated,"+z[Schema.H_TICK]+","+ownHp(z)+","+enemyHp(z)+","+
          (p0-observe(e,0)[Schema.H_ILLEGAL])+","+(p1-observe(e,1)[Schema.H_ILLEGAL]);
    }catch(RuntimeException|AssertionError|StackOverflowError ex){return "trial-fault,0,0,0,0,0";}
  }
  @Test void shard() throws Exception{
    int worker=Integer.parseInt(System.getenv("ARENA_DECK_SHARD"));
    int total=Integer.parseInt(System.getenv("ARENA_DECK_SHARDS"));
    String mode=System.getenv("ARENA_DECK_PHASE");
    var decks=Files.readAllLines(Path.of(System.getenv("ARENA_DECK_CORPUS"))).stream()
        .filter(l->!l.isBlank()&&!l.startsWith("#")).map(ArenaSupremaDeckTest::read).toList();
    var tables=GameData.tables();Vocabulary v=VectorEnv.vocabulary(tables);
    var sink=new StringBuilder("a,b,seed,posture,status,tick,own_hp,rival_hp,issued_minus_illegal_0,issued_minus_illegal_1\n");
    int key=0,measured=0;
    boolean[] valid=new boolean[decks.size()];
    for(int i=0;i<decks.size();i++)valid[i]=available(decks.get(i),v);
    try(VectorEnv vec=VectorEnv.ladder(tables,EnvConfig.DEFAULT,1,1)){
      for(int i=0;i<decks.size();i++)for(int j=0;j<decks.size();j++){
        var a=decks.get(i);var b=decks.get(j);
        boolean both=a.group().equals("meta")&&b.group().equals("meta");
        if(mode.equals("anchors")!=both)continue;
        for(int pick=0;pick<2;pick++)for(int k=0;k<4;k++){
          if(key++%total!=worker)continue;
          int seed=15601+k*73;
          String result=valid[i]&&valid[j]?pair(vec,v,a,b,seed,pick):"unsupported-deck,0,0,0,0,0";
          sink.append(a.id()).append(',').append(b.id()).append(',').append(seed).append(',')
             .append(pick).append(',').append(result).append('\n');
          if(result.startsWith("simulated,"))measured++;
        }
      }
    }finally{Files.writeString(Path.of(System.getenv("ARENA_DECK_RESULT")),sink);}
    if(measured==0)throw new AssertionError("shard has no executed deck scenario");
  }
}
