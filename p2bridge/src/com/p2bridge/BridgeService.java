package com.p2bridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;
import java.io.FileInputStream;

public class BridgeService extends Service {
    private static final String TAG = "P2Bridge";
    private static final String DEVICE = "/dev/umidokey";
    private volatile boolean running;
    private Thread worker;

    @Override
    public void onCreate() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("p2", "P2 Bridge", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, "p2").setContentTitle("P2 Bridge").setSmallIcon(android.R.drawable.ic_media_play).build();
        startForeground(1, n);
        running = true;
        worker = new Thread(this::loop, "p2bridge");
        worker.start();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        worker.interrupt();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void loop() {
        while (running) {
            try (FileInputStream in = new FileInputStream(DEVICE)) {
                byte[] b = new byte[4];
                int lastP1 = -1;
                int lastP2 = -1;
                Log.i(TAG, "opened " + DEVICE);
                while (running) {
                    int r = in.read(b, 0, 4);
                    int p1 = ((b[1] & 255) << 8) | (b[0] & 255);
                    int p2 = ((b[3] & 255) << 8) | (b[2] & 255);
                    if (p1 != lastP1 || p2 != lastP2) {
                        Log.i(TAG, "read=" + r + " p1=" + Integer.toBinaryString(0x10000 | p1).substring(1) + " p2=" + Integer.toBinaryString(0x10000 | p2).substring(1));
                        lastP1 = p1;
                        lastP2 = p2;
                    }
                    Thread.sleep(10);
                }
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                Log.e(TAG, "read failed", e);
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException ie) {
                    return;
                }
            }
        }
    }
}
