package org.arena.update;

import android.app.Activity;
import android.content.Intent;
import android.os.*;
import android.widget.*;
import java.net.URI;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Keep non-exported. Production passes baked-in BUILD channel and host, not a deep link. */
public final class UpdateActivity extends Activity {
    private InAppUpdate updater;
    private InAppUpdate.Offer offer;
    private boolean busy;
    private TextView status;
    private Button check,install;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private String shownResult="";
    private final Runnable refresh=new Runnable(){
        @Override public void run(){
            String s=UpdateResult.status;
            if(!shownResult.equals(s)){
                shownResult=s;
                if(!s.isEmpty())status.setText(s);
            }
            if(UpdateResult.pendingConfirmation!=null){
                install.setText("Abrir confirmación de Android");
                install.setEnabled(true);
            }
            ui.postDelayed(this,350);
        }
    };
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout layout=new LinearLayout(this);
        int p=Math.round(getResources().getDisplayMetrics().density*24);
        layout.setOrientation(LinearLayout.VERTICAL);layout.setPadding(p,p,p,p);
        TextView title=new TextView(this);title.setText("Actualizaciones de Arena");title.setTextSize(24);
        layout.addView(title);
        status=new TextView(this);status.setText("Buscá una nueva versión cuando quieras.");
        layout.addView(status);
        check=new Button(this);check.setText("Buscar actualización");layout.addView(check);
        install=new Button(this);install.setText("Descargar e instalar");install.setEnabled(false);layout.addView(install);
        setContentView(layout);
        try{
            updater=new InAppUpdate(this,URI.create(getIntent().getStringExtra("release-manifest")),
                                   getIntent().getStringExtra("release-host"),
                                   getIntent().getBooleanExtra("private-channel",false));
        }catch(IllegalArgumentException|NullPointerException e){
            status.setText("Canal de actualización no configurado");check.setEnabled(false);return;
        }
        check.setOnClickListener(v->checkForUpdate());install.setOnClickListener(v->installUpdate());
    }
    private void checkForUpdate(){
        if(busy)return;
        busy=true;offer=null;check.setEnabled(false);install.setEnabled(false);
        status.setText("Buscando actualización…");
        worker.submit(()->{
            try{
                InAppUpdate.Offer found=updater.check();
                ui.post(()->{if(isDestroyed())return;offer=found;busy=false;check.setEnabled(true);
                    install.setText("Descargar e instalar");install.setEnabled(found!=null);
                    status.setText(found==null?"Ya tenés la versión actual":"Hay una actualización disponible");});
            }catch(Exception e){ui.post(()->complete("No se pudo comprobar el canal"));}
        });
    }
    private void installUpdate(){
        if(busy)return;
        Intent prompt=UpdateResult.pendingConfirmation;
        if(prompt!=null){
            try{startActivity(prompt);}
            catch(android.content.ActivityNotFoundException|SecurityException e){status.setText("No se pudo abrir el instalador");}
            return;
        }
        if(offer==null)return;
        if(!updater.canInstall()){
            status.setText("Permití que Arena instale su actualización y volvé acá.");
            startActivity(updater.settingsForInstallPermission());return;
        }
        InAppUpdate.Offer chosen=offer;
        busy=true;check.setEnabled(false);install.setEnabled(false);status.setText("Descargando y verificando…");
        worker.submit(()->{
            try{updater.install(chosen);ui.post(()->complete("Esperando al instalador de Android…"));}
            catch(Exception e){ui.post(()->complete("No se pudo verificar o preparar la actualización"));}
        });
    }
    private void complete(String text){
        if(isDestroyed())return;
        busy=false;check.setEnabled(true);install.setEnabled(offer!=null);
        status.setText(text);
    }
    @Override protected void onStart(){super.onStart();ui.post(refresh);}
    @Override protected void onStop(){ui.removeCallbacks(refresh);super.onStop();}
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
}
