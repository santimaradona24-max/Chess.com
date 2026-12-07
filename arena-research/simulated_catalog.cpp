#include "ClashEnv.h"
#include <algorithm>
#include <array>
#include <iostream>
#include <numeric>
#include <string>
#include <vector>
int main(){
 const std::vector<int> deck{0,1,41,3,7,2,6,5};
 ClashEnv simulated(deck,deck,3600); simulated.seed(61);
 const auto& all=CardRegistry::getInstance().getAllCards();
 std::vector<int> keys;for(auto& [id,_]:all)keys.push_back(id);std::sort(keys.begin(),keys.end());
 std::cerr<<"Catalog entries (simulator only): "<<keys.size()<<"\n";
 std::cout<<"sim_id\tname\tform\tcost\tability_cost\tcycle\tspell\tbuilding\tflying\tanywhere\trolling\town_side_only\tlegal_0\tlegal_1\tteam_mirror_differences\tmask_0_by_y\tmask_1_by_y\n";
 int total=0;int mirrors=0;
 for(int id:keys){
  const auto& c=all.at(id);
  std::string masks[2];int n[2]={0,0},diff=0;
  for(int y=0;y<ClashEnv::BOARD_HEIGHT;y++){
   if(y) {masks[0]+='/';masks[1]+='/';}
   for(int x=0;x<ClashEnv::BOARD_WIDTH;x++) {
    const bool a=simulated.isValidPlacementForCard(id,x,y,0),b=simulated.isValidPlacementForCard(id,x,y,1);
    masks[0]+=a?'1':'0';masks[1]+=b?'1':'0';n[0]+=a;n[1]+=b;
    const bool opposite=simulated.isValidPlacementForCard(id,x,ClashEnv::BOARD_HEIGHT-1-y,1);
    diff+=(a!=opposite);
    total+=2;
   }
  }
  mirrors+=diff;
  std::cout<<id<<'\t'<<c.name<<'\t'<<(c.isEvolution?"evolution":c.isHero?"hero":c.isChampion?"champion":"base")
           <<'\t'<<c.cost<<'\t'<<c.abilityElixirCost<<'\t'<<c.evolutionCycleThreshold
           <<'\t'<<c.isSpell<<'\t'<<c.isBuilding<<'\t'<<c.isFlying<<'\t'<<c.deployAnywhere<<'\t'<<(c.rollRange>0)<<'\t'<<c.castOwnSideOnly
           <<'\t'<<n[0]<<'\t'<<n[1]<<'\t'<<diff<<'\t'<<masks[0]<<'\t'<<masks[1]<<'\n';
 }
 std::cerr<<"team-card-cell queries="<<total<<" mirror mismatches="<<mirrors<<"\n";
}
