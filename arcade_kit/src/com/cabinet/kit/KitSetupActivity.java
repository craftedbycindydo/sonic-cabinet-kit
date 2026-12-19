package com.cabinet.kit;

import android.app.Activity;
import android.app.PendingIntent;
import android.app.role.RoleManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.IntentSender;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Process;
import android.os.UserHandle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public class KitSetupActivity extends Activity {
    static final String EXTRA_STICK = "STICK";
    private static final String ACTION = "com.cabinet.kit.INSTALL_DONE";
    private static final String[] STORAGE = {"android.permission.READ_EXTERNAL_STORAGE", "android.permission.WRITE_EXTERNAL_STORAGE"};
    private static final String[][] NEEDED = {{Kit.RETROARCH, "RetroArch"}, {Kit.PEGASUS, "game menu (Pegasus)"}, {Kit.P2BRIDGE, "Player 2 controls"}};
    private static final int IMPORT_REQUEST = 1;
    private static final long RESTART_GRACE_MS = 20_000;
    private static final int FLAG_REVIEW_REQUIRED = 1 << 6;
    private static final File PEGASUS_CONFIG = new File("/storage/emulated/0/Android/data/" + Kit.PEGASUS + "/files/pegasus-frontend");
    private static final File KIT_CONFIG = new File("/storage/emulated/0/RetroArch/kit/retroarch.cfg");
    private static final String[] KIT_KEYS = {"input_menu_toggle_gamepad_combo", "input_quit_gamepad_combo", "input_exit_emulator_btn", "quit_on_close_content"};
    private static final String[] PEGASUS_SETTINGS = {
            "keys.accept: Return,Enter,GamepadX",
            "keys.cancel: Esc,Backspace,GamepadB",
            "keys.prev-page: Q,A,GamepadL1,GamepadA",
            "keys.next-page: E,D,GamepadR1,GamepadStart",
            "keys.page-up: PgUp",
            "keys.page-down: PgDown",
            "keys.filters: F,GamepadY",
            "keys.details: I",
            "keys.menu: F1",
            "providers.androidapps.enabled: false"};
    private static final File RETROARCH_CONFIG = new File("/storage/emulated/0/Android/data/" + Kit.RETROARCH + "/files/retroarch.cfg");
    private static final File SHARED_PEGASUS_CONFIG = new File("/storage/emulated/0/pegasus-frontend");
    private static final int PANEL_DARK = 0xB3000000;
    private static final int SONIC_YELLOW = 0xFFFFCC00;
    private static final int ART_HEIGHT = 960;
    private static final int ART_STRIP = 97;
    private static final long BIG_APP = 50L * 1024 * 1024;
    private static final String CONTROLS = "Buttons\n•  Move: joystick\n•  Play: RED     Back: ORANGE\n•  Change system: BLUE or 1P\n•  Game menu (restart, resume, quit): hold 1P (2 sec)\n•  Quit game, back to menu: hold 1P + 2P (3 sec)";
    private static final AtomicBoolean RUNNING = new AtomicBoolean();

    private LinearLayout list;
    private ScrollView scroll;
    private File stick;
    private volatile boolean finished;
    private volatile boolean ok;
    private volatile boolean restarting;
    private volatile CountDownLatch importLatch;
    private volatile int importResult;
    private volatile String importError;

    static boolean isRunning() {
        return RUNNING.get();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(buildScreen());
        String path = getIntent().getStringExtra(EXTRA_STICK);
        if (path == null || !RUNNING.compareAndSet(false, true)) {
            finish();
            return;
        }
        stick = new File(path);
        addLine("Setting up…", SONIC_YELLOW);
        new Thread(this::run, "kit-setup").start();
    }

    private View buildScreen() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        int bg = getResources().getIdentifier("local_sonic_bg", "drawable", getPackageName());
        if (bg != 0) {
            ImageView art = new ImageView(this);
            art.setScaleType(ImageView.ScaleType.FIT_XY);
            art.setImageResource(bg);
            root.addView(art, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }
        GradientDrawable panel = new GradientDrawable();
        panel.setColor(PANEL_DARK);
        panel.setStroke(4, SONIC_YELLOW);
        panel.setCornerRadius(24);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(36, 28, 36, 28);
        scroll = new ScrollView(this);
        scroll.setDefaultFocusHighlightEnabled(false);
        scroll.setBackground(panel);
        scroll.addView(list);
        int bandHeight = getResources().getDisplayMetrics().heightPixels * ART_STRIP / ART_HEIGHT;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        lp.setMargins(bg != 0 ? 400 : 60, 60, 60, bandHeight + 40);
        root.addView(scroll, lp);
        int stripColor = bg != 0 ? stripColor(bg) : Color.WHITE;
        TextView note = new TextView(this);
        note.setBackgroundColor(stripColor);
        note.setGravity(Gravity.CENTER);
        note.setPadding(40, 8, 40, 8);
        note.setTextSize(18);
        note.setTextColor(Color.luminance(stripColor) > 0.4f ? Color.BLACK : Color.WHITE);
        note.setTypeface(Typeface.DEFAULT_BOLD, Typeface.ITALIC);
        note.setText("Don't touch  •  Don't unplug  •  Don't turn off\nScreen may pause or go dark. That's OK.");
        root.addView(note, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, bandHeight, Gravity.BOTTOM));
        return root;
    }

    private int stripColor(int res) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 8;
            Bitmap b = BitmapFactory.decodeResource(getResources(), res, o);
            if (b == null) return Color.WHITE;
            int c = b.getPixel(1, b.getHeight() - 2);
            b.recycle();
            return c | 0xFF000000;
        } catch (RuntimeException e) {
            return Color.WHITE;
        }
    }

    private TextView addLine(String s, int color) {
        TextView t = new TextView(this);
        t.setTextSize(22);
        t.setTextColor(color);
        t.setTypeface(Typeface.DEFAULT_BOLD, Typeface.ITALIC);
        t.setShadowLayer(4, 2, 2, Color.BLACK);
        t.setText(s);
        list.addView(t);
        scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN));
        return t;
    }

    private TextView line(String s, int color) {
        TextView[] out = new TextView[1];
        CountDownLatch l = new CountDownLatch(1);
        runOnUiThread(() -> {
            try {
                out[0] = addLine(s, color);
            } finally {
                l.countDown();
            }
        });
        try {
            l.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return out[0];
    }

    private void set(TextView t, String s, int color) {
        if (t == null) return;
        runOnUiThread(() -> {
            t.setText(s);
            t.setTextColor(color);
        });
    }

    private static String describe(Throwable e) {
        Throwable cause = e instanceof InvocationTargetException && e.getCause() != null ? e.getCause() : e;
        if (String.valueOf(cause.getMessage()).contains("ENOSPC")) return "not enough space on the cabinet";
        return cause.getClass().getSimpleName() + (cause.getMessage() == null ? "" : ": " + cause.getMessage());
    }

    private boolean step(String label, Callable<String> s) {
        TextView t = line("…  " + label, Color.LTGRAY);
        String err;
        try {
            err = s.call();
        } catch (Throwable e) {
            err = describe(e);
        }
        if (err == null) {
            set(t, "✓  " + label, Color.GREEN);
            return true;
        }
        set(t, "✗  " + label + ": " + err, Color.RED);
        return false;
    }

    private void run() {
        boolean good = false;
        String id = null;
        try {
            File kit = new File(stick, Kit.KIT_DIR);
            id = Kit.kitId(stick);
            String kitId = id;
            File[] found = new File(kit, "apps").listFiles((d, n) -> !n.startsWith(".") && n.toLowerCase().endsWith(".apk"));
            File[] apks = found == null ? new File[0] : found;
            Arrays.sort(apks);
            good = step("Reading stick", () -> kitId == null ? "cabinet-kit/kit.txt missing" : apks.length == 0 ? "cabinet-kit/apps is empty" : null);
            good = good && step("Start screen", this::claimHome);
            if (good && Kit.updatePending(this, stick)) {
                good = step("Updating Sonic menu (restarts by itself)", this::updateSelf);
                if (good) return;
            }
            for (int i = 0; good && i < apks.length; i++) {
                File apk = apks[i];
                good = step("Installing " + label(apk) + (apk.length() > BIG_APP ? " (slow)" : ""), () -> install(apk));
            }
            good = good && step("Checking apps", this::missingApps);
            good = good && step("Stick access", this::grant);
            good = good && step("Emulators + settings (slow)", this::importCores);
            if (good) step("Game menu look", this::unpackMenu);
            good = good && step("Player 2", this::startBridge);
            good = good && step("Finding games", this::writeGameDirs);
            if (good) menuButtons();
            if (good) chooseTheme(kit);
            if (good) Kit.forceStop(this, Kit.PEGASUS);
            if (good) checkBios(kit);
            good = good && step("Saving", () -> saveMarker(kitId));
        } catch (Throwable e) {
            good = false;
            line("✗  Unexpected problem: " + describe(e), Color.RED);
        } finally {
            if (restarting) {
                RUNNING.set(false);
                try {
                    Thread.sleep(RESTART_GRACE_MS);
                } catch (InterruptedException ignored) {
                }
                runOnUiThread(() -> {
                    Kit.openHome(this);
                    finish();
                });
                return;
            }
            if (!good) recordFailure(id);
            ok = good;
            if (good) line(CONTROLS, Color.WHITE);
            line(good ? "All set! Press any button." : "Setup stopped.\n•  Press any button: normal Sonic menu\n•  Retry: cabinet on, unplug + replug stick", good ? SONIC_YELLOW : Color.YELLOW);
            finished = true;
            RUNNING.set(false);
        }
    }

    private void recordFailure(String id) {
        try {
            Kit.writeAtomic(Kit.failedMarker(this), id == null ? "unknown" : id);
        } catch (IOException ignored) {
        }
    }

    private String label(File apk) {
        try {
            PackageInfo info = getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0);
            if (info == null || info.applicationInfo == null) return apk.getName();
            info.applicationInfo.sourceDir = apk.getAbsolutePath();
            info.applicationInfo.publicSourceDir = apk.getAbsolutePath();
            CharSequence name = info.applicationInfo.loadLabel(getPackageManager());
            return name == null ? apk.getName() : name.toString();
        } catch (RuntimeException e) {
            return apk.getName();
        }
    }

    private String install(File apk) throws Exception {
        PackageManager pm = getPackageManager();
        PackageInfo archive = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNATURES);
        if (archive == null) return apk.getName() + " is damaged. Copy the kit again.";
        if (archive.packageName.equals(getPackageName())) return "remove " + apk.getName() + " from cabinet-kit/apps; the Sonic menu app belongs in SonicUpdate.state";
        PackageInfo current = installed(archive.packageName, PackageManager.GET_SIGNATURES);
        boolean sameSigner = current != null && sameSignatures(archive.signatures, current.signatures);
        if (current != null && sameSigner && current.getLongVersionCode() >= archive.getLongVersionCode()) return null;
        if (current != null && !sameSigner) {
            String saves = savesAtRisk(archive.packageName);
            if (saves != null) return "old saves would be deleted (" + saves + "). Stopped to protect them. See README > Saves.";
            String u = await(r -> getPackageManager().getPackageInstaller().uninstall(archive.packageName, r), 2);
            if (u != null) return "could not remove the old version (" + u + ")";
        }
        return commit(apk);
    }

    private String updateSelf() throws Exception {
        File apk = new File(getCacheDir(), "kit-update.apk");
        apk.delete();
        SelfUpdate.decrypt(new File(stick, "SonicUpdate.state"), apk);
        PackageInfo info = getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0);
        String wanted = Kit.read(new File(stick, Kit.KIT_DIR + "/arcade.version"));
        if (info == null || !getPackageName().equals(info.packageName) || !String.valueOf(info.getLongVersionCode()).equals(wanted)) {
            apk.delete();
            return "SonicUpdate.state does not match this kit. Copy the kit again.";
        }
        boolean installed = false;
        try {
            String err = commit(apk);
            installed = err == null;
            return err;
        } finally {
            apk.delete();
            restarting = installed;
        }
    }

    private String savesAtRisk(String pkg) {
        for (File root : new File[] {new File("/storage/emulated/0"), stick}) {
            for (String sub : new String[] {"saves", "states"}) {
                File d = new File(root, "Android/data/" + pkg + "/files/" + sub);
                if (d.exists()) return d.getAbsolutePath();
            }
        }
        return null;
    }

    private static boolean sameSignatures(Signature[] a, Signature[] b) {
        return a != null && b != null && a.length > 0 && Arrays.equals(a, b);
    }

    private PackageInfo installed(String pkg, int flags) {
        try {
            return getPackageManager().getPackageInfo(pkg, flags);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private String commit(File apk) throws Exception {
        PackageInstaller pi = getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setSize(apk.length());
        int id = pi.createSession(params);
        boolean committed = false;
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (OutputStream out = s.openWrite("base.apk", 0, apk.length())) {
                Files.copy(apk.toPath(), out);
                s.fsync(out);
            }
            committed = true;
            return await(s::commit, 5);
        } finally {
            if (!committed) {
                try {
                    pi.abandonSession(id);
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    private String await(Consumer<IntentSender> sender, int minutes) throws InterruptedException {
        String action = ACTION + "." + System.nanoTime();
        CountDownLatch latch = new CountDownLatch(1);
        Intent[] got = new Intent[1];
        BroadcastReceiver rx = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                got[0] = i;
                latch.countDown();
            }
        };
        registerReceiver(rx, new IntentFilter(action));
        try {
            PendingIntent p = PendingIntent.getBroadcast(this, action.hashCode(), new Intent(action).setPackage(getPackageName()), PendingIntent.FLAG_UPDATE_CURRENT);
            sender.accept(p.getIntentSender());
            if (!latch.await(minutes, TimeUnit.MINUTES)) return "took too long";
        } finally {
            unregisterReceiver(rx);
        }
        int status = got[0].getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_SUCCESS) return null;
        if (status == PackageInstaller.STATUS_FAILURE_STORAGE) return "not enough space on the cabinet";
        String msg = got[0].getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        return msg == null ? "Android refused (code " + status + ")" : msg;
    }

    private String missingApps() {
        List<String> missing = new ArrayList<>();
        for (String[] app : NEEDED) if (installed(app[0], 0) == null) missing.add(app[1]);
        return missing.isEmpty() ? null : "missing: " + String.join(", ", missing) + ". Copy the kit again.";
    }

    private String claimHome() throws Exception {
        RoleManager rm = getSystemService(RoleManager.class);
        if (rm == null) return "could not make the Sonic menu the start screen";
        if (rm.isRoleHeld(RoleManager.ROLE_HOME)) return null;
        CountDownLatch latch = new CountDownLatch(1);
        boolean[] result = new boolean[1];
        Consumer<Boolean> done = success -> {
            result[0] = Boolean.TRUE.equals(success);
            latch.countDown();
        };
        Method m = RoleManager.class.getMethod("addRoleHolderAsUser", String.class, String.class, int.class, UserHandle.class, Executor.class, Consumer.class);
        m.invoke(rm, RoleManager.ROLE_HOME, getPackageName(), 0, Process.myUserHandle(), (Executor) Runnable::run, done);
        if (!latch.await(1, TimeUnit.MINUTES) || !result[0]) return "could not make the Sonic menu the start screen";
        return null;
    }

    private String grant() throws Exception {
        PackageManager pm = getPackageManager();
        Method m = PackageManager.class.getMethod("grantRuntimePermission", String.class, String.class, UserHandle.class);
        Method flags = PackageManager.class.getMethod("updatePermissionFlags", String.class, String.class, int.class, int.class, UserHandle.class);
        for (String[] app : new String[][] {NEEDED[0], NEEDED[1]}) {
            PackageInfo info = installed(app[0], PackageManager.GET_PERMISSIONS);
            if (info != null && info.requestedPermissions != null) {
                for (String perm : info.requestedPermissions) {
                    try {
                        flags.invoke(pm, perm, app[0], FLAG_REVIEW_REQUIRED, 0, Process.myUserHandle());
                    } catch (ReflectiveOperationException ignored) {
                    }
                }
            }
            for (String perm : STORAGE) {
                if (pm.checkPermission(perm, app[0]) == PackageManager.PERMISSION_GRANTED) continue;
                m.invoke(pm, app[0], perm, Process.myUserHandle());
                if (pm.checkPermission(perm, app[0]) != PackageManager.PERMISSION_GRANTED) return "Android did not allow " + app[1] + " to read the stick";
            }
        }
        return null;
    }

    private String importCores() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        importResult = RESULT_CANCELED;
        importError = null;
        importLatch = latch;
        File kit = new File(stick, Kit.KIT_DIR);
        Intent i = new Intent().setComponent(new ComponentName(Kit.RETROARCH, "com.retroarch.kit.CoreImportActivity"))
                .putExtra("DIR", new File(kit, "cores").getAbsolutePath())
                .putExtra("TEMPLATE", new File(kit, "retroarch.cfg").getAbsolutePath())
                .putExtra("CONFIG", new File(kit, "config").getAbsolutePath())
                .putExtra("BIOS", new File(stick, "bios").getAbsolutePath())
                .putExtra("STICK", stick.getAbsolutePath());
        String[] startError = new String[1];
        runOnUiThread(() -> {
            try {
                startActivityForResult(i, IMPORT_REQUEST);
            } catch (RuntimeException e) {
                startError[0] = "this RetroArch has no kit import screen. Use the RetroArch app from this kit.";
                latch.countDown();
            }
        });
        if (!latch.await(10, TimeUnit.MINUTES)) {
            runOnUiThread(() -> finishActivity(IMPORT_REQUEST));
            return "took too long";
        }
        if (startError[0] != null) return startError[0];
        if (importResult != RESULT_OK) return importError == null ? "RetroArch closed before finishing" : importError;
        return applyKitKeys(new File(kit, "retroarch.cfg"));
    }

    private static String applyKitKeys(File template) throws IOException {
        Map<String, String> wanted = new LinkedHashMap<>();
        for (String row : Files.readAllLines(template.toPath(), StandardCharsets.UTF_8)) {
            String key = configKey(row);
            if (key != null && Arrays.asList(KIT_KEYS).contains(key)) wanted.put(key, row);
        }
        List<String> rows = new ArrayList<>();
        for (String row : Files.readAllLines(KIT_CONFIG.toPath(), StandardCharsets.UTF_8)) {
            String key = configKey(row);
            rows.add(key != null && wanted.containsKey(key) ? wanted.remove(key) : row);
        }
        rows.addAll(wanted.values());
        Kit.writeAtomic(KIT_CONFIG, String.join("\n", rows) + "\n");
        return null;
    }

    private static String configKey(String row) {
        int eq = row.indexOf('=');
        return eq > 0 ? row.substring(0, eq).trim() : null;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != IMPORT_REQUEST) return;
        importResult = resultCode;
        importError = data == null ? null : data.getStringExtra("ERROR");
        CountDownLatch latch = importLatch;
        if (latch != null) latch.countDown();
    }

    private String unpackMenu() throws InterruptedException {
        PackageInfo ra = installed(Kit.RETROARCH, 0);
        if (ra == null) return "RetroArch missing";
        String version = String.valueOf(ra.getLongVersionCode());
        if (version.equals(menuVersion())) return null;
        runOnUiThread(() -> startActivity(new Intent().setComponent(new ComponentName(Kit.RETROARCH, "com.retroarch.browser.mainmenu.MainMenuActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        for (int i = 0; i < 120 && !version.equals(menuVersion()); i++) Thread.sleep(1000);
        Thread.sleep(2000);
        runOnUiThread(() -> startActivity(new Intent(this, KitSetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        Thread.sleep(1500);
        Kit.forceStop(this, Kit.RETROARCH);
        return version.equals(menuVersion()) ? null : "took too long";
    }

    private static String menuVersion() {
        try {
            for (String row : Files.readAllLines(RETROARCH_CONFIG.toPath(), StandardCharsets.UTF_8)) {
                String[] p = row.split("=", 2);
                if (p.length == 2 && p[0].trim().equals("bundle_assets_extract_last_version")) return p[1].trim().replace("\"", "");
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return null;
    }

    private String startBridge() {
        ComponentName started = startForegroundService(new Intent().setComponent(new ComponentName(Kit.P2BRIDGE, "com.cabinet.p2bridge.BridgeService")));
        return started == null ? "the Player 2 app is missing its service" : null;
    }

    private String writeGameDirs() throws IOException {
        File[] systems = new File(stick, "ROMs").listFiles(f -> f.isDirectory() && new File(f, "metadata.pegasus.txt").isFile());
        if (systems == null || systems.length == 0) return "no game folders found (ROMs/<system>/metadata.pegasus.txt)";
        Arrays.sort(systems);
        List<String> lines = new ArrayList<>();
        for (File f : systems) lines.add(f.getAbsolutePath());
        String text = String.join("\n", lines) + "\n";
        try {
            writePegasusFile("game_dirs.txt", text);
            new File(SHARED_PEGASUS_CONFIG, "game_dirs.txt").delete();
        } catch (IOException e) {
            if (!SHARED_PEGASUS_CONFIG.isDirectory() && !SHARED_PEGASUS_CONFIG.mkdirs()) return "cannot save the game list";
            Kit.writeAtomic(new File(SHARED_PEGASUS_CONFIG, "game_dirs.txt"), text);
        }
        return null;
    }

    private void writePegasusFile(String name, String text) throws IOException {
        if (!PEGASUS_CONFIG.isDirectory() && !PEGASUS_CONFIG.mkdirs()) throw new IOException("cannot create " + PEGASUS_CONFIG);
        Kit.writeAtomic(new File(PEGASUS_CONFIG, name), text);
    }

    private void chooseTheme(File kit) {
        String theme = Kit.read(new File(kit, "theme.txt"));
        if (theme == null || theme.isEmpty()) return;
        File dir = new File(stick, "pegasus-frontend/themes/" + theme);
        if (theme.contains("/") || !new File(dir, "theme.qml").isFile()) {
            line("!  Theme missing (menu keeps its look)", Color.YELLOW);
            return;
        }
        try {
            setPegasusSettings(Arrays.asList("general.theme: " + dir.getAbsolutePath() + "/"));
        } catch (IOException e) {
            line("!  Theme not set (pick it in menu settings)", Color.YELLOW);
        }
    }

    private void menuButtons() {
        try {
            setPegasusSettings(Arrays.asList(PEGASUS_SETTINGS));
        } catch (IOException e) {
            line("!  Menu buttons not set", Color.YELLOW);
        }
    }

    private void setPegasusSettings(List<String> values) throws IOException {
        Map<String, String> wanted = new LinkedHashMap<>();
        for (String v : values) wanted.put(v.substring(0, v.indexOf(':')).trim(), v);
        File settings = new File(PEGASUS_CONFIG, "settings.txt");
        List<String> rows = new ArrayList<>();
        if (settings.isFile()) {
            for (String row : Files.readAllLines(settings.toPath(), StandardCharsets.UTF_8)) {
                int colon = row.indexOf(':');
                if (colon <= 0 || !wanted.containsKey(row.substring(0, colon).trim())) rows.add(row);
            }
        }
        rows.addAll(wanted.values());
        writePegasusFile("settings.txt", String.join("\n", rows) + "\n");
    }

    private void checkBios(File kit) {
        File check = new File(kit, "bios-check.txt");
        if (!check.isFile()) return;
        try {
            for (String row : Files.readAllLines(check.toPath(), StandardCharsets.UTF_8)) {
                String[] p = row.split("\\|", 2);
                if (p.length == 2 && !p[0].trim().isEmpty() && !hasBios(p[0].trim())) {
                    line("!  " + p[1].trim() + ": add " + p[0].trim() + " (optional)", Color.YELLOW);
                }
            }
        } catch (IOException e) {
            line("!  BIOS list unreadable", Color.YELLOW);
        }
    }

    private boolean hasBios(String path) {
        String inSystem = path.startsWith("bios/") ? path.substring(5) : path;
        return new File(stick, path).isFile()
                || new File(stick, "Android/data/" + Kit.RETROARCH + "/files/system/" + inSystem).isFile()
                || new File("/storage/emulated/0/RetroArch/system/" + inSystem).isFile();
    }

    private String saveMarker(String id) throws IOException {
        if (id == null || !id.equals(Kit.kitId(stick))) return "the stick changed during setup";
        Kit.writeAtomic(Kit.marker(this), id);
        Kit.failedMarker(this).delete();
        return null;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (finished && !isRunning()) {
            setIntent(intent);
            recreate();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_UP || !finished) return true;
        try {
            if (!ok || Kit.findStick(this) == null || !Kit.launchPegasus(this)) Kit.openStockMenu(this);
        } catch (Throwable ignored) {
        }
        finish();
        return true;
    }
}
