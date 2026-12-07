package org.arena.capture;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.view.View;
import android.widget.ScrollView;
import java.io.IOException;
import java.io.InputStream;
import android.media.projection.MediaProjectionManager;
import android.media.projection.MediaProjectionConfig;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.arena.update.UpdateActivity;
import org.arena.update.UpdateActivity.Surface;

public final class MainActivity extends Activity {
    static final int REQUEST_CAPTURE=21;
    private static final int REQUEST_OVERLAY=22;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private TextView status,overlayState;
    private boolean requesting,prepareControl,requestingOverlay;
    private long preparingUntil;
    private Button primary;
    private android.widget.Switch openingPilot;
    private final Runnable refresh=new Runnable(){
        @Override public void run(){
            if(primary!=null){renderHome();ui.postDelayed(this,400);return;}
            setIfChanged(status,CaptureService.status);
            setIfChanged(overlayState,Settings.canDrawOverlays(MainActivity.this)
                ?"Aro permitido":"Falta el permiso para mostrar el aro");
            if(openingPilot!=null)openingPilot.setEnabled(!requesting&&!CaptureService.prepared);
            ui.postDelayed(this,500);
        }
    };
    @Override protected void onCreate(Bundle save){
        super.onCreate(save);
        requesting=save!=null&&save.getBoolean("requesting");
        prepareControl=save!=null&&save.getBoolean("prepareControl");
        requestingOverlay=save!=null&&save.getBoolean("requestingOverlay");
        if(!ReleaseChannel.ENABLE_FIXTURE||getIntent().getBooleanExtra("qa-home",false)){showHome();return;}
        getWindow().setStatusBarColor(0xff0d1924);
        getWindow().setNavigationBarColor(0xff0d1924);
        final boolean coach=hasCoach();
        final boolean additionalTactics=hasAsset("metal-tactics.bin.gz");
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);scroll.setBackgroundColor(0xff0d1924);
        LinearLayout box=new LinearLayout(this);
        box.setPadding(dp(22),dp(24),dp(22),dp(24));
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        scroll.addView(box,new ScrollView.LayoutParams(-1,-2));
        box.addView(text(coach?"ENTRENADOR · ACCESO DE PRUEBA":"DIAGNÓSTICO INTERNO",12,0xff7fe5bc,false));
        LinearLayout.LayoutParams titleMargin=new LinearLayout.LayoutParams(-1,-2);
        titleMargin.topMargin=dp(7);
        box.addView(text("Arena",38,Color.WHITE,true),titleMargin);
        LinearLayout.LayoutParams explainMargin=new LinearLayout.LayoutParams(-1,-2);
        explainMargin.topMargin=dp(10);explainMargin.bottomMargin=dp(18);
        box.addView(text(coach?(additionalTactics
                ?"Sugerencias de ataque y defensa en arenas compatibles. Arena marca una casilla sin tocar cartas ni guardar video."
                :"Defensa asistida contra el Gigante noble en el castillo con Mago eléctrico. Arena no toca cartas ni graba la pantalla.")
            :"Captura local, sin recomendaciones en esta compilación. No guarda video.",15,0xffd9e5ef,false),explainMargin);
        LinearLayout visible=new LinearLayout(this);
        visible.setOrientation(LinearLayout.VERTICAL);
        visible.setPadding(dp(14),dp(13),dp(14),dp(13));
        visible.setBackground(shape(0xff172e40,0xff2b4c5e,13));
        status=text(CaptureService.status,15,0xff8cf0c1,true);
        overlayState=text("Comprobando permiso del aro",13,0xffb5c7d5,false);
        visible.addView(status);visible.addView(overlayState);
        LinearLayout.LayoutParams cardMargin=new LinearLayout.LayoutParams(-1,-2);
        cardMargin.bottomMargin=dp(18);
        box.addView(visible,cardMargin);
        if(ReleaseChannel.ENABLE_OPENING_PILOT&&hasAsset("starter-deck-hand.bin.gz")){
            openingPilot=new android.widget.Switch(this);
            openingPilot.setText("Probar apertura 1 contra 1");
            openingPilot.setTextColor(0xffe3f0f5);
            openingPilot.setTextSize(15);
            openingPilot.setMinimumHeight(dp(48));
            openingPilot.setChecked(save!=null&&save.getBoolean("openingPilot"));
            box.addView(openingPilot,new LinearLayout.LayoutParams(-1,-2));
        }
        addButton(box,"Activar botón flotante",true,v->{
            if(!Settings.canDrawOverlays(this)){
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:"+getPackageName())));
                return;
            }
            if(CaptureService.prepared){
                if(!FloatingControlService.enabled){
                    FloatingControlService.requested=true;
                    startForegroundService(new Intent(this,FloatingControlService.class));
                }
                return;
            }
            requestCapture(true);
        });
        addButton(box,"Ocultar botón flotante",false,v->stopService(
            new Intent(this,FloatingControlService.class)));
        addButton(box,"Compartir pantalla",false,v->requestCapture(false));
        addButton(box,"Detener captura",false,v->{
            android.util.Log.i("ArenaCapture","USER_STOP");
            if(CaptureService.prepared)startService(new Intent(this,CaptureService.class).setAction("stop"));
        });
        addButton(box,"Dar permiso al aro",false,v->startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:"+getPackageName()))));
        if(!ReleaseChannel.URL.isEmpty()){
            addButton(box,"Actualizaciones",false,v->openUpdates());
        }
        LinearLayout.LayoutParams footer=new LinearLayout.LayoutParams(-1,-2);
        footer.topMargin=dp(11);
        box.addView(text("Versión "+version()+"  ·  Autorizá el botón antes de abrir Clash. Iniciar y Detener no abren ventanas.",12,0xffa8bbc9,false),footer);
        setContentView(scroll);
    }
    private void showHome(){
        Surface skin=new Surface(this);
        LinearLayout page=skin.page();
        skin.add(page,skin.text("ARENA   /   GUÍA DE PARTIDA",11,Surface.MINT,true),0);
        TextView cover=skin.text("Arena",54,Surface.INK,true);
        cover.setLetterSpacing(-.055f);
        if(Build.VERSION.SDK_INT>=28)cover.setAccessibilityHeading(true);
        skin.add(page,cover,7);
        skin.add(page,skin.text("Leé la jugada.\nMarcá tu próxima casilla.",20,Surface.SOFT,false),3);
        skin.add(page,skin.cover(),20,154);
        LinearLayout session=skin.panel();
        skin.add(session,skin.text("TU PARTIDA",11,Surface.MINT,true),0);
        status=skin.text("",19,Surface.INK,true);
        skin.add(session,status,6);
        overlayState=skin.text("",14,Surface.SOFT,false);
        skin.add(session,overlayState,5);
        primary=skin.button("Preparar partida",true,v->homeAction());
        skin.add(session,primary,15);
        skin.add(page,session,16);
        if(!ReleaseChannel.URL.isEmpty()){
            Button updates=skin.button("Actualizaciones",false,v->openUpdates());
            updates.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            skin.add(page,updates,12);
        }
        skin.add(page,skin.text("Versión "+version()+"  ·  No guarda video",12,Surface.SOFT,false),14);
        renderHome();
    }
    private void renderHome(){
        boolean ready=CaptureService.prepared&&FloatingControlService.enabled;
        boolean preparing=!ready&&android.os.SystemClock.elapsedRealtime()<preparingUntil;
        String detail=CaptureService.status;
        boolean issue=detail.startsWith("No se pudo")||detail.startsWith("Cambió el tamaño")
            ||detail.startsWith("Volvé a compartir")||detail.startsWith("Faltan datos");
        boolean allowed=Settings.canDrawOverlays(this);
        boolean denied="Permiso no concedido".equals(CaptureService.status);
        setIfChanged(status,CaptureService.active?"Analizando partida":ready?"Botón flotante listo":
            requesting?"Esperando a Android":preparing?"Preparando el botón…":denied?"Pantalla no compartida":issue?"La captura no está disponible":"Listo para preparar");
        setIfChanged(overlayState,ready?"Usá Iniciar o Detener en el botón sobre el juego.":
            issue?detail:!allowed?"Concedé el permiso para mostrar el aro y el botón sobre el juego.":
            "Autorizá la pantalla completa antes de abrir Clash.");
        setIfChanged(primary,ready?"Retirar botón flotante":"Preparar partida");
        primary.setEnabled(!requesting&&!requestingOverlay&&!preparing);
    }
    private void homeAction(){
        if(requesting||requestingOverlay)return;
        if(CaptureService.prepared&&FloatingControlService.enabled){
            stopService(new Intent(this,FloatingControlService.class));
            if(CaptureService.prepared)startService(new Intent(this,CaptureService.class).setAction("stop"));
            return;
        }
        if(!Settings.canDrawOverlays(this)){
            requestingOverlay=true;renderHome();
            try{
                startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:"+getPackageName())),REQUEST_OVERLAY);
            }catch(RuntimeException error){
                requestingOverlay=false;
                CaptureService.status="No se pudo abrir el permiso de ventanas flotantes. Buscalo en Ajustes de Android.";
                renderHome();
            }
            return;
        }
        if(CaptureService.prepared){
            try{
                FloatingControlService.requested=true;
                preparingUntil=android.os.SystemClock.elapsedRealtime()+2200;
                startForegroundService(new Intent(this,FloatingControlService.class));
                renderHome();
            }catch(RuntimeException e){CaptureService.status="No se pudo mostrar el botón. Revisá el permiso de ventanas flotantes.";preparingUntil=0;renderHome();}
            return;
        }
        requestCapture(true);
    }
    private void openUpdates(){
        Intent page=new Intent(this,UpdateActivity.class);
        page.putExtra("release-manifest",ReleaseChannel.URL);
        page.putExtra("release-host",ReleaseChannel.HOST);
        page.putExtra("private-channel",ReleaseChannel.PRIVATE_CHANNEL);
        startActivity(page);
    }
    private boolean hasCoach(){
        try(InputStream file=getAssets().open("castle-giant.bin")){return file.read()=='C';}
        catch(IOException ignored){return false;}
    }
    private boolean hasAsset(String name){
        try(InputStream file=getAssets().open(name)){return file.read()>=0;}
        catch(IOException ignored){return false;}
    }
    private String version(){
        try{
            PackageInfo info=getPackageManager().getPackageInfo(getPackageName(),0);
            return Build.VERSION.SDK_INT>=28?Long.toString(info.getLongVersionCode()):Integer.toString(info.versionCode);
        }catch(android.content.pm.PackageManager.NameNotFoundException ignored){return "interna";}
    }
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView text(String words,float size,int color,boolean accent){
        TextView label=new TextView(this);
        label.setText(words);label.setTextSize(size);label.setTextColor(color);
        if(accent)label.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
        return label;
    }
    private GradientDrawable shape(int fill,int outline,int radius){
        GradientDrawable box=new GradientDrawable();
        box.setColor(fill);box.setStroke(dp(1),outline);box.setCornerRadius(dp(radius));return box;
    }
    private void addButton(LinearLayout box,String label,boolean primary,View.OnClickListener action){
        Button b=new Button(this);
        b.setAllCaps(false);b.setText(label);b.setTextSize(15);
        b.setTextColor(primary?0xff072119:0xffe3f0f5);
        GradientDrawable face=primary?shape(0xff8bf3bd,0xff8bf3bd,11):shape(0xff192c3b,0xff365267,11);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(primary?0x2941233a:0x39ffffff),face,null));
        b.setOnClickListener(action);
        LinearLayout.LayoutParams attrs=new LinearLayout.LayoutParams(-1,dp(50));
        attrs.bottomMargin=dp(8);
        box.addView(b,attrs);
    }
    private static void setIfChanged(TextView label,String value){
        if(!value.contentEquals(label.getText()))label.setText(value);
    }
    private void requestCapture(boolean forControl){
        if(requesting)return;
        if(CaptureService.prepared){
            if(!forControl&&!CaptureService.active)startService(
                new Intent(this,CaptureService.class).setAction("resume"));
            return;
        }
        requesting=true;prepareControl=forControl;
        if(primary!=null)renderHome();
        CaptureBoundary.run(()->{
            MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
            if(manager==null)throw new IllegalStateException("Media projection unavailable");
            Intent permission=Build.VERSION.SDK_INT>=34
                ?manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                :manager.createScreenCaptureIntent();
            startActivityForResult(permission,REQUEST_CAPTURE);
        },error->{
            // Android or the OEM may refuse to resolve this activity. Do
            // not leave preparation or the update screen stuck behind it.
            requesting=false;prepareControl=false;preparingUntil=0;
            CaptureService.status="No se pudo abrir el permiso de captura. Probá preparar la partida otra vez.";
            if(primary!=null)renderHome();
        });
    }
    @Override protected void onActivityResult(int code,int result,Intent payload){
        super.onActivityResult(code,result,payload);
        if(code==REQUEST_OVERLAY){
            requestingOverlay=false;
            if(primary!=null){
                renderHome();
                if(Settings.canDrawOverlays(this))requestCapture(true);
            }
            return;
        }
        if(code!=REQUEST_CAPTURE)return;
        requesting=false;
        if(result!=RESULT_OK||payload==null){
            prepareControl=false;preparingUntil=0;
            CaptureService.status="Permiso no concedido";
            if(primary!=null)renderHome();
            return;
        }
        Intent work=new Intent(this,CaptureService.class);
        work.putExtra("consent",payload);
        if(ReleaseChannel.ENABLE_OPENING_PILOT&&openingPilot!=null&&openingPilot.isChecked())
            work.putExtra("known-starter-1v1-pilot",true);
        try{
            if(prepareControl){
                if(!Settings.canDrawOverlays(this)){
                    CaptureService.status="No se pudo mostrar el botón sin permiso de ventanas flotantes.";
                    return;
                }
                FloatingControlService.requested=true;
                preparingUntil=android.os.SystemClock.elapsedRealtime()+2200;
                if(!FloatingControlService.enabled)startForegroundService(new Intent(this,FloatingControlService.class));
                work.putExtra("prepare-control",true);
            }
            startForegroundService(work);
        }catch(RuntimeException e){
            preparingUntil=0;
            CaptureService.status="No se pudo iniciar la captura. Volvé a autorizar la pantalla completa.";
            stopService(new Intent(this,FloatingControlService.class));
        }
    }
    @Override protected void onSaveInstanceState(Bundle result){
        super.onSaveInstanceState(result); result.putBoolean("requesting",requesting);result.putBoolean("prepareControl",prepareControl);
        result.putBoolean("requestingOverlay",requestingOverlay);
        result.putBoolean("openingPilot",openingPilot!=null&&openingPilot.isChecked());
    }
    @Override protected void onStart(){super.onStart();ui.post(refresh);}
    @Override protected void onStop(){ui.removeCallbacks(refresh);super.onStop();}
}


