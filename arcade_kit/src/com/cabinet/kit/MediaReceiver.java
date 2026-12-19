package com.cabinet.kit;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;

import java.io.File;

public class MediaReceiver extends BroadcastReceiver {
    private static final long DEBOUNCE_MS = 5_000;
    private static final long BOOT_MOUNT_MS = 120_000;
    private static long lastRemoval;
    private static volatile boolean unpluggedSinceBoot;

    @Override
    public void onReceive(Context c, Intent intent) {
        try {
            String action = intent.getAction();
            if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action) || Intent.ACTION_BOOT_COMPLETED.equals(action)) {
                if (!KitSetupActivity.isRunning() && Kit.needsSetup(c)) Kit.openHome(c);
                return;
            }
            Uri data = intent.getData();
            if (action == null || data == null || data.getPath() == null || KitSetupActivity.isRunning()) return;
            String uuid = new File(data.getPath()).getName();
            if (Intent.ACTION_MEDIA_MOUNTED.equals(action)) {
                if (!Kit.hasKit(new File("/storage", uuid))) return;
                if (unpluggedSinceBoot || SystemClock.elapsedRealtime() > BOOT_MOUNT_MS) Kit.failedMarker(c).delete();
                Kit.openHome(c);
                return;
            }
            unpluggedSinceBoot = true;
            if (!uuid.equals(Kit.markedStick(c))) return;
            long now = System.currentTimeMillis();
            if (now - lastRemoval < DEBOUNCE_MS) return;
            lastRemoval = now;
            String top = Kit.topPackage(c);
            Kit.forceStop(c, Kit.RETROARCH);
            Kit.forceStop(c, Kit.PEGASUS);
            if (Kit.RETROARCH.equals(top) || Kit.PEGASUS.equals(top)) Kit.openStockMenu(c);
        } catch (Throwable ignored) {
        }
    }
}
