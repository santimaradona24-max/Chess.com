package org.chessvision.diagnostics;
import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.nio.ByteBuffer;
import java.util.Locale;

public class MainActivity extends Activity {
 static final String PREF="capture_stats";
 static final int REQ=41;
 final Handler ui=new Handler(Looper.getMainLooper());
 TextView output;
 ImageView preview;
 static volatile Bitmap latestPreview;
 static volatile long previewAt;
 static volatile boolean previewEnabled=true;
 final Runnable refresh=new Runnable(){public void run(){output.setText(getSharedPreferences(PREF,0).getString("report","Sin sesión")+(previewAt==0?"":"\nÚltima vista previa: hace "+((SystemClock.elapsedRealtime()-previewAt)/1000)+" s"));preview.setImageBitmap(latestPreview);ui.postDelayed(this,500);}};
 @Override public void onCreate(Bundle b){super.onCreate(b);
 LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(30,70,30,30);ScrollView scroll=new ScrollView(this);scroll.addView(l);setContentView(scroll);
 TextView t=new TextView(this);t.setText("Chess Vision · Laboratorio");t.setTextSize(26);l.addView(t);
 TextView h=new TextView(this);h.setText("Diagnóstico de captura: elegí la aplicación de prueba en Android. La vista previa permanece únicamente en memoria. No identifica automáticamente el paquete capturado.");l.addView(h);
 Button start=new Button(this);start.setText("Iniciar prueba");l.addView(start);
 start.setOnClickListener(v->{latestPreview=null;previewAt=0;previewEnabled=true;stopService(new Intent(this,CaptureService.class));MediaProjectionManager m=getSystemService(MediaProjectionManager.class);startActivityForResult(m.createScreenCaptureIntent(),REQ);});
 Button stop=new Button(this);stop.setText("Detener prueba");l.addView(stop);stop.setOnClickListener(v->stopService(new Intent(this,CaptureService.class)));
 Button freeze=new Button(this);freeze.setText("Congelar / reanudar vista previa");l.addView(freeze);freeze.setOnClickListener(v->{previewEnabled=!previewEnabled;freeze.setText(previewEnabled?"Congelar vista previa":"Reanudar vista previa");});
 Button clear=new Button(this);clear.setText("Borrar vista previa");l.addView(clear);clear.setOnClickListener(v->{previewEnabled=false;latestPreview=null;previewAt=0;preview.setImageDrawable(null);freeze.setText("Reanudar vista previa");});
 Button training=new Button(this);training.setText("Entrenamiento · Stockfish");l.addView(training);training.setOnClickListener(v->{stopService(new Intent(this,CaptureService.class));latestPreview=null;previewAt=0;startActivity(new Intent(this,TrainingActivity.class));});
 output=new TextView(this);output.setTextSize(17);output.setTextIsSelectable(true);l.addView(output);
 preview=new ImageView(this);preview.setAdjustViewBounds(true);preview.setMaxHeight((int)(getResources().getDisplayMetrics().heightPixels*0.55));preview.setScaleType(ImageView.ScaleType.FIT_CENTER);l.addView(preview,new LinearLayout.LayoutParams(-1,-2));
 }
 @Override protected void onStart(){super.onStart();ui.post(refresh);}
 @Override protected void onStop(){ui.removeCallbacks(refresh);super.onStop();}
 @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req!=REQ)return;
 if(result!=RESULT_OK||data==null){getSharedPreferences(PREF,0).edit().putString("report","Permiso rechazado o cancelado").apply();return;}
 Intent i=new Intent(this,CaptureService.class);i.putExtra("consent",data);startForegroundService(i);}
 public static class CaptureService extends Service {
 Handler main=new Handler(Looper.getMainLooper());MediaProjection projection;VirtualDisplay display;ImageReader reader;
 long frames, dark, changed, begin,lastFrame,lastReport,signature,lastPreview;boolean hasSignature,closed;int w,h;
 MediaProjection.Callback callback=new MediaProjection.Callback(){@Override public void onStop(){finish("Proyección revocada");}};
 final Runnable tick=new Runnable(){public void run(){if(closed)return;report(lastFrame==0?"Esperando fotogramas":SystemClock.elapsedRealtime()-lastFrame>3000?"Sin fotogramas recientes":"Captura activa");main.postDelayed(this,1000);}};
 void report(String state){long now=SystemClock.elapsedRealtime();String msg=String.format(Locale.US,"%s\nResolución de salida: %d x %d\nFotogramas: %d\nCasi negros (muestreo): %d\nCambios de imagen: %d\nFPS medio: %.2f\nTiempo: %.1f s",state,w,h,frames,dark,changed,frames*1000.0/Math.max(1,now-begin),(now-begin)/1000.0);getSharedPreferences(PREF,0).edit().putString("report",msg).apply();}
 @Override public int onStartCommand(Intent i,int flags,int id){
 if(projection!=null||closed){return START_NOT_STICKY;}
 begin=SystemClock.elapsedRealtime();
 try{
 NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("capture","Diagnóstico de captura",NotificationManager.IMPORTANCE_LOW));
 PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
 startForeground(12,new Notification.Builder(this,"capture").setContentTitle("Prueba de captura en curso").setContentText("Solo métricas; tocar para detener o consultar").setSmallIcon(android.R.drawable.ic_menu_view).setContentIntent(open).setOngoing(true).build());
 Intent consent=i==null?null:(Build.VERSION.SDK_INT>=33?i.getParcelableExtra("consent",Intent.class):(Intent)i.getParcelableExtra("consent"));
 if(consent==null)throw new IllegalArgumentException("Sin autorización");
 projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,consent);if(projection==null)throw new IllegalStateException("Proyección nula");
 projection.registerCallback(callback,main);
 android.util.DisplayMetrics dm=new android.util.DisplayMetrics();getSystemService(WindowManager.class).getDefaultDisplay().getRealMetrics(dm);
 double scale=Math.min(1.0,720.0/Math.max(dm.widthPixels,dm.heightPixels));w=Math.max(1,(int)(dm.widthPixels*scale));h=Math.max(1,(int)(dm.heightPixels*scale));
 reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);
 reader.setOnImageAvailableListener(r->{try(Image img=r.acquireLatestImage()){if(img==null||closed)return;Image.Plane p=img.getPlanes()[0];ByteBuffer buf=p.getBuffer();long sum=0,hash=17;int n=0;
 for(int y=0;y<h;y+=Math.max(1,h/16))for(int x=0;x<w;x+=Math.max(1,w/16)){int k=y*p.getRowStride()+x*p.getPixelStride();if(k+2>=buf.limit())continue;int a=buf.get(k)&255,b=buf.get(k+1)&255,c=buf.get(k+2)&255;sum+=Math.max(a,Math.max(b,c));hash=31*hash+(a>>4)*256+(b>>4)*16+(c>>4);n++;}
 if(n==0)return;frames++;if(sum<=n*8L)dark++;if(hasSignature&&hash!=signature)changed++;signature=hash;hasSignature=true;lastFrame=SystemClock.elapsedRealtime();
 if(previewEnabled&&sum>n*8L&&lastFrame-lastPreview>=700){
 int[] rgb=new int[w*h];for(int yy=0;yy<h;yy++)for(int xx=0;xx<w;xx++){int k=yy*p.getRowStride()+xx*p.getPixelStride();if(k+2<buf.limit())rgb[yy*w+xx]=Color.rgb(buf.get(k)&255,buf.get(k+1)&255,buf.get(k+2)&255);}
 latestPreview=Bitmap.createBitmap(rgb,w,h,Bitmap.Config.ARGB_8888);previewAt=lastFrame;lastPreview=lastFrame;
 }
 if(lastFrame-lastReport>=1000){lastReport=lastFrame;report("Captura activa");}
 }catch(RuntimeException e){finish("Error de lectura: "+e.getClass().getSimpleName());}},main);
 display=projection.createVirtualDisplay("diagnostics",w,h,dm.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,main);
 if(display==null)throw new IllegalStateException("VirtualDisplay nulo");main.post(tick);
 }catch(RuntimeException e){finish("Error: "+e.getClass().getSimpleName()+" "+e.getMessage());}
 return START_NOT_STICKY;}
 void finish(String reason){if(closed)return;closed=true;main.removeCallbacks(tick);if(display!=null){display.release();display=null;}if(reader!=null){reader.close();reader=null;}if(projection!=null){projection.unregisterCallback(callback);projection.stop();projection=null;}report(reason);stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
 @Override public void onDestroy(){finish("Prueba detenida");super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
 }
}
