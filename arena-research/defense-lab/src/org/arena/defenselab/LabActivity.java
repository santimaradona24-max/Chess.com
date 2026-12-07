package org.arena.defenselab;

import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Color;
import android.view.View;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.util.Log;
import android.content.Context;

/** Sandbox screen: shows the decision gate's synthetic receipts, never captures or overlays other apps. */
public final class LabActivity extends Activity {
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        String extra=getIntent().getStringExtra("example");
        TrialSequence.Example example=TrialSequence.Example.CAPTURE_PAUSED;
        try{if(extra!=null)example=TrialSequence.Example.valueOf(extra);}catch(IllegalArgumentException ignored){}
        setContentView(new Board(this,example));
    }
    private static final class Board extends View {
        private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TrialSequence.Example example;
        private StarterDefenseJoin.Answer answer;
        private boolean armed,painted,erased;
        Board(Context c,TrialSequence.Example e){
            super(c);example=e;setClickable(true);
            setContentDescription("Tablero sintético. Tocá el panel inferior para ejecutar.");
        }
        @Override public boolean onTouchEvent(MotionEvent ev){
            if(ev.getAction()==MotionEvent.ACTION_UP&&ev.getY()>getHeight()*657f/806){
                performClick();
                return true;
            }
            return super.onTouchEvent(ev);
        }
        @Override public boolean performClick(){
            super.performClick();
            armed=true;painted=false;erased=false;answer=null;invalidate();
            return true;
        }
        private void text(Canvas c,String label,float x,float y,float size,int color){
            brush.setStyle(Paint.Style.FILL);brush.setTextSize(size);brush.setColor(color);
            c.drawText(label,x,y,brush);
        }
        private void fill(Canvas c,int color,float l,float t,float r,float b){
            brush.setColor(color);brush.setStyle(Paint.Style.FILL);c.drawRect(l,t,r,b,brush);
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            final long now=SystemClock.elapsedRealtime();
            canvas.save();
            float sx=getWidth()/384f,sy=getHeight()/806f;
            canvas.scale(sx,sy);
            fill(canvas,0xff132128,0,0,384,806);
            for(int y=128;y<642;y+=16)for(int x=12;x<372;x+=20)
                fill(canvas,(((x-12)/20+(y-128)/16)%2==0)?0xff41623e:0xff3b5a39,x,y,Math.min(x+20,372),Math.min(y+16,642));
            fill(canvas,0xff32758b,12,332,372,369);
            fill(canvas,0xffa98b60,57,330,98,371);
            fill(canvas,0xffa98b60,285,330,325,371);
            text(canvas,"LAB DE DEFENSA · ARENA INICIAL",18,38,17,0xffdce8e7);
            text(canvas,"Escena sintética, no es una partida de Clash",18,60,12,0xffb3c6c4);
            text(canvas,"Entrada: "+example.name(),18,86,12,0xffb3c6c4);
            fill(canvas,0xff182f38,12,657,372,786);
            if(!armed){
                text(canvas,"Ejecutar ensayo",24,695,20,Color.WHITE);
                text(canvas,"Tocá este panel para empezar.",24,727,13,0xffdfeae9);
                canvas.restore();
                return;
            }
            if(answer==null){
                // Two separate sample receipts, in the same fixture's clock domain.
                final int[] origin=new int[2];
                getLocationOnScreen(origin);
                Log.i("ArenaStarterLab","GEOMETRY "+origin[0]+","+origin[1]+","+getWidth()+","+getHeight());
                answer=TrialSequence.run(new StarterDefenseJoin(),example,now,0,0);
                Log.i("ArenaStarterLab","RESULT "+answer.result.name());
                if(answer.paintableAt(now)){
                    // Kept long enough for normal compositing, then rejected by the SAME expiry onDraw.
                    postDelayed(this::invalidate,Math.max(0,answer.validUntil-now+10));
                }
            }
            final boolean show=answer.paintableAt(now);
            if(show){
                final float x=answer.x,y=answer.y;
                // Inset from the synthetic grass seams, including outline thickness.
                brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(3);brush.setColor(0xff192724);
                canvas.drawRoundRect(new RectF(x-7,y-5,x+7,y+5),3,3,brush);
                brush.setStrokeWidth(2);brush.setColor(0xff76ff96);
                canvas.drawRoundRect(new RectF(x-7,y-5,x+7,y+5),3,3,brush);
                text(canvas,answer.action(),24,692,20,Color.WHITE);
                text(canvas,answer.target(),24,720,17,0xffdfeae9);
                text(canvas,answer.place(),24,748,17,0xffbff7cc);
                if(!painted){
                    painted=true;
                    Log.i("ArenaStarterLab","PAINT "+Math.round(x*sx)+","+Math.round(y*sy));
                }
            }else{
                text(canvas,"Sin marcador",24,696,20,Color.WHITE);
                text(canvas,"Una prueba no equivale a una jugada real.",24,727,13,0xffdfeae9);
                if(painted&&!erased){
                    erased=true;
                    Log.i("ArenaStarterLab","ERASE_AFTER_EXPIRY");
                }
            }
            canvas.restore();
        }
    }
}
