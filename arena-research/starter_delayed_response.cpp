// Host-only sensitivity with matched future opponent action, no game automation.
#include "ClashEnv.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <iostream>
#include <limits>
#include <string_view>
#include <vector>

using Cards=std::vector<int>;
const Cards deck{0,1,41,3,7,2,6,5}, ownHand{41,2,5,6};
const std::array<int,4> ownCost{3,5,4,4};
struct Reply {const char* tag; int id,cost,slot; bool spell,cross;};
constexpr Reply replies[]{
    {"none",-1,0,-1,false,false},
    {"arrows",3,3,0,true,false},
    {"fireball",7,4,1,true,false},
    {"late-minions",41,3,2,false,false},
    {"late-musketeer",6,4,3,false,false},
    {"opposite-giant",2,5,0,false,true}
};
struct Totals {
    int paid=0,rejected=0,replyRejected=0,neutral=0,zero=0,better=0,worse=0,
        survives=0,enemyClear=0,killedTower=0;
    int minSaved=std::numeric_limits<int>::max();
};
int towerHp(const ClashEnv& e){int hp=0;for(int k=0;k<3;k++)hp+=std::max(0,e.getTowerHp(0,k));return hp;}
bool lostPrincess(const ClashEnv& e){return e.getTowerHp(0,1)<=0||e.getTowerHp(0,2)<=0;}
int stillAlive(const ClashEnv& e,int team){int n=0;for(const auto& u:e.getUnits())n+=u.team==team&&!u.tower&&u.targetable;return n;}
float laneX(float x,bool right){return right?17.f-x:x;}
void wait(ClashEnv& e,int t){if(t>0)e.stepSelfPlayFast(-1,0,0,-1,0,0,t);}

int main(int argc,char** argv){
    bool second=argc==2&&std::string_view(argv[1])=="--second-row";
    if(argc!=1&&!second){std::cerr<<"Usage: starter-delayed [--second-row]\n";return 2;}
    const std::vector<int> rows=second?std::vector<int>{14}:std::vector<int>{11,15};
    const int col=second?4:3;
    int verified=0,rejected=0,discarded=0;
    std::cout<<"reply\tdefender\trow_model\tverified\tblocked_own\tblocked_reply\tno_pressure_hold\tzero_damage\tbetter_than_hold\tworse_than_hold\tworst_hp_saved\tally_any_survives\tenemy_cleared\tprincess_lost\n";
    for(const auto& rep:replies)
    for(int c=0;c<4;c++)
    for(int row:rows){
        Totals sum;
        for(bool right:{false,true})
        for(int tower:{0,1})
        for(float foeX:{2.5f,3.5f,4.5f})
        for(float foeY:{17.25f,18.5f,20.25f})
        for(int blueAt:{0,6,12})
        for(int redAt:{18,36,60})
        for(int dx:{-1,0,1}){
            ClashEnv scene(deck,deck,3600);
            scene.seed(61);scene.setCurrentTick(300);
            scene.setElixirForTeam(0,10);scene.setElixirForTeam(1,10);
            assert(scene.setHandForTeam(0,ownHand));
            assert(scene.setHandForTeam(1,{rep.cross?2:3,7,41,6}));
            if(tower==0)for(int k:{1,2})assert(scene.setTowerStats(0,k,1400,50,8));
            scene.inject(0,laneX(foeX,right),foeY,1,-1,0);

            const float x=laneX(col+dx,right);
            const float rx=rep.spell?x:laneX(3,rep.cross?!right:right);
            const float ry=rep.spell?(row+(rep.id==7?1:0)):22.f;
            const int start=towerHp(scene);
            auto play=scene.snapshot();
            auto hold=scene.snapshot();
            wait(play,blueAt);
            if(!play.isValidPlacementForCard(ownHand[c],x,row,0)){
                sum.rejected++;rejected++;continue;
            }
            play.stepSelfPlayFast(c,x,row,-1,0,0,redAt-blueAt);
            assert(play.getElixirSpentOnCard(ownHand[c],0)==ownCost[c]);
            wait(hold,redAt);
            if(rep.id>=0){
                if(!play.isValidPlacementForCard(rep.id,rx,ry,1)
                    ||!hold.isValidPlacementForCard(rep.id,rx,ry,1)){
                    sum.replyRejected++;discarded++;continue;
                }
                // team 1 self-play input is in the mirrored Y coordinate space.
                play.stepSelfPlayFast(-1,0,0,rep.slot,rx,33.f-ry,240-redAt);
                hold.stepSelfPlayFast(-1,0,0,rep.slot,rx,33.f-ry,240-redAt);
                assert(play.getElixirSpentOnCard(rep.id,1)==rep.cost);
                assert(hold.getElixirSpentOnCard(rep.id,1)==rep.cost);
            }else{
                wait(play,240-redAt);wait(hold,240-redAt);
            }
            assert(towerHp(scene)==start&&scene.getElixirSpent(0)==0&&scene.getElixirSpent(1)==0);
            const int damage=start-towerHp(play), holdDamage=start-towerHp(hold);
            const int saved=holdDamage-damage;
            sum.paid++;verified++;
            sum.neutral+=holdDamage<=0;
            sum.zero+=damage==0;
            sum.better+=saved>0;
            sum.worse+=saved<0;
            sum.minSaved=std::min(sum.minSaved,saved);
            sum.survives+=stillAlive(play,0)>0;
            sum.enemyClear+=stillAlive(play,1)==0;
            sum.killedTower+=lostPrincess(play);
        }
        assert(sum.paid+sum.rejected+sum.replyRejected==972);
        std::cout<<rep.tag<<'\t'<<ownHand[c]<<'\t'<<row<<'\t'<<sum.paid<<'\t'<<sum.rejected<<'\t'
                 <<sum.replyRejected<<'\t'<<sum.neutral<<'\t'<<sum.zero<<'\t'<<sum.better<<'\t'
                 <<sum.worse<<'\t'<<sum.minSaved<<'\t'<<sum.survives<<'\t'<<sum.enemyClear<<'\t'<<sum.killedTower<<'\n';
    }
    assert(verified+rejected+discarded==972*6*4*static_cast<int>(rows.size()));
    std::cerr<<"matched="<<verified<<" blocked-own="<<rejected<<" blocked-reply="<<discarded<<'\n';
}
