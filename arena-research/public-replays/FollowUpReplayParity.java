import java.nio.file.*;
import java.util.*;

/** Independent JVM check of the offline one-ticket timeline model. */
final class FollowUpReplayParity {
    record Frame(long pts,boolean valid,boolean good,int diff,List<StarterKnightEvidence.Detection> plaques) {}

    static List<Frame> frames(String filename)throws Exception{
        var out=new ArrayList<Frame>();
        long pt=-1;
        for(String line:Files.readAllLines(Path.of(filename))){
            String[] cols=line.split("\t",-1);
            if(cols.length!=5)throw new IllegalArgumentException("expected five TSV columns");
            long t=Long.parseLong(cols[0]);
            if(t<=pt)throw new IllegalArgumentException("timestamp went backward");
            pt=t;
            var items=new ArrayList<StarterKnightEvidence.Detection>();
            if(!cols[4].isEmpty())for(String s:cols[4].split(",")){
                String[] p=s.split(":");
                items.add(new StarterKnightEvidence.Detection(Integer.parseInt(p[0]),Integer.parseInt(p[1]),
                        p[2].equals("1")?.9:0,0,false));
            }
            out.add(new Frame(t,cols[1].equals("1"),cols[2].equals("1"),Integer.parseInt(cols[3]),items));
        }
        if(out.isEmpty())throw new IllegalArgumentException("empty timeline");
        return out;
    }

    static void evaluate(List<Frame> frames,int poll,int work,int minMotion){
        int yielded=0,boosts=0,minScans=Integer.MAX_VALUE,maxScans=0;
        long first=Long.MAX_VALUE,lastFirst=-1;
        for(int phase=0;phase<poll;phase++){
            var gate=new OneFollowUpGate();gate.onEpoch(0);
            var tracker=new StarterKnightEvidence.Track();
            long firstAccepted=-1,lastWork=-1;
            int f=-1,scans=0;
            for(long tick=frames.get(0).pts+phase;tick<=frames.get(frames.size()-1).pts;tick+=poll){
                while(f+1<frames.size()&&frames.get(f+1).pts<=tick)f++;
                if(f<0||tick-frames.get(f).pts>35)continue;
                Frame sample=frames.get(f);
                boolean ordinary=lastWork<0 || tick-lastWork>=300;
                boolean extra=gate.request(0,tick,true,false,ordinary);
                if(!ordinary&&!extra)continue;
                if(extra)boosts++;
                scans++;lastWork=tick;
                if(!sample.valid){
                    tracker.reset();
                    gate.invalidateTicket();
                    continue;
                }
                var paired=tracker.observe(sample.pts,1,sample.plaques,true);
                if(firstAccepted<0 && sample.good && sample.diff>=minMotion && paired.stream().anyMatch(x->x.now().x()<192))
                    firstAccepted=sample.pts;
                if(firstAccepted<0 && sample.good && sample.diff>=minMotion)
                    gate.arm(0,tick,tick+work,true);
            }
            if(firstAccepted>=0){
                yielded++;
                first=Math.min(first,firstAccepted);
                lastFirst=Math.max(lastFirst,firstAccepted);
            }
            minScans=Math.min(minScans,scans); maxScans=Math.max(maxScans,scans);
        }
        System.out.printf("%d\t%d\t%d\t%d\t%d\t%d\t%d\t%d\t%d%n",
            poll,work,minMotion,yielded,boosts,minScans,maxScans,first==Long.MAX_VALUE?-1:first,lastFirst);
    }

    public static void main(String[] args)throws Exception{
        var frames=frames(args[0]);
        for(int poll:new int[]{170,178,195})
            for(int work:new int[]{0,25,60,130,220})
                for(int movement:new int[]{100,300})evaluate(frames,poll,work,movement);
    }
}
