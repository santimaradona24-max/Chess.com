// Independently audit the pinned model's spell execution. Not live rules or tile approval.
#include "ClashEnv.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <iostream>
#include <vector>
const std::vector<int> player{0,1,41,3,7,2,6,5};
const int mirrorId=164;
static int sumHp(const ClashEnv&s,int side){int hp=0;for(int s0=0;s0<3;s0++)hp+=std::max(s.getTowerHp(side,s0),0);return hp;}
static int yFor(int y,int side){return side?33-y:y;}
static void step(ClashEnv& s,int side,int slot,int x,int y,int t){
 if(slot<0)s.stepSelfPlayFast(-1,0,0,-1,0,0,t);
 else if(side==0)s.stepSelfPlayFast(slot,x,y,-1,0,0,t);
 else s.stepSelfPlayFast(-1,0,0,slot,x,33-y,t);
}
static std::vector<int> deck(int test,int predecessor=-1){
 std::vector<int> d{test};
 if(predecessor>=0)d.push_back(predecessor);
 for(int p:player)if(p!=test&&p!=predecessor&&d.size()<8)d.push_back(p);
 assert(d.size()==8);return d;
}
static void hand(ClashEnv& s,int side,const std::vector<int>& d){
 const std::vector<int> h(d.begin(),d.begin()+4);
 assert(s.setHandForTeam(side,h));s.setElixirForTeam(side,10);
}
int main(){
 const auto& all=CardRegistry::getInstance().getAllCards();
 std::vector<int> spells;
 for(const auto& [id,c]:all)if(c.isSpell&&id!=mirrorId)spells.push_back(id);
 std::sort(spells.begin(),spells.end());
 std::cout<<"sim_spell_id\tform\tname\tboard\tdeclared_cost\texact_legal_and_paid\tblocked_by_model\tdamage_enemy_tower_vs_hold\tmax_extra_damage_on_enemy_tower\tmatch_ends\n";
 int total=0,blocked=0;
 for(int id:spells){
  const auto& def=all.at(id);
  auto d=deck(id);
  const int spellSlot=def.isHero?1:0;
  if(spellSlot==1)std::swap(d[0],d[1]);
  for(int field=0;field<2;field++){
   int legal=0,illegal=0,pressure=0,best=0,done=0;
   for(int side=0;side<2;side++){
    ClashEnv state(d,d,3600);
    state.seed(61);state.setCurrentTick(450);hand(state,side,d);
    if(field){
     state.inject(0,4,side?18.5f:14.5f,side,-1,0);
     state.inject(1,5,side?20.f:13.f,side,-1,0);
     state.inject(41,4,side?14.f:19.f,1-side,-1,0);
     state.inject(2,3,side?13.f:20.f,1-side,-1,0);
    }
    const int original=sumHp(state,1-side);
    auto hold=state.snapshot();step(hold,side,-1,0,0,90);
    int reference=sumHp(hold,1-side);
    for(int y=0;y<34;y++)for(int x=0;x<18;x++){
     int actualY=yFor(y,side);
     if(!state.isValidPlacementForCard(id,x,actualY,side)){illegal++;continue;}
     auto candidate=state.snapshot();step(candidate,side,spellSlot,x,actualY,90);
     if(candidate.getElixirSpentOnCard(id,side)!=def.cost){
      std::cerr<<"cast mismatch id="<<id<<" side="<<side<<" x="<<x<<" world_y="<<actualY
               <<" paid="<<candidate.getElixirSpentOnCard(id,side)<<" expected="<<def.cost<<'\n';return 2;
     }
     int extra=reference-sumHp(candidate,1-side);
     if(extra>0)pressure++;
     best=std::max(best,extra);
     done+=sumHp(candidate,1-side)==0;
     legal++;
    }
    assert(sumHp(state,1-side)==original&&state.getElixirSpent(side)==0);
   }
   std::cout<<id<<'\t'<<(def.isEvolution?"evolution":def.isHero?"hero":"base")<<'\t'<<def.name
    <<'\t'<<(field?"with-actors":"empty")<<'\t'<<def.cost<<'\t'<<legal<<'\t'<<illegal<<'\t'<<pressure<<'\t'<<best<<'\t'<<done<<'\n'<<std::flush;
   assert(legal+illegal==1224);total+=legal;blocked+=illegal;
  }
 }
 std::cerr<<"non_mirror_spell_forms="<<spells.size()<<" two_board_states_two_teams_paid_casts="<<total
          <<" rejected_positions="<<blocked<<" no_mutation=true\n";
 for(int previous:{-1,3,7,0,2,116}){
  int actual=0,staticallyLegal=0,declaredWrong=0,expectedCost=previous<0?0:all.at(previous).cost+1;
  auto d=deck(mirrorId,previous);
  for(int side=0;side<2;side++){
   ClashEnv state(d,d,3600);state.seed(61);state.setCurrentTick(450);hand(state,side,d);
   if(previous>=0){
    step(state,side,1,7,yFor(11,side),1);
    assert(state.getElixirSpentOnCard(previous,side)==all.at(previous).cost);
    state.setElixirForTeam(side,10);
   }
   for(int y=0;y<34;y++)for(int x=0;x<18;x++){
    int py=yFor(y,side);
    bool nominal=state.isValidPlacementForCard(mirrorId,x,py,side);
    auto scene=state.snapshot();step(scene,side,0,x,py,1);
    int paid=scene.getElixirSpentOnCard(mirrorId,side);
    assert(paid==0||paid==expectedCost);
    if(nominal)staticallyLegal++;
    if(paid)actual++;
    if(nominal!=(paid>0))declaredWrong++;
   }
   assert(state.getElixirSpentOnCard(mirrorId,side)==0);
  }
  std::cerr<<"mirror_previous_id="<<previous<<" expected_paid_cost="<<expectedCost<<" nominal_legal="
           <<staticallyLegal<<" actual_paid="<<actual<<" disagreements="<<declaredWrong<<'\n';
 }
}
