package org.arena.ringlab.target;
import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.util.Log;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;
public final class Pad extends Activity {
 private int n;
 @Override protected void onCreate(Bundle b){
  super.onCreate(b);
  FrameLayout f=new FrameLayout(this);f.setBackgroundColor(0xff152139);
  TextView hit=new TextView(this);
  hit.setTextColor(Color.WHITE);hit.setTextSize(19);hit.setGravity(Gravity.CENTER);
  hit.setText("Superficie de prueba");
  hit.setOnClickListener(v->{hit.setText("Toques que llegaron: "+(++n));Log.i("ArenaRingTarget","TARGET_TAP "+n);});
  f.addView(hit,new FrameLayout.LayoutParams(-1,-1));
  setContentView(f);Log.i("ArenaRingTarget","TARGET_READY");
 }
}