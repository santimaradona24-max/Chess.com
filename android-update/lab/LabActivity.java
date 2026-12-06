package org.arena.update.qa;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.TextView;
import org.arena.update.UpdateActivity;

/** Isolated lab package only. Not included in any Arena distribution. */
public final class LabActivity extends Activity {
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        SharedPreferences p=getSharedPreferences("update-qa",MODE_PRIVATE);
        if(getResources().getBoolean(getResources().getIdentifier("first_version","bool",getPackageName()))){
            if(!p.contains("retained"))p.edit().putString("retained","only-written-in-v1-f8d2").commit();
            if(getIntent().getBooleanExtra("native_auto",false))LabDrive.attach(getApplication());
            Intent page=new Intent(this,UpdateActivity.class);
            page.putExtra("release-manifest","https://127.0.0.1:18443/channel.json");
            page.putExtra("release-host","127.0.0.1");
            page.putExtra("private-channel",true);
            startActivity(page);
            finish();
        }else{
            TextView label=new TextView(this);
            label.setText("Arena QA v2: "+p.getString("retained","missing"));
            setContentView(label);
        }
    }
}
