package org.arena.capture;

import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.*;

public final class MainActivity extends Activity {
    private static final int REQUEST_CAPTURE=21;
    private TextView note;
    private boolean waitingOverlay,requesting;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        waitingOverlay=saved!=null&&saved.getBoolean("waitingOverlay");
        requesting=saved!=null&&saved.getBoolean("requesting");
        getWindow().setStatusBarColor(0xff111e2d);
        getWindow().setNavigationBarColor(0xff111e2d);
        LinearLayout box=new LinearLayout(this);
        box.setBackgroundColor(0xff111e2d);box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);box.setPadding(dp(22),dp(24),dp(22),dp(24));
        TextView title=new TextView(this);title.setText("Diagnóstico 1v1");
        title.setTextColor(Color.WHITE);title.setTextSize(32);box.addView(title);
        note=new TextView(this);note.setTextColor(0xffc9d7e4);note.setTextSize(15);
        note.setPadding(0,dp(10),0,dp(21));box.addView(note);
        note.setText("Prepará la prueba, abrí Clash y tocá Iniciar en el botón flotante.");
        Button start=button("Iniciar prueba 1v1",true);box.addView(start,params());
        start.setOnClickListener(v->begin());
        Button copy=button("Copiar diagnóstico",false);box.addView(copy,params());
        copy.setOnClickListener(v->{
            ClipboardManager clipboard=getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText("Diagnóstico de apertura",OpeningTrace.snapshot()));
            OpeningTrace.write("EXPORTACIÓN",0,"copiado");
            note.setText("Diagnóstico copiado. Pegalo en el chat.");
        });
        ScrollView screen=new ScrollView(this);screen.setFillViewport(true);screen.addView(box);
        setContentView(screen);
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout.LayoutParams params(){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(52));p.bottomMargin=dp(9);return p;
    }
    private Button button(String label,boolean primary){
        Button b=new Button(this);b.setAllCaps(false);b.setText(label);b.setTextSize(16);
        b.setTextColor(primary?0xff092018:0xffe9f1f8);
        GradientDrawable face=new GradientDrawable();
        face.setColor(primary?0xff99ecc5:0xff21364a);face.setCornerRadius(dp(10));
        b.setBackground(face);return b;
    }
    private void begin(){
        if(requesting||waitingOverlay)return;
        if(!Settings.canDrawOverlays(this)){
            waitingOverlay=true;note.setText("Permití que el diagnóstico se muestre encima de Clash.");
            try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}
            catch(ActivityNotFoundException e){waitingOverlay=false;note.setText("Habilitá «Mostrar sobre otras apps» en Ajustes y volvé a tocar Iniciar prueba 1v1.");}
            return;
        }
        openConsent();
    }
    @Override protected void onResume(){
        super.onResume();
        if(waitingOverlay){
            waitingOverlay=false;
            if(Settings.canDrawOverlays(this))openConsent();
            else note.setText("Falta autorizar que el diagnóstico se muestre sobre otras apps.");
        }
    }
    private void openConsent(){
        if(requesting)return;
        if(CaptureService.prepared){
            if(!FloatingControlService.enabled){
                FloatingControlService.requested=true;
                startForegroundService(new Intent(this,FloatingControlService.class));
            }
            note.setText("Volvé a Clash y usá el botón flotante.");
            return;
        }
        MediaProjectionManager m=getSystemService(MediaProjectionManager.class);
        if(m==null){note.setText("No se pudo preparar la captura.");return;}
        requesting=true;
        Intent consent=Build.VERSION.SDK_INT>=34
            ?m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            :m.createScreenCaptureIntent();
        startActivityForResult(consent,REQUEST_CAPTURE);
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code!=REQUEST_CAPTURE)return;
        requesting=false;
        if(result!=RESULT_OK||data==null){note.setText("No se autorizó compartir la pantalla.");return;}
        if(!Settings.canDrawOverlays(this)){note.setText("Falta el permiso del botón flotante.");return;}
        FloatingControlService.requested=true;
        startForegroundService(new Intent(this,FloatingControlService.class));
        startForegroundService(new Intent(this,CaptureService.class)
            .putExtra("consent",data).putExtra("prepare-control",true));
        note.setText("Abrí Clash y tocá Iniciar en el botón flotante.");
    }
    @Override protected void onSaveInstanceState(Bundle s){
        super.onSaveInstanceState(s);s.putBoolean("waitingOverlay",waitingOverlay);s.putBoolean("requesting",requesting);
    }
}
