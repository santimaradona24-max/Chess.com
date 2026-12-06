package org.arena.vision;

import java.io.*;
import java.util.*;

/** Raw video replay plus withheld/altered scene controls for the local castle point. */
public final class MeasuredPlacementReplay {
    static final int W=384,H=806;
    static void check(boolean value,String name){if(!value)throw new AssertionError(name);}
    static void box(int[] rgb,int x,int y,int w,int h,int color){
        for(int j=y;j<y+h;j++)Arrays.fill(rgb,j*W+x,j*W+x+w,color);
    }
    static int[] shift(int[] rgb,int dx,int dy){
        int[] result=new int[W*H];
        int x0=Math.max(0,-dx),length=W-Math.abs(dx);
        for(int y=Math.max(0,-dy);y<Math.min(H,H-dy);y++)
            System.arraycopy(rgb,y*W+x0,result,(y+dy)*W+x0+dx,length);
        return result;
    }
    public static void main(String[] args)throws Exception{
        Map<String,LocalAnchor> banks=new LinkedHashMap<>();
        for(String name:new String[]{"castle","dungeon","metal"})
            try(InputStream input=new FileInputStream(args[0]+"/"+name+".bin")){
                banks.put(name,new LocalAnchor(input));
            }
        ArenaAtlas atlas=new ArenaAtlas(banks);
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        byte[] packed=new byte[W*H*3];
        int n=in.readInt(),accepted=0,usable=0,rejected=0,witnesses=0,repacked=0,repackedTotal=0;
        int[] control=null;
        ArenaAtlas.Vote controlVote=null;
        List<String> yes=new ArrayList<>(),no=new ArrayList<>(),spells=new ArrayList<>();
        for(int i=0;i<n;i++){
            int kind=in.readUnsignedByte(),x=in.readShort(),y=in.readShort();
            String id=in.readUTF();
            in.readFully(packed);
            int[] rgb=new int[W*H];
            for(int p=0,k=0;p<rgb.length;p++,k+=3)
                rgb[p]=((packed[k]&255)<<16)|((packed[k+1]&255)<<8)|(packed[k+2]&255);
            ArenaAtlas.Vote vote=atlas.read(rgb);
            MeasuredPlacement.Target target=MeasuredPlacement.locate(rgb,vote);
            if(kind==2){
                check(vote!=null&&"castle".equals(vote.arena),"witness unregistered "+id);
                check(284+vote.dx==x&&418+vote.dy==y,"witness mismatch "+id);
                check(target==null,"pre-existing drag not suppressed "+id);
                witnesses++;
            }else if(kind==1){
                usable++;
                if(target!=null){
                    check(vote!=null&&"castle".equals(vote.arena),"other scene "+id);
                    check(target.x==284+vote.dx&&target.y==418+vote.dy,"placement coordinate "+id);
                    check(target.x>250&&target.x<310&&target.y>400&&target.y<440,"outside local verified envelope "+id);
                    accepted++;
                    yes.add(id+"@"+target.x+","+target.y);
                    if(control==null){control=rgb;controlVote=vote;}
                }else no.add(id);
            }else if(kind==4){
                repackedTotal++;
                if(target!=null){
                    check(Math.abs(target.x-283)<=2&&Math.abs(target.y-418)<=2,"resampling moved the target "+id);
                    repacked++;
                }
            }else if(kind==3){
                // A spell may be previewed far away without tinting troop placement zones.
                // The caller must still fail closed on the blank hand slot.
                if(target!=null)spells.add(id);
            }else{
                check(target==null,"foreign vote leaked "+id);
                check(MeasuredPlacement.locate(rgb,new ArenaAtlas.Vote("castle",0,0))==null,
                    "forged/stale castle vote leaked "+id);
                rejected++;
            }
        }
        check(control!=null&&controlVote!=null,"missing held-out positive");
        check(MeasuredPlacement.locate(control,null)==null,"missing atlas accepted");
        check(MeasuredPlacement.locate(control,new ArenaAtlas.Vote("metal",0,0))==null,"wrong profile accepted");
        check(MeasuredPlacement.locate(control,new ArenaAtlas.Vote("castle",Integer.MIN_VALUE,0))==null,"invalid pose accepted");
        check(MeasuredPlacement.locate(new int[3],controlVote)==null,"wrong viewport accepted");
        int[] moved=shift(control,4,-3);
        ArenaAtlas.Vote movedVote=atlas.read(moved);
        MeasuredPlacement.Target movedHere=MeasuredPlacement.locate(moved,movedVote);
        check(movedHere!=null&&movedHere.x==284+controlVote.dx+4&&movedHere.y==418+controlVote.dy-3,
            "same target didn't follow a translated capture");
        check(MeasuredPlacement.locate(moved,controlVote)==null,"stale pose from previous viewport accepted");
        int x=284+controlVote.dx,y=418+controlVote.dy;
        int[] blocked=control.clone();
        box(blocked,x-4,y-3,9,7,0xc04aaf);
        check(MeasuredPlacement.locate(blocked,controlVote)==null,"visible target occlusion accepted");
        blocked=control.clone();
        box(blocked,x-4,y-3,9,7,0xcc5f59);
        check(MeasuredPlacement.locate(blocked,controlVote)==null,"visibly restricted target accepted");
        blocked=control.clone();
        box(blocked,35,355,315,3,0xf04435);
        check(MeasuredPlacement.locate(blocked,controlVote)==null,"broad active troop drag accepted");
        blocked=control.clone();
        box(blocked,244+controlVote.dx,419+controlVote.dy,25,25,0x96969e);
        check(MeasuredPlacement.locate(blocked,controlVote)==null,"independent floor witness was missing");
        check(witnesses==2&&rejected>=29&&accepted>=4,"audit lacks positive, repeated or negative evidence");
        check(repacked>=4,"repacked footage uncovered too few usable samples");
        System.out.printf("%d/%d eligible frames in a later segment of the recording (same castle): %s%n",accepted,usable,yes);
        System.out.println("Abstained: "+no);
        System.out.println(witnesses+" same center readings from real Wizard previews, both suppressed while dragging.");
        System.out.println(rejected+" foreign/spectator images rejected, including with injected castle pose.");
        System.out.printf("%d/%d replay samples confirmed after 480x960 round-trip resampling (host control, not Android).%n",repacked,repackedTotal);
        System.out.println("Nonlocal spell previews with usable geometry (must be blocked by the HUD caller): "+spells);
        System.out.println("Ten negative/translation controls passed.");
    }
}
