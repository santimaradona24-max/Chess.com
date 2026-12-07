/** Pure offline appearance probe. A matching appearance is not a unit owner, troop path or a legal tile. */
final class ActorHue {
    static final int LENGTH=280;
    private ActorHue(){}
    static float[] measure(int[] rgb,int width,int height,int centerX,int centerY) {
        if(rgb==null||width<48||height<48||rgb.length!=(long)width*height)return null;
        final int x0=centerX-22,y0=centerY+4,w=45,h=40;
        if(x0<0||y0<0||(long)x0+w>width||(long)y0+h>height)return null;
        float[] result=new float[LENGTH];
        int[] colors=new int[48*48];
        for(int y=0;y<48;y++)for(int x=0;x<48;x++){
            int sx=x0+(2*x+1)*w/96,sy=y0+(2*y+1)*h/96;
            colors[y*48+x]=bin(rgb[sy*width+sx]);
        }
        int at=0; float norm=0;
        for(int div=2;div<=4;div*=2) {
            int stride=48/div;
            for(int y=0;y<48;y+=stride)for(int x=0;x<48;x+=stride) {
                int[] counts=new int[14];
                for(int j=y;j<y+stride;j++)for(int k=x;k<x+stride;k++)counts[colors[48*j+k]]++;
                for(int v:counts){
                    float p=(float)Math.sqrt(v/(float)(stride*stride)+1e-6f);
                    result[at++]=p;norm+=p*p;
                }
            }
        }
        norm=(float)Math.sqrt(norm);
        for(int i=0;i<result.length;i++)result[i]/=norm;
        return result;
    }
    private static int bin(int rgb) {
        int r=(rgb>>>16)&255,g=(rgb>>>8)&255,b=rgb&255;
        int max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b)),span=max-min;
        if(max==0||span*255<max*39)return 12;
        if(max<44)return 13;
        float h=max==r?(g-b)/(float)span:max==g?2+(b-r)/(float)span:4+(r-g)/(float)span;
        if(h<0)h+=6;
        return Math.min(11,(int)(h*255/6)/22);
    }
    static float cosine(float[] a,float[] b){
        if(a==null||b==null||a.length!=LENGTH||b.length!=LENGTH)return -1;
        float sum=0;
        for(int i=0;i<a.length;i++)sum+=a[i]*b[i];
        return sum;
    }
}
