#include "ClashEnv.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <iostream>
#include <string>
#include <vector>

// Pinned offline simulator only. Do not turn a legal cell here into live advice.
int main(){
    constexpr int columns=ClashEnv::BOARD_WIDTH, rows=ClashEnv::BOARD_HEIGHT;
    const std::vector<int> deck{0,1,41,3,7,2,6,5};
    ClashEnv original(deck,deck,3600);original.seed(61);original.setCurrentTick(300);
    const auto& all=CardRegistry::getInstance().getAllCards();
    int cage=-1;
    std::vector<int> ids;
    for(auto& [id,definition]:all){
        ids.push_back(id);
        if(definition.name=="Goblin Cage"&&!definition.isEvolution)cage=id;
    }
    assert(cage>=0);
    std::sort(ids.begin(),ids.end());
    std::array<std::string,3> cases{"left-down","right-down","both-down"};
    std::cout<<"state\tsim_id\tform_name\tblue_own_tower_loss_gains\tred_own_tower_loss_gains"
              <<"\tblue_enemy_tower_loss_gains\tred_enemy_tower_loss_gains\tordinary_enemy_half_gains\tnewly_blocked\n";
    unsigned long checks=0,mirror=0,ordinaryEnemyHalfBefore=0,ordinaryEnemyHalfAfter=0,ordinaryEnemyHalfGained=0;
    for(int which=0;which<3;which++){
        std::array<ClashEnv,2> env{original.snapshot(),original.snapshot()};
        for(int target=0;target<2;target++){
            if(which!=1)assert(env[target].destroyTower(target,1));
            if(which!=0)assert(env[target].destroyTower(target,2));
            assert(env[target].getTowersAlive(target)==(which==2?1:2));
            assert(original.getTowersAlive(target)==3);
        }
        for(int id:ids){
            const auto& c=all.at(id);
            unsigned ordinaryGain=0,blueOwn=0,redOwn=0,blueOpponent=0,redOpponent=0,loss=0;
            for(int y=0;y<rows;y++)for(int x=0;x<columns;x++){
                for(int team=0;team<2;team++){
                    bool a=original.isValidPlacementForCard(id,x,y,team);
                    bool b=env[1-team].isValidPlacementForCard(id,x,y,team); // enemy tower fell
                    bool d=env[team].isValidPlacementForCard(id,x,y,team); // own tower fell
                    const bool flipped=env[team].isValidPlacementForCard(id,x,rows-1-y,1-team);
                    mirror+=b!=flipped;
                    checks+=4;
                    loss+=(a&&!b)+(a&&!d);
                    if(!a&&b){if(team)redOpponent++;else blueOpponent++;}
                    if(!a&&d){if(team)redOwn++;else blueOwn++;}
                    bool cross=team==0 ? y>=rows/2+1 : y<=rows/2-2;
                    if(!c.isSpell&&!c.deployAnywhere&&cross){
                        ordinaryEnemyHalfBefore+=a;ordinaryEnemyHalfAfter+=b;
                        ordinaryGain+=!a&&b;
                    }
                }
            }
            ordinaryEnemyHalfGained+=ordinaryGain;
            std::cout<<cases[which]<<'\t'<<id<<'\t'<<c.name<<'\t'<<blueOwn<<'\t'<<redOwn<<'\t'
                     <<blueOpponent<<'\t'<<redOpponent<<'\t'<<ordinaryGain<<'\t'<<loss<<'\n';
        }
    }
    for(int side=0;side<2;side++){
        auto obstructed=original.snapshot();
        const float y=side==0 ? 10.f : rows-1-10.f;
        obstructed.inject(cage,8.f,y,side,-1.f,0);
        obstructed.stepSelfPlayFast(-1,0,0,-1,0,0,1);
        unsigned losses=0,spellLosses=0,gains=0;
        for(int id:ids){
            const auto& c=all.at(id);
            for(int i=0;i<rows;i++)for(int x=0;x<columns;x++){
                for(int team=0;team<2;team++){
                    bool a=original.isValidPlacementForCard(id,x,i,team);
                    bool b=obstructed.isValidPlacementForCard(id,x,i,team);
                    losses+=a&&!b;spellLosses+=a&&!b&&c.isSpell;gains+=!a&&b;checks+=2;
                }
            }
        }
        assert(losses>0&&spellLosses==0&&gains==0);
        std::cerr<<"building_side="<<side<<" now_blocked="<<losses<<" spell_blocked="<<spellLosses<<" new_legal="<<gains<<'\n';
    }
    std::cerr<<"queries="<<checks<<" mirror_discrepancies="<<mirror<<" ordinary_enemy_half_before="
             <<ordinaryEnemyHalfBefore<<" after="<<ordinaryEnemyHalfAfter<<" newly_legal="<<ordinaryEnemyHalfGained<<'\n';
    assert(mirror==0&&ordinaryEnemyHalfBefore==0&&ordinaryEnemyHalfAfter==0&&ordinaryEnemyHalfGained==0);
}
