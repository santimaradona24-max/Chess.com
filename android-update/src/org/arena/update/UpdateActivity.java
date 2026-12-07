package org.arena.update;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.URI;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Keep non-exported. Production passes baked-in BUILD channel and host, not a deep link. */
public final class UpdateActivity extends Activity {
    private InAppUpdate updater;
    private InAppUpdate.Offer offer;
    private boolean busy;
    private TextView status,detail,badge;
    private ProgressBar progress;
    private Button check,install;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private String shownResult="";
    private boolean shownConfirmation,shownActive,shownOrphan;
    private long lastPromptAt;
    private final Runnable refresh=new Runnable(){
        @Override public void run(){
            refreshInstaller();
            ui.postDelayed(this,350);
        }
    };
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        Surface skin=new Surface(this);
        LinearLayout page=skin.page();
        Button back=skin.button("‹   Arena",false,v->finish());
        back.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        skin.add(page,back,0);
        skin.add(page,skin.text("ARENA   /   VERSIÓN",11,Surface.MINT,true),22);
        TextView title=skin.text("Actualizaciones\nde Arena",34,Surface.INK,true);
        title.setLetterSpacing(-.03f);
        if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);
        skin.add(page,title,6);
        skin.add(page,skin.text("Actualizá Arena sin desinstalarla.",15,Surface.SOFT,false),8);
        LinearLayout panel=skin.panel();
        badge=skin.text("VERSIÓN INSTALADA  /  "+version(),11,Surface.MINT,true);
        skin.add(panel,badge,0);
        status=skin.text("Lista para buscar",19,Surface.INK,true);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        skin.add(panel,status,9);
        detail=skin.text("",14,Surface.SOFT,false);
        detail.setVisibility(View.GONE);
        skin.add(panel,detail,5);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setIndeterminateTintList(ColorStateList.valueOf(Surface.MINT));
        progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        progress.setVisibility(View.GONE);
        skin.add(panel,progress,11,6);
        skin.add(page,panel,22);
        check=skin.button("Buscar actualización",true,v->checkForUpdate());
        install=skin.button("Descargar e instalar",true,v->installUpdate());
        skin.add(page,install,14);
        skin.add(page,check,10);
        skin.add(page,skin.text("Arena verifica la firma y la integridad del archivo antes de instalarlo.",12,Surface.SOFT,false),16);
        try{
            updater=new InAppUpdate(this,URI.create(getIntent().getStringExtra("release-manifest")),
                                   getIntent().getStringExtra("release-host"),
                                   getIntent().getBooleanExtra("private-channel",false));
        }catch(IllegalArgumentException|NullPointerException e){
            status.setText("Canal de actualización no configurado");
        }
        renderActions();
    }
    private String version(){
        try{
            android.content.pm.PackageInfo p=getPackageManager().getPackageInfo(getPackageName(),0);
            return Long.toString(Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode);
        }catch(android.content.pm.PackageManager.NameNotFoundException e){return "—";}
    }
    private void refreshInstaller(){
        UpdateResult.reconcile(this);
        UpdateResult.Snapshot state=UpdateResult.snapshot();
        if(!shownResult.equals(state.text)){
            shownResult=state.text;
            if(!state.text.isEmpty())status.setText(state.text);
        }
        if(shownActive!=state.active||shownOrphan!=state.orphan||shownConfirmation!=(state.prompt!=null))
            renderActions();
    }
    private void renderActions(){
        UpdateResult.Snapshot state=UpdateResult.snapshot();
        shownConfirmation=state.prompt!=null;
        shownActive=state.active;shownOrphan=state.orphan;
        boolean special=shownConfirmation||shownOrphan;
        boolean canInstall=special||(!shownActive&&updater!=null&&offer!=null);
        install.setVisibility(canInstall?View.VISIBLE:View.GONE);
        install.setText(shownConfirmation?"Abrir confirmación de Android":
            shownOrphan?"Cancelar intento anterior":"Descargar e instalar");
        install.setEnabled(canInstall&&!busy);
        check.setEnabled(updater!=null&&!busy&&!shownActive);
        check.setVisibility(special?View.GONE:View.VISIBLE);
        new Surface(this).styleButton(check,!canInstall);
        progress.setVisibility(busy||(shownActive&&!special)?View.VISIBLE:View.GONE);
        detail.setVisibility(offer==null?View.GONE:View.VISIBLE);
        if(offer!=null){
            Number size=offer.bytes/1048576d;
            java.text.NumberFormat format=java.text.NumberFormat.getNumberInstance();
            format.setMaximumFractionDigits(1);
            detail.setText("Versión "+offer.version+"  ·  "+format.format(size)+" MB");
        }
    }
    private void checkForUpdate(){
        if(busy||updater==null||UpdateResult.snapshot().active)return;
        UpdateResult.clearMessage();shownResult="";
        busy=true;offer=null;renderActions();
        status.setText("Buscando actualización…");
        worker.submit(()->{
            try{
                InAppUpdate.Offer found=updater.check();
                ui.post(()->{if(isDestroyed())return;offer=found;busy=false;renderActions();
                    status.setText(found==null?"Ya tenés la versión actual":"Hay una actualización disponible");});
            }catch(Exception e){ui.post(()->complete("No se pudo comprobar el canal"));}
        });
    }
    private void installUpdate(){
        if(busy)return;
        UpdateResult.Snapshot state=UpdateResult.snapshot();
        if(state.prompt!=null){
            long now=android.os.SystemClock.elapsedRealtime();
            if(lastPromptAt!=0&&now-lastPromptAt<1000)return;
            lastPromptAt=now;
            try{startActivity(state.prompt);}
            catch(android.content.ActivityNotFoundException|SecurityException e){
                lastPromptAt=0;
                UpdateResult.promptFailed(state.id,state.prompt);
                refreshInstaller();
            }
            return;
        }
        if(state.orphan){
            UpdateResult.cancelPrevious(this);
            refreshInstaller();
            return;
        }
        if(state.active||updater==null||offer==null)return;
        if(!updater.canInstall()){
            status.setText("Permití que Arena instale su actualización y volvé acá.");
            try{startActivity(updater.settingsForInstallPermission());}
            catch(android.content.ActivityNotFoundException|SecurityException e){status.setText("No se pudo abrir el permiso de instalación");}
            return;
        }
        InAppUpdate.Offer chosen=offer;
        if(!UpdateResult.begin(this)){refreshInstaller();return;}
        refreshInstaller();
        worker.submit(()->{
            try{updater.install(chosen);}
            catch(Exception error){UpdateResult.failed(getApplicationContext());}
        });
    }
    private void complete(String text){
        if(isDestroyed())return;
        busy=false;renderActions();status.setText(text);
    }
    @Override protected void onStart(){
        super.onStart();
        UpdateResult.restore(this);
        refreshInstaller();
        ui.post(refresh);
    }
    @Override protected void onStop(){ui.removeCallbacks(refresh);super.onStop();}
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}

    /** Internal visual primitives shared by home and the update page. Resource-free for the APK builder. */
    public static final class Surface {
        public static final int INK=0xfff4faf8, SOFT=0xffadc2cd, MINT=0xffa6f6ca;
        private static final int NIGHT=0xff0b151e, PANEL=0xff142630, EDGE=0xff304753;
        private final Activity owner;
        public Surface(Activity owner){this.owner=owner;}
        private int dp(float n){return Math.round(n*owner.getResources().getDisplayMetrics().density);}
        public LinearLayout page(){
            owner.getWindow().setStatusBarColor(NIGHT);
            owner.getWindow().setNavigationBarColor(NIGHT);
            owner.getWindow().getDecorView().setSystemUiVisibility(0);
            ScrollView scroll=new ScrollView(owner);
            scroll.setFillViewport(true);
            scroll.setBackgroundColor(NIGHT);
            LinearLayout content=new LinearLayout(owner);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(dp(23),dp(23),dp(23),dp(26));
            scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
            owner.setContentView(scroll);
            return content;
        }
        public TextView text(String value,float sp,int color,boolean strong){
            TextView x=new TextView(owner);
            x.setText(value);x.setTextSize(sp);x.setTextColor(color);
            x.setTypeface(Typeface.create(strong?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
            if(sp<=12&&strong)x.setLetterSpacing(.10f);
            x.setLineSpacing(dp(1),1.03f);
            return x;
        }
        public LinearLayout panel(){
            LinearLayout row=new LinearLayout(owner);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(17),dp(16),dp(17),dp(16));
            row.setBackground(shape(PANEL,EDGE,16));
            return row;
        }
        public void add(LinearLayout parent,View child,int gap){add(parent,child,gap,-2);}
        public void add(LinearLayout parent,View child,int gap,int height){
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));
            p.topMargin=dp(gap);
            parent.addView(child,p);
        }
        public Button button(String words,boolean primary,View.OnClickListener action){
            Button b=new Button(owner);
            b.setAllCaps(false);b.setText(words);b.setTextSize(15);
            b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            b.setMinimumHeight(dp(52));b.setMinHeight(dp(52));
            b.setPadding(dp(15),dp(10),dp(15),dp(10));
            b.setStateListAnimator(null);
            b.setOnClickListener(action);
            styleButton(b,primary);
            return b;
        }
        private void styleButton(Button b,boolean primary){
            b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
                new int[]{0xff92a2a6,primary?0xff10291f:INK}));
            android.graphics.drawable.StateListDrawable bg=new android.graphics.drawable.StateListDrawable();
            bg.addState(new int[]{-android.R.attr.state_enabled},shape(0xff24353e,EDGE,11));
            bg.addState(new int[]{},primary?shape(MINT,MINT,11):shape(PANEL,EDGE,11));
            b.setBackground(new RippleDrawable(ColorStateList.valueOf(primary?0x29244435:0x33ffffff),bg,null));
        }
        private GradientDrawable shape(int color,int border,int radius){
            GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));d.setStroke(dp(1),border);return d;
        }
        public View cover(){
            View art=new View(owner){
                private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
                private void line(Canvas c,float x,float y,float xx,float yy,int color,float width){
                    pen.setColor(color);pen.setStrokeWidth(width);c.drawLine(x,y,xx,yy,pen);
                }
                @Override protected void onDraw(Canvas c){
                    super.onDraw(c);
                    float w=getWidth(),h=getHeight(),gap=h/8f,x0=w/2f;
                    pen.setStyle(Paint.Style.FILL);pen.setStrokeCap(Paint.Cap.ROUND);
                    for(int i=-10;i<=10;i++){
                        float x=x0+i*gap;
                        if(x>0&&x<w)line(c,x,0,x,h,0xff274349,dp(1));
                    }
                    for(int i=1;i<8;i++)line(c,0,i*gap,w,i*gap,0xff274349,dp(1));
                    pen.setColor(0xff264947);c.drawRect(0,h*.49f,w,h*.55f,pen);
                    line(c,x0-w*.28f,h*.46f,x0-w*.28f,h*.58f,0xff81a9a1,dp(3));
                    line(c,x0+w*.28f,h*.46f,x0+w*.28f,h*.58f,0xff81a9a1,dp(3));
                    float x=x0+w*.16f,y=h*.73f,r=gap*.66f;
                    pen.setColor(0x44a6f6ca);c.drawCircle(x,y,r*1.5f,pen);
                    pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp(2.3f));pen.setColor(MINT);c.drawCircle(x,y,r,pen);
                    pen.setStyle(Paint.Style.FILL);pen.setColor(MINT);c.drawCircle(x,y,dp(2.1f),pen);
                    pen.setColor(0xff8aaca9);
                    float tower=gap*.31f;
                    for(int j:new int[]{-1,1}){
                        float xx=x0+j*w*.18f;
                        c.drawRoundRect(new RectF(xx-tower,h*.24f-tower,xx+tower,h*.24f+tower),dp(2),dp(2),pen);
                    }
                }
            };
            GradientDrawable back=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff243c48,0xff12282c,0xff1b3d37});
            back.setCornerRadius(dp(16));back.setStroke(dp(1),EDGE);
            art.setBackground(back);
            art.setClipToOutline(true);
            art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            return art;
        }
    }
}


