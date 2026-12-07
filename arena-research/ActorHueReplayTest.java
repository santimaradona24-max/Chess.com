import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
final class ActorHueReplayTest {
    static final class Row {
        String match,label;
        int x,y;
        Path path;
        float[] bins;
        Row(String[] p,Path folder)throws Exception {
            match=p[0];label=p[1];path=folder.resolve(p[2]);x=Integer.parseInt(p[3]);y=Integer.parseInt(p[4]);
            BufferedImage im=ImageIO.read(path.toFile());
            bins=ActorHue.measure(im.getRGB(0,0,im.getWidth(),im.getHeight(),null,0,im.getWidth()),im.getWidth(),im.getHeight(),x,y);
            if(bins==null)throw new IllegalArgumentException(path.toString());
        }
    }
    static float max(float[] v,List<Row> refs,Row exclude){
        float best=-1;
        for(Row r:refs)if(r!=exclude)best=Math.max(best,ActorHue.cosine(v,r.bins));
        return best;
    }
    public static void main(String[] args)throws Exception{
        Path mapping=Path.of(args[0]),folder=Path.of(args[1]);
        List<Row> rows=new ArrayList<>(),refs=new ArrayList<>();
        for(String line:Files.readAllLines(mapping)){
            if(line.isBlank()||line.startsWith("#"))continue;
            Row r=new Row(line.split("\t"),folder);rows.add(r);
            if(r.match.equals("same")&&r.label.equals("giant"))refs.add(r);
        }
        float trainMin=1,trainMax=-1;
        for(Row p:rows)if(p.match.equals("same")){
            if(p.label.equals("giant"))trainMin=Math.min(trainMin,max(p.bins,refs,p));
            else trainMax=Math.max(trainMax,max(p.bins,refs,null));
        }
        float cut=(trainMin+trainMax)*.5f;
        System.out.printf(Locale.ROOT,"Train giant LOO min %.4f; negative max %.4f; cut %.4f%n",trainMin,trainMax,cut);
        if(trainMin<=trainMax)throw new AssertionError("no separated training interval");
        for(String match:List.of("right","left")){
            int positive=0,negative=0,tp=0,fp=0,stable=0;
            final int[][] jitter={{-2,0},{2,0},{0,-2},{0,2}};
            int n=0;long start=System.nanoTime(),accumulated=0;
            for(Row r:rows)if(r.match.equals(match)) {
                float v=max(r.bins,refs,null);
                boolean accepts=v>=cut;
                if(r.label.equals("giant")){positive++;if(accepts)tp++;}
                else{negative++;if(accepts)fp++;}
                if(r.label.equals("giant")&&accepts){
                    BufferedImage im=ImageIO.read(r.path.toFile());
                    int[] px=im.getRGB(0,0,im.getWidth(),im.getHeight(),null,0,im.getWidth());
                    boolean all=true;
                    for(int[] d:jitter){
                        final long at=System.nanoTime();
                        float[] s=ActorHue.measure(px,im.getWidth(),im.getHeight(),r.x+d[0],r.y+d[1]);
                        all&=max(s,refs,null)>=cut;
                        accumulated+=System.nanoTime()-at;n++;
                    }
                    if(all)stable++;
                }
            }
            System.out.printf(Locale.ROOT,"%s: positive %d/%d; non-giant admits %d/%d; all jitter %d; mean observed eval %.3fms (%d jitters); wall %.3fs%n",
                match,tp,positive,fp,negative,stable,n==0?0:accumulated/1e6/n,n,(System.nanoTime()-start)/1e9);
        }
    }
}
