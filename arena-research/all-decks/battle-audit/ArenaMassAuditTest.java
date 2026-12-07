package org.crforge.env;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.crforge.core.battle.GameData;
import org.junit.jupiter.api.Test;

class ArenaMassAuditTest {
  record Scene(String card, String prior, boolean allied, int extra, int seat) {}
  static final List<String> FILL=List.of("Knight","Archer","Musketeer","Giant","MiniPekka","Fireball",
      "Arrows","Zap","Cannon","HogRider","Tesla","Balloon");
  static final int W=18, H=32, STRIDE=Schema.SEAT_INTS+Schema.INFO_INTS;
  static List<String> deck(String... first){
    var d=new ArrayList<String>();
    for(String c:first) if(c!=null&&!d.contains(c)) d.add(c);
    for(String c:FILL) if(d.size()<8&&!d.contains(c)) d.add(c);
    return d;
  }
  static int[] obs(LadderEnv e,int side){
    int[] a=new int[Schema.SEAT_INTS]; e.copyObservation(side,a,0); return a;
  }
  static int slot(LadderEnv e,int side,int deckIndex){
    int[] o=obs(e,side);
    for(int h=0;h<4;h++) if(o[Schema.H_HAND_CARD+h]==o[Schema.H_DECK+deckIndex])return h;
    return -1;
  }
  static int action(int h,int x,int y){ return 1+h*Schema.TILES+y*W+x; }
  static int health(int[] obs,int at,boolean enemy){
    int i=at+Schema.H_TOWERS+(enemy?6:0);
    return obs[i]+obs[i+2]+obs[i+4];
  }
  static void play(LadderEnv e,int side,int a){
    e.step(side==0?a:Schema.WAIT,side==1?a:Schema.WAIT);
  }
  static int initial(LadderEnv e,int side,int slot){
    // Preferred bridge-adjacent legal point, not assumed legal.
    int best=-1, error=Integer.MAX_VALUE;
    for(int y=0;y<H;y++)for(int x=0;x<W;x++){
      int a=action(slot,x,y),distance=Math.abs(x-13)+Math.abs(y-14);
      if(distance<error&&e.open(side,a)){best=a;error=distance;}
    }
    if(best<0)throw new AssertionError("prior play has no applicable cell");
    return best;
  }
  static void scene(VectorEnv env,Scene s,StringBuilder out){
    LadderEnv e=(LadderEnv)env.env(0);
    int seat=s.seat(), priorSeat=s.allied()?seat:1-seat;
    List<String> our=deck(s.card(),s.allied()?s.prior():null);
    List<String> foe=deck(s.allied()?null:s.prior());
    boolean ready=false;
    for(int seed=910;seed<1010;seed++){
      env.reset(new int[]{seed},seat==0?our:foe,seat==0?foe:our);
      if(slot(e,seat,0)>=0&&(s.prior()==null||slot(e,priorSeat,s.allied()?1:0)>=0)){
        ready=true;break;
      }
    }
    if(!ready)throw new AssertionError("could not draw scenario cards");
    for(int i=0;i<34;i++)play(e,seat,Schema.WAIT);
    if(s.prior()!=null){
      int h=slot(e,priorSeat,s.allied()?1:0);
      play(e,priorSeat,initial(e,priorSeat,h));
      for(int i=0;i<5+s.extra()/5;i++)play(e,priorSeat,Schema.WAIT);
      int[] witness=obs(e,seat);
      if(!s.allied()&&witness[Schema.H_ENEMY_PLAY_COUNT]<1)
        throw new AssertionError("threat must already be observed, not merely pending");
      if(s.allied()&&slot(e,seat,1)==h)
        throw new AssertionError("support command did not cycle");
    }
    int h=slot(e,seat,0); if(h<0)throw new AssertionError("candidate not actually in hand");
    int[] before=obs(e,seat);
    int horizon=(s.prior()==null?500:210)-s.extra();
    int[] wait=env.lookahead(new int[]{0},new int[]{seat},new int[]{Schema.WAIT},horizon);
    if(wait[Schema.SEAT_INTS+Schema.I_FAULT]!=0)throw new AssertionError("wait fault");
    var candidates=new ArrayList<Integer>();
    for(int y=0;y<H;y++)for(int x=0;x<W;x++){
      int a=action(h,x,y);
      if(e.open(seat,a)) candidates.add(a);
      else write(out,s,x,y,0,0,0,0,0,0);
    }
    if(candidates.isEmpty())throw new AssertionError("scenario has no choices");
    for(int off=0;off<candidates.size();off+=48){
      int[] aa=candidates.subList(off,Math.min(off+48,candidates.size())).stream().mapToInt(i->i).toArray();
      int[] seats=new int[aa.length]; Arrays.fill(seats,seat);
      int[] rr=env.lookahead(new int[aa.length],seats,aa,horizon);
      for(int i=0;i<aa.length;i++){
        int offset=i*STRIDE, cell=aa[i]-1-h*Schema.TILES;
        int fault=rr[offset+Schema.SEAT_INTS+Schema.I_FAULT];
        int cycled=fault==0&&rr[offset+Schema.H_HAND_CARD+h]!=before[Schema.H_HAND_CARD+h]?1:0;
        write(out,s,cell%W,cell/W,1,fault,cycled,
            fault==0?health(rr,offset,false)-health(wait,0,false):0,
            fault==0?health(wait,0,true)-health(rr,offset,true):0,
            fault==0?rr[offset+Schema.H_TICK]:0);
      }
    }
    if(!Arrays.equals(before,obs(e,seat)))throw new AssertionError("lookahead mutated source");
  }
  static void write(StringBuilder b,Scene s,int x,int y,int open,int fault,int cycled,int own,int foe,int tick){
    b.append(s.card()).append(',').append(s.prior()==null?"none":s.prior()).append(',').append(s.allied())
        .append(',').append(s.extra()).append(',').append(s.seat()).append(',').append(x).append(',')
        .append(y).append(',').append(open).append(',').append(fault).append(',').append(cycled).append(',')
        .append(own).append(',').append(foe).append(',').append(tick).append('\n');
  }
  @Test void grid() throws Exception {
    var out=new StringBuilder("card,prior,allied,extra,side,x,y,open,fault,cycled,own_hp_saved,rival_hp_extra,tick\n");
    try(VectorEnv env=VectorEnv.ladder(GameData.tables(),EnvConfig.DEFAULT,1,2)){
      for(int side=0;side<2;side++){
        scene(env,new Scene("Cannon","HogRider",false,0,side),out);
        scene(env,new Scene("Cannon","HogRider",false,15,side),out);
        scene(env,new Scene("Tesla","Balloon",false,0,side),out);
        scene(env,new Scene("Giant",null,false,0,side),out);
        scene(env,new Scene("Musketeer","Knight",true,0,side),out);
      }
    } finally {
      Files.writeString(Path.of(System.getenv("ARENA_MASS_REPORT")),out);
    }
  }
}
