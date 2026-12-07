// Only asks a pinned host simulator's nominal placement predicate. No game inputs or outputs.
#include "ClashEnv.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <iostream>
#include <vector>

using Cells=std::array<bool,18*34>;
std::vector<int> Deck{0,1,41,3,7,2,6,5};
Cells cells(const ClashEnv& field,int card,int team){
    Cells mask{};
    for(int y=0;y<34;y++)for(int x=0;x<18;x++)
        mask[y*18+x]=field.isValidPlacementForCard(card,x,y,team);
    return mask;
}

struct Layout{const char* tag;int ownLeft,ownRight,foeLeft,foeRight;};
constexpr Layout states[]{
    {"intact",0,0,0,0},{"own-slot1-gone",1,0,0,0},{"own-slot2-gone",0,1,0,0},
    {"foe-slot1-gone",0,0,1,0},{"foe-slot2-gone",0,0,0,1},
    {"foe-both-princesses-gone",0,0,1,1},{"own-both-princesses-gone",1,1,0,0},
};

int main(){
    std::cout<<"id\tname\tspell\tanywhere\tbuilding\tteam\tstate\tintact\tnew_count\tremoved_count\tnew_beyond_river\tcoords_new\n";
    auto &registry=CardRegistry::getInstance();
    std::vector<int> ids;
    for(auto &[id,c]:registry.getAllCards())ids.push_back(id);
    std::sort(ids.begin(),ids.end());
    int queries=0,changed=0;
    for(int team:{0,1}){
      ClashEnv initial(Deck,Deck,3600);
      for(auto s:states){
        auto field=initial.snapshot();
        if(s.ownLeft)assert(field.destroyTower(team,1));
        if(s.ownRight)assert(field.destroyTower(team,2));
        if(s.foeLeft)assert(field.destroyTower(1-team,1));
        if(s.foeRight)assert(field.destroyTower(1-team,2));
        assert(field.getTowersAlive(team)==3-s.ownLeft-s.ownRight);
        assert(field.getTowersAlive(1-team)==3-s.foeLeft-s.foeRight);
        assert(initial.getTowersAlive(0)==3&&initial.getTowersAlive(1)==3);
        for(auto id:ids){
          auto *def=registry.getCard(id);assert(def);
          auto before=cells(initial,id,team),after=cells(field,id,team);
          int count=0,open=0,closed=0,beyond=0;
          std::string coordinates;
          for(int y=0;y<34;y++)for(int x=0;x<18;x++){
            int c=y*18+x;
            count+=before[c];
            if(!before[c]&&after[c]){
              if(!coordinates.empty())coordinates+=',';
              coordinates+=std::to_string(x)+':'+std::to_string(y);
              open++;
              beyond+=(team==0?y>18:y<15);
            }
            if(before[c]&&!after[c])closed++;
          }
          queries+=18*34;
          changed+=open+closed;
          std::cout<<id<<'\t'<<def->name<<'\t'<<def->isSpell<<'\t'<<def->deployAnywhere<<'\t'
                   <<def->isBuilding<<'\t'<<team<<'\t'<<s.tag<<'\t'<<count<<'\t'<<open<<'\t'<<closed
                   <<'\t'<<beyond<<'\t'<<coordinates<<'\n';
        }
      }
    }
    std::cerr<<"registered="<<ids.size()<<" queries="<<queries<<" changed="<<changed<<'\n';
}
