package com.cabinet.kit;

import android.app.Activity;
import android.os.Bundle;

public class KitHomeActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Kit.redirect(this)) return;
        try {
            Kit.openStockMenu(this);
        } catch (Throwable ignored) {
        }
        finish();
    }
}
