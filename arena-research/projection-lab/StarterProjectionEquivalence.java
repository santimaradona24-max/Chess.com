import java.io.*;
import java.util.*;
import java.lang.management.ManagementFactory;

/** Host equivalence and paired CPU-time experiment. Not Android performance data. */
final class StarterProjectionEquivalence {
    static final int OUT=384*854*3, IN=384*345*3;
    static volatile int blackhole;
    static void check(byte[] data) {
        byte[] a=new byte[OUT],b=new byte[OUT];
        Arrays.fill(a,(byte)77);Arrays.fill(b,(byte)77);
        StarterPlayerProjectionBaseline.projectThreatBand(data,a);
        StarterPlayerProjection.projectThreatBand(data,b);
        if(!Arrays.equals(a,b))throw new AssertionError("partial transform changed a byte");
        if(!Arrays.equals(StarterPlayerProjectionBaseline.toReplay(data),StarterPlayerProjection.toReplay(data)))
            throw new AssertionError("full transform changed a byte");
    }
    static double trial(List<byte[]> inputs, boolean cache, int repeat){
        var clock=ManagementFactory.getThreadMXBean();
        var out=new byte[OUT];
        long start=clock.getCurrentThreadCpuTime();
        int sum=0;
        for(int i=0;i<repeat;i++)for(var frame:inputs){
            if(cache)StarterPlayerProjection.projectThreatBand(frame,out);
            else StarterPlayerProjectionBaseline.projectThreatBand(frame,out);
            sum+=out[600000];
        }
        long elapsed=clock.getCurrentThreadCpuTime()-start;
        blackhole=sum;
        return elapsed/(1000000d*repeat*inputs.size());
    }
    public static void main(String[] args)throws Exception{
        var sources=new ArrayList<byte[]>();
        var rnd=new Random(3943367);
        for(int i=0;i<64;i++){
            var f=new byte[IN];rnd.nextBytes(f);check(f);if(i<8)sources.add(f);
        }
        int actual=0;
        for(String file:args)try(var in=new BufferedInputStream(new FileInputStream(file))){
            for(var data=in.readNBytes(IN);data.length>0;data=in.readNBytes(IN)){
                if(data.length!=IN)throw new IllegalArgumentException("truncated");
                check(data);if(actual%19==0)sources.add(data);actual++;
            }
        }
        System.out.println("Equal in full and partial output: 64 random cases plus "+actual+" board export samples (including rejected frames).");
        trial(sources,false,5);trial(sources,true,5);
        var orig=new double[7];var next=new double[7];
        for(int i=0;i<orig.length;i++){
            if(i%2==0){orig[i]=trial(sources,false,5);next[i]=trial(sources,true,5);}
            else {next[i]=trial(sources,true,5);orig[i]=trial(sources,false,5);}
        }
        Arrays.sort(orig);Arrays.sort(next);
        System.out.printf(Locale.ROOT,"Median ms CPU per threat transform: %.3f -> %.3f; not a Redmi timing.%n",orig[3],next[3]);
    }
}
