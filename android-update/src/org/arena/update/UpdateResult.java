package org.arena.update;
import android.content.*;
import android.content.pm.PackageInstaller;

public final class UpdateResult extends BroadcastReceiver {
    static final String ACTION="org.arena.update.INSTALL_STATUS";
    public static volatile String status="";
    static volatile Intent pendingConfirmation;
    @Override public void onReceive(Context context,Intent result){
        if(!ACTION.equals(result.getAction()))return;
        int code=result.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        if(code==PackageInstaller.STATUS_PENDING_USER_ACTION){
            Intent confirmation=result.getParcelableExtra(Intent.EXTRA_INTENT);
            status="Confirma la actualización en el instalador de Android";
            pendingConfirmation=confirmation;
        }else{
            pendingConfirmation=null;
            if(code==PackageInstaller.STATUS_SUCCESS)status="Actualización instalada";
            else if(code==PackageInstaller.STATUS_FAILURE_ABORTED)status="Actualización cancelada";
            else status="Android no instaló la actualización";
        }
    }
}
