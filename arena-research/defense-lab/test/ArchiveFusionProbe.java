import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.EnumMap;
import java.util.Map;
import org.arena.defenselab.StarterDefenseJoin;
import static org.arena.defenselab.StarterDefenseJoin.*;

/** Opens only local, derived receipts. Archive Source is fixed here and never upgraded. */
public final class ArchiveFusionProbe {
    private static boolean y(String s){return "1".equals(s);}
    private static int i(String[] v,int a){return Integer.parseInt(v[a]);}
    private static Map<Result,Integer> result(String path,boolean forcedObservation)throws Exception {
        StarterDefenseJoin[] actors={new StarterDefenseJoin(),new StarterDefenseJoin(),new StarterDefenseJoin(),new StarterDefenseJoin()};
        Map<Result,Integer> tally=new EnumMap<>(Result.class);
        try(BufferedReader f=Files.newBufferedReader(Paths.get(path))){
            for(String line;(line=f.readLine())!=null;){
                if(line.isEmpty()||line.charAt(0)=='#')continue;
                String[] v=line.split("\t",-1);
                if(v.length!=24)throw new IllegalArgumentException("receipt shape: "+v.length);
                long epoch=Long.parseLong(v[1]),at=Long.parseLong(v[2]);
                Key frame=new Key(epoch,at,v[3],Long.parseLong(v[4]));
                Key hand=new Key(epoch,at,v[5],Long.parseLong(v[6]));
                boolean registered=y(v[7]),active=y(v[8]),visible=y(v[9]),select=y(v[10]);
                int dx=i(v,11),dy=i(v,12);
                Frame scene=new Frame(frame,registered?Mode.STARTER_CONFIRMED:Mode.UNKNOWN,Source.ARCHIVE,
                        active||forcedObservation,visible,select,dx,dy);
                Hand hud=new Hand(hand,i(v,13),i(v,14),i(v,15),y(v[16]));
                Rival rival=new Rival(frame,y(v[17]),y(v[18]),true,y(v[19]),i(v,20),i(v,21),i(v,22));
                // A verified terrain observation is NOT a license to reuse an old tile in the current game.
                Floor floor=new Floor(frame,101,391,false,false,false);
                Answer out=actors[i(v,0)].observe(scene,hud,rival,floor,Long.parseLong(v[23]));
                if(out.result==Result.LAB_MARKER||out.paintableAt(at+21))throw new AssertionError("archive painted");
                tally.merge(out.result,1,Integer::sum);
                if(forcedObservation&&out.result==Result.TILE_UNPROVEN)System.out.println("floor-only historical receipt at "+at+" ms");
            }
        }return tally;
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=1)throw new IllegalArgumentException("One local TSV path expected");
        System.out.println("using recorded control: "+result(args[0],false));
        System.out.println("observing as counterfactual only (still no capture/territory consent): "+result(args[0],true));
    }
}
