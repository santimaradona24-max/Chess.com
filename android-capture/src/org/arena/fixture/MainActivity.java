package org.arena.fixture;
import android.app.Activity;
import android.graphics.*;
import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.*;
import java.io.IOException;
import java.io.FileInputStream;
import java.io.InputStream;

public final class MainActivity extends Activity{
    private MediaPlayer motionPlayer;
    private Surface motionSurface;

    private void setFixtureSource(MediaPlayer player,boolean local)throws IOException{
        if(local){
            // Only the disposable, debuggable fixture can read a private test file
            // inserted via run-as. Never add an exported file provider or read outside filesDir.
            try(FileInputStream input=openFileInput("local-replay.mp4")){
                long size=input.getChannel().size();
                if(size<1024||size>32L*1024*1024)throw new IOException("invalid local replay size");
                player.setDataSource(input.getFD(),0,size);
            }
        }else try(AssetFileDescriptor descriptor=getAssets().openFd("moving-starter.mp4")){
            player.setDataSource(descriptor.getFileDescriptor(),descriptor.getStartOffset(),descriptor.getLength());
        }
    }
    private void startMotionFixture(boolean local){
        TextureView screen=new TextureView(this);
        screen.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            @Override public void onSurfaceTextureAvailable(SurfaceTexture buffer,int w,int h){
                try{
                    motionSurface=new Surface(buffer);
                    motionPlayer=new MediaPlayer();
                    motionPlayer.setSurface(motionSurface);
                    setFixtureSource(motionPlayer,local);
                    motionPlayer.setOnPreparedListener(player->{
                        Log.i("ArenaFixture","MOTION_READY "+player.getDuration());
                        screen.setOnClickListener(view->{
                            if(!player.isPlaying()){
                                Log.i("ArenaFixture","MOTION_START");
                                player.start();
                            }
                        });
                    });
                    motionPlayer.setOnCompletionListener(player->Log.i("ArenaFixture","MOTION_END"));
                    motionPlayer.setOnErrorListener((player,what,extra)->{
                        Log.e("ArenaFixture","MOTION_ERROR "+what+" "+extra);return true;
                    });
                    motionPlayer.prepareAsync();
                }catch(IOException|RuntimeException e){
                    Log.e("ArenaFixture","MOTION_ERROR "+e.getClass().getSimpleName());
                }
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture buffer,int w,int h){}
            @Override public void onSurfaceTextureUpdated(SurfaceTexture buffer){}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture buffer){
                releaseMotion();return true;
            }
        });
        setContentView(screen);
    }
    private void releaseMotion(){
        if(motionPlayer!=null){motionPlayer.release();motionPlayer=null;}
        if(motionSurface!=null){motionSurface.release();motionSurface=null;}
    }
    @Override protected void onDestroy(){releaseMotion();super.onDestroy();}

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().getDecorView().setSystemUiVisibility(5894);
        if(getIntent().getBooleanExtra("local_replay_scene",false)
            &&(getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0){
            startMotionFixture(true);return;
        }
        if(getIntent().getBooleanExtra("moving_starter_scene",false)){startMotionFixture(false);return;}
        Bitmap sample=null,other=null;
        boolean coach=getIntent().getBooleanExtra("coach_scene",false);
        if(getIntent().getBooleanExtra("redmi_scene",false)){
            try(InputStream ready=getAssets().open("redmi-ready.webp");
                InputStream exit=getAssets().open("redmi-exit.webp")){
                sample=BitmapFactory.decodeStream(ready);
                other=BitmapFactory.decodeStream(exit);
            }catch(IOException ignored){}
        }
        if(getIntent().getBooleanExtra("starter_scene",false)){
            try(InputStream ready=getAssets().open("coach-starter-ready.webp");
                InputStream exit=getAssets().open("coach-starter-exit.webp")){
                sample=BitmapFactory.decodeStream(ready);
                other=BitmapFactory.decodeStream(exit);
            }catch(IOException ignored){}
        }
        if(getIntent().getBooleanExtra("starter_giant_scene",false)){
            try(InputStream ready=getAssets().open("giant-ready.webp");
                InputStream exit=getAssets().open("giant-exit.webp")){
                sample=BitmapFactory.decodeStream(ready);
                other=BitmapFactory.decodeStream(exit);
            }catch(IOException ignored){}
        }
        String metalMode=getIntent().getStringExtra("metal_scene");
        Bitmap[] moving=null;
        if("attack".equals(metalMode)||"defense".equals(metalMode)){
            try{
                if("attack".equals(metalMode)){
                    moving=new Bitmap[5];
                    for(int n=0;n<5;n++)try(InputStream f=getAssets().open("coach-metal-attack-"+(30+n)+".webp")){
                        moving[n]=BitmapFactory.decodeStream(f);
                    }
                    sample=moving[0];
                }else try(InputStream f=getAssets().open("coach-metal-defense.webp")){
                    sample=BitmapFactory.decodeStream(f);
                }
                try(InputStream f=getAssets().open("coach-metal-"+metalMode+"-exit.webp")){
                    other=BitmapFactory.decodeStream(f);
                }
            }catch(IOException ignored){moving=null;}
        }
        if(coach){
            try(InputStream ready=getAssets().open("coach-ready.png");
                InputStream drag=getAssets().open("coach-drag.png")){
                sample=BitmapFactory.decodeStream(ready);
                other=BitmapFactory.decodeStream(drag);
            }catch(IOException ignored){}
        }
        boolean hand=getIntent().getBooleanExtra("recorded_hand",false);
        if(!coach&&(hand||getIntent().getBooleanExtra("recorded_field",false))){
            try(InputStream source=getAssets().open(hand?"diagnostic-hand.png":"diagnostic-replay.png")){
                sample=BitmapFactory.decodeStream(source);
            }catch(IOException ignored){}
        }
        final Bitmap frame=sample,alternate=other;
        final Bitmap[] animation=moving;
        final long started=SystemClock.uptimeMillis();
        View guide=new View(this){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            boolean visible=true,pulse=false;
            void mark(Canvas c,float u,float v,int color){
                float x=u*getWidth(),y=v*getHeight();
                paint.setColor(color);c.drawRect(x-28,y-28,x+28,y+28,paint);
            }
            @Override protected void onDraw(Canvas c){
                if(frame!=null){
                    paint.setFilterBitmap(true);
                    Bitmap current=visible||alternate==null?frame:alternate;
                    if(visible&&animation!=null){
                        // Vary the attack reel's idle tail across the capture cadence.
                        // Keep the real frames and motion dwell unchanged, sampling
                        // different phases instead of repeating an unlucky alignment.
                        long period="attack".equals(metalMode)?6937L:6800L;
                        long phase=(SystemClock.uptimeMillis()-started)%period;
                        int n=phase<1900?0:(int)Math.min(animation.length-1,1+(phase-1900)/470);
                        if(phase>=4200&&alternate!=null)current=alternate;
                        else if(animation[n]!=null)current=animation[n];
                    }
                    c.drawBitmap(current,null,new Rect(0,0,getWidth(),getHeight()),paint);
                    paint.setColor(pulse?0xff2e3a47:0xff354553);pulse=!pulse;
                    c.drawRect(4,4,12,12,paint);
                    postInvalidateDelayed(animation!=null?65:coach?280:330);
                    return;
                }
                c.drawColor(0xff172530);
                if(visible){
                    mark(c,.20f,.20f,0xfff52337);mark(c,.80f,.20f,0xff23dceb);
                    mark(c,.20f,.76f,0xfff0d32d);mark(c,.80f,.76f,0xffa841f0);
                }
                paint.setColor(pulse?0xff2e3a47:0xff354553);pulse=!pulse;
                c.drawRect(5,5,30,30,paint);
                paint.setColor(Color.WHITE);paint.setTextSize(19);paint.setTextAlign(Paint.Align.CENTER);
                c.drawText(visible?"PATRÓN DE PRUEBA":"PATRÓN OCULTO",getWidth()/2f,getHeight()*.6f,paint);
                postInvalidateDelayed(115);
            }
            @Override public boolean onTouchEvent(MotionEvent e){
                if(e.getActionMasked()==MotionEvent.ACTION_UP){
                    Log.i("ArenaFixture","TOUCH "+e.getRawX()+","+e.getRawY());
                    visible=!visible;invalidate();
                }
                return true;
            }
        };
        setContentView(guide);
    }
}

