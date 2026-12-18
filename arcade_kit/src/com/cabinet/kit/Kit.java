package com.cabinet.kit;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.Settings;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Kit {
    static final String PEGASUS = "org.pegasus_frontend.android";
    static final String RETROARCH = "com.retroarch";
    static final String P2BRIDGE = "com.cabinet.p2bridge";
    static final String LEGAL = "com.arcade.activity.legal.LegalActivity";
    static final String KIT_DIR = "cabinet-kit";
    static final int MAX_DEPTH = 6;
    private static final long LOOP_WINDOW_MS = 60_000;
    private static final int LOOP_LIMIT = 3;
    private static final long MAX_SMALL_FILE = 4096;

    private Kit() { }

    public static boolean redirect(Activity a) {
        try {
            if (KitSetupActivity.isRunning()) {
                a.finish();
                return true;
            }
            File stick = findStick(a);
            if (stick == null) return false;
            String id = kitId(stick);
            if (id == null || id.equals(read(failedMarker(a)))) return false;
            if (id.equals(read(marker(a))) && !updatePending(a, stick)) {
                if (pegasusLooping(a) || !launchPegasus(a)) return false;
            } else {
                a.startActivity(new Intent(a, KitSetupActivity.class)
                        .putExtra(KitSetupActivity.EXTRA_STICK, stick.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
            a.finish();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean needsSetup(Context c) {
        File stick = findStick(c);
        if (stick == null) return false;
        String id = kitId(stick);
        return id != null && !id.equals(read(failedMarker(c))) && (!id.equals(read(marker(c))) || updatePending(c, stick));
    }

    static File findStick(Context c) {
        StorageManager sm = c.getSystemService(StorageManager.class);
        if (sm == null) return null;
        for (StorageVolume v : sm.getStorageVolumes()) {
            if (!v.isRemovable() || v.getUuid() == null || !Environment.MEDIA_MOUNTED.equals(v.getState())) continue;
            File root = new File("/storage", v.getUuid());
            if (hasKit(root)) return root;
        }
        return null;
    }

    static boolean hasKit(File root) {
        return new File(root, KIT_DIR + "/kit.txt").isFile();
    }

    static boolean updatePending(Context c, File stick) {
        String wanted = read(new File(stick, KIT_DIR + "/arcade.version"));
        if (wanted == null || !new File(stick, "SonicUpdate.state").isFile()) return false;
        try {
            long installed = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode();
            return Long.parseLong(wanted) > installed;
        } catch (NumberFormatException | PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static String kitId(File stick) {
        String version = read(new File(stick, KIT_DIR + "/kit.txt"));
        if (version == null || version.isEmpty()) return null;
        return version.replace('@', '_').replace('#', '_') + "@" + stick.getName() + "#" + biosSignature(new File(stick, "bios"));
    }

    static String biosSignature(File dir) {
        List<String> parts = new ArrayList<>();
        collect(dir, "", parts, 0);
        Collections.sort(parts);
        return Integer.toHexString(String.join(";", parts).hashCode());
    }

    private static void collect(File dir, String prefix, List<String> out, int depth) {
        File[] files = depth > MAX_DEPTH ? null : dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.getName().startsWith(".")) continue;
            String name = prefix + f.getName();
            if (f.isDirectory()) collect(f, name + "/", out, depth + 1);
            else out.add(name + ":" + f.length());
        }
    }

    static File marker(Context c) {
        return new File(c.getFilesDir(), "kit_done");
    }

    static File failedMarker(Context c) {
        return new File(c.getFilesDir(), "kit_failed");
    }

    static String markedStick(Context c) {
        String m = read(marker(c));
        if (m == null) return null;
        int hash = m.lastIndexOf('#');
        int at = hash < 0 ? -1 : m.lastIndexOf('@', hash);
        return at < 0 ? null : m.substring(at + 1, hash);
    }

    static String read(File f) {
        try {
            if (!f.isFile() || f.length() > MAX_SMALL_FILE) return null;
            return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    static void writeAtomic(File target, String text) throws IOException {
        File tmp = new File(target.getPath() + ".tmp");
        try (FileOutputStream os = new FileOutputStream(tmp)) {
            os.write(text.getBytes(StandardCharsets.UTF_8));
            os.getFD().sync();
        }
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    private static boolean pegasusLooping(Context c) {
        if (isRunning(c, PEGASUS)) return false;
        File log = new File(c.getFilesDir(), "pegasus_starts");
        String boot = Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0) + ":";
        long now = SystemClock.elapsedRealtime();
        List<String> recent = new ArrayList<>();
        String old = read(log);
        if (old != null) {
            for (String s : old.split("\n")) {
                s = s.trim();
                if (!s.startsWith(boot)) continue;
                try {
                    long age = now - Long.parseLong(s.substring(boot.length()));
                    if (age >= 0 && age < LOOP_WINDOW_MS) recent.add(s);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        recent.add(boot + now);
        try {
            writeAtomic(log, String.join("\n", recent));
        } catch (IOException ignored) {
        }
        return recent.size() > LOOP_LIMIT;
    }

    static boolean launchPegasus(Context c) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(PEGASUS);
        if (i == null) return false;
        try {
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void openStockMenu(Context c) {
        c.startActivity(new Intent().setComponent(new ComponentName(c.getPackageName(), LEGAL))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    static void openHome(Context c) {
        c.startActivity(new Intent(c, KitHomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    static void forceStop(Context c, String pkg) {
        try {
            ActivityManager am = c.getSystemService(ActivityManager.class);
            ActivityManager.class.getMethod("forceStopPackage", String.class).invoke(am, pkg);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    private static boolean isRunning(Context c, String pkg) {
        try {
            List<ActivityManager.RunningAppProcessInfo> procs = c.getSystemService(ActivityManager.class).getRunningAppProcesses();
            if (procs == null) return false;
            for (ActivityManager.RunningAppProcessInfo p : procs) if (pkg.equals(p.processName)) return true;
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    static String topPackage(Context c) {
        try {
            List<ActivityManager.RunningTaskInfo> tasks = c.getSystemService(ActivityManager.class).getRunningTasks(1);
            if (tasks == null || tasks.isEmpty() || tasks.get(0).topActivity == null) return null;
            return tasks.get(0).topActivity.getPackageName();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
