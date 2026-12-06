package org.arena.ringlab;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.input.InputManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.util.Log;
import android.view.*;
import android.widget.*;

public final class MainActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER);
        page.setPadding(24,24,24,24);
        page.setBackgroundColor(0xff162032);
        TextView title=new TextView(this);title.setTextSize(26);title.setTextColor(-1);
        title.setText("Prueba externa del aro");page.addView(title);
        TextView notes=new TextView(this);notes.setTextSize(16);notes.setTextColor(0xffc8d4e5);
        notes.setText("No es Arena. No lee ni graba la pantalla.\nPrepará el botón, abrí el juego y tocá Probar aro. Mantené el botón apretado para quitarlo.");
        page.addView(notes);
        Button prepare=new Button(this);prepare.setText("Preparar botón");
        prepare.setOnClickListener(v->{
            if(!Settings.canDrawOverlays(this)){
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));
                return;
            }
            startForegroundService(new Intent(this,LabService.class));
        });
        page.addView(prepare);
        Button close=new Button(this);close.setText("Cerrar prueba");
        close.setOnClickListener(v->stopService(new Intent(this,LabService.class)));page.addView(close);
        setContentView(page);
    }

    public static final class LabService extends Service {
        private static final String TAG="ArenaRingLab", CHANNEL="ring_lab";
        private final Handler ui=new Handler(Looper.getMainLooper());
        private final Runnable timeout=()->removeRing("timeout");
        private WindowManager wm;
        private TextView control;
        private View ring;
        private long attachedNs;
        @Override public IBinder onBind(Intent request){return null;}
        @Override public int onStartCommand(Intent intent,int flags,int id){
            if(!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Prueba de aro",NotificationManager.IMPORTANCE_LOW));
            Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_view)
                  .setContentTitle("Prueba externa del aro").setContentText("No captura la pantalla.").build();
            if(Build.VERSION.SDK_INT>=34)startForeground(19,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(19,n);
            if(control==null){wm=getSystemService(WindowManager.class);addControl();}
            return START_NOT_STICKY;
        }
        private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
        private WindowManager.LayoutParams p(int w,int h,int flags,String title){
            WindowManager.LayoutParams p=new WindowManager.LayoutParams(dp(w),dp(h),
                 WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,flags,PixelFormat.TRANSLUCENT);
            p.setTitle(title);return p;
        }
        private void updateControl(){
            if(control==null)return;
            control.setText(ring==null?"Probar aro":"Quitar aro");
        }
        private void addControl(){
            TextView view=new TextView(this);
            view.setTextSize(14);view.setTextColor(0xffffffff);view.setGravity(Gravity.CENTER);
            GradientDrawable g=new GradientDrawable();g.setColor(0xff182131);g.setCornerRadius(dp(10));g.setStroke(dp(2),0xffa0deb7);
            view.setBackground(g);
            view.setOnClickListener(v->{if(ring==null)showRing();else removeRing("manual");});
            view.setOnLongClickListener(v->{stopSelf();return true;});
            WindowManager.LayoutParams l=p(90,44,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|
                              WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,"RingLab: control");
            l.gravity=Gravity.TOP|Gravity.RIGHT;l.x=dp(8);l.y=dp(92);
            try {
                wm.addView(view,l);control=view;updateControl();
                view.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener(){
                    public void onGlobalLayout(){
                        if(view.getWidth()==0||view.getHeight()==0)return;
                        view.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                        if(control!=view)return;
                        int[] xy=new int[2];view.getLocationOnScreen(xy);
                        Log.i(TAG,"LAB_CONTROL "+(xy[0]+view.getWidth()/2)+","+(xy[1]+view.getHeight()/2));
                    }
                });
            }catch(RuntimeException e){Log.w(TAG,"CONTROL_ERROR "+e.getClass().getSimpleName());stopSelf();}
        }
        private float opacity(){
            if(!Settings.canDrawOverlays(this))return 0;
            float max=1f;
            if(Build.VERSION.SDK_INT>=31){
              InputManager input=getSystemService(InputManager.class);
              if(input==null)return 0;
              max=input.getMaximumObscuringOpacityForTouch();
            }
            return Math.min(.70f,max-.05f);
        }
        private void showRing(){
            float alpha=opacity();
            if(!Float.isFinite(alpha)||alpha<=0){Log.i(TAG,"RING_REFUSED");return;}
            WindowManager.LayoutParams l=p(148,124,WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,"RingLab: marcador");
            if(Build.VERSION.SDK_INT>=30)l.setFitInsetsTypes(0);
            l.gravity=Gravity.CENTER;l.alpha=alpha;
            View view=new View(this){
                private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                private boolean logged;
                @Override protected void onDraw(Canvas c){
                    if(ring!=this)return;
                    float x=getWidth()/2f,y=getHeight()/2f;
                    paint.setStrokeCap(Paint.Cap.ROUND);paint.setStyle(Paint.Style.STROKE);
                    paint.setColor(0xff071018);paint.setStrokeWidth(dp(11));c.drawCircle(x,y,dp(35),paint);
                    paint.setColor(0xff77ff9c);paint.setStrokeWidth(dp(7));c.drawCircle(x,y,dp(35),paint);
                    paint.setStyle(Paint.Style.FILL);paint.setColor(0xff0a172a);
                    c.drawRoundRect(x-dp(59),y+dp(43),x+dp(59),y+dp(63),dp(6),dp(6),paint);
                    paint.setColor(0xfff3fff8);paint.setTextSize(dp(12));paint.setTextAlign(Paint.Align.CENTER);
                    c.drawText("PRUEBA DE ARO",x,y+dp(57),paint);
                    if(!logged){
                      logged=true;int[] xy=new int[2];getLocationOnScreen(xy);
                      Log.i(TAG,"LAB_DRAW "+Math.round(xy[0]+x)+","+Math.round(xy[1]+y)
                          +" radius="+dp(35)+" delayMs="+((SystemClock.elapsedRealtimeNanos()-attachedNs)/1000000));
                    }
                }
            };
            ring=view;
            try{
              attachedNs=SystemClock.elapsedRealtimeNanos();
              wm.addView(view,l);Log.i(TAG,"LAB_ATTACHED alpha="+alpha);
              ui.removeCallbacks(timeout);ui.postDelayed(timeout,5500);updateControl();
            }catch(RuntimeException e){ring=null;Log.w(TAG,"RING_ERROR "+e.getClass().getSimpleName());}
        }
        private void detach(View target){
          if(target!=null&&wm!=null)try{wm.removeViewImmediate(target);}catch(IllegalArgumentException ignored){}
        }
        private void removeRing(String reason){
            ui.removeCallbacks(timeout);View target=ring;ring=null;
            if(target!=null){detach(target);Log.i(TAG,"LAB_REMOVED "+reason);}
            updateControl();
        }
        @Override public void onDestroy(){
            removeRing("close");detach(control);control=null;ui.removeCallbacksAndMessages(null);
            stopForeground(STOP_FOREGROUND_REMOVE);Log.i(TAG,"LAB_CLOSED");super.onDestroy();
        }
    }
}