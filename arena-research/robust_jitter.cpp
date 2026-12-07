#include "ClashEnv.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <climits>
#include <iostream>
#include <map>
#include <tuple>
#include <vector>
static const std::vector<int> deck{0,1,41,3,7,2,6,5};
static const std::array<int,8> costs{3,3,3,3,4,5,4,4};
static int hp(const ClashEnv&e){int p=0;for(int k=0;k<3;k++)p+=std::max(0,e.getTowerHp(0,k));return p;}
static void advance(ClashEnv&e,int n){if(n>0)e.stepSelfPlayFast(-1,0,0,-1,0,0,n);}
static float lane(float x,bool right){return right?17.0f-x:x;}
struct Score {int samples=0,worst=INT_MAX,worstSaved=INT_MAX,harm=0,preventAll=0;long long sum=0;};
int main(){
  const std::array<std::array<int,3>,2> towers{{{3052,109,8},{1400,50,8}}};
  const std::array<int,5> enemies{{0,2,45,2,2}};
  const std::array<const char*,5> names{{"knight","giant","balloon","giant+near-knight","giant+opposite-balloon"}};
  const std::array<int,8> waits{{0,2,3,5,7,8,10,12}};
  const std::array<float,2> fractions{{.72f,1.f}};
  long long trials=0;
  for(int family=0;family<5;family++){
    std::map<std::tuple<int,int,int,int>,Score> scores;
    int cases=0,pressure=0,baseMin=INT_MAX,baseMax=0,invalid=0;
    for(int right=0;right<2;right++)for(int spawn=0;spawn<2;spawn++)for(float fraction:fractions)for(auto t:towers){
      ClashEnv scene(deck,deck,3600);scene.seed(61);scene.setCurrentTick(300);scene.setElixirForTeam(0,10);
      for(int k=1;k<=2;k++)assert(scene.setTowerStats(0,k,t[0],t[1],t[2]));
      const int hits[]={1766,3968,1676,3968,3968};
      const float x=2.5f+2.2f*spawn,y=18.f+1.10f*spawn;
      scene.inject(enemies[family],lane(x,right),y,1,hits[family]*fraction,0);
      if(family==3)scene.inject(0,lane(x+1.4f,right),y-0.9f,1,1766*fraction,0);
      if(family==4)scene.inject(45,lane(3.f,!right),y+0.35f,1,1676*fraction,0);
      const int initial=hp(scene);auto hold=scene.snapshot();advance(hold,150);
      const int baseline=initial-hp(hold);cases++;pressure+=(baseline>0);
      baseMin=std::min(baseMin,baseline);baseMax=std::max(baseMax,baseline);
      for(int card=0;card<8;card++){
        std::vector<int> hand{deck[card]};for(int d:deck)if(d!=deck[card]&&hand.size()<4)hand.push_back(d);
        auto ready=scene.snapshot();assert(ready.setHandForTeam(0,hand));
        for(int delay:waits){
          auto at=ready.snapshot();advance(at,delay);
          for(int yy=0;yy<34;yy++)for(int xx=0;xx<18;xx++){
            float xpos=lane(float(xx),right);
            if(!at.isValidPlacementForCard(deck[card],xpos,float(yy),0)){invalid++;continue;}
            auto trial=at.snapshot();
            trial.stepSelfPlayFast(0,xpos,float(yy),-1,0,0,150-delay);
            assert(trial.getElixirSpentOnCard(deck[card],0)==costs[card]);
            const int after=initial-hp(trial), saved=baseline-after;
            const int ratio=baseline?int(10000LL*saved/baseline):(saved<0?-10000:0);
            auto&r=scores[{card,delay,xx,yy}];r.samples++;r.worst=std::min(r.worst,ratio);
            r.worstSaved=std::min(r.worstSaved,saved);r.sum+=ratio;r.harm+=saved<0;r.preventAll+=baseline>0&&after==0;
            trials++;
          }
        }
      }
      assert(hp(scene)==initial&&scene.getElixirSpent(0)==0);
    }
    std::cout<<names[family]<<" cases="<<cases<<" pressure="<<pressure<<" baseline="<<baseMin<<":"<<baseMax<<" illegal_checks="<<invalid<<"\n";
    std::array<std::tuple<int,int,int,int>,8> arg{};std::array<Score,8> best{};
    for(const auto& kv:scores){
      auto[c,d,x,y]=kv.first;
      if(d!=0&&d!=5&&d!=10)continue;
      // Exclude border choices when a one-cell projection error would land
      // on an illegal tile. Check the same intended action across scenarios.
      static const int dx[]={0,-1,1,0,0},dy[]={0,0,0,-1,1};
      Score r; r.samples=cases;r.preventAll=INT_MAX;bool valid=true;
      for(int dt : {-2,0,2})for(int i=0;i<5;i++){
        int actual=std::max(0,d+dt);
        auto spot=scores.find({c,actual,x+dx[i],y+dy[i]});
        if(spot==scores.end()||spot->second.samples!=cases){valid=false;continue;}
        const auto& j=spot->second;
        r.worst=std::min(r.worst,j.worst);
        r.worstSaved=std::min(r.worstSaved,j.worstSaved);
        r.sum+=j.sum;r.harm+=j.harm;r.preventAll=std::min(r.preventAll,j.preventAll);
      }
      if(!valid)continue;
      if(best[c].samples==0||std::tie(r.worst,r.sum)>std::tie(best[c].worst,best[c].sum)){best[c]=r;arg[c]=kv.first;}
    }
    int pick=-1;
    for(int c=0;c<8;c++)if(best[c].samples!=0){auto[i,d,x,y]=arg[c];auto&r=best[c];
      std::cout<<"  card="<<deck[c]<<" cost="<<costs[c]<<" cell="<<x<<","<<y<<" delay="<<d<<" worstBP="<<r.worst<<" minSaved="<<r.worstSaved<<" harm="<<r.harm<<" zeroDmg="<<r.preventAll<<"\n";
      if(r.worst<=0||r.harm!=0)continue;
      if(pick<0||std::make_tuple(r.worst,-costs[c],r.sum)>std::make_tuple(best[pick].worst,-costs[pick],best[pick].sum))pick=c;
    }
    std::cout<<"  robust_pick="<<(pick<0?-1:deck[pick])<<"\n"<<std::flush;
  }
  std::cout<<"jitter=+/-1 orthogonal tile,+/-2 ticks; verified_paid_trials="<<trials<<" no_mutation=true\n";
}
