package org.arena.capture;

import android.app.*;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.hardware.input.InputManager;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.provider.Settings;
import android.util.Log;
import android.view.*;
import org.arena.hand.DeckResolver;
import org.arena.vision.FieldCheck;
import org.arena.vision.LocalAnchor;
import org.arena.vision.ArenaAtlas;
import org.arena.vision.CastleGiant;
import org.arena.vision.MeasuredPlacement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.io.IOException;
import java.io.InputStream;

public final class CaptureService extends Service {
    static volatile String status="Captura detenida";
    static volatile boolean active,prepared;
    private final Handler ui=new Handler(Looper.getMainLooper());
    // A painted tile publishes card + position on the main looper. This
    // narrow callback need not wait behind the next view sync barrier;
    // the visible panel independently checks the current lease at execution.
    private final Handler paintedUi=Build.VERSION.SDK_INT>=28?Handler.createAsync(Looper.getMainLooper()):ui;
    private boolean paintedUiQueued;
    private static final String TAG="ArenaCapture";
    private MediaProjection projection;
    private VirtualDisplay display;
    private volatile ImageReader reader;
    private HandlerThread cameraThread;
    private Handler camera;
    private WindowManager wm;
    private View ring;
    private boolean ringIsAdvice,ringCompact;
    private WindowManager.LayoutParams adviceParams;
    private String ringLabel;
    private CastleCoach.Advice displayedAdvice;
    private long markerDrawnAt=-1;
    // Our own marker is mirrored by MediaProjection; see OwnMark.
    private volatile OwnMark.Window mark=OwnMark.Window.NONE;
    private volatile CastleCoach.Advice anchorAdvice;
    private volatile long anchorAt=-1;
    private int shownElixir=-1,shownCardCost=-1;
    private String shownArena;
    private float ringWantX,ringWantY;
    private int ringShiftX,ringShiftY;
    private String lastGate="",lastProof="";
    private static volatile long startedAt,lastPixelsAt,lastCheckAt,adviceUntil;
    private static volatile boolean guidanceVisible=true;
    private static volatile GuidanceFrame guidance=GuidanceFrame.EMPTY;
    private GuidanceFrame pendingGuidance;
    private final Readiness.Stabilizer captionState=new Readiness.Stabilizer();
    private int lastSceneEpoch;
    private long lastSceneAt;
    private String lastStarterGate="";
    private static final long SCENE_GAP_MS=1450;
    private LocalAnchor localAnchor;
    private ArenaAtlas atlas;
    private CastleGiant giant;
    private CastleQuickHand castleHand;
    private MetalTactics metalTactics;
    private StarterTactics starterTactics,starterGiant;
    private StarterLiveWire starterWire;
    private StarterDeckHand freeHand; // Arena 10: lectura de las cartas de la mano en producción
    private boolean labStandardPilot;
    private String lastStarterWire="";
    private byte[] rawFrameCopy;
    private java.nio.ByteBuffer heapFrame;
    private volatile boolean coachingScene;
    private volatile boolean metalInView;
    private volatile boolean starterInView;
    private final AdviceLatch adviceLatch=new AdviceLatch();
    private final BridgeContact bridgeContact=new BridgeContact();
    private final ArenaAtlas.Tracker atlasTracker=new ArenaAtlas.Tracker();
    private final ExecutorService vision=Executors.newSingleThreadExecutor(job->new Thread(()->{
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        job.run();
    },"Arena análisis"));
    private volatile boolean scanning,modelsReady;
    private long lastRecoverableLog=-1;
    private static final String RETRYING="Lectura interrumpida · reintentando";
    private static final String OVERLAY_UNAVAILABLE="Android no mostró el aro · revisá ventanas flotantes";
    private static final String NAVIGATION_COVER="La barra de Android tapa el elixir";
    private final DeckResolver deckResolver=DeckResolver.diagnostics();
    private final DeckResolver.Tracker profiles=new DeckResolver.Tracker(deckResolver,1400);
    private String lastProfile;
    private boolean sampleStageLogged;
    private int loggedRound;
    private volatile int epoch;
    private boolean showingFixture;
    private boolean localWasMatched;
    private long lastSample;
    private volatile long lastFieldScan;
    private int[] scanPixels,hudPixels;
    private final FieldSampler fieldSampler=new FieldSampler();
    private HudEvidence hand;
    private SpendEvidence spend;
    private int lastSpendMask,diagnosticRead=-1;
    private int lastStaleMask=-1;
    private boolean hudWasMatched;
    private int inputWidth,inputHeight,inputRotation;
    private volatile int frames,captureRound;
    private volatile boolean finished,contentVisible=true;
    private final LatestSample<Pattern> patterns=new LatestSample<>();
    private final LatestSample<Runnable> analysisUpdates=new LatestSample<>();
    private static final class Pattern {
        final boolean recognized;final int token;final long at;
        Pattern(boolean recognized,int token,long at){this.recognized=recognized;this.token=token;this.at=at;}
    }
    static GuidanceFrame liveGuidance(long now){
        if(!active)return GuidanceFrame.EMPTY;
        String caption=Readiness.captureCaption(guidanceVisible,now,startedAt,lastPixelsAt,lastCheckAt);
        return caption==null?guidance.at(now):GuidanceFrame.status(caption);
    }
    private final Runnable hideStale=()->{
        boolean wasAdvice=ringIsAdvice;
        if(wasAdvice&&adviceUntil>0){
            long now=SystemClock.elapsedRealtime();
            Log.i(TAG,"RING_LEASE_END overdueMs="+(now-adviceUntil)
                +" lastImageMs="+(now-lastPixelsAt)+" lastAnalysisMs="+(now-lastCheckAt));
        }
        hideRing();
        this.lastFieldScan=0; // next sample is taken without our own marker in view
        if((wasAdvice||adviceUntil>0)&&active&&!finished){
            status="Captura activa · esperando una jugada verificada";
            guidance=GuidanceFrame.status(Readiness.READING);
            adviceUntil=0;displayedAdvice=null;
            FloatingControlService.renderCaptureState();
        }
    };
    private final MediaProjection.Callback consent=new MediaProjection.Callback(){
        @Override public void onStop(){finish("revoked");}
        @Override public void onCapturedContentResize(int w,int h){
            // No transformation is trusted after the capture geometry changes.
            if(inputWidth>0&&(w!=inputWidth||h!=inputHeight)){
                Log.i(TAG,"VIEWPORT_CHANGE "+inputWidth+"x"+inputHeight+" -> "+w+"x"+h);
                finish("viewport-change");
            }
        }
        @Override public void onCapturedContentVisibilityChanged(boolean visible){
            if(finished||visible==contentVisible)return;
            if(!visible){
                contentVisible=false;
                guidanceVisible=false;
                status="La app compartida no está visible. Volvé a Clash.";
                epoch++;
                profiles.invalidate();lastProfile=null;
                atlasTracker.observe(null,SystemClock.elapsedRealtime());
                invalidateVisibleAdvice("Volvé a Clash");
                return;
            }
            // The previous frame and its checks belonged to a different
            // visibility epoch. A return always starts with new evidence.
            epoch++;
            startedAt=SystemClock.elapsedRealtime();
            lastPixelsAt=0;lastCheckAt=0;lastFieldScan=0;
            atlasTracker.observe(null,startedAt);
            status=active?"Captura retomada · esperando imágenes":"Captura pausada";
            guidance=GuidanceFrame.EMPTY;
            guidanceVisible=true;
            contentVisible=true;
            FloatingControlService.renderCaptureState();
        }
    };
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent request,int flags,int id){
        String action=request==null?null:request.getAction();
        if("stop".equals(action)){finish("stop");return START_NOT_STICKY;}
        if("pause".equals(action)){if(prepared&&active)pauseCapture();return START_NOT_STICKY;}
        if("resume".equals(action)){if(prepared&&!active)resumeCapture();return START_NOT_STICKY;}
        if(prepared)return START_NOT_STICKY;
        labStandardPilot=ReleaseChannel.ENABLE_OPENING_PILOT&&request!=null
            &&request.getBooleanExtra("known-starter-1v1-pilot",false);
        try{
            Intent token=request==null?null:request.getParcelableExtra("consent");
            if(token==null){finish("missing-consent");return START_NOT_STICKY;}
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("arena_capture","Captura de Arena",NotificationManager.IMPORTANCE_LOW));
            Intent stop=new Intent(this,CaptureService.class).setAction("stop");
            PendingIntent command=PendingIntent.getService(this,4,stop,PendingIntent.FLAG_IMMUTABLE);
            Notification notification=new Notification.Builder(this,"arena_capture")
                .setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("Arena: pantalla compartida")
                .setContentText("Análisis en pantalla. No guarda video.").setOngoing(true)
                .addAction(new Notification.Action.Builder(null,"Detener",command).build()).build();
            if(Build.VERSION.SDK_INT>=29)startForeground(21,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(21,notification);
            boolean prepareControl=request.getBooleanExtra("prepare-control",false);
            if(prepareControl&&!FloatingControlService.requested){finish("control-hidden");return START_NOT_STICKY;}
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,token);
            if(projection==null){finish("missing-projection");return START_NOT_STICKY;}
            guidanceVisible=contentVisible;
            projection.registerCallback(consent,ui);
            wm=getSystemService(WindowManager.class);
            Rect size=physicalBounds();
            inputWidth=size.width();inputHeight=size.height();
            inputRotation=wm.getDefaultDisplay().getRotation();
            if(inputWidth<220||inputHeight<=inputWidth){finish("portrait-required");return START_NOT_STICKY;}
            // The HUD cost/elixir glyphs lose decisive strokes when reduced to 384px.
            // Keep 480 device pixels if available; the field still normalizes to 384.
            int width=Math.min(PlayerHud.WIDTH,inputWidth),height=Math.round(inputHeight*(width/(float)inputWidth));
            cameraThread=new HandlerThread("Arena image reader",android.os.Process.THREAD_PRIORITY_BACKGROUND);
            cameraThread.start();
            camera=new Handler(cameraThread.getLooper());
            reader=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,3);
            display=projection.createVirtualDisplay("Arena",width,height,
                getResources().getDisplayMetrics().densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                null,null,ui);
            if(display==null){finish("missing-display");return START_NOT_STICKY;}
            vision.execute(()->CaptureBoundary.run(()->{
                loadModels();
                if(!finished)modelsReady=true;
            },error->{
                Log.e(TAG,"MODEL_INITIALIZATION_FAILED "+error.getClass().getSimpleName());
                ui.post(()->finish("models-unavailable"));
            }));
            prepared=true;status="Permiso listo. Iniciá desde el botón.";
            Log.i(TAG,"PREPARED "+width+"x"+height+" without surface");
            if(!prepareControl)resumeCapture();
        }catch(RuntimeException e){Log.e(TAG,"START_FAILED "+e.getClass().getSimpleName());finish("error");}
        return START_NOT_STICKY;
    }
    private void resumeCapture(){
        if(!prepared||finished||reader==null)return;
        try{
            if(!geometryMatches()){
                finish("configuration-geometry-change");
                return;
            }
            startedAt=SystemClock.elapsedRealtime();
            lastPixelsAt=0;lastCheckAt=0;guidance=GuidanceFrame.EMPTY;adviceUntil=0;displayedAdvice=null;epoch++;
            atlasTracker.observe(null,startedAt);
            lastFieldScan=0;
            anchorAdvice=null;anchorAt=-1;
            active=true;
            int round=++captureRound;
            status="Captura iniciada";
            FloatingControlService.renderCaptureState();
            display.setSurface(reader.getSurface());
            Log.i(TAG,"START "+reader.getWidth()+"x"+reader.getHeight());
            scheduleRead(round,0,true);
        }catch(RuntimeException e){Log.e(TAG,"RESUME_FAILED "+e.getClass().getSimpleName());finish("error");}
    }
    private void pauseCapture(){
        active=false;captureRound++;epoch++;
        status="Captura pausada";
        invalidateVisibleAdvice("");
        try{display.setSurface(null);}
        catch(RuntimeException e){finish("error");return;}
        Log.i(TAG,"PAUSED without surface frames="+frames);
    }
    private void scheduleRead(int round,long delay,boolean first){
        if(camera==null)return;
        camera.postDelayed(()->{
            ImageReader source=reader;
            if(!active||finished||round!=captureRound||source==null)return;
            final int token=epoch;
            final long entered=SystemClock.elapsedRealtime();
            CaptureBoundary.poll(()->{
                // Drop the first queued frame on reconnect so a pre-pause image cannot drive advice.
                if(first&&frames>0){
                    try(Image old=source.acquireLatestImage()){}
                }else onFrame(source,round);
            },()->{
                if(active&&!finished&&round==captureRound){
                    long now=SystemClock.elapsedRealtime();
                    boolean renewing=coachingScene&&adviceUntil>now&&contentVisible;
                    scheduleRead(round,CaptureCadence.pollDelay(ReleaseChannel.ENABLE_FIXTURE,renewing,now-entered),false);
                }
            },error->ui.post(()->recoverRead("image",error,round,token)));
        },delay);
    }
    @FunctionalInterface private interface ModelRead<T>{T open(InputStream source)throws IOException;}
    private <T> T model(String name,ModelRead<T> decode){
        try(InputStream bank=getAssets().open(name)){return decode.open(bank);}
        catch(IOException|RuntimeException error){
            Log.w(TAG,"MODEL_UNAVAILABLE "+name+" "+error.getClass().getSimpleName());
            return null;
        }
    }
    private void loadModels(){
        localAnchor=model("diagnostic-anchors.bin",LocalAnchor::new);
        Map<String,LocalAnchor> sources=new LinkedHashMap<>();
        for(String sceneId:new String[]{"castle","dungeon","metal","starter"}){
            LocalAnchor anchor=model("scene-"+sceneId+".bin",LocalAnchor::new);
            if(anchor!=null)sources.put(sceneId,anchor);
        }
        if(!sources.isEmpty())atlas=new ArenaAtlas(sources);
        hand=model("diagnostic-hud.bin.gz",HudEvidence::open);
        spend=model("diagnostic-spend.bin",SpendEvidence::open);
        giant=model("castle-giant.bin",CastleGiant::new);
        castleHand=model("castle-quick-hand.bin",CastleQuickHand::new);
        metalTactics=model("metal-tactics.bin.gz",MetalTactics::new);
        starterTactics=model("starter-tactics.bin.gz",StarterTactics::new);
        // Former back marker lies on a visible row seam. Keep that scene
        // available for comparison in QA, not as a released placement.
        if(ReleaseChannel.ENABLE_FIXTURE)
            starterGiant=model("starter-giant-opening.bin.gz",bank->new StarterTactics(bank,true));
        freeHand=model("starter-deck-hand.bin.gz",StarterDeckHand::new);
        if(labStandardPilot)starterWire=model("starter-deck-hand.bin.gz",StarterLiveWire::new);
        if((atlas==null&&localAnchor==null)||spend==null)
            throw new IllegalStateException("Required capture models missing");
    }
    private void recoverRead(String stage,RuntimeException error,int round,int token){
        if(!CaptureBoundary.current(round,captureRound,token,epoch,active,finished,contentVisible))return;
        final long now=SystemClock.elapsedRealtime();
        if(lastRecoverableLog<0||now-lastRecoverableLog>=3000){
            lastRecoverableLog=now;
            Log.w(TAG,"CAPTURE_RETRY "+stage+" "+error.getClass().getSimpleName());
        }
        epoch++;
        lastCheckAt=now;
        status=RETRYING;
        showingFixture=false;
        profiles.invalidate();lastProfile=null;
        atlasTracker.observe(null,now);
        invalidateVisibleAdvice(RETRYING);
    }
    private void offerPattern(boolean seen,int snapshotEpoch,long now){
        if(patterns.offer(new Pattern(seen,snapshotEpoch,now)))ui.post(this::applyLatestPattern);
    }
    private void applyLatestPattern(){
        Pattern p=patterns.take();
        if(p==null||finished||!active||!contentVisible||p.token!=epoch)return;
        long now=SystemClock.elapsedRealtime();
        boolean fresh=p.recognized&&Freshness.accept(p.at,now,p.token,epoch,contentVisible,700)
            &&getSystemService(PowerManager.class).isInteractive();
        if(fresh!=showingFixture){
            showingFixture=fresh;epoch++;
            profiles.invalidate();lastProfile=null;
            atlasTracker.observe(null,now);
        }
        if(!fresh){if(!ringIsAdvice)hideRing();return;}
        status="Patrón de prueba reconocido · "+frames+" cuadros";
        showFixtureRing();
        ui.removeCallbacks(hideStale);
        ui.postDelayed(hideStale,700-(now-p.at));
    }
    private void onFrame(ImageReader source,int round){
        try(Image image=source.acquireLatestImage()){
            if(image==null||finished||!active||round!=captureRound||!modelsReady)return;
            long now=SystemClock.elapsedRealtime();
            if(round!=captureRound)return;
            lastPixelsAt=now;
            if(now-lastSample<75)return;
            lastSample=now;
            frames++;
            if(loggedRound!=round){loggedRound=round;Log.i(TAG,"FIRST_FRAME");}
            int snapshotEpoch=epoch;
            if(!contentVisible)return;
            boolean pattern=ReleaseChannel.ENABLE_FIXTURE&&matchesFixture(image);
            if(ReleaseChannel.ENABLE_FIXTURE)offerPattern(pattern,snapshotEpoch,now);
            long scanInterval=CaptureCadence.scanInterval(coachingScene,now,adviceUntil);
            if(pattern||scanning||now-lastFieldScan<scanInterval)return;
            lastFieldScan=now;
            if(scanPixels==null)scanPixels=new int[384*806];
            Image.Plane plane=image.getPlanes()[0];
            int w=image.getWidth(),h=image.getHeight();
            int row=plane.getRowStride(),px=plane.getPixelStride();
            java.nio.ByteBuffer raw=plane.getBuffer();
            if(castleHand!=null){
                int size=raw.remaining();
                if(size<=0||size>4*1024*1024)return;
                if(rawFrameCopy==null||rawFrameCopy.length!=size){
                    rawFrameCopy=new byte[size];heapFrame=java.nio.ByteBuffer.wrap(rawFrameCopy);
                }
                raw.duplicate().get(rawFrameCopy);
                raw=heapFrame;
            }
            PlayerHud.Viewport viewport=PlayerHud.viewport(raw,w,h,row,px);
            boolean wideMetal=metalInView&&metalTactics!=null;
            boolean wideStarter=starterInView&&starterTactics!=null;
            boolean hasMap=viewport==null?FrameStamp.unpack(raw,w,h,row,px,scanPixels):
                fieldSampler.sample(raw,w,h,row,px,viewport,scanPixels,castleHand==null?0:(wideMetal?144:wideStarter?230:315),
                    castleHand==null?806:665);
            if(!sampleStageLogged){
                sampleStageLogged=true;
                Log.i(TAG,hasMap?"FIRST_ANALYSIS_BUFFER":"ANALYSIS_BUFFER_REJECTED");
            }
            if(hasMap){
                if((hand!=null||castleHand!=null)&&hudPixels==null)hudPixels=new int[PlayerHud.WIDTH*PlayerHud.HEIGHT];
                boolean hasHud=hudPixels!=null&&PlayerHud.crop(raw,row,px,hudPixels,true,viewport);
                analyze(now,hasHud,snapshotEpoch,round,viewport,w,h,wideMetal,wideStarter);
            }
        }
    }
    private void analyze(long frameTime,boolean hasHud,int currentEpoch,int round,
                         PlayerHud.Viewport viewport,int frameW,int frameH,boolean wideMetal,boolean wideStarter){
        final int[] pixels=scanPixels;
        final int[] hud=hasHud?hudPixels:null;
        scanning=true;
        try{vision.execute(()->{
            try{
            final long entered=SystemClock.elapsedRealtime();
            // Registration itself or a queued worker can outlast the entire
            // observation budget. Don't run the models on a frame that can
            // only be rejected, especially on an already saturated device.
            if(!CaptureBoundary.analyze(frameTime,entered,round,captureRound,currentEpoch,epoch,
                    active,finished,contentVisible))return;
            final ArenaAtlas.Vote vote=atlas==null?null:atlas.read(pixels);
            // A strong system-bars witness means the digit and card pixels
            // are occluded. Do not try to infer elixir from a visible bar.
            boolean starterOrRecentlyVisible=vote!=null?"starter".equals(vote.arena):
                starterInView&&lastSceneEpoch==currentEpoch&&frameTime-lastSceneAt<=SCENE_GAP_MS;
            if(starterOrRecentlyVisible&&NavigationOcclusion.present(hud)){
                adviceLatch.observe(null,currentEpoch,frameTime);
                bridgeContact.reset();
                long computed=SystemClock.elapsedRealtime();
                if(analysisUpdates.offer(()->{
                    long now=SystemClock.elapsedRealtime();
                    if(!CaptureBoundary.current(round,captureRound,currentEpoch,epoch,active,finished,contentVisible)
                        ||!Freshness.accept(frameTime,now,currentEpoch,epoch,contentVisible,Freshness.OBSERVATION_MAX_AGE_MS))return;
                    atlasTracker.observe(null,frameTime);
                    lastCheckAt=frameTime;
                    status=NAVIGATION_COVER;
                    noteGate("system-navigation",frameTime,entered,computed,now);
                    invalidateVisibleAdvice(NAVIGATION_COVER);
                }))ui.post(this::applyLatestAnalysis);
                return;
            }
            final int[] local=atlas==null&&localAnchor!=null?localAnchor.register(pixels):null;
            final boolean supported=giant!=null&&vote!=null&&"castle".equals(vote.arena);
            final String[] cards=hud==null||(!supported&&!ReleaseChannel.ENABLE_FIXTURE)?null:
                castleHand!=null?castleHand.observe(hud):hand!=null?hand.observe(hud):null;
            final boolean complete=HudEvidence.complete(cards);
            final boolean starter=vote!=null&&"starter".equals(vote.arena);
            final int elixir=hud==null||spend==null?-1:starter?spend.starterElixir(hud):spend.elixir(hud);
            final int affordable=spend==null||!complete||deckResolver.match(cards)==null?0:spend.affordable(hud,cards,elixir);
            // Keep the wider sampler through a brief failed read. Every
            // recommendation below still needs the current registered frame.
            if(vote!=null||lastSceneEpoch!=currentEpoch||frameTime-lastSceneAt>SCENE_GAP_MS){
                metalInView=metalTactics!=null&&vote!=null&&"metal".equals(vote.arena);
                starterInView=starterTactics!=null&&starter;
                coachingScene=supported||metalInView||starterInView;
                lastSceneAt=frameTime;
                lastSceneEpoch=currentEpoch;
            }
            final boolean dragging=(hud!=null&&MetalTactics.selectedCard(hud))
                ||(starter&&starterTactics!=null&&starterTactics.selectionTint(vote,pixels,wideStarter));
            CastleCoach.Advice candidate=null;
            final int referenceWizard=CastleCoach.wizardFromReferenceHand(cards);
            if(supported&&!dragging&&referenceWizard>=0&&elixir>=4&&CastleGiant.rightTowerStanding(pixels,vote.dx,vote.dy)){
                CastleGiant.Seen threat=giant.read(pixels,vote.dx,vote.dy);
                if(threat!=null){
                    MeasuredPlacement.Target place=MeasuredPlacement.locate(pixels,vote);
                    if(place!=null){
                        candidate=CastleCoach.decideForWizardSlot(vote,threat,place.x,place.y,referenceWizard,elixir,
                            spend.cost(hud,referenceWizard));
                    }
                }
            }
            if(metalTactics!=null){
                CastleCoach.Advice metal=metalTactics.evaluate(vote,pixels,hud,spend,elixir,currentEpoch,frameTime,wideMetal);
                if(metal!=null)candidate=metal;
            }
            if(starterTactics!=null&&starterInView&&!dragging){
                if(!labStandardPilot){
                    CastleCoach.Advice opening=starterGiant==null?null:starterGiant.evaluate(vote,pixels,hud,spend,elixir,wideStarter);
                    if(opening==null)opening=starterTactics.evaluate(vote,pixels,hud,spend,elixir,wideStarter);
                    if(opening!=null)candidate=opening;
                }else if(starterWire!=null){
                    CastleCoach.Advice opening=starterTactics.evaluate(vote,pixels,hud,spend,elixir,wideStarter);
                    StarterLiveWire.Observation joined=starterWire.decide(frameTime,labStandardPilot,
                        Freshness.accept(frameTime,SystemClock.elapsedRealtime(),currentEpoch,epoch,contentVisible,350),
                        vote,hud,spend,elixir,opening);
                    candidate=joined.play;
                    if(!joined.check.equals(lastStarterWire)){
                        lastStarterWire=joined.check;
                        Log.i(TAG,"WIRED_STARTER "+joined.check);
                    }
                }
            }
            // Arena 10: sin apertura verificada, cualquier mano del mazo recibe una orientación.
            FreePlay.Plan freePlan=null;
            int bridge=0;
            if(starter&&wideStarter&&hud!=null&&!dragging)
                bridge=bridgeContact.observe(pixels,vote.dx,vote.dy,currentEpoch,frameTime);
            else bridgeContact.reset();
            final boolean bridgeSeen=bridge!=0;
            if(bridgeSeen){
                // A moving hostile badge invalidates a quiet opening, but is not a target class.
                candidate=null;
                freePlan=FreePlay.noteForBridge(bridge);
            }
            if(bridge==0&&candidate==null&&starterInView&&starterTactics!=null&&freeHand!=null&&!labStandardPilot
               &&hud!=null&&spend!=null&&!dragging)
                freePlan=freePlanFor(vote,pixels,hud,elixir,wideStarter);
            if(freePlan!=null&&freePlan.ring())
                candidate=new CastleCoach.Advice(freePlan.slot,freePlan.x+vote.dx,freePlan.y+vote.dy,
                    freePlan.card.name,true);
            if(ReleaseChannel.ENABLE_FIXTURE&&starterInView&&starterTactics!=null){
                String gate=starterTactics.diagnosticGate()+"/"
                        +(starterGiant==null?"-":starterGiant.diagnosticGate())+" e="+elixir;
                if(!gate.equals(lastStarterGate)){
                    lastStarterGate=gate;
                    Log.i(TAG,"STARTER_DECISION_GATE "+gate);
                }
            }
            // A frame that includes our own marker can confirm what is already shown,
            // but its silence is not evidence that the advice is gone.
            final boolean ownMark=mark.includes(frameTime);
            final CastleCoach.Advice shown=anchorAdvice;
            final long shownAt=anchorAt;
            final int shownSlotCost=shown==null||hud==null||spend==null||shown.slot<0||shown.slot>3?-1:spend.cost(hud,shown.slot);
            final int thisAdviceCost=adviceCardCost(candidate,hud);
            final DeckDecision.Card shownSlotNow=ownMark&&shown!=null&&starter&&wideStarter
                &&freeHand!=null&&hud!=null&&shownSlotCost>0&&candidate==null&&!bridgeSeen&&!dragging
                ?freeHand.confirmedSlot(hud,shown.slot,shownSlotCost):null;

            final CastleCoach.Advice advice=adviceLatch.forFrame(candidate,currentEpoch,frameTime,
                dragging,ownMark,shown,shownAt);
            final boolean candidateSeen=!dragging&&candidate!=null;
            final FreePlay.Plan hint=freePlan!=null&&!freePlan.ring()?freePlan:null;
            final AdviceScreenPoint point=advice==null?null:AdviceScreenPoint.of(advice.x,advice.y,
                viewport,frameW,frameH,inputWidth,inputHeight);
            final long computed=SystemClock.elapsedRealtime();
            final boolean hudRegistered=hud!=null;
            if(analysisUpdates.offer(()->{
                long now=SystemClock.elapsedRealtime();
                if(!CaptureBoundary.current(round,captureRound,currentEpoch,epoch,active,finished,contentVisible))return;
                if(!Freshness.accept(frameTime,now,currentEpoch,epoch,contentVisible,Freshness.OBSERVATION_MAX_AGE_MS)){
                    invalidateVisibleAdvice(Readiness.READING);
                    int mask=(complete?1:0)|((vote!=null||local!=null)?2:0);
                    if(lastStaleMask!=mask){
                        lastStaleMask=mask;
                        Log.i(TAG,"STALE_DIAGNOSTIC_RESULT ageMs="+(now-frameTime)
                            +" sampleMs="+(entered-frameTime)+" workerMs="+(computed-entered)
                            +" uiMs="+(now-computed)+" hudRead="+complete+" fieldRead="+(vote!=null||local!=null));
                    }
                    return;
                }
                lastStaleMask=-1;
                if(ownMark&&!bridgeSeen&&!candidateSeen&&ringIsAdvice&&shown==anchorAdvice&&shownAt==anchorAt
                    &&HandEvidence.currentSlotConsistent(shownCardCost,shownSlotCost,dragging,
                        vote!=null&&(shownArena==null||!shownArena.equals(vote.arena)),
                        shown==null?null:shown.label,shownSlotNow)&&OwnMark.mayKeep(
                    frameTime,now,anchorAt,adviceUntil,markerDrawnAt)
                    && (elixir<0||elixir>=shownElixir) && getSystemService(PowerManager.class).isInteractive()){
                    lastCheckAt=frameTime;
                    noteGate("own-mark",frameTime,entered,computed,now);
                    return;
                }
                ArenaAtlas.Vote stable=atlasTracker.observe(vote,frameTime);
                boolean overlayAllowed=android.provider.Settings.canDrawOverlays(this);
                // Snapshot what is already painted before staging a renewed lease.
                final GuidanceFrame previousGuidance=guidance;
                final CastleCoach.Advice previousAdvice=displayedAdvice;
                final long previousDeadline=adviceUntil;
                final View previousRing=ringIsAdvice&&markerDrawnAt>=0?ring:null;
                final float previousX=ringWantX,previousY=ringWantY;
                status=Readiness.caption(stable==null?null:stable.arena,hudRegistered,elixir,
                    candidateSeen,overlayAllowed);
                final long deadline=frameTime+CastleCoach.MAX_AGE_MS;
                GuidanceFrame play=stable!=null&&vote!=null&&stable.arena.equals(vote.arena)
                    ?GuidanceFrame.play(vote.arena,vote.dx,vote.dy,advice,deadline):null;
                boolean present=play!=null&&point!=null
                    &&PresentationLease.canPresent(frameTime,now,currentEpoch,epoch,contentVisible,
                        CastleCoach.MAX_AGE_MS,ringIsAdvice&&markerDrawnAt>=0?displayedAdvice:null,adviceUntil,advice);
                noteGate(stable==null?"scene":dragging?"selection":!hudRegistered?"hud":elixir<0?"elixir"
                    :!candidateSeen?"no-candidate":advice==null?"latch":point==null?"point"
                    :!present?"lease rem="+(CastleCoach.MAX_AGE_MS-(now-frameTime)):"ok",
                    frameTime,entered,computed,now);
                adviceUntil=0;displayedAdvice=null;
                ui.removeCallbacks(hideStale);
                String shortText=Readiness.shortCaption(stable==null?null:stable.arena,hudRegistered,elixir,candidateSeen,overlayAllowed);
                if(dragging&&overlayAllowed&&stable!=null&&vote!=null&&stable.arena.equals(vote.arena)&&now<deadline){
                    guidance=GuidanceFrame.note("Carta seleccionada","",deadline);
                    status="Carta seleccionada";
                }else if(hint!=null&&!candidateSeen&&overlayAllowed&&stable!=null&&vote!=null
                    &&stable.arena.equals(vote.arena)&&now<frameTime+850){
                    guidance=GuidanceFrame.note(hint.caption,elixir<0?hint.place+" · Elixir sin confirmar":hint.place,frameTime+850);
                    status=hint.caption;
                }else{
                    guidance=GuidanceFrame.status(captionState.observe(shortText,currentEpoch,frameTime));
                }
                lastCheckAt=frameTime;
                if(ringIsAdvice&&!present)hideRing();
                if(stable!=null||local!=null){
                    if(!localWasMatched)Log.i(TAG,"RECORDED_FIELD "+(stable==null?"castle":stable.arena));
                }
                localWasMatched=stable!=null||local!=null;
                int readState=!hudRegistered?0:!complete?1:elixir<0?2:affordable==0?3:4;
                if(readState!=diagnosticRead){
                    diagnosticRead=readState;
                    // State only: do not log the raw frame, decoded identities or user information.
                    Log.i(TAG,"HUD_DIAGNOSTIC_STAGE "+readState);
                }
                if(complete&&!hudWasMatched)Log.i(TAG,"RECORDED_HUD_COMPLETE");
                hudWasMatched=complete;
                String profile=profiles.observe(cards,frameTime);
                if(profile!=null&&!profile.equals(lastProfile))Log.i(TAG,"DECK_PROFILE_RECOGNIZED");
                lastProfile=profile;
                if(affordable!=0&&affordable!=lastSpendMask)
                    Log.i(TAG,"RECORDED_SPEND_PROOF "+Integer.bitCount(affordable));
                lastSpendMask=affordable;
                if(!showingFixture&&present&&getSystemService(PowerManager.class).isInteractive()){
                    // Set the budget before adding the window. onDraw still checks
                    // whether that budget survived scheduling.
                    adviceUntil=deadline;
                    displayedAdvice=advice;
                    boolean drawn=showAdviceRing(point,advice.label,
                        "starter".equals(stable.arena)&&FloatingControlService.enabled);
                    if(drawn){
                        if(thisAdviceCost>=0||!PresentationLease.same(anchorAdvice,advice))shownCardCost=thisAdviceCost;
                        anchorAdvice=advice;anchorAt=frameTime;shownElixir=elixir;shownArena=stable.arena;
                    }
                    if(!drawn){
                        noteGate("overlay-refused",frameTime,entered,computed,now);
                        status=OVERLAY_UNAVAILABLE;
                        invalidateVisibleAdvice(OVERLAY_UNAVAILABLE);
                        return;
                    }
                    pendingGuidance=play;
                    if(GuidanceFrame.keepPainted(previousGuidance,play,now,previousDeadline,
                        previousRing!=null&&previousRing==ring,PresentationLease.same(previousAdvice,advice),
                        previousX,previousY,point.x,point.y)){
                        guidance=previousGuidance;
                        status=adviceStatus(advice);
                        if(ReleaseChannel.ENABLE_FIXTURE)
                            Log.i(TAG,"GUIDANCE_RENEWAL previousRemainingMs="+(previousDeadline-now));
                    }
                    ui.removeCallbacks(hideStale);
                    ui.postDelayed(hideStale,adviceUntil-now);
                    if(markerDrawnAt<0)status="Jugada detectada · preparando el aro";

                }else if(ringIsAdvice)hideRing();
            }))ui.post(this::applyLatestAnalysis);
            }catch(RuntimeException error){
                ui.post(()->recoverRead("analysis",error,round,currentEpoch));
            }finally{scanning=false;}
        });}catch(java.util.concurrent.RejectedExecutionException e){scanning=false;}
    }
    private int adviceCardCost(CastleCoach.Advice candidate,int[] hud){
        return candidate==null||spend==null||hud==null||candidate.slot<0||candidate.slot>3
            ?-1:spend.cost(hud,candidate.slot);
    }
    private FreePlay.Plan freePlanFor(ArenaAtlas.Vote vote,int[] pixels,int[] hud,int elixir,boolean wide){
        int activity=starterTactics.fieldActivity(vote,pixels,wide);
        if(activity<0)return null;
        if(activity!=0)return FreePlay.noteForActivity(activity);
        if(elixir<0)return null;
        DeckDecision.Card[] hand=freeHand.readLoose(hud,spend);
        if(hand==null)return FreePlay.waitForHand();
        int[] cost=new int[4];
        for(int i=0;i<4;i++)cost[i]=spend.cost(hud,i);
        boolean center=activity==0&&starterTactics.tileClear(vote,pixels,wide,(int)FreePlay.CENTER_X,(int)FreePlay.CENTER_Y);
        boolean back=ReleaseChannel.ENABLE_FIXTURE&&activity==0
            &&starterTactics.tileClear(vote,pixels,wide,(int)FreePlay.BACK_X,(int)FreePlay.BACK_Y);
        return FreePlay.choose(hand,cost,elixir,activity,center,back);
    }
    private void applyLatestAnalysis(){
        Runnable newest=analysisUpdates.take();
        if(newest==null||finished)return;
        int round=captureRound,token=epoch;
        CaptureBoundary.run(newest,error->recoverRead("presentation",error,round,token));
        FloatingControlService.renderCaptureState();
    }
    private void invalidateVisibleAdvice(String nonActionable){
        ui.removeCallbacks(hideStale);
        hideRing();
        anchorAdvice=null;anchorAt=-1;
        displayedAdvice=null;adviceUntil=0;guidance=GuidanceFrame.status(nonActionable);
        FloatingControlService.renderCaptureState();
    }
    private void updatePaintedPanel(){
        if(paintedUiQueued)return;
        paintedUiQueued=true;
        if(!paintedUi.post(()->{
            paintedUiQueued=false;
            if(!finished)FloatingControlService.renderCaptureState();
        }))paintedUiQueued=false;
    }
    private boolean publishPainted(GuidanceFrame play,View paintedView){
        if(play==null||paintedView==null||play!=pendingGuidance||paintedView!=ring
            ||!ringIsAdvice||!active||finished||!contentVisible||markerDrawnAt<0
            ||displayedAdvice==null||adviceUntil!=play.until||SystemClock.elapsedRealtime()>=play.until)return false;
        pendingGuidance=null;
        guidance=play;
        status=adviceStatus(displayedAdvice);
        if(ReleaseChannel.ENABLE_FIXTURE){
            String proof=play.action+" | "+play.context+" | "+play.place;
            if(!proof.equals(lastProof)){lastProof=proof;Log.i(TAG,"GUIDANCE "+proof);}
        }
        return true;
    }
    private boolean matchesFixture(Image im){
        Image.Plane plane=im.getPlanes()[0];
        return FrameStamp.fixture(plane.getBuffer(),im.getWidth(),im.getHeight(),
                                  plane.getRowStride(),plane.getPixelStride());
    }
    private static String adviceStatus(CastleCoach.Advice advice){
        return (advice.offense?"Ataque sugerido · ":"Defensa sugerida · ")+advice.label;
    }
    /** Reason the marker is (not) shown, as a state transition with timings. No frames, no player data. */
    private void noteGate(String gate,long frameTime,long entered,long computed,long now){
        if(!ReleaseChannel.ENABLE_FIXTURE)return;
        int space=gate.indexOf(' ');
        String kind=space<0?gate:gate.substring(0,space);
        if(kind.equals(lastGate))return;
        lastGate=kind;
        Log.i(TAG,"RING_GATE "+gate+" ageMs="+(now-frameTime)+" sampleMs="+(entered-frameTime)
            +" workerMs="+(computed-entered)+" uiMs="+(now-computed));
    }
    private static void allowCutout(WindowManager.LayoutParams lp){
        if(Build.VERSION.SDK_INT>=30)lp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        else if(Build.VERSION.SDK_INT>=28)lp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
    }
    /** First draw reported a different screen position than requested (cutout, insets): correct it once. */
    private void calibrateRing(View view,float dx,float dy){
        if(view!=ring||adviceParams==null||wm==null)return;
        int sx=Math.round(dx),sy=Math.round(dy);
        adviceParams.x+=sx;adviceParams.y+=sy;
        try{
            wm.updateViewLayout(ring,adviceParams);
            ringShiftX+=sx;ringShiftY+=sy;
            ring.invalidate();
            Log.i(TAG,"COACH_RING_CALIBRATED "+sx+","+sy);
        }catch(IllegalArgumentException|SecurityException error){discardMisalignedRing(view);}
    }
    private void discardMisalignedRing(View view){
        if(view!=ring)return;
        ringShiftX=0;ringShiftY=0;
        Log.w(TAG,"COACH_RING_POSITION_UNVERIFIED");
        status="Volviendo a medir la casilla";
        invalidateVisibleAdvice(status);
    }
    private float ringOpacity(){
        if(!Settings.canDrawOverlays(this))return 0;
        float limit=1;
        if(Build.VERSION.SDK_INT>=31){
            InputManager input=getSystemService(InputManager.class);
            if(input==null)return 0;
            limit=input.getMaximumObscuringOpacityForTouch();
        }
        return Math.min(.70f,limit-.05f);
    }
    private void showFixtureRing(){
        if(ringIsAdvice)hideRing();
        if(ring!=null)return;
        float opacity=ringOpacity();
        if(!Float.isFinite(opacity)||opacity<=0)return;
        int size=Math.round(44*getResources().getDisplayMetrics().density);
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(size,size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT);
        lp.alpha=opacity;
        lp.gravity=Gravity.CENTER;
        View v=new View(this){
            private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                p.setColor(0xff67ff86);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);
                c.drawCircle(getWidth()/2f,getHeight()/2f,getWidth()*.32f,p);
            }
        };
        try{wm.addView(v,lp);ring=v;Log.i(TAG,"FIXTURE_RING_ON");}
        catch(SecurityException|WindowManager.BadTokenException e){Log.w(TAG,"RING_UNAVAILABLE");}
    }
    private boolean showAdviceRing(AdviceScreenPoint point,String label,boolean compact){
        float opacity=ringOpacity();
        if(!Float.isFinite(opacity)||opacity<=0){hideRing();return false;}
        if(ring!=null&&(!ringIsAdvice||!label.equals(ringLabel)||ringCompact!=compact
                ||Math.abs(ringWantX-point.x)>4||Math.abs(ringWantY-point.y)>4))hideRing();
        ringWantX=point.x;ringWantY=point.y;
        if(ringIsAdvice&&adviceParams!=null){
            int x=Math.round(point.x-adviceParams.width*.5f)+ringShiftX;
            int y=Math.round(point.y-adviceParams.height*.72f)+ringShiftY;
            // The lease was renewed: repaint even if the position did not change.
            ring.invalidate();
            if(x==adviceParams.x&&y==adviceParams.y)return true;
            adviceParams.x=x;adviceParams.y=y;
            try{wm.updateViewLayout(ring,adviceParams);return true;}
            catch(IllegalArgumentException|SecurityException error){hideRing();return false;}
        }
        float density=getResources().getDisplayMetrics().density;
        int width=Math.round(130*density),height=Math.round(58*density);
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(width,height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                |WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);
        if(Build.VERSION.SDK_INT>=30)lp.setFitInsetsTypes(0);
        allowCutout(lp);
        lp.alpha=opacity;lp.gravity=Gravity.TOP|Gravity.LEFT;
        lp.x=Math.round(point.x-width*.5f)+ringShiftX;lp.y=Math.round(point.y-height*.72f)+ringShiftY;
        lp.setTitle("Arena: aro");
        View v=new View(this){
            private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path tileCorners=new Path();
            private final int[] onScreen=new int[2];
            private boolean drew,skipLogged,correctionQueued,correctionAttempted;
            @Override protected void onDraw(Canvas canvas){
                long paintedAt=SystemClock.elapsedRealtime();
                if(!active||!contentVisible||adviceUntil<=paintedAt){
                    if(!drew&&!skipLogged){
                        skipLogged=true;
                        Log.w(TAG,"COACH_RING_DRAW_SKIPPED active="+active+" visible="+contentVisible
                            +" lateMs="+(paintedAt-adviceUntil));
                    }
                    return;
                }
                if(this!=ring||!ringIsAdvice)return;
                float x=getWidth()*.5f,y=getHeight()*.72f;
                getLocationOnScreen(onScreen);
                final float expectX=ringWantX,expectY=ringWantY;
                final float stillX=onScreen[0]+x,stillY=onScreen[1]+y;
                final View self=this;
                int placement=MarkerAlignment.check(expectX,expectY,stillX,stillY,inputWidth,correctionAttempted);
                if(placement!=MarkerAlignment.ALIGNED){
                    if(!correctionQueued){
                        correctionQueued=true;
                        ui.post(()->{
                            correctionQueued=false;
                            if(self!=ring||!ringIsAdvice||SystemClock.elapsedRealtime()>=adviceUntil)return;
                            if(ringWantX!=expectX||ringWantY!=expectY){self.invalidate();return;}
                            // A queued relayout can land between the draw and this runnable.
                            // Recheck the real window before applying an offset.
                            self.getLocationOnScreen(onScreen);
                            float currentX=onScreen[0]+self.getWidth()*.5f,currentY=onScreen[1]+self.getHeight()*.72f;
                            int current=MarkerAlignment.check(expectX,expectY,currentX,currentY,inputWidth,correctionAttempted);
                            if(current==MarkerAlignment.ALIGNED){self.invalidate();return;}
                            if(current==MarkerAlignment.REJECT){discardMisalignedRing(self);return;}
                            correctionAttempted=true;
                            calibrateRing(self,expectX-currentX,expectY-currentY);
                        });
                    }
                    return;
                }
                p.setStyle(Paint.Style.STROKE);
                if(compact){
                    // The four corners outline one measured tile on this viewport,
                    // without the old width-derived circle spanning neighbours.
                    // Leave the tile interior clear for the terrain reader.
                    float rx=point.starterHalfW(),ry=point.starterHalfH();
                    tileCorners.rewind();
                    for(int sx=-1;sx<=1;sx+=2)for(int sy=-1;sy<=1;sy+=2){
                        tileCorners.moveTo(x+sx*rx*.94f,y+sy*ry);
                        tileCorners.lineTo(x+sx*rx,y+sy*ry);
                        tileCorners.lineTo(x+sx*rx,y+sy*ry*.38f);
                    }
                    p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
                    final float markStroke=point.starterStroke(density);
                    // Mint over bright grass is hard to read on its own. Keep
                    // the cue in the same cell and add a narrow dark outline.
                    p.setColor(0xff132427);
                    p.setStrokeWidth(markStroke+2f*Math.min(markStroke*.57f,1.18f*density));
                    canvas.drawPath(tileCorners,p);
                    p.setColor(0xff4dff91);p.setStrokeWidth(markStroke);
                    canvas.drawPath(tileCorners,p);
                }else{
                    float r=11*density;
                    p.setColor(0xff101522);p.setStrokeWidth(5f*density);
                    canvas.drawArc(x-r,y-r,x+r,y+r,180,180,false,p);
                    p.setColor(0xff67ff86);p.setStrokeWidth(2f*density);
                    canvas.drawArc(x-r,y-r,x+r,y+r,180,180,false,p);
                }
                if(!compact){
                    p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);
                    p.setTextSize(12*density);
                    p.setColor(0xfff6fff9);p.setShadowLayer(2*density,0,1,Color.BLACK);
                    canvas.drawText(label,x,y-22*density,p);
                    p.clearShadowLayer();
                }
                if(!drew){
                    drew=true;
                    markerDrawnAt=paintedAt;
                    mark=new OwnMark.Window(paintedAt,-1);
                    if(ReleaseChannel.ENABLE_FIXTURE)
                        Log.i(TAG,"ADVICE_DRAW_BUDGET "+(adviceUntil-paintedAt));
                    Log.i(TAG,"COACH_RING_DRAW "+Math.round(stillX)+","+Math.round(stillY)+" "+label);
                }
                // Associate this Canvas draw with exactly the lease it painted.
                // State only here; updating the floating view is still deferred.
                if(publishPainted(pendingGuidance,self))updatePaintedPanel();
            }
        };
        try{
            wm.addView(v,lp);ring=v;ringIsAdvice=true;adviceParams=lp;ringLabel=label;
            ringCompact=compact;
            Log.i(TAG,"COACH_RING_ON "+Math.round(point.x)+","+Math.round(point.y));return true;
        }catch(RuntimeException error){
            Log.w(TAG,"COACH_RING_REFUSED "+error.getClass().getSimpleName());
            return false;
        }
    }
    private void hideRing(){
        pendingGuidance=null;
        if(ring==null)return;
        // addView registers the window at once; isAttachedToWindow only turns true on the
        // first traversal, so guarding on it could leave an orphan window behind.
        try{wm.removeViewImmediate(ring);}catch(RuntimeException ignored){}
        if(ringIsAdvice){
            mark=mark.closedAt(SystemClock.elapsedRealtime());
            anchorAdvice=null;anchorAt=-1;shownElixir=-1;shownCardCost=-1;shownArena=null;
        }
        ring=null;adviceParams=null;ringLabel=null;lastProof="";
        if(ringIsAdvice&&markerDrawnAt>=0&&ReleaseChannel.ENABLE_FIXTURE)
            Log.i(TAG,"ADVICE_DRAW_DURATION "+(SystemClock.elapsedRealtime()-markerDrawnAt));
        markerDrawnAt=-1;
        if(ringIsAdvice)Log.i(TAG,"COACH_RING_OFF");
        else if(ReleaseChannel.ENABLE_FIXTURE)Log.i(TAG,"FIXTURE_RING_OFF");
        ringIsAdvice=false;
    }
    private Rect physicalBounds(){
        if(Build.VERSION.SDK_INT>=30)return wm.getMaximumWindowMetrics().getBounds();
        android.util.DisplayMetrics metrics=new android.util.DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(metrics);
        return new Rect(0,0,metrics.widthPixels,metrics.heightPixels);
    }
    private boolean geometryMatches(){
        Rect current=physicalBounds();
        return FrameStamp.sameGeometry(inputWidth,inputHeight,inputRotation,current.width(),current.height(),
            wm.getDefaultDisplay().getRotation());
    }
    @Override public void onConfigurationChanged(Configuration cfg){
        super.onConfigurationChanged(cfg);
        if(finished||!prepared||wm==null)return;
        if(!geometryMatches()){
            finish("configuration-geometry-change");
            return;
        }
        if(!active)return;
        // Android also dispatches configuration events for insets/immersive changes
        // without resizing the capture. Clear prior reads, but keep the same consent.
        epoch++;
        status="Captura activa · volviendo a medir";
        localWasMatched=false;hudWasMatched=false;diagnosticRead=-1;lastSpendMask=0;
        profiles.invalidate();lastProfile=null;
        atlasTracker.observe(null,SystemClock.elapsedRealtime());
        invalidateVisibleAdvice(Readiness.READING);
        Log.i(TAG,"CONFIGURATION_RESAMPLE");
    }
    private void finish(String reason){
        release(reason);
        stopSelf();
    }
    private void release(String reason){
        if(finished)return;
        finished=true;active=false;prepared=false;captureRound++;epoch++;
        status="viewport-change".equals(reason)||"configuration-geometry-change".equals(reason)
            ?"Cambió el tamaño de la pantalla. Volvé a compartirla completa y en vertical."
            :"portrait-required".equals(reason)?"Volvé a compartir la pantalla en vertical."
            :"control-hidden".equals(reason)?"No se pudo mostrar el botón. Revisá el permiso de ventanas flotantes."
            :"revoked".equals(reason)?"Volvé a compartir la pantalla para seguir."
            :"models-unavailable".equals(reason)?"Faltan datos de lectura. Revisá la instalación de Arena."
            :"error".equals(reason)||"missing-display".equals(reason)||"missing-projection".equals(reason)
                ?"No se pudo iniciar la captura. Volvé a autorizar la pantalla completa.":"Captura detenida";
        cleanup("advice",()->invalidateVisibleAdvice(""));
        final VirtualDisplay previousDisplay=display;display=null;
        if(previousDisplay!=null)cleanup("display",previousDisplay::release);
        final ImageReader toClose=reader;reader=null;
        final HandlerThread thread=cameraThread;cameraThread=null;
        Runnable closeReader=()->{
            if(toClose!=null)cleanup("reader",toClose::close);
            if(thread!=null)cleanup("reader-thread",thread::quitSafely);
        };
        if(camera==null||thread==null||!camera.post(closeReader))closeReader.run();
        cleanup("worker",vision::shutdownNow);
        final MediaProjection previousProjection=projection;projection=null;
        if(previousProjection!=null){
            cleanup("projection-callback",()->previousProjection.unregisterCallback(consent));
            if(!"revoked".equals(reason))cleanup("projection",previousProjection::stop);
        }
        cleanup("foreground",()->stopForeground(STOP_FOREGROUND_REMOVE));
        Log.i(TAG,"STOP "+reason+" frames="+frames);
    }
    private static void cleanup(String stage,Runnable release){
        CaptureBoundary.run(release,error->Log.w(TAG,"CAPTURE_CLEANUP "+stage+" "+error.getClass().getSimpleName()));
    }
    @Override public void onDestroy(){release("destroy");super.onDestroy();}
}



