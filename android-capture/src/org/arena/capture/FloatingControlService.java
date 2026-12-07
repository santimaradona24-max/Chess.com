package org.arena.capture;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.hardware.input.InputManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.widget.Toast;

/** Visible, opt-in controls. This service holds no capture token, images or model state. */
public final class FloatingControlService extends Service {
    static boolean enabled,requested;
    private static FloatingControlService attachedControls;
    /** Capture dispatch and the floating controls share Android's main looper. */
    static void renderCaptureState(){
        FloatingControlService service=attachedControls;
        if(service!=null)CaptureBoundary.run(service::paint,service::lostControl);
    }
    private static final String HIDE="hide-float", CHANNEL="arena_controls";
    private static final int NOTIFICATION=22;
    private static final String START_LABEL="▶ Iniciar", STOP_LABEL="■ Detener", CLOSED_LABEL="Sin captura";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private WindowManager windows;
    private TextView button,caption,context,placement;
    private LinearLayout panel;
    private WindowManager.LayoutParams controlLayout,detailLayout;
    private Boolean paintedRunning;
    private final Runnable refresh=new Runnable(){
        @Override public void run(){
            CaptureBoundary.run(()->{
                if(!Settings.canDrawOverlays(FloatingControlService.this)){stopSelf();return;}
                paint();
                handler.postDelayed(this,CaptureService.active?250:450);
            },FloatingControlService.this::lostControl);
        }
    };
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        try{
            if(intent==null||HIDE.equals(intent.getAction())||!Settings.canDrawOverlays(this)){
                stopSelf();return START_NOT_STICKY;
            }
            if(button!=null)return START_NOT_STICKY;
            Intent open=new Intent(this,MainActivity.class);
            Intent hide=new Intent(this,FloatingControlService.class).setAction(HIDE);
            NotificationManager manager=getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Botón de Arena",NotificationManager.IMPORTANCE_LOW));
            Notification notice=new Notification.Builder(this,CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("Botón de Arena")
                .setContentText("El botón flotante inicia o detiene la captura.")
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null,"Abrir Arena",
                    PendingIntent.getActivity(this,8,open,PendingIntent.FLAG_IMMUTABLE)).build())
                .addAction(new Notification.Action.Builder(null,"Ocultar botón",
                    PendingIntent.getService(this,9,hide,PendingIntent.FLAG_IMMUTABLE)).build()).build();
            if(Build.VERSION.SDK_INT>=34)startForeground(NOTIFICATION,notice,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else if(Build.VERSION.SDK_INT>=29)startForeground(NOTIFICATION,notice,ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE);
            else startForeground(NOTIFICATION,notice);
            windows=getSystemService(WindowManager.class);
            TextView candidate=new TextView(this);
            candidate.setTextSize(13);
            candidate.setGravity(Gravity.CENTER);
            candidate.setPadding(dp(8),dp(2),dp(8),dp(2));
            candidate.setMaxLines(1);
            candidate.setOnClickListener(view->toggle());
            candidate.setOnLongClickListener(view->{stopSelf();return true;});
            caption=new TextView(this);
            caption.setTextSize(13);
            caption.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);
            caption.setTextColor(0xffe6eeec);
            caption.setGravity(Gravity.CENTER);
            caption.setPadding(dp(9),dp(4),dp(9),dp(4));
            caption.setMaxLines(2);
            caption.setMaxWidth(Math.max(dp(112),getResources().getDisplayMetrics().widthPixels-dp(20)));
            caption.setVisibility(android.view.View.GONE);
            GradientDrawable noteFace=new GradientDrawable();
            noteFace.setColor(0xf5132226);
            noteFace.setCornerRadius(dp(6));
            caption.setBackground(noteFace);
            panel=new LinearLayout(this);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setGravity(Gravity.RIGHT);
            LinearLayout.LayoutParams note=new LinearLayout.LayoutParams(-2,-2);
            note.topMargin=dp(2);
            panel.addView(caption,note);
            context=new TextView(this);
            context.setTextSize(11);
            context.setTextColor(0xffc1d3e5);
            context.setGravity(Gravity.CENTER);
            context.setPadding(dp(9),dp(2),dp(9),dp(3));
            context.setBackground(new GradientDrawable(){
                {setColor(0xf5152535);setCornerRadius(dp(6));}
            });
            context.setVisibility(android.view.View.GONE);
            panel.addView(context,new LinearLayout.LayoutParams(-2,-2));
            placement=new TextView(this);
            placement.setTextSize(12);
            placement.setTextColor(0xffedfff2);
            placement.setGravity(Gravity.CENTER);
            placement.setPadding(dp(7),0,dp(7),0);
            placement.setMaxLines(2);
            placement.setMaxWidth(Math.max(dp(112),getResources().getDisplayMetrics().widthPixels-dp(20)));
            placement.setVisibility(android.view.View.GONE);
            GradientDrawable locationFace=new GradientDrawable();
            locationFace.setColor(0xf513322b);
            locationFace.setCornerRadius(dp(6));
            placement.setBackground(locationFace);
            panel.addView(placement,new LinearLayout.LayoutParams(-2,-2));
            // A variable-width or disappearing hint must never relocate the
            // control or change the target of a tap already in flight.
            WindowManager.LayoutParams control=new WindowManager.LayoutParams(
                controlWidth(candidate),controlHeight(candidate),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    |WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
            control.gravity=Gravity.TOP|Gravity.RIGHT;
            control.x=dp(8);control.y=dp(92);
            control.setTitle("Arena: botón flotante");
            windows.addView(candidate,control);
            button=candidate;
            controlLayout=control;
            WindowManager.LayoutParams details=new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    |WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,PixelFormat.TRANSLUCENT);
            details.gravity=Gravity.TOP|Gravity.RIGHT;
            details.x=dp(8);details.y=control.y+control.height+dp(1);
            details.setTitle("Arena: indicación");
            float opacity=.71f;
            if(Build.VERSION.SDK_INT>=31){
                InputManager input=getSystemService(InputManager.class);
                opacity=input==null?0f:Math.max(0f,Math.min(opacity,input.getMaximumObscuringOpacityForTouch()-.05f));
            }
            details.alpha=opacity;
            panel.setVisibility(android.view.View.GONE);
            windows.addView(panel,details);
            detailLayout=details;
            attachedControls=this;
            enabled=true;
            handler.post(refresh);
            Log.i("ArenaCapture","FLOAT_READY");
        }catch(RuntimeException e){
            lostControl(e);
        }
        return START_NOT_STICKY;
    }
    private void lostControl(RuntimeException error){
        Log.w("ArenaCapture","FLOAT_FAILED "+error.getClass().getSimpleName());
        if(attachedControls==this)attachedControls=null;
        requested=false;
        enabled=false;
        handler.removeCallbacks(refresh);
        CaptureService.status="No se pudo mostrar el botón flotante";
        stopSelf();
    }
    private void toggle(){
        try{
            if(CaptureService.active){
                Log.i("ArenaCapture","FLOAT_STOP_TAP");
                startService(new Intent(this,CaptureService.class).setAction("pause"));
            }else if(CaptureService.prepared){
                Log.i("ArenaCapture","FLOAT_START_TAP");
                startService(new Intent(this,CaptureService.class).setAction("resume"));
            }else{
                Toast.makeText(this,"Arena no tiene permiso activo. Preparalo antes de jugar.",Toast.LENGTH_SHORT).show();
            }
        }catch(RuntimeException e){
            Log.w("ArenaCapture","FLOAT_TAP_FAILED "+e.getClass().getSimpleName());
            Toast.makeText(this,"No se pudo cambiar la captura de Arena",Toast.LENGTH_SHORT).show();
        }
    }
    private void paint(){
        if(button==null)return;
        boolean running=CaptureService.active;
        String label=running?STOP_LABEL:CaptureService.prepared?START_LABEL:CLOSED_LABEL;
        long now=SystemClock.elapsedRealtime();
        GuidanceFrame frame=CaptureService.liveGuidance(now);
        String details=frame.action,where=frame.place;
        if(!frame.context.contentEquals(context.getText()))context.setText(frame.context);
        context.setVisibility(frame.context.isEmpty()?android.view.View.GONE:android.view.View.VISIBLE);
        if(!where.contentEquals(placement.getText())){
            placement.setText(where);
            if(ReleaseChannel.ENABLE_FIXTURE&&!where.isEmpty())Log.i("ArenaCapture","FLOAT_PLACE "+where);
        }
        placement.setVisibility(where.isEmpty()?android.view.View.GONE:android.view.View.VISIBLE);
        if(!details.contentEquals(caption.getText())){
            caption.setText(details);
            if(ReleaseChannel.ENABLE_FIXTURE&&!details.isEmpty())Log.i("ArenaCapture","FLOAT_HINT "+details);
        }
        caption.setVisibility(details.isEmpty()?android.view.View.GONE:android.view.View.VISIBLE);
        panel.setVisibility(details.isEmpty()&&where.isEmpty()&&frame.context.isEmpty()?android.view.View.GONE:android.view.View.VISIBLE);
        if(label.contentEquals(button.getText())&&Boolean.valueOf(running).equals(paintedRunning))return;
        paintedRunning=running;
        button.setText(label);
        button.setContentDescription(running?"Detener Arena":"Iniciar Arena");
        button.setTextColor(running?0xffffe0d4:0xffd5ffe9);
        GradientDrawable face=new GradientDrawable();
        face.setColor(running?0xf5302427:0xf510302a);
        face.setStroke(dp(1),running?0xffff966e:0xff85eab7);
        face.setCornerRadius(dp(14));
        button.setBackground(face);
    }
    private int controlWidth(TextView view){
        // Measure the actual SP rendering once for all states. The window
        // should not move when the user taps Start and it changes to Stop.
        android.text.TextPaint paint=view.getPaint();
        float widest=Math.max(paint.measureText(START_LABEL),
            Math.max(paint.measureText(STOP_LABEL),paint.measureText(CLOSED_LABEL)));
        return Math.max(dp(90),(int)Math.ceil(widest)+view.getPaddingLeft()+view.getPaddingRight()+dp(2));
    }
    private int controlHeight(TextView view){
        android.graphics.Paint.FontMetricsInt metrics=view.getPaint().getFontMetricsInt();
        return Math.max(dp(44),metrics.bottom-metrics.top+view.getPaddingTop()+view.getPaddingBottom());
    }
    @Override public void onConfigurationChanged(Configuration config){
        super.onConfigurationChanged(config);
        if(button==null||controlLayout==null||detailLayout==null||windows==null)return;
        CaptureBoundary.run(()->{
            button.setTextSize(13);button.setPadding(dp(8),dp(2),dp(8),dp(2));
            caption.setTextSize(13);context.setTextSize(11);placement.setTextSize(12);
            int textWidth=Math.max(dp(112),getResources().getDisplayMetrics().widthPixels-dp(20));
            caption.setMaxWidth(textWidth);context.setMaxWidth(textWidth);placement.setMaxWidth(textWidth);
            controlLayout.x=dp(8);controlLayout.y=dp(92);
            controlLayout.width=controlWidth(button);controlLayout.height=controlHeight(button);
            detailLayout.x=dp(8);detailLayout.y=controlLayout.y+controlLayout.height+dp(1);
            windows.updateViewLayout(button,controlLayout);
            windows.updateViewLayout(panel,detailLayout);
        },this::lostControl);
    }
    private int dp(int px){return Math.round(px*getResources().getDisplayMetrics().density);}
    @Override public void onDestroy(){
        enabled=false;requested=false;
        if(attachedControls==this)attachedControls=null;
        handler.removeCallbacks(refresh);
        if(panel!=null&&windows!=null){try{windows.removeViewImmediate(panel);}catch(RuntimeException ignored){}}
        if(button!=null&&windows!=null){try{windows.removeViewImmediate(button);}catch(RuntimeException ignored){}}
        button=null;panel=null;controlLayout=null;detailLayout=null;
        // Hiding the control also releases any active capture.
        CaptureBoundary.run(()->{
            if(CaptureService.prepared)stopService(new Intent(this,CaptureService.class));
        },error->Log.w("ArenaCapture","FLOAT_STOP_CAPTURE "+error.getClass().getSimpleName()));
        CaptureBoundary.run(()->stopForeground(STOP_FOREGROUND_REMOVE),
            error->Log.w("ArenaCapture","FLOAT_STOP_FOREGROUND "+error.getClass().getSimpleName()));
        Log.i("ArenaCapture","FLOAT_HIDDEN");
        super.onDestroy();
    }
}


