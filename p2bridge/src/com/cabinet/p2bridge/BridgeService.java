package com.cabinet.p2bridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.hardware.input.InputManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import java.io.FileInputStream;
import java.lang.reflect.Method;

public class BridgeService extends Service implements Runnable {
    static final String TAG = "P2Bridge";
    static final int[] BITS = {4, 8, 2, 1, 16384, 512, 256, 32};
    static final int[] KEYS = {
        KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_4,
        KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_8
    };

    private Thread thread;
    private InputManager im;
    private Method inject;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable goHome = () -> {
        Log.i(TAG, "launching home");
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    };
    private final Runnable home = () -> {
        if (retroArchOnTop()) {
            Log.i(TAG, "start combo held 3s, quitting RetroArch");
            new Thread(() -> {
                try {
                    tap(KeyEvent.KEYCODE_ESCAPE);
                    Thread.sleep(400);
                    tap(KeyEvent.KEYCODE_ESCAPE);
                } catch (InterruptedException ignored) {
                }
            }).start();
            handler.postDelayed(goHome, 4000);
        } else {
            goHome.run();
        }
    };

    private int autoSlotPid = -1;
    private final Runnable autoSave = new Runnable() {
        @Override
        public void run() {
            int pid = retroArchPid();
            if (pid > 0 && retroArchOnTop()) {
                boolean setSlot = pid != autoSlotPid;
                autoSlotPid = pid;
                new Thread(() -> {
                    try {
                        if (setSlot) {
                            tap(KeyEvent.KEYCODE_F6);
                            Thread.sleep(300);
                        }
                        tap(KeyEvent.KEYCODE_F2);
                    } catch (InterruptedException ignored) {
                    }
                }).start();
            }
            handler.postDelayed(this, 60000);
        }
    };

    private int retroArchPid() {
        for (android.app.ActivityManager.RunningAppProcessInfo p : getSystemService(android.app.ActivityManager.class).getRunningAppProcesses()) {
            if ("com.retroarch".equals(p.processName)) {
                return p.pid;
            }
        }
        return -1;
    }

    private boolean retroArchOnTop() {
        java.util.List<android.app.ActivityManager.RunningTaskInfo> t = getSystemService(android.app.ActivityManager.class).getRunningTasks(1);
        return !t.isEmpty() && t.get(0).topActivity != null && "com.retroarch".equals(t.get(0).topActivity.getPackageName());
    }

    private void tap(int code) throws InterruptedException {
        send(code, true);
        Thread.sleep(80);
        send(code, false);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(TAG, "P2 Bridge", NotificationManager.IMPORTANCE_MIN));
        startForeground(1, new Notification.Builder(this, TAG)
                .setContentTitle("P2 Bridge")
                .setSmallIcon(android.R.drawable.stat_notify_more)
                .build());
        if (thread == null) {
            thread = new Thread(this, TAG);
            thread.start();
            handler.postDelayed(autoSave, 60000);
        }
        return START_STICKY;
    }

    @Override
    public void run() {
        try {
            im = getSystemService(InputManager.class);
            inject = InputManager.class.getMethod("injectInputEvent", InputEvent.class, int.class);
            Log.i(TAG, "uid=" + android.os.Process.myUid() + " INJECT_EVENTS granted=" + (checkSelfPermission("android.permission.INJECT_EVENTS") == 0));
        } catch (Exception e) {
            Log.e(TAG, "injectInputEvent unavailable", e);
            return;
        }
        try (FileInputStream in = new FileInputStream("/dev/umidokey")) {
            Log.i(TAG, "opened /dev/umidokey");
            byte[] b = new byte[4];
            int p1 = -1, p2 = 0;
            boolean warned = false;
            boolean held = false;
            while (true) {
                int r = in.read(b, 0, 4);
                if (r != 4 && !warned) {
                    Log.w(TAG, "short read " + r);
                    warned = true;
                }
                if (r == 4) {
                    int n1 = ((b[1] & 255) << 8) | (b[0] & 255);
                    int n2 = ((b[3] & 255) << 8) | (b[2] & 255);
                    if (n1 != p1 || n2 != p2) {
                        Log.d(TAG, "p1=0x" + Integer.toHexString(n1) + " p2=0x" + Integer.toHexString(n2));
                    }
                    if (p1 == -1) {
                        p2 = n2;
                    }
                    int diff = n2 ^ p2;
                    for (int i = 0; i < BITS.length; i++) {
                        if ((diff & BITS[i]) != 0) {
                            send(KEYS[i], (n2 & BITS[i]) != 0);
                        }
                    }
                    boolean combo = (n1 & 0xC020) == 0x20 && (n2 & 0x20) != 0;
                    if (combo != held) {
                        held = combo;
                        Log.i(TAG, "start combo " + (combo ? "armed" : "released"));
                        if (combo) {
                            handler.postDelayed(home, 3000);
                        } else {
                            handler.removeCallbacks(home);
                        }
                    }
                    p1 = n1;
                    p2 = n2;
                }
                Thread.sleep(10);
            }
        } catch (Exception e) {
            Log.e(TAG, "umidokey loop stopped", e);
        }
    }

    private void send(int code, boolean down) {
        long t = SystemClock.uptimeMillis();
        KeyEvent ev = new KeyEvent(t, t, down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP, code, 0, 0,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD);
        try {
            if (!(Boolean) inject.invoke(im, ev, 0)) {
                Log.w(TAG, "inject returned false for " + KeyEvent.keyCodeToString(code));
            }
        } catch (Exception e) {
            Log.e(TAG, "inject failed for " + KeyEvent.keyCodeToString(code), e);
        }
    }

    @Override
    public void onDestroy() {
        Log.i(TAG, "stopping");
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
