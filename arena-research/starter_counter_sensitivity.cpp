// Offline falsification exercise. Sim coordinates are NOT touch points.
#include "ClashEnv.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <iostream>
#include <vector>
using V=std::vector<int>;
const V deck{0,1,41,3,7,2,6,5}, exactHand{41,2,5,6};
static int hp(const ClashEnv& e){int n=0;for(int k=0;k<3;k++)n+=std::max(0,e.getTowerHp(0,k));return n;}
static void idle(ClashEnv&e,int t){if(t>0)e.stepSelfPlayFast(-1,0,0,-1,0,0,t);}
static float xFor(float x,int right){return right?17-x:x;}
static int enemyAlive(const ClashEnv& e){
 int n=0;for(const auto& u:e.getUnits())n+=u.team==1&&!u.tower&&u.targetable;
 return n;
}
struct Sum{int press=0,zero=0,harm=0,noGain=0,liveAt120=0,zeroAt240=0,harmAt240=0,liveAt240=0; int minSave=100000;};
int main(){
 const std::array<int,4> cost{3,5,4,4};
 int paid=0,skip=0;
 std::cout<<"scenario\tdefender_sim_id\tapprox_y\tpressure_trials\tzero_damage\tno_improvement\tworse_than_hold\tworst_hp_saved\tenemies_alive_cases_at_120_ticks\tzero_damage_at_240_ticks\tworse_than_hold_at_240_ticks\tenemies_alive_cases_at_240_ticks\n";
 for(auto scenario:{"knight-only","hostile-minions","hostile-musketeer","friendly-already-present"})
 for(int spot:{15,11})for(int card=0;card<4;card++){
  Sum totals;
  for(int side=0;side<2;side++)
  for(int tier:{0,1})
  for(float foeY:{17.25f,18.5f,20.25f})
  for(float foeX:{2.5f,3.5f,4.5f}){
   ClashEnv model(deck,deck,3600);model.seed(61);model.setCurrentTick(300);model.setElixirForTeam(0,10);
   if(tier==0)for(int k=1;k<=2;k++)assert(model.setTowerStats(0,k,1400,50,8));
   assert(model.setHandForTeam(0,exactHand));
   model.inject(0,xFor(foeX,side),foeY,1,-1,0);
   std::string tag=scenario;
   if(tag=="hostile-minions")model.inject(41,xFor(foeX+1,side),foeY+1.25f,1,-1,0);
   if(tag=="hostile-musketeer")model.inject(6,xFor(foeX+1,side),foeY+2.25f,1,-1,0);
   if(tag=="friendly-already-present"){model.inject(0,xFor(4,side),13,0,-1,0);model.inject(6,xFor(5,side),11,0,-1,0);}
   int original=hp(model);auto hold=model.snapshot();idle(hold,120);
   int base=original-hp(hold);
   idle(hold,120);const int base240=original-hp(hold);
   for(int dt:{0,2,6,12})
   for(auto [dx,dy]:std::array<std::pair<int,int>,5>{{{0,0},{1,0},{-1,0},{0,1},{0,-1}}}){
    auto candidate=model.snapshot();idle(candidate,dt);
    if(!candidate.isValidPlacementForCard(exactHand[card],xFor(3+dx,side),spot+dy,0)){skip++;continue;}
    candidate.stepSelfPlayFast(card,xFor(3+dx,side),spot+dy,-1,0,0,120-dt);
    assert(candidate.getElixirSpentOnCard(exactHand[card],0)==cost[card]);
    paid++;
    int damage=original-hp(candidate),save=base-damage;
    totals.press+=base>0;
    totals.zero+=base>0&&damage==0;
    totals.harm+=save<0;
    totals.noGain+=base>0&&save==0;
    totals.minSave=std::min(totals.minSave,save);
    totals.liveAt120+=enemyAlive(candidate)>0;
    idle(candidate,120);
    int damage240=original-hp(candidate);
    totals.zeroAt240+=base240>0&&damage240==0;
    totals.harmAt240+=damage240>base240;
    totals.liveAt240+=enemyAlive(candidate)>0;
   }
   assert(hp(model)==original&&model.getElixirSpent(0)==0);
  }
  std::cout<<scenario<<'\t'<<exactHand[card]<<'\t'<<spot<<'\t'<<totals.press<<'\t'<<totals.zero<<'\t'<<totals.noGain<<'\t'<<totals.harm<<'\t'<<totals.minSave<<'\t'<<totals.liveAt120<<'\t'<<totals.zeroAt240<<'\t'<<totals.harmAt240<<'\t'<<totals.liveAt240<<'\n';
 }
 std::cerr<<"paid_and_verified="<<paid<<" rejected_tiles="<<skip<<" no_mutation=true\n";
}
