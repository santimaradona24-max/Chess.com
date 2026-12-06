package org.arena.fixture;
import android.app.Activity;
import android.graphics.*;
import android.os.Bundle;
import android.util.Log;
import android.view.*;
import java.io.IOException;
import java.io.InputStream;

public final class MainActivity extends Activity{
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().getDecorView().setSystemUiVisibility(5894);
        Bitmap sample=null,other=null;
        boolean coach=getIntent().getBooleanExtra("coach_scene",false);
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
                    c.drawBitmap(visible||alternate==null?frame:alternate,null,new Rect(0,0,getWidth(),getHeight()),paint);
                    paint.setColor(pulse?0xff2e3a47:0xff354553);pulse=!pulse;
                    c.drawRect(4,4,12,12,paint);
                    postInvalidateDelayed(coach?280:330);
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
