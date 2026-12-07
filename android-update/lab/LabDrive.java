package org.arena.update.qa;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import org.arena.update.UpdateActivity;

/** Test driver compiled only into the isolated QA APK. Clicks real application buttons. */
final class LabDrive implements Application.ActivityLifecycleCallbacks {
    private static final String TAG="ArenaUpdateQA";
    private final Handler ui=new Handler(Looper.getMainLooper());
    private Activity resumed;
    private int stage;
    private boolean restartedAfterCancel;
    private final int[] retried={0,0,0};
    private long deadline;

    static void attach(Application app) { app.registerActivityLifecycleCallbacks(new LabDrive()); }

    private static Button find(View v,String label) {
        if(v instanceof Button && label.contentEquals(((Button)v).getText())) return (Button)v;
        if(v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++) {
                Button b=find(g.getChildAt(i),label);
                if(b!=null)return b;
            }
        }
        return null;
    }

    private static boolean contains(View v,String text){
        if(v instanceof TextView && text.contentEquals(((TextView)v).getText()))return true;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)if(contains(g.getChildAt(i),text))return true;
        }
        return false;
    }

    private final Runnable advance=new Runnable(){
        @Override public void run() {
            Activity a=resumed;
            if(a==null||stage>=3&&restartedAfterCancel)return;
            if(SystemClock.elapsedRealtime()>deadline) {
                Log.e(TAG,"Real updater controls stalled at stage "+stage);
                return;
            }
            String[] labels={"Buscar actualización","Descargar e instalar","Abrir confirmación de Android"};
            View decor=a.getWindow().getDecorView();
            if(stage==3){
                if(!contains(decor,"Actualización cancelada")){ui.postDelayed(this,350);return;}
                restartedAfterCancel=true;stage=1;
                Log.i(TAG,"Verified cancellation in the real updater UI; retrying same offer");
            }
            if(stage==1&&contains(decor,"No se pudo comprobar el canal")&&retried[stage]++==0)stage=0;
            else if(stage==2&&contains(decor,"No se pudo verificar o preparar la actualización")&&retried[stage]++==0)stage=1;
            Button b=find(decor,labels[stage]);
            if(b!=null&&b.isEnabled()&&b.isShown()) {
                String label=labels[stage];
                stage++;
                b.performClick();
                Log.i(TAG,"QA clicked production control: "+label);
            }
            if(stage<3||!restartedAfterCancel)ui.postDelayed(this,350);
        }
    };

    @Override public void onActivityResumed(Activity a){
        if(!(a instanceof UpdateActivity))return;
        resumed=a;
        deadline=SystemClock.elapsedRealtime()+120000;
        ui.removeCallbacks(advance);
        ui.postDelayed(advance,350);
    }
    @Override public void onActivityPaused(Activity a){
        if(resumed==a){resumed=null;ui.removeCallbacks(advance);}
    }
    @Override public void onActivityCreated(Activity a,Bundle b){}
    @Override public void onActivityStarted(Activity a){}
    @Override public void onActivityStopped(Activity a){}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}
    @Override public void onActivityDestroyed(Activity a){}
}

