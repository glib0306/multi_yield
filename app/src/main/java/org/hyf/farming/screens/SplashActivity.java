package org.hyf.farming.screens;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.hyf.farming.data.Db;
import org.hyf.farming.ui.Ui;

/** UI-01: splash with application and institute names; opens the database (first-run seed) meanwhile. */
public class SplashActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.apply(this);
        getWindow().setStatusBarColor(Ui.pal.primaryDark);
        LinearLayout box = Ui.vbox(this);
        box.setGravity(Gravity.CENTER);
        box.setBackground(Ui.gradient(0, Ui.pal.primaryDark, Ui.pal.primary, 0xFFB7C93A));
        box.addView(Ui.icon(this, "🌾💻", 64));
        TextView t = Ui.text(this, "", 30, Color.WHITE, true);
        t.setText(android.text.Html.fromHtml("High-Yield <font color='#FFD54F'>Farming</font>", 0));
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        TextView s = Ui.text(this, "Intelligent Agricultural Platform · Offline Edition", 14, 0xEEFFFFFF, false);
        s.setGravity(Gravity.CENTER);
        box.addView(s);
        box.addView(Ui.space(this, 1, 40));
        TextView inst = Ui.text(this, "Agricultural Institute", 15, Color.WHITE, true);
        inst.setGravity(Gravity.CENTER);
        box.addView(inst);
        setContentView(box);
        new Thread(() -> {
            Db.get(this).getWritableDatabase(); // creates and seeds on first run
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (isFinishing()) return;
                startActivity(new Intent(this, HomeActivity.class));
                // Debug builds only: "--es hyf.goto <Screen> --ei tab N" opens a screen directly (documentation screenshots).
                String go = org.hyf.farming.BuildConfig.DEBUG ? getIntent().getStringExtra("hyf.goto") : null;
                if (go != null && go.matches("[A-Za-z]+Activity")) {
                    try {
                        startActivity(new Intent(this, Class.forName("org.hyf.farming.screens." + go))
                                .putExtra("tab", getIntent().getIntExtra("tab", 0)));
                    } catch (ClassNotFoundException ignored) {
                    }
                }
                finish();
            }, 900);
        }).start();
    }
}
