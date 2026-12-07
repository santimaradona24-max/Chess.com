package org.arena.update;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;

/** One installer transaction per app process; the OS session ID survives Activity/process recreation. */
public final class UpdateResult extends BroadcastReceiver {
    static final String ACTION="org.arena.update.INSTALL_STATUS";
    private static final String STATE="arena-update-session", ID="session-id";
    private static final int NONE=-1, PREPARING=-2;
    private static int session=NONE;
    private static boolean orphan;
    private static String message="";
    private static Intent confirmation;
    static final class Snapshot {
        final boolean active,orphan;
        final String text;
        final Intent prompt;
        Snapshot(boolean active,boolean orphan,String text,Intent prompt){
            this.active=active;this.orphan=orphan;this.text=text;this.prompt=prompt;
        }
    }
    private static SharedPreferences state(Context context){
        return context.getSharedPreferences(STATE,Context.MODE_PRIVATE);
    }
    static synchronized Snapshot snapshot(){return new Snapshot(session!=NONE,orphan,message,confirmation);}
    static synchronized void restore(Context context){
        if(session!=NONE)return;
        final int id=state(context).getInt(ID,NONE);
        if(id<0)return;
        try{
            if(context.getPackageManager().getPackageInstaller().getSessionInfo(id)!=null){
                session=id;orphan=true;message="Hay un intento anterior pendiente";
            }else{
                state(context).edit().remove(ID).apply();
            }
        }catch(RuntimeException failure){
            message="No se pudo consultar el instalador de Android";
            session=id;orphan=true;
        }
    }
    static synchronized boolean begin(Context context){
        restore(context);
        if(session!=NONE)return false;
        session=PREPARING;message="Descargando y verificando…";
        confirmation=null;orphan=false;
        return true;
    }
    static synchronized void clearMessage(){if(session==NONE)message="";}
    static synchronized void expect(Context context,int id){
        if(session!=PREPARING||id<0)throw new IllegalStateException("Unexpected update session");
        if(!state(context).edit().putInt(ID,id).commit())throw new IllegalStateException("Cannot save session");
        session=id;message="Esperando al instalador de Android…";
    }
    static synchronized void failed(Context context){
        if(session!=NONE)close(context,"No se pudo verificar o preparar la actualización");
    }
    private static void close(Context context,String text){
        state(context).edit().remove(ID).apply();
        session=NONE;orphan=false;confirmation=null;message=text;
    }
    static synchronized void cancelPrevious(Context context){
        if(session<0||!orphan)return;
        PackageInstaller installer=context.getPackageManager().getPackageInstaller();
        try{
            if(installer.getSessionInfo(session)!=null)installer.abandonSession(session);
            close(context,"Intento anterior cancelado. Ya podés buscar otra vez.");
        }catch(RuntimeException failure){
            message="Android todavía no permite cancelar esta instalación";
        }
    }
    @Override public void onReceive(Context context,Intent result){
        if(!ACTION.equals(result.getAction()))return;
        final int id=result.getIntExtra(PackageInstaller.EXTRA_SESSION_ID,NONE);
        final int code=result.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        synchronized(UpdateResult.class){
            if(id<0||(session!=id&&(session!=NONE||state(context).getInt(ID,NONE)!=id)))return;
            if(code==PackageInstaller.STATUS_PENDING_USER_ACTION){
                Intent prompt=result.getParcelableExtra(Intent.EXTRA_INTENT);
                session=id;orphan=prompt==null;
                confirmation=prompt;
                message=prompt==null?"Android no devolvió la confirmación":
                    "Confirma la actualización en el instalador de Android";
            }else{
                close(context,code==PackageInstaller.STATUS_SUCCESS?"Actualización instalada":
                    code==PackageInstaller.STATUS_FAILURE_ABORTED?"Actualización cancelada":
                    "Android no instaló la actualización");
            }
        }
    }
}
