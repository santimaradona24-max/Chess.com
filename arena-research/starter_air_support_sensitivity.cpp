// Archived open simulator only. No device input, connection or Arena code.
#include "ClashEnv.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <iostream>
#include <limits>
#include <vector>

static const std::vector<int> Deck{0,1,41,3,7,2,6,5};
struct Reply{const char* name;int id;int slot;int price;};
static constexpr Reply Replies[]={{"none",-1,-1,0},{"arrows",3,0,3},{"fireball",7,1,4},{"opposite-giant",2,0,5}};
static constexpr int H[]={120,240,480};
struct Outcome{
  int samples=0,same=0,better=0,worse=0,zeroWithout=0,zeroWith=0,blueSurvives=0,rivalCleared=0,
      bothClear=0,onlyClearWith=0,onlyClearWithout=0,worst=std::numeric_limits<int>::max();
};
float lane(float x,bool right){return right?17.f-x:x;}
int hp(const ClashEnv& s){int n=0;for(int i=0;i<3;i++)n+=std::max(0,s.getTowerHp(0,i));return n;}
int troops(const ClashEnv& s,int color){
    int n=0;for(const auto& u:s.getUnits()) n+=u.team==color&&!u.tower&&u.targetable;
    return n;
}
void tick(ClashEnv& s,int t){if(t>0)s.stepSelfPlayFast(-1,0,0,-1,0,0,t);}
int main(){
    int ok=0,blocked=0,badReply=0;
    std::cout<<"support\trow\tenemy_reply\thorizon\tpaired\thold_zero\tplay_zero\tbetter\tsame\tworse\tclear_both\tclear_only_play\tclear_only_hold\tclear_play\town_any_survives\tworst_saved\n";
    for(int support:{0,1,2,3})for(int row:{14,15})for(auto rep:Replies){
        std::array<Outcome,3> o{};
        for(int elixir:{4,10})for(bool right:{false,true})for(bool weaker:{false,true})
        for(float foeX:{2.5f,3.5f,4.5f})for(float foeY:{17.5f,19.5f})
        for(int at:{0,10})for(int redAt:{26,52})for(int col:{2,3,4}){
            ClashEnv base(Deck,Deck,3600);
            base.seed(917);base.setCurrentTick(300);
            base.setElixirForTeam(0,elixir);base.setElixirForTeam(1,10);
            assert(base.setHandForTeam(0,{41,0,6,5}));
            assert(base.setHandForTeam(1,{rep.id==2?2:3,7,41,6}));
            if(weaker)for(int t:{1,2})assert(base.setTowerStats(0,t,1400,50,8));
            base.inject(0,lane(foeX,right),foeY,1,-1,0);
            if(support>=1)base.inject(0,lane(4.5f,support==3?!right:right),13.5f,0,-1,0);
            if(support>=2)base.inject(6,lane(5.5f,support==3?!right:right),10.5f,0,-1,0);
            const int initial=hp(base);
            auto hold=base.snapshot(),play=base.snapshot();
            const float x=lane(float(col),right);
            tick(play,at);
            if(!play.isValidPlacementForCard(41,x,row,0)){blocked++;continue;}
            play.stepSelfPlayFast(0,x,row,-1,0,0,redAt-at);
            assert(play.getElixirSpentOnCard(41,0)==3);
            tick(hold,redAt);
            int passed=redAt;
            if(rep.id>=0){
                float y=rep.id==2?22.f:float(row)+(rep.id==7?1.f:0.f);
                float rx=rep.id==2?lane(3.f,!right):x;
                if(!hold.isValidPlacementForCard(rep.id,rx,y,1)||!play.isValidPlacementForCard(rep.id,rx,y,1)){badReply++;continue;}
                hold.stepSelfPlayFast(-1,0,0,rep.slot,rx,33.f-y,1);
                play.stepSelfPlayFast(-1,0,0,rep.slot,rx,33.f-y,1);
                passed++;
                assert(hold.getElixirSpentOnCard(rep.id,1)==rep.price&&play.getElixirSpentOnCard(rep.id,1)==rep.price);
            }
            assert(base.getElixirSpent(0)==0&&base.getElixirSpent(1)==0&&hp(base)==initial);
            for(int q=0;q<3;q++){
                tick(play,H[q]-passed);tick(hold,H[q]-passed);passed=H[q];
                const int a=initial-hp(play),b=initial-hp(hold);
                int n=troops(play,1), m=troops(hold,1);
                auto& out=o[q];out.samples++;
                out.same+=(a==b);out.better+=(a<b);out.worse+=(a>b);
                out.zeroWith+=(a==0);out.zeroWithout+=(b==0);
                out.rivalCleared+=(n==0);out.blueSurvives+=(troops(play,0)>0);
                out.bothClear+=(n==0&&m==0);out.onlyClearWith+=(n==0&&m>0);out.onlyClearWithout+=(n>0&&m==0);
                out.worst=std::min(out.worst,b-a);
            }
            ++ok;
        }
        for(int i=0;i<3;i++){
            const auto& x=o[i];assert(x.better+x.same+x.worse==x.samples);
            std::cout<<support<<'\t'<<row<<'\t'<<rep.name<<'\t'<<H[i]<<'\t'<<x.samples<<'\t'
                <<x.zeroWithout<<'\t'<<x.zeroWith<<'\t'<<x.better<<'\t'<<x.same<<'\t'<<x.worse
                <<'\t'<<x.bothClear<<'\t'<<x.onlyClearWith<<'\t'<<x.onlyClearWithout<<'\t'
                <<x.rivalCleared<<'\t'<<x.blueSurvives<<'\t'<<x.worst<<'\n';
        }
    }
    assert(ok+blocked+badReply==18432);
    std::cerr<<"paid="<<ok<<" blocked-own="<<blocked<<" blocked-reply="<<badReply<<'\n';
}
