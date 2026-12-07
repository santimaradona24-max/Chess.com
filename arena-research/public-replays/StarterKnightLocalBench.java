import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Optional host microbenchmark; no APKS and no phone performance claims. */
public final class StarterKnightLocalBench {
    public static void main(String[] args)throws Exception {
        double[][] pos,neg;
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of(args[0]))))){
            int p=in.readInt(),n=in.readInt();
            pos=StarterKnightEvidence.vectors(in,p);
            neg=StarterKnightEvidence.vectors(in,n);
        }
        byte[][] frames;
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of(args[1]))))){
            int num=in.readInt();
            if(num<1||num>400)throw new IOException("Expected 1–400 local board frames");
            frames=new byte[num][384*345*3];
            for(var a:frames)in.readFully(a);
            if(in.read()!=-1)throw new IOException("Unexpected field tail");
        }
        var scratch=new byte[384*854*3];int iterations=6;
        var proj=new long[frames.length*iterations];var total=proj.clone();int run=0;
        long badgeChecksum=0;
        boolean band=Boolean.parseBoolean(args[2]);
        for(int i=-2;i<iterations;i++)for(var board:frames){
            long start=System.nanoTime();
            byte[] out;
            if(band){StarterPlayerProjection.projectThreatBand(board,scratch);out=scratch;}
            else out=StarterPlayerProjection.toReplay(board);
            long projected=System.nanoTime();
            var seen=new StarterKnightEvidence(out).detect(pos,neg);
            long end=System.nanoTime();
            if(i>=0){
                for(var d:seen)badgeChecksum=badgeChecksum*31+d.hashCode();
                proj[run]=projected-start;total[run++]=end-start;
            }
        }
        Arrays.sort(proj);Arrays.sort(total);
        System.out.printf(Locale.ROOT,"band=%b frames=%d check=%s projection p50=%.3fms/p95=%.3fms "
            +"total p50=%.3fms/p95=%.3fms%n",band,run,Long.toHexString(badgeChecksum),
            proj[run/2]/1e6,proj[(int)(run*.95)]/1e6,total[run/2]/1e6,total[(int)(run*.95)]/1e6);
    }
}
