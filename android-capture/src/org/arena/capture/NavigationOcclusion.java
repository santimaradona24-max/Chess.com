package org.arena.capture;

/**
 * Strong three-button system navigation witness on the registered Starter HUD.
 * One white digit, a swipe handle, or a brief faded control is not evidence.
 */
final class NavigationOcclusion {
    private NavigationOcclusion(){}
    static boolean present(int[] hud){
        if(hud==null||hud.length!=PlayerHud.WIDTH*PlayerHud.HEIGHT)return false;
        if(count(hud,331,358,126,155)<50||count(hud,222,259,130,156)<34)return false;
        for(int dy=-4;dy<=4;dy++)for(int dx=-4;dx<=4;dx++){
            if(shifted(hud,125,143,134,146,dx,dy)<174)continue;
            if(shifted(hud,226,231,135,144,dx,dy)<10||
               shifted(hud,249,255,135,144,dx,dy)<10||
               shifted(hud,234,247,149,152,dx,dy)<14)continue;
            if(shifted(hud,340,354,138,142,dx,dy)>=40&&
               shifted(hud,335,341,137,142,dx,dy)>=10&&
               shifted(hud,335,341,130,134,dx,dy)+shifted(hud,335,341,146,150,dx,dy)<=7)return true;
        }
        return false;
    }
    private static int shifted(int[] hud,int left,int right,int top,int bottom,int dx,int dy){
        return count(hud,left+dx,right+dx,top+dy,bottom+dy);
    }
    private static int count(int[] hud,int left,int right,int top,int bottom){
        int sum=0;
        for(int y=top;y<bottom;y++)for(int x=left;x<right;x++){
            int p=hud[y*PlayerHud.WIDTH+x],r=p>>16&255,g=p>>8&255,b=p&255;
            int low=Math.min(r,Math.min(g,b)),high=Math.max(r,Math.max(g,b));
            if(low>120&&high-low<40)sum++;
        }
        return sum;
    }
}
