package org.crforge.env;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import org.crforge.core.battle.GameData;
import org.junit.jupiter.api.Test;

class ArenaSequencesAuditTest {
  record Script(String id,String first,String second,int gap,int react,boolean split,String candidate){}
  static final List<Script> CASES=List.of(
      new Script("close-air","Balloon","Bats",5,35,false,"Musketeer"),
      new Script("reverse-air","Bats","Balloon",5,35,false,"Musketeer"),
      new Script("tank-and-support","Giant","Wizard",5,35,false,"MiniPekka"),
      new Script("two-lanes","Assassin","BattleRam",5,35,true,"Cannon"),
      new Script("bait-early","Princess","GoblinBarrel",55,30,true,"Arrows"),
      new Script("bait-late","Princess","GoblinBarrel",55,85,true,"Arrows"),
      new Script("punish-building","RoyalHogs","Earthquake",45,30,false,"Cannon"));
  static int pick(LadderEnv e,int seat,int h,int x0,int y0){
    int best=-1,score=Integer.MAX_VALUE;
    for(int y=0;y<32;y++)for(int x=0;x<18;x++){
      int a=ArenaMassAuditTest.action(h,x,y),v=Math.abs(x-x0)+Math.abs(y-y0);
      if(v<score&&e.open(seat,a)){best=a;score=v;}
    }
    return best;
  }
  static int[] ours(LadderEnv e,int seat){return ArenaMassAuditTest.obs(e,seat);}
  static void wait(LadderEnv e,int n){
    for(int d=0;d<n&&!e.done();d++)e.step(Schema.WAIT,Schema.WAIT);
  }
  static void row(StringBuilder out,Script sc,int side,LadderEnv e,int h,int a,int secondX,int secondY){
    int foe=1-side;
    int[] u=ours(e,side);
    for(int run=0;run<2;run++){
      var f=e.fork(-1); // controlled opponent test, not a strategy granted hidden knowledge
      int start=f.tick(), beforeHp=ArenaMassAuditTest.health(ours(f,side),0,false),
          beforeEnemy=ArenaMassAuditTest.health(ours(f,side),0,true);
      int secondIssued=-1, firstSeen=0, lastSeen=0;
      if(f.tick()>=start+sc.gap())throw new AssertionError("second must occur after first fork");
      while(!f.done()&&f.tick()<start+410){
        int dt=f.tick()-start,aOwn=Schema.WAIT,aRival=Schema.WAIT;
        if(dt==sc.gap()){
          int pos=ArenaMassAuditTest.slot(f,foe,1);
          if(pos<0||(aRival=pick(f,foe,pos,secondX,secondY))<0)
            throw new IllegalStateException("second unavailable");
          secondIssued=dt;
        }
        int seen=ours(f,side)[Schema.H_ENEMY_PLAY_COUNT];
        if(seen>=1&&firstSeen==0)firstSeen=dt;
        if(seen>=2&&lastSeen==0)lastSeen=dt;
        if(dt==sc.react()&&run==1){
          if(seen<1)throw new AssertionError("can't react to an unseen first card");
          if(f.open(side,a))aOwn=a;
        }
        f.step(side==0?aOwn:aRival,side==0?aRival:aOwn);
      }
      int[] z=ours(f,side);
      if(secondIssued<0||z[Schema.H_ENEMY_PLAY_COUNT]<2)throw new IllegalStateException("second not executed");
      int ownLoss=beforeHp-ArenaMassAuditTest.health(z,0,false);
      int enemyLoss=beforeEnemy-ArenaMassAuditTest.health(z,0,true);
      int spent=u[Schema.H_ELIXIR]-z[Schema.H_ELIXIR]; // net snapshot, not the card cost
      int cycled=z[Schema.H_HAND_CARD+h]!=u[Schema.H_HAND_CARD+h]?1:0;
      int cell=a-1-h*Schema.TILES;
      out.append(sc.id()).append(',').append(sc.first()).append(',').append(sc.second()).append(',')
         .append(sc.candidate()).append(',').append(side).append(',').append(sc.gap()).append(',')
         .append(sc.react()).append(',').append(cell%18).append(',').append(cell/18).append(',')
         .append(run).append(',').append(firstSeen).append(',').append(lastSeen).append(',')
         .append(ownLoss).append(',').append(enemyLoss).append(',').append(spent).append(',').append(cycled).append('\n');
    }
  }
  static void run(VectorEnv v,Script s,int side,StringBuilder out){
    var e=(LadderEnv)v.env(0);
    var a=ArenaMassAuditTest.deck(s.candidate());var b=ArenaMassAuditTest.deck(s.first(),s.second());
    boolean drawn=false;int foe=1-side;
    for(int sd=455;sd<610;sd++){
      v.reset(new int[]{sd},side==0?a:b,side==0?b:a);
      if(ArenaMassAuditTest.slot(e,side,0)>=0&&ArenaMassAuditTest.slot(e,foe,0)>=0&&ArenaMassAuditTest.slot(e,foe,1)>=0){
        drawn=true;break;
      }
    }
    if(!drawn)throw new AssertionError("opening hand fixture");
    wait(e,85);
    int foeFirst=ArenaMassAuditTest.slot(e,foe,0);
    int act=pick(e,foe,foeFirst,13,14);
    if(act<0)throw new IllegalStateException("first unavailable");
    ArenaMassAuditTest.play(e,foe,act);
    int h=ArenaMassAuditTest.slot(e,side,0);
    if(h<0)throw new AssertionError("candidate out of hand");
    var options=new TreeSet<Integer>();
    for(int[] p:new int[][]{{4,8},{8,10},{4,14},{13,14},{4,25},{13,25}}){
      int c=pick(e,side,h,p[0],p[1]);if(c>=0)options.add(c);
    }
    if(options.size()<2)throw new AssertionError("insufficient legal trial cells");
    var before=ours(e,side);
    for(int c:options)row(out,s,side,e,h,c,s.split()?4:13,s.second().equals("GoblinBarrel")?25:14);
    if(!Arrays.equals(before,ours(e,side)))throw new AssertionError("branches mutated base");
  }
  @Test void rapidAndBait() throws Exception {
    var out=new StringBuilder("script,first,second,candidate,side,gap,react,x,y,try,first_seen,second_seen,own_loss,rival_loss,net_elixir_delta,cycled\n");
    try(VectorEnv v=VectorEnv.ladder(GameData.tables(),EnvConfig.DEFAULT,1,2)){
      for(Script s:CASES)for(int side=0;side<2;side++)run(v,s,side,out);
    } finally{
      Files.writeString(Path.of(System.getenv("ARENA_SEQUENCE_REPORT")),out);
    }
  }
}
