package com.arcade.activity.legal;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.TextView;

public class LegalActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView t = new TextView(this);
        t.setText("STOCK 1UP MENU");
        t.setTextSize(48);
        t.setTextColor(Color.WHITE);
        t.setBackgroundColor(Color.BLUE);
        setContentView(t);
    }
}
