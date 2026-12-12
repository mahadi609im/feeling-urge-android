package com.maha609im.days111;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;

/** Invisible activity that handles taps on the widget: note open/close, next note, or open the app. */
public class TapActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String t = getIntent() == null ? null : getIntent().getStringExtra("t");
        SharedPreferences sp = getSharedPreferences("w", MODE_PRIVATE);
        if ("note".equals(t)) {
            sp.edit().putBoolean("open", !sp.getBoolean("open", false)).apply();
            CleanWidget.refreshAll(getApplicationContext());
        } else if ("next".equals(t)) {
            sp.edit().putInt("ni", sp.getInt("ni", 0) + 1).putBoolean("open", false).apply();
            CleanWidget.refreshAll(getApplicationContext());
        } else {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        }
        finish();
    }
}
