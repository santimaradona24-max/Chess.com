package org.arena.capture;

import java.io.*;
import java.util.Random;

/** Independent generated masks; no APK or original screen data required. */
public final class SpendPackedTest {
    private static final int[] X={149,240,330,421};
    private static final int COLS=15,ROWS=19;
    private static void require(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
    }
    private static byte[] mask(int area,long seed){
        byte[] result=new byte[area];
        Random random=new Random(seed);
        for(int i=0;i<area;i++)result[i]=(byte)(random.nextInt(5)==0?1:0);
        return result;
    }
    private static byte[] bank(byte[] cost3,byte[] cost4)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)){
            out.writeInt(0x41535031);
            out.writeByte(2);
            out.writeByte(8);out.write(mask(23*21,71));
            out.writeByte(9);out.write(mask(23*21,73));
            out.writeByte(2);
            out.writeByte(3);out.write(cost3);
            out.writeByte(4);out.write(cost4);
        }
        return bytes.toByteArray();
    }
    private static int[] hud(byte[] glyph,int slot,int dx,int dy){
        int[] out=new int[480*175];
        for(int y=0;y<ROWS;y++)for(int x=0;x<COLS;x++){
            if(glyph[y*COLS+x]==1)
                out[(93+dy+y)*480+X[slot]-9+dx+x]=0xfffcf8;
        }
        return out;
    }
    public static void main(String[] args)throws Exception{
        byte[] cost3=mask(COLS*ROWS,11),cost4=mask(COLS*ROWS,29);
        byte[] data=bank(cost3,cost4);
        SpendEvidence spend=SpendEvidence.open(new ByteArrayInputStream(data));
        int tested=0;
        for(int s=0;s<4;s++)for(int dx=0;dx<=4;dx++)for(int dy:new int[]{0,17,35}){
            int[] a=hud(cost3,s,dx,dy),b=hud(cost4,s,dx,dy);
            require(spend.cost(a,s)==3,"right read for 3 at "+s+","+dx+","+dy);
            require(spend.cost(b,s)==4,"right read for 4 at "+s+","+dx+","+dy);
            require(spend.cost(a,(s+1)%4)==-1&&spend.cost(b,(s+1)%4)==-1,"adjacent stays empty");
            tested+=3;
        }
        byte[] bad=cost3.clone();bad[15]=2; // one non-binary sample
        try{
            SpendEvidence.open(new ByteArrayInputStream(bank(bad,cost4)));
            throw new AssertionError("invalid bank accepted");
        }catch(IOException expected){tested++;}
        require(spend.elixir(new int[480*175])==-1&&spend.starterElixir(new int[480*175])==-1,
            "blank HUD never confirms an elixir");
        System.out.println((tested+1)+" packed HUD checks: full offset edges, two costs, blanks, corrupt bank");
    }
}
