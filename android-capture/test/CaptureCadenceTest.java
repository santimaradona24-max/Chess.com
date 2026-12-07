package org.arena.capture;
public final class CaptureCadenceTest {
    private static void need(boolean valid){if(!valid)throw new AssertionError();}
    public static void main(String[] args){
        need(CaptureCadence.scanInterval(false,900,1000)==900);
        need(CaptureCadence.scanInterval(true,900,900)==300);
        need(CaptureCadence.scanInterval(true,900,0)==300);
        need(CaptureCadence.scanInterval(true,900,1000)==140);
        int cases=0;
        for(boolean fixture:new boolean[]{false,true})for(int cameraMs=0;cameraMs<=95;cameraMs++){
            int interval=fixture?150:170;
            long next=CaptureCadence.pollDelay(fixture,true,cameraMs);
            need(next>=40);
            need(cameraMs+next==interval);
            need(CaptureCadence.pollDelay(fixture,false,cameraMs)==interval);
            // With a displayed cue, the next successful read after one dropped
            // sample still has room for 100 ms compute and a 180 ms UI hiccup.
            need(2*(cameraMs+next)+100+180<680);
            cases++;
        }
        for(int cameraMs=220;cameraMs<=300;cameraMs++)need(CaptureCadence.pollDelay(false,true,cameraMs)==40);
        System.out.println("PASS "+cases+" polling configurations preserve refresh budget; idle unchanged; 81 overload cases prevent spinning.");
    }
}
