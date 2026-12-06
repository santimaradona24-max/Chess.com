package org.arena.update;

import android.app.PendingIntent;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import java.io.*;
import java.net.URI;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Connect these methods to explicit, foreground update controls, never the capture loop. */
public final class InAppUpdate {
    private final Context app;
    private final URI channel;
    private final String host;
    private final String channelKey;
    public InAppUpdate(Context context,URI manifestUrl,String releaseHost){
        this(context,manifestUrl,releaseHost,false);
    }
    public InAppUpdate(Context context,URI manifestUrl,String releaseHost,boolean privateChannel){
        app=context.getApplicationContext();
        if(!UpdatePolicy.trustedUrl(manifestUrl,releaseHost))throw new IllegalArgumentException("Invalid channel");
        host=releaseHost;channel=manifestUrl;
        channelKey=privateChannel?readChannelKey(app):null;
    }
    private static String readChannelKey(Context app){
        byte[] raw=new byte[64];
        try(InputStream data=app.getAssets().open("arena-update-key.txt")){
            new DataInputStream(data).readFully(raw);
            if(data.read()!=-1)throw new IOException("Invalid channel credential");
        }catch(IOException e){throw new IllegalArgumentException("Missing channel credential",e);}
        String k=new String(raw,java.nio.charset.StandardCharsets.US_ASCII);
        if(!k.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Invalid channel credential");
        return k;
    }
    public static final class Offer {
        public final long version,bytes;
        private final URI url;
        private final String sha;
        private Offer(long version,long bytes,URI url,String sha){
            this.version=version;this.bytes=bytes;this.url=url;this.sha=sha;
        }
    }
    public Intent settingsForInstallPermission(){
        return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+app.getPackageName()));
    }
    public boolean canInstall(){return app.getPackageManager().canRequestPackageInstalls();}
    private static int signaturesFlag(){
        return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
    }
    private static long version(PackageInfo info){
        return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
    }
    private static Signature[] signers(PackageInfo info){
        if(Build.VERSION.SDK_INT>=28){
            return info.signingInfo==null?null:info.signingInfo.getApkContentsSigners();
        }
        return info.signatures;
    }
    private HttpsURLConnection get(URI url)throws Exception{
        if(!UpdatePolicy.trustedUrl(url,host))throw new IOException("Unexpected host");
        HttpsURLConnection c=(HttpsURLConnection)url.toURL().openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(10000);c.setReadTimeout(12000);
        c.setRequestProperty("Accept-Encoding","identity");
        if(channelKey!=null)c.setRequestProperty("Authorization","Bearer "+channelKey);
        return c;
    }
    public Offer check()throws Exception{
        HttpsURLConnection c=get(channel);
        try{
            if(c.getResponseCode()!=200)throw new IOException("No update manifest");
            ByteArrayOutputStream buf=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] chunk=new byte[2048]; int n;
                while((n=in.read(chunk))!=-1){
                    if(buf.size()+n>16*1024)throw new IOException("Manifest too large");
                    buf.write(chunk,0,n);
                }
            }
            JSONObject j=new JSONObject(buf.toString("UTF-8"));
            long current=version(app.getPackageManager().getPackageInfo(app.getPackageName(),0));
            long next=j.getLong("versionCode"),bytes=j.getLong("size");
            URI url=URI.create(j.getString("apk"));
            String pkg=j.getString("packageName"),sha=j.getString("sha256");
            if(!app.getPackageName().equals(pkg))throw new IOException("Wrong package");
            if(next<=current)return null;
            if(!UpdatePolicy.offered(url,host,app.getPackageName(),pkg,current,next,bytes,sha))
                throw new IOException("Invalid update manifest");
            return new Offer(next,bytes,url,sha);
        }finally{c.disconnect();}
    }
    public void install(Offer update)throws Exception{
        if(update==null||!canInstall())throw new IllegalStateException("Installation permission required");
        File staged=File.createTempFile("arena-update-",".apk",app.getCacheDir());
        try{
            fetchAndVerify(update,staged);
            PackageInstaller installer=app.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams p=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            p.setAppPackageName(app.getPackageName());p.setSize(update.bytes);
            if(Build.VERSION.SDK_INT>=31)p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
            int id=installer.createSession(p);
            boolean sent=false;
            try(PackageInstaller.Session s=installer.openSession(id)){
                try(FileInputStream from=new FileInputStream(staged);
                    OutputStream to=s.openWrite("base.apk",0,update.bytes)){
                    byte[] buf=new byte[32768];int n;
                    while((n=from.read(buf))!=-1)to.write(buf,0,n);
                    s.fsync(to);
                }
                Intent reply=new Intent(app,UpdateResult.class).setAction(UpdateResult.ACTION);
                int flags=PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0);
                s.commit(PendingIntent.getBroadcast(app,id,reply,flags).getIntentSender());
                sent=true;
            }finally{if(!sent)installer.abandonSession(id);}
        }finally{staged.delete();}
    }
    private void fetchAndVerify(Offer update,File file)throws Exception{
        HttpsURLConnection c=get(update.url);
        try{
            if(c.getResponseCode()!=200)throw new IOException("No APK");
            long declared=c.getContentLengthLong();
            if(declared>=0&&declared!=update.bytes)throw new IOException("Wrong length");
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            long bytes=0;
            try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(file)){
                byte[] b=new byte[32768];int n;
                while((n=in.read(b))!=-1){
                    bytes+=n;
                    if(bytes>update.bytes)throw new IOException("Wrong length");
                    digest.update(b,0,n);out.write(b,0,n);
                }
            }
            if(bytes!=update.bytes||!UpdatePolicy.sameSha(update.sha,digest.digest()))throw new IOException("Wrong APK hash");
            PackageManager pm=app.getPackageManager();
            PackageInfo archive=pm.getPackageArchiveInfo(file.getAbsolutePath(),signaturesFlag());
            PackageInfo installed=pm.getPackageInfo(app.getPackageName(),signaturesFlag());
            if(archive==null||!installed.packageName.equals(archive.packageName)
                ||version(archive)!=update.version||version(archive)<=version(installed))
                throw new IOException("Wrong APK package or version");
            Signature[] old=signers(installed),pot=signers(archive);
            if(old==null||old.length!=1||pot==null||pot.length!=1||!Arrays.equals(old,pot))
                throw new IOException("APK signer does not match the installed app");
        }finally{c.disconnect();}
    }
}
