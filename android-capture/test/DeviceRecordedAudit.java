package org.arena.capture;
import org.arena.vision.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

/** Runs Android-equivalent sampling and spend checks on a private device recording. */
final class DeviceRecordedAudit {
    public static void main(String[] a)throws Exception{
        int w=Integer.parseInt(a[0]),h=Integer.parseInt(a[1]);
        ArenaAtlas atlas;
        Map<String,LocalAnchor> models=new LinkedHashMap<>();
        for(String key:new String[]{"castle","dungeon","metal","starter"}){
            File f=new File(a[2],key+".bin");
            if(f.isFile())try(InputStream in=new FileInputStream(f)){models.put(key,new LocalAnchor(in));}
        }
        atlas=new ArenaAtlas(models);
        SpendEvidence elixir=SpendEvidence.open(new FileInputStream(a[3]));
        FieldSampler sampler=new FieldSampler();
        byte[] frame=new byte[w*h*3];
        ByteBuffer bytes=ByteBuffer.wrap(frame);
        int[] pitch=new int[384*806],hud=new int[480*175];
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in,524288));
        int n=in.readInt();
        File out=a.length>4?new File(a[4]):null;
        if(out!=null)out.mkdirs();
        for(int i=0;i<n;i++){
            int frameNumber=in.readUnsignedShort();in.readFully(frame);
            PlayerHud.Viewport v=PlayerHud.viewport(bytes,w,h,w*3,3);
            boolean map=v!=null&&sampler.sample(bytes,w,h,w*3,3,v,pitch);
            boolean hasHud=v!=null&&PlayerHud.crop(bytes,w*3,3,hud,true,v);
            ArenaAtlas.Vote pose=map?atlas.read(pitch):null;
            System.out.print(frameNumber+" view="+(v==null?"-":v.x+","+v.y+" "+v.w+"x"+v.h)
                +" hud="+hasHud+" atlas="+(pose==null?"-":pose.arena+" "+pose.dx+","+pose.dy));
            if(hasHud){
                System.out.print(" elixir="+elixir.elixir(hud)+" costs=");
                for(int s=0;s<4;s++)System.out.print(elixir.cost(hud,s)+" ");
            }
            System.out.println();
            if(out!=null){
                if(map)dump(new File(out,"board-"+frameNumber+".rgb"),pitch);
                if(hasHud)dump(new File(out,"hud-"+frameNumber+".rgb"),hud);
            }
        }
    }
    private static void dump(File file,int[] p)throws IOException{
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){for(int c:p){
            out.write(c>>>16);out.write(c>>>8);out.write(c);
        }}
    }
}
