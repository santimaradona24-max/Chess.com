package org.crforge.env;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.crforge.core.battle.GameData;
import org.crforge.core.battle.match.MatchCard;
import org.junit.jupiter.api.Test;

class ArenaFormsAuditTest {
  static List<Integer> openFor(LadderEnv env,int seat,int h){
    var a=new ArrayList<Integer>();
    for(int xy=0;xy<Schema.TILES;xy++){
      int act=1+h*Schema.TILES+xy;
      if(env.open(seat,act))a.add(act);
    }
    return a;
  }
  static int run(VectorEnv vec,String root,MatchCard form,int seat,StringBuilder out){
    var mine=ArenaMassAuditTest.deck(root);
    var other=ArenaMassAuditTest.deck("HogRider");
    int[] flags=new int[8],plain=new int[8];
    if(form.form()==MatchCard.EVO_FORM)flags[0]=Schema.SLOT_EVOLUTION;
    if(form.form()==MatchCard.HERO_FORM)flags[0]=Schema.SLOT_HERO;
    var env=(LadderEnv)vec.env(0);
    for(int seed=288;seed<304;seed++){
      vec.reset(new int[]{seed},seat==0?mine:other,seat==0?other:mine,seat==0?flags:plain,seat==0?plain:flags);
      if(vec.fault(0)!=null)throw new IllegalStateException("reset-fault");
      if(ArenaMassAuditTest.slot(env,seat,0)>=0)break;
    }
    for(int i=0;i<80;i++)ArenaMassAuditTest.play(env,seat,Schema.WAIT);
    int h=ArenaMassAuditTest.slot(env,seat,0);
    if(h<0){
      for(int i=0;i<30&&h<0&&!env.done();i++){
        int a=0;
        for(int k=0;k<4;k++){
          var acts=openFor(env,seat,k);
          if(!acts.isEmpty()){ a=acts.get(acts.size()/2);break;}
        }
        ArenaMassAuditTest.play(env,seat,a);
        for(int j=0;j<8&&!env.done();j++)ArenaMassAuditTest.play(env,seat,Schema.WAIT);
        h=ArenaMassAuditTest.slot(env,seat,0);
      }
    }
    if(h<0||env.done())throw new IllegalStateException("slot-absent");
    if(form.form()==MatchCard.EVO_FORM){
      // Fixture only: set readiness via the match's existing refusion-count path.
      // Does not certify the natural history of the evolution cycle.
      var match=env.battle().getMatch();
      for(int i=0;i<form.darkElixirCost();i++)match.refused(seat,match.item(seat,0));
      ArenaMassAuditTest.play(env,seat,Schema.WAIT);
    }
    int[] before=ArenaMassAuditTest.obs(env,seat);
    if(before[Schema.H_HAND_FORM+h]!=form.form())
      throw new IllegalStateException("form-not-confirmed");
    var acts=openFor(env,seat,h);
    if(acts.isEmpty())throw new IllegalStateException("mask-empty");
    var picks=new TreeSet<Integer>();
    for(int i:new int[]{0,acts.size()/3,2*acts.size()/3,acts.size()-1})picks.add(acts.get(i));
    int[] actions=new int[picks.size()+1], sides=new int[actions.length];
    int i=1;for(int a:picks)actions[i++]=a;
    java.util.Arrays.fill(sides,seat);
    int[] results=vec.lookahead(new int[actions.length],sides,actions,200);
    if(results[Schema.SEAT_INTS+Schema.I_FAULT]!=0)throw new IllegalStateException("baseline-fault");
    for(int j=1;j<actions.length;j++){
      int at=j*ArenaMassAuditTest.STRIDE;
      int fault=results[at+Schema.SEAT_INTS+Schema.I_FAULT];
      int cell=actions[j]-1-h*Schema.TILES;
      write(out,root,form.name(),form.form(),seat,acts.size(),cell%18,cell/18,
          fault!=0?"rollout-fault":results[at+Schema.H_HAND_CARD+h]==before[Schema.H_HAND_CARD+h]?
            "did-not-cycle":"played",
          fault!=0?0:ArenaMassAuditTest.health(results,0,true)-ArenaMassAuditTest.health(results,at,true));
    }
    return actions.length-1;
  }
  static void write(StringBuilder b,String base,String row,int form,int side,int legal,int x,int y,String status,int damage){
    b.append(base).append(',').append(row).append(',').append(form).append(',').append(side)
      .append(',').append(legal).append(',').append(x).append(',').append(y).append(',')
      .append(status).append(',').append(damage).append('\n');
  }
  @Test void fromCurrentDeckTable() throws Exception {
    var out=new StringBuilder("base,row,form,side,legal,x,y,status,extra_enemy_hp_loss\n");
    var table=GameData.tables();
    var vocab=VectorEnv.vocabulary(table);
    int attempted=0,rolls=0;
    try(VectorEnv env=VectorEnv.ladder(table,EnvConfig.DEFAULT,1,2)){
      for(String card:vocab.names())if(vocab.isDeckCard(card)){
        MatchCard base;
        try{base=GameData.records().matchCard(card);}
        catch(RuntimeException ex){write(out,card,card,-1,-1,0,-1,-1,"row-unsupported",0);continue;}
        var forms=new ArrayList<MatchCard>();
        if(base.form()==MatchCard.BASIC_FORM)forms.add(base);
        for(var f:base.evolvedSpells())if(f.form()==MatchCard.HERO_FORM||
            f.form()==MatchCard.EVO_FORM&&f.darkElixirCost()>0)forms.add(f);
        if(forms.isEmpty()){write(out,card,card,base.form(),-1,0,-1,-1,"no-root-form",0);continue;}
        for(MatchCard f:forms)for(int seat=0;seat<2;seat++){
          attempted++;
          try{rolls+=run(env,card,f,seat,out);}
          catch(RuntimeException|AssertionError ex){
            String status=ex instanceof IllegalStateException && ex.getMessage()!=null
                && ex.getMessage().matches("[a-z-]+")?ex.getMessage():ex.getClass().getSimpleName();
            write(out,card,f.name(),f.form(),seat,0,-1,-1,status,0);
          }
        }
      }
    } finally{
      Files.writeString(Path.of(System.getenv("ARENA_FORMS_REPORT")),out);
    }
    if(attempted<150||rolls<200)throw new AssertionError("unexpectedly thin current-table sample "+attempted+"/"+rolls);
  }
}
