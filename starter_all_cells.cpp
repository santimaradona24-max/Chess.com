// Offline, historical model; no advice integration, game control, or live legal mask.
#include "ClashEnv.h"
#include <array>
#include <cassert>
#include <iostream>
#include <string_view>
#include <vector>
using Hand=std::vector<int>;
const Hand Deck{0,1,41,3,7,2,6,5};
const std::array<int,8> Price{3,3,3,3,4,5,4,4};
struct Threat {const char* name; int first,second; bool split;};
constexpr Threat scenarios[]{
    {"empty",-1,-1,false},{"knight",0,-1,false},{"giant",2,-1,false},
    {"mini-pekka",5,-1,false},{"archers",1,-1,false},{"musketeer",6,-1,false},
    {"minions",41,-1,false},{"knight-and-minions",0,41,false},
    {"knight-and-opposite-giant",0,2,true},{"giant-and-musketeer",2,6,false}
};
float mirror(float x,bool right){return right?17.f-x:x;}
int hp(const ClashEnv& env,int team){
    int out=0;for(int k=0;k<3;k++)out+=std::max(0,env.getTowerHp(team,k));return out;
}
int live(const ClashEnv& env,int team){
    int n=0;for(const auto& x:env.getUnits())n+=(x.team==team&&!x.tower&&x.targetable);return n;
}
void advance(ClashEnv& env,int ticks){if(ticks>0)env.stepSelfPlayFast(-1,0,0,-1,0,0,ticks);}
int main(){
    std::cout<<"threat\tcard\tcost\tx_relative\trow\tpaid\trejected\tzero_pre\tzero_late\tworse_late"
               "\tcleared_late\town_loss_late\tmin_late_hp_saved\tenemy_hp_delta_late\n";
    int paid=0,rejected=0;
    struct Variant {ClashEnv before;int origin,preDamage,lateDamage,lateFoeHp,towers0;bool right;int delay;};
    for(auto pattern:scenarios)for(int ci=0;ci<8;ci++){
        int group=ci/4;
        Hand own(Deck.begin()+group*4,Deck.begin()+group*4+4);
        std::vector<Variant> v;
        // One scenario affects board state but never pretends to recover the real
        // card levels. Two sides, two pause lengths, two tower-strength settings.
        for(bool right:{false,true})for(bool low:{false,true})for(int delay:{0,12}){
            ClashEnv env(Deck,Deck,3600);
            env.seed(61);env.setCurrentTick(300);
            env.setElixirForTeam(0,10);env.setElixirForTeam(1,10);
            assert(env.setHandForTeam(0,own));
            if(low)for(int k=1;k<=2;k++)assert(env.setTowerStats(0,k,1400,50,8));
            if(pattern.first>=0)env.inject(pattern.first,mirror(3.5f,right),20.25f,1,-1,0);
            if(pattern.second>=0)env.inject(pattern.second,mirror(3.0f,right!=pattern.split),23.5f,1,-1,0);
            const int origin=hp(env,0);
            auto hold=env.snapshot();
            advance(hold,120);
            const int preDamage=origin-hp(hold,0);
            advance(hold,300);
            v.push_back({env.snapshot(),origin,preDamage,origin-hp(hold,0),hp(hold,1),env.getTowersAlive(0),right,delay});
        }
        for(int y=0;y<34;y++)for(int x=0;x<18;x++){
            int valid=0,invalid=0,zeroPre=0,zeroLate=0,worse=0,cleared=0,lost=0,minSaved=999999,maxDamageDelta=-999999;
            for(auto &variant:v){
                auto playing=variant.before.snapshot();
                advance(playing,variant.delay);
                const float laneX=mirror(static_cast<float>(x),variant.right);
                if(!playing.isValidPlacementForCard(Deck[ci],laneX,y,0)){invalid++;rejected++;continue;}
                playing.stepSelfPlayFast(ci%4,laneX,y,-1,0,0,120-variant.delay);
                assert(playing.getElixirSpentOnCard(Deck[ci],0)==Price[ci]);
                assert(playing.getElixirSpent(1)==0);
                const int partial=variant.origin-hp(playing,0);
                advance(playing,300);
                const int late=variant.origin-hp(playing,0);
                const int saved=variant.lateDamage-late;
                valid++;paid++;
                zeroPre+=partial==0;zeroLate+=late==0;
                worse+=saved<0;
                lost+=playing.getTowersAlive(0)<variant.towers0;
                cleared+=live(playing,1)==0;
                minSaved=std::min(saved,minSaved);
                maxDamageDelta=std::max(maxDamageDelta,variant.lateFoeHp-hp(playing,1));
                assert(variant.origin==hp(variant.before,0)&&variant.before.getElixirSpent(0)==0);
            }
            assert(valid+invalid==8);
            std::cout<<pattern.name<<'\t'<<Deck[ci]<<'\t'<<Price[ci]<<'\t'<<x<<'\t'<<y<<'\t'
                     <<valid<<'\t'<<invalid<<'\t'<<zeroPre<<'\t'<<zeroLate<<'\t'<<worse<<'\t'<<cleared
                     <<'\t'<<lost<<'\t'<<(valid?minSaved:0)<<'\t'<<(valid?maxDamageDelta:0)<<'\n';
        }
    }
    assert(paid+rejected==10*8*18*34*8);
    std::cerr<<"paid="<<paid<<" simulator_rejected="<<rejected<<'\n';
}
