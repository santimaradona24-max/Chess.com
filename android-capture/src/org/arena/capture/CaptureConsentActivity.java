package org.arena.capture;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;

/** Asks for capture consent without taking the user back to Arena's main task. */
public final class CaptureConsentActivity extends Activity {
    private static final int REQUEST=61;
    static boolean showing;
    private boolean ownsPrompt;
    @Override protected void onCreate(Bundle previous){
        super.onCreate(previous);
        if(previous==null&&showing){finish();return;}
        showing=true;
        ownsPrompt=true;
        if(!FloatingControlService.enabled||!Settings.canDrawOverlays(this)||CaptureService.active){
            finish();
            return;
        }
        if(previous!=null)return;
        MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
        try{
            final Intent consent=Build.VERSION.SDK_INT>=34
                ?manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                :manager.createScreenCaptureIntent();
            startActivityForResult(consent,REQUEST);
        }catch(RuntimeException e){
            CaptureService.status="No se pudo abrir el permiso de captura";
            Log.w("ArenaCapture","FLOAT_CONSENT_FAILED "+e.getClass().getSimpleName());
            finish();
        }
    }
    @Override protected void onActivityResult(int code,int result,Intent payload){
        super.onActivityResult(code,result,payload);
        if(code!=REQUEST)return;
        try{
            if(result==RESULT_OK&&payload!=null&&FloatingControlService.enabled
                        &&Settings.canDrawOverlays(this)&&!CaptureService.active){
                startForegroundService(new Intent(this,CaptureService.class).putExtra("consent",payload)
                    .putExtra("require-floating-control",true));
                Log.i("ArenaCapture","FLOAT_CONSENT_GRANTED");
            }else{
                CaptureService.status="Captura no iniciada";
                Log.i("ArenaCapture","FLOAT_CONSENT_CANCELLED");
            }
        }catch(RuntimeException e){
            CaptureService.status="Android no pudo iniciar la captura";
            Log.w("ArenaCapture","FLOAT_START_FAILED "+e.getClass().getSimpleName());
        }finally{finish();}
    }
    @Override protected void onDestroy(){
        if(ownsPrompt&&!isChangingConfigurations())showing=false;
        super.onDestroy();
    }
}
