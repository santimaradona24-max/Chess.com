package org.arena.capture;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

/** Independent proof: visible bar and numeral agree, then verify each in-hand price. */
final class SpendEvidence {
    private static final int W=PlayerHud.WIDTH;
    private static final int[] CX={149,240,330,421};
    private static final class Glyph{
        final int number,count;
        final int[] rows;
        Glyph(int n,byte[] m,int w,int h){
            number=n;rows=new int[h];
            int s=0;
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                byte b=m[y*w+x];
                if(b!=0&&b!=1)throw new IllegalArgumentException();
                rows[y]|=b<<x;s+=b;
            }
            count=s;
        }
    }
    private final List<Glyph> levels=new ArrayList<>(),costs=new ArrayList<>();
    private SpendEvidence(){}
    static SpendEvidence open(InputStream bank)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(bank))){
            if(in.readInt()!=0x41535031)throw new IOException("bad spend bank");
            SpendEvidence proof=new SpendEvidence();
            load(in,proof.levels,23,21);
            load(in,proof.costs,15,19);
            if(in.read()!=-1)throw new IOException("trailing spend data");
            return proof;
        }catch(IllegalArgumentException ex){throw new IOException("invalid mask",ex);}
    }
    private static void load(DataInputStream in,List<Glyph> bank,int width,int height)throws IOException{
        int n=in.readUnsignedByte(),seen=0;
        if(n<2||n>32)throw new IOException("bad glyph count");
        for(int i=0;i<n;i++){
            int label=in.readUnsignedByte();
            if(label<1||label>10)throw new IOException("bad glyph number");
            byte[] m=new byte[width*height];in.readFully(m);
            Glyph g=new Glyph(label,m,width,height);
            if(g.count<25)throw new IOException("bad glyph coverage");
            bank.add(g);seen|=1<<label;
        }
        if(Integer.bitCount(seen)<2)throw new IOException("bad glyph diversity");
    }
    int elixir(int[] hud){
        int a=elixirAt(hud,0),b=elixirAt(hud,-10);
        if(a>=0&&b>=0&&a!=b)return -1;
        return a>=0?a:b;
    }
    // Starter HUD interpolates the visible fill during recharge. The digit
    // still names the spendable integer, so compare it against its own band.
    int starterElixir(int[] hud){
        int exact=elixir(hud);
        return exact>=0?exact:elixirAt(hud,-10,true);
    }
    int elixirAt(int[] hud,int shift){
        return elixirAt(hud,shift,false);
    }
    private int elixirAt(int[] hud,int shift,boolean fractional){
        if(hud.length!=W*PlayerHud.HEIGHT||(shift!=0&&shift!=-10))return -1;
        int last=-1,pinkColumns=0;
        for(int x=150;x<465;x++){
            int count=0;
            for(int y=156+shift;y<168+shift;y++){
                int p=hud[y*W+x],r=(p>>16)&255,g=(p>>8)&255,b=p&255;
                if(r>110&&r-g>50&&b>105&&b-g>25)count++;
            }
            if(count>=8){last=x;pinkColumns++;}
        }
        if(last<0||pinkColumns/(double)(last-149)<.93)return -1;
        if(!fractional){
            int n=(int)Math.round((last-131)/33.35);
            if(n<1||n>10||Math.abs(last-(131+33.35*n))>7)return -1;
        }
        int label=best(hud,levels,130,142+shift,27,25,23,21,181,50,false,
            fractional?.80:.65,fractional?.14:.16);
        if(label<1||label>10)return -1;
        double gap=last-(131+33.35*label);
        // Do not borrow the next integer when the displayed digit is
        // transitioning. A fully filled 10 has the same strict band.
        if(fractional&&gap>=-24&&gap< -7&&label>1)return label-1;
        return gap>=-7&&gap<=7?label:-1;
    }
    int cost(int[] hud,int slot){
        if(hud.length!=W*PlayerHud.HEIGHT||slot<0||slot>=4)return -1;
        return best(hud,costs,CX[slot]-9,93,19,54,15,19,170,48,true,.64,.11);
    }
    /** Contrast-only trials (offline); no replacement of the real cost API. */
    int costAtContrast(int[] hud,int slot,int minimum,int whiteness){
        if(hud.length!=W*PlayerHud.HEIGHT||slot<0||slot>=4)return -1;
        return best(hud,costs,CX[slot]-9,93,19,54,15,19,minimum,whiteness,true,.64,.11);
    }
    private static int best(int[] hud,List<Glyph> bank,int left,int top,int rw,int rh,
                            int w,int h,int min,int range,boolean cost,double threshold,double margin){
        int[] region=new int[rh];
        for(int j=0;j<rh;j++)for(int i=0;i<rw;i++){
            int p=hud[(top+j)*W+left+i],r=(p>>16)&255,g=(p>>8)&255,b=p&255;
            int low=Math.min(r,Math.min(g,b)),high=Math.max(r,Math.max(g,b));
            if(low>min&&high-low<range)region[j]|=1<<i;
        }
        int rowMask=(1<<w)-1;
        double[] scores=new double[11];
        for(int y=cost?0:1;y<=(cost?rh-h:3);y++)for(int x=cost?0:1;x<=(cost?rw-w:3);x++){
            int count=0;
            for(int j=0;j<h;j++)count+=Integer.bitCount((region[y+j]>>>x)&rowMask);
            if(count==0||(cost&&(count<24||count>120)))continue;
            for(Glyph ref:bank){
                int both=0;
                for(int j=0;j<h;j++)both+=Integer.bitCount((region[y+j]>>>x)&ref.rows[j]);
                scores[ref.number]=Math.max(scores[ref.number],both/(double)(count+ref.count-both));
            }
        }
        int n=-1;double first=0,second=0;
        for(int i=1;i<scores.length;i++){
            double v=scores[i];
            if(v>first){n=i;second=first;first=v;}
            else if(v>second)second=v;
        }
        return first>=threshold&&first-second>=margin?n:-1;
    }
    int affordable(int[] hud,String[] cards,int level){
        if(hud==null||cards==null||cards.length!=5||level<=0||level>10)return 0;
        int mask=0;
        for(int i=0;i<4;i++){
            int expected=expectedCost(cards[i+1]);
            if(expected>0&&expected<=level&&cost(hud,i)==expected)mask|=1<<i;
        }
        return mask;
    }
    static int expectedCost(String card){
        switch(card){
            case "B":case "H":case "T":return 2;
            case "A":case "N":case "C":case "D":case "R":return 3;
            case "F":case "U":case "L":case "M":case "P":case "V":return 4;
            case "G":return 8;
            default:return -1;
        }
    }
}

