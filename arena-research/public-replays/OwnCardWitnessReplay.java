import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Joins held-out native HUD results with one independently annotated deployment.
 * Receipts contain no video or screenshot. Output is historical only. */
final class OwnCardWitnessReplay {
    private record Hud(OwnCardActionWitness.Frame frame,int elixir,String[] slots,int[] printed,boolean selecting) {}
    private static String[] array(String s){return s.substring(1,s.length()-1).split(", ");}

    public static void main(String[] argv)throws Exception{
        if(argv.length!=1)throw new IllegalArgumentException("HUD trace path required");
        List<String> data=Files.readAllLines(Path.of(argv[0]));
        Map<Long,Hud> index=new HashMap<>();
        for(String line:data.subList(1,data.size())){
            String[] v=line.split("\\|",-1);
            if(v.length!=11||!"true".equals(v[1])||!"false".equals(v[8]))continue;
            long t=Long.parseLong(v[0]);
            Hud h=new Hud(new OwnCardActionWitness.Frame("local-annotated-match",0,t,v[10]),
                Integer.parseInt(v[2]),array(v[5]),Arrays.stream(array(v[6])).mapToInt(Integer::parseInt).toArray(),
                Boolean.parseBoolean(v[7]));
            if(index.put(t,h)!=null)throw new IllegalArgumentException("Repeated native timestamp");
        }
        long seenAt=54566,selectedAt=54588,fieldAt=55531,debitedAt=55708,refillAt=56895;
        Hud a=index.get(seenAt),b=index.get(selectedAt),v=index.get(fieldAt),d=index.get(debitedAt),g=index.get(refillAt);
        if(a==null||b==null||v==null||d==null||g==null)throw new IllegalArgumentException("missing evidence frame");
        int slot=2;
        OwnCardActionWitness.Card card=OwnCardActionWitness.Card.valueOf(a.slots[slot]);
        OwnCardActionWitness.Card selected=OwnCardActionWitness.Card.valueOf(b.slots[slot]);
        OwnCardActionWitness.Card next=OwnCardActionWitness.Card.valueOf(g.slots[slot]);
        var start=new OwnCardActionWitness.Start(a.frame,card,slot,a.printed[slot],a.elixir,
            Arrays.stream(a.slots).filter(card.name()::equals).count()==1,!a.selecting);
        var drag=new OwnCardActionWitness.Drag(b.frame,selected,slot,b.elixir,b.selecting);
        // Annotated from the synchronised field crop: grouped card name, same
        // own unit timer, no intervening second own debit in this interval.
        var field=new OwnCardActionWitness.Field(v.frame,OwnCardActionWitness.Card.MUSKETEER,
            OwnCardActionWitness.Effect.TROOP_CLOCK,true,
            new OwnCardActionWitness.Cell(151.5f,442.5f,170.5f,458.5f),161,452.5f,1.5f);
        var debit=new OwnCardActionWitness.Debit(d.frame,d.elixir,!d.selecting && v.elixir==-1,
            "null".equals(d.slots[slot])&&d.printed[slot]==-1);
        var refill=new OwnCardActionWitness.Refill(g.frame,slot,next,g.printed[slot],!g.selecting);
        var input=new OwnCardActionWitness.Trial(OwnCardActionWitness.Source.ORIGINAL_PHONE_RECORDING,start,drag,debit,refill,field);
        var verdict=OwnCardActionWitness.verify(input);
        System.out.printf(java.util.Locale.ROOT, "%s: %s slot %d / cost %d / elixir %d→%d / refill %s / %d native observations%n",
            verdict,card,slot+1,a.printed[slot],a.elixir,d.elixir,next,index.size());
        if(verdict!=OwnCardActionWitness.Verdict.OWN_ACTION_OBSERVED)throw new AssertionError("no native witness");
    }
}
