package org.arena.vision;

/**
 * One measured Electro Wizard preview center on the own castle terrain.
 * Never generalizes to other target cells, arenas, or a complete legal grid.
 * The caller must supply a unique, same-frame atlas vote, known live player
 * context and its own card/drag/session checks before displaying anything.
 */
public final class MeasuredPlacement {
    private MeasuredPlacement(){}
    private static final int W=384,H=806, BASE_X=284, BASE_Y=418;
    // Original player clip kzmtrkqn9m2f1 at 12fps, zero-based:
    // frame 100 saw the cyan Wizard square at (283,418) with atlas dx=-1,dy=0.
    // Independent later frame 127 saw that same square again before the holdout.
    // Floor reference (no preview here): frame 38, pose (0,0).
    // Frame 38 BILINEAR PNG SHA-256: e833dcc1fe0770d385d59fa1ff3d61c1246d70745e473c2d797f19d653176445
    private static final Patch BELOW=new Patch(270,424,19,18,
        "a2a2a29e969497979a9897969594959895795ca9a9a9a69b979c9d9e9d9c9998989797957b5ca9a9a9a69b989d9e9e9d9c9b989a"
        +"9897957d5ca9a9a9a69c9a9e9e9e9e9c9b989a9b98968863a9a9a9a69c9b9f9f9e9e9d9b98989a9897916ea9a9a9a69c9ca19f9e"
        +"9e9d9c9b9b9a9a98916ca9a9a9a69c9da2a09d9d9c9c9d9c9c9b9a8d65a9a9a9a69d9da3a3a09f9fa0a09f9d9b9a825fa9a9a9a8"
        +"9d9fa4a4a3a2a2a3a2a09e9d9b8061a9a9a9a89ea0a5a4a3a3a3a3a3a2a19e9c8061a9a9a9a99fa2a5a4a4a3a3a3a3a3a29f9d81"
        +"62a9a9a9a89fa2a5a4a4a4a3a3a3a3a2a19e8163a8a9a9a69ea1a4a5a4a4a3a3a3a3a2a19e8264a6a8a8a69e9ea3a4a5a4a4a4a3"
        +"a3a2a09e8364a5a5a5a49e9c9fa2a2a2a2a2a2a2a1a19e8263aaaaa49896979b9c9d9d9d9d9d9e9e9d9c8264aaabaa9f9aa1a5a6"
        +"a6a6a6a6a6a5a5a5a5976ea8a8aaa59aa3a8a9a9a9a9a9a9a9a8a9a99c6f"
    );
    private static final Patch FLANK=new Patch(245,419,25,25,
        "a5a5a5a6a4a4a4aaa286939c9d9d9d9d9d9fa1a2a2a2a2a2a4a5a4a5a6a8a8a6aaa388939c9d9d9d9d9e9fa1a1a2a2a2a3a4a3a3"
        +"a4a4a4a3a1a19c88949c9d9d9d9d9d9e9fa1a2a3a3a4a488898889898887868380949b9c9d9d9c9d9e9e9e9fa2a2a3a3706f6f6f"
        +"6f6e6e6e6d788f959697969696969797989a9a9b9a898989898988888783899a9e9fa19f9e9d9d9e9fa1a2a3a3a397969698999a"
        +"9a9a9595a3a6a6a7a7a7a6a7a7a8a8a9a9a9a99797989a9b9b9b9b9596a4a6a6a7a7a7a7a7a7a8a8a9a9a9a9979798999b9c9c9c"
        +"9696a4a6a6a7a7a7a7a7a7a8a9a9a9a9a997989a9a9b9c9c9d9796a4a6a6a7a7a7a7a7a7a9a9a9a9a9a9979a9b9b9d9f9f9e9897"
        +"a4a6a7a7a7a7a7a7a7a9a9a9a9a9a99b9c9c9c9fa2a2a09998a5a8a8a8a8a7a7a8a8a9a9a9a9a9a99d9d9d9d9fa2a2a19b9aa6a8"
        +"a8a8a8a7a7a8a8a9a9a9a9a9a99d9e9e9f9f9fa0a09b99a6a8a8a8a8a7a7a8a8a9a9a9a9a9a99d9ea0a0a09f9fa09b99a6a8a8a8"
        +"a8a7a7a8a8a9a9a9a9a9a99d9ea0a2a2a2a2a09b99a6a8a8a8a8a8a8a8a8a9a9a9a9a9a99d9fa2a3a3a3a3a29b99a5a8a8a8a8a8"
        +"a8a8a8a9a9a9a9a9a99d9ea2a3a3a3a3a09996a4a8a8a8a8a8a8a8a8a8a9a9a9a9a99d9ea0a3a3a2a3a19a96a3a6a6a6a6a6a6a6"
        +"a6a6a6a7a9a7a69b9c9f9f9f9f9f9c9693a1a8abaaaaa9aaaaabaaaaaaa9a8a597979898979797968e8a9ca6aaa9aaaaacadb0b0"
        +"b0b0afabaaa3a4a4a4a4a4a4a4988d9da8a8a8a8a8a9a9a9a9a9a9a9a9a9a6a8a9a9a9a8a8a69c8fa2a9a9a6a8a8a8a8a8a8a8a8"
        +"a8a8a8a6a8a9a9a9a7a7a69c8ea3aaa9a8a8a8a8a8a8a8a8a8a8a8a8a6a8a8a8a8a8a6a69b8da4abaaa8a8a8a8a8a8a8a8a8a8a8"
        +"a8"
    );

    public static final class Target {
        public final float x,y;
        public final String id="castle-own-right-wizard";
        private Target(float x,float y){this.x=x;this.y=y;}
    }

    public static Target locate(int[] rgb,ArenaAtlas.Vote vote){
        if(rgb==null||rgb.length!=W*H||vote==null||!"castle".equals(vote.arena)
            ||vote.dx< -7||vote.dx>7||vote.dy< -7||vote.dy>7)return null;
        int dx=vote.dx,dy=vote.dy;
        // Separate checks: actual nearby ground, sufficient unoccluded gray
        // surface at the target, no local red zone, no broad troop drag mask.
        if(BELOW.score(rgb,dx,dy)<.89||FLANK.score(rgb,dx,dy)<.89
            ||!visibleStone(rgb,BASE_X+dx,BASE_Y+dy)||troopDrag(rgb,dy))return null;
        return new Target(BASE_X+dx,BASE_Y+dy);
    }

    private static boolean visibleStone(int[] rgb,int x,int y){
        int neutral=0,red=0;
        for(int j=y-3;j<=y+3;j++)for(int i=x-4;i<=x+4;i++){
            int color=rgb[j*W+i],r=(color>>16)&255,g=(color>>8)&255,b=color&255;
            // Gray-lilac stone survives the Royal Giant's changing shadow.
            if(r>60&&r<210&&g-r>=-20&&g-r<=18&&b-r>=-8&&b-r<=38)neutral++;
            if(r-g>33&&r-b>25)red++;
        }
        return neutral>=32&&red<=8;
    }

    private static boolean troopDrag(int[] rgb,int dy){
        // The overlay border only; the fill alone is unreliable. Multiple
        // separated strips reject the red on a lone tower or projectile.
        for(int y=330+dy;y<398+dy;y++){
            int strong=0,sum=0;
            for(int strip=0;strip<5;strip++){
                int count=0;
                for(int x=35+strip*63;x<35+(strip+1)*63;x++){
                    int col=rgb[y*W+x],r=(col>>16)&255,g=(col>>8)&255,b=col&255;
                    if(r>190&&r-g>72&&r-b>50)count++;
                }
                if(count>=27)strong++;
                sum+=count;
            }
            if(strong>=4&&sum>=158)return true;
        }
        return false;
    }

    private static final class Patch {
        final int x,y,w,h;
        final double mean,norm;
        final int[] samples;
        Patch(int x,int y,int w,int h,String hex){
            this.x=x;this.y=y;this.w=w;this.h=h;
            if(hex.length()!=2*w*h)throw new IllegalArgumentException("patch size");
            samples=new int[w*h];
            int sum=0;
            for(int i=0;i<samples.length;i++){
                int v=Integer.parseInt(hex.substring(2*i,2*i+2),16);
                samples[i]=v;sum+=v;
            }
            mean=sum/(double)samples.length;
            double q=0;
            for(int v:samples){double d=v-mean;q+=d*d;}
            norm=Math.sqrt(q);
        }
        double score(int[] rgb,int dx,int dy){
            double dot=0;int sum=0,square=0,k=0;
            for(int j=0;j<h;j++)for(int i=0;i<w;i++){
                int color=rgb[(y+dy+j)*W+x+dx+i];
                int r=(color>>16)&255,g=(color>>8)&255,b=color&255;
                int v=(r*299+g*587+b*114+500)/1000;
                sum+=v;square+=v*v;dot+=v*(samples[k++]-mean);
            }
            return dot/(norm*Math.sqrt(Math.max(1.,square-sum*(double)sum/samples.length)));
        }
    }
}
