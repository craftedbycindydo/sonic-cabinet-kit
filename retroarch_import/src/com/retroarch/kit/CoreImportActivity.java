package com.retroarch.kit;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class CoreImportActivity extends Activity {
    static final File CONFIG_FILE = new File("/storage/emulated/0/RetroArch/kit/retroarch.cfg");
    private static final String[] DATA_DIRS = {"saves", "states", "config", "system", "screenshots"};
    private static final File OLD_ROOT = new File("/storage/emulated/0/RetroArch");
    private static final int MAX_DEPTH = 6;

    private TextView text;

    private static final class ImportException extends Exception {
        ImportException(String message) {
            super(message);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        text = new TextView(this);
        text.setTextColor(0xFFFFCC00);
        text.setTypeface(Typeface.DEFAULT_BOLD, Typeface.ITALIC);
        text.setBackgroundColor(Color.BLACK);
        text.setPadding(80, 60, 80, 60);
        text.setTextSize(26);
        setContentView(text);
        Intent in = getIntent();
        new Thread(() -> {
            Intent result = new Intent();
            int code = RESULT_CANCELED;
            try {
                String stick = require(in.getStringExtra("STICK"), "no stick path");
                String data = stickData(stick);
                importCores(require(in.getStringExtra("DIR"), "no cores path"));
                show("Copying old saves");
                syncTree(new File(OLD_ROOT, "saves"), new File(data, "saves"), false, 0);
                syncTree(new File(OLD_ROOT, "states"), new File(data, "states"), false, 0);
                syncTree(new File(OLD_ROOT, "system"), new File(data, "system"), false, 0);
                show("Copying BIOS");
                syncTree(new File(require(in.getStringExtra("BIOS"), "no bios path")), new File(data, "system"), true, 0);
                show("Copying settings");
                syncTree(new File(require(in.getStringExtra("CONFIG"), "no config path")), new File(data, "config"), false, 0);
                writeConfig(new File(require(in.getStringExtra("TEMPLATE"), "no settings template")), stick, data);
                code = RESULT_OK;
            } catch (ImportException e) {
                result.putExtra("ERROR", e.getMessage());
            } catch (Throwable e) {
                String msg = String.valueOf(e.getMessage());
                result.putExtra("ERROR", msg.contains("ENOSPC") ? "not enough space on the cabinet" : e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + msg));
            }
            int done = code;
            runOnUiThread(() -> {
                setResult(done, result);
                finish();
            });
        }, "kit-import").start();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        return true;
    }

    @Override
    public void onBackPressed() {
    }

    private static String require(String value, String error) throws ImportException {
        if (value == null || value.isEmpty()) throw new ImportException(error);
        return value;
    }

    private void show(String s) {
        runOnUiThread(() -> text.setText(s + "\n\nPlease wait. Closes by itself."));
    }

    private String stickData(String stick) throws ImportException {
        for (File f : getExternalFilesDirs(null)) {
            if (f != null && f.getAbsolutePath().startsWith(stick + "/")) {
                for (String sub : DATA_DIRS) {
                    File d = new File(f, sub);
                    if (!d.isDirectory() && !d.mkdirs()) throw new ImportException("cannot create " + d);
                }
                return f.getAbsolutePath();
            }
        }
        throw new ImportException("RetroArch cannot write to the stick (no app folder on " + stick + ")");
    }

    private void importCores(String dir) throws IOException, ImportException {
        File[] cores = new File(dir).listFiles((d, name) -> !name.startsWith(".") && name.endsWith("_libretro_android.so"));
        if (cores == null || cores.length == 0) throw new ImportException("no emulator cores in " + dir);
        File target = new File(getApplicationInfo().dataDir, "cores");
        if (!target.isDirectory() && !target.mkdirs()) throw new ImportException("cannot create " + target);
        for (int i = 0; i < cores.length; i++) {
            show("Adding emulators " + (i + 1) + "/" + cores.length);
            copyIfChanged(cores[i], new File(target, cores[i].getName()));
        }
    }

    private void syncTree(File from, File to, boolean overwrite, int depth) throws IOException, ImportException {
        if (!from.exists() || depth > MAX_DEPTH) return;
        File[] files = from.listFiles();
        if (files == null) throw new ImportException("cannot read " + from);
        if (!to.isDirectory() && !to.mkdirs()) throw new ImportException("cannot create " + to);
        for (File f : files) {
            if (f.getName().startsWith(".")) continue;
            File out = new File(to, f.getName());
            if (f.isDirectory()) syncTree(f, out, overwrite, depth + 1);
            else if (f.getName().endsWith(".tmp")) continue;
            else if (overwrite) copyIfChanged(f, out);
            else if (!out.exists()) copy(f, out);
        }
    }

    private static void copyIfChanged(File from, File to) throws IOException {
        if (to.isFile() && to.length() == from.length() && to.lastModified() == from.lastModified()) return;
        copy(from, to);
    }

    private static void copy(File from, File to) throws IOException {
        File tmp = new File(to.getPath() + ".tmp");
        try (FileOutputStream os = new FileOutputStream(tmp)) {
            Files.copy(from.toPath(), os);
            os.getFD().sync();
        } catch (IOException e) {
            tmp.delete();
            throw e;
        }
        Files.move(tmp.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        to.setLastModified(from.lastModified());
    }

    private static void writeConfig(File template, String stick, String data) throws IOException, ImportException {
        if (!template.isFile()) throw new ImportException("missing settings template " + template);
        List<String> base = Files.readAllLines(template.toPath(), StandardCharsets.UTF_8);
        Map<String, String> placed = new LinkedHashMap<>();
        for (String row : base) {
            if (!row.contains("{STICK}") && !row.contains("{DATA}")) continue;
            int eq = row.indexOf('=');
            if (eq > 0) placed.put(row.substring(0, eq).trim(), row.replace("{STICK}", stick).replace("{DATA}", data));
        }
        List<String> rows = new ArrayList<>();
        List<String> source = CONFIG_FILE.isFile() && CONFIG_FILE.length() > 0 ? Files.readAllLines(CONFIG_FILE.toPath(), StandardCharsets.UTF_8) : base;
        for (String row : source) {
            int eq = row.indexOf('=');
            String key = eq > 0 ? row.substring(0, eq).trim() : null;
            rows.add(key != null && placed.containsKey(key) ? placed.remove(key) : row);
        }
        rows.addAll(placed.values());
        File dir = CONFIG_FILE.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new ImportException("cannot create " + dir);
        File tmp = new File(CONFIG_FILE.getPath() + ".tmp");
        try (FileOutputStream os = new FileOutputStream(tmp)) {
            os.write((String.join("\n", rows) + "\n").getBytes(StandardCharsets.UTF_8));
            os.getFD().sync();
        }
        Files.move(tmp.toPath(), CONFIG_FILE.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
}
