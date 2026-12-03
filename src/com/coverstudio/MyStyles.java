package com.coverstudio;

import android.graphics.Typeface;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Own text styles («Лого» → «Текст»): fonts added from a site (Google Fonts, DaFont) or from the device.
 * TTF and OTF are taken, also out of a ZIP; WOFF / WOFF2 are not (Android can't read them).
 * A style is called "font:&lt;file&gt;" and is drawn by LogoTpl in the chosen colour.
 */
final class MyStyles {
    private MyStyles() {}

    /** files/fonts (set when the app starts) */
    static File dir;
    static final Map<String, Typeface> cache = new HashMap<>();

    static List<String> list() {
        List<String> l = new ArrayList<>();
        File[] fs = dir == null ? null : dir.listFiles();
        if (fs == null) return l;
        Arrays.sort(fs, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        for (File f : fs) { String n = f.getName().toLowerCase(); if (n.endsWith(".ttf") || n.endsWith(".otf")) l.add(f.getName()); }
        return l;
    }

    /** the name shown under the tile */
    static String display(String file) {
        String n = file.replaceAll("\\.(ttf|otf|TTF|OTF)$", "").replace('_', ' ').replace('-', ' ');
        return n.length() > 28 ? n.substring(0, 28) + "…" : n;
    }

    static synchronized Typeface typeface(String file) {
        Typeface t = cache.get(file);
        if (t != null) return t;
        try {
            t = Typeface.createFromFile(new File(dir, file));
            if (t != null) cache.put(file, t);
        } catch (Throwable e) { t = null; }
        return t;
    }

    static void delete(String file) {
        new File(dir, file).delete();
        synchronized (MyStyles.class) { cache.remove(file); }
    }

    /**
     * Adds a downloaded / picked file. Returns how many styles were added, or throws with a message for the user
     * (wrong format and the like).
     */
    static int add(String name, byte[] d) throws Exception {
        if (d == null || d.length < 4) throw new Exception("Пустой файл");
        dir.mkdirs();
        String low = name == null ? "" : name.toLowerCase();
        if (d[0] == 'P' && d[1] == 'K') return fromZip(d);
        if (low.endsWith(".woff") || low.endsWith(".woff2") || (d[0] == 'w' && d[1] == 'O' && d[2] == 'F')) throw new Exception("WOFF / WOFF2 не подходят — нужен TTF или OTF");
        boolean ttf = (d[0] == 0 && d[1] == 1 && d[2] == 0 && d[3] == 0) || (d[0] == 't' && d[1] == 'r' && d[2] == 'u' && d[3] == 'e');
        boolean otf = d[0] == 'O' && d[1] == 'T' && d[2] == 'T' && d[3] == 'O';
        if (!ttf && !otf) throw new Exception("Это не шрифт — нужен TTF, OTF или ZIP с ними");
        String base = low.isEmpty() ? "font" : name;
        base = base.replaceAll("\\.(ttf|otf|TTF|OTF)$", "");
        return save(base, otf ? ".otf" : ".ttf", d) ? 1 : 0;
    }

    /** a font family archive: the main fonts are taken (not every weight from «static/»), at most four */
    static int fromZip(byte[] d) throws Exception {
        List<String> names = new ArrayList<>();
        List<byte[]> data = new ArrayList<>();
        ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(d));
        ZipEntry e;
        while ((e = z.getNextEntry()) != null) {
            String n = e.getName(), l = n.toLowerCase();
            if (e.isDirectory() || l.startsWith("__macosx") || !(l.endsWith(".ttf") || l.endsWith(".otf"))) continue;
            names.add(n);
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            for (int k; (k = z.read(buf)) > 0; ) bo.write(buf, 0, k);      // the archive stays open for the next file
            data.add(bo.toByteArray());
        }
        z.close();
        if (names.isEmpty()) throw new Exception("В архиве нет шрифтов TTF или OTF");
        // the archive's own fonts first (a variable font of Google Fonts), then Regular / Bold from the rest
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) if (!names.get(i).toLowerCase().contains("static/")) order.add(i);
        for (String want : new String[]{"-bold.", "-regular.", "-black."})
            for (int i = 0; i < names.size(); i++) if (!order.contains(i) && names.get(i).toLowerCase().contains(want)) order.add(i);
        if (order.isEmpty()) for (int i = 0; i < names.size(); i++) order.add(i);
        int n = 0;
        for (int i : order) {
            if (n >= 4) break;
            String fn = names.get(i).replaceAll(".*/", "");
            String ext = fn.toLowerCase().endsWith(".otf") ? ".otf" : ".ttf";
            if (save(fn.replaceAll("\\.(ttf|otf|TTF|OTF)$", ""), ext, data.get(i))) n++;
        }
        if (n == 0) throw new Exception("Шрифты из архива не открылись");
        return n;
    }

    static boolean save(String base, String ext, byte[] d) throws Exception {
        String safe = base.replaceAll("[^A-Za-z0-9А-Яа-я_\\- ]+", "_").trim();
        if (safe.isEmpty()) safe = "font";
        if (safe.length() > 40) safe = safe.substring(0, 40);
        File f = new File(dir, safe + ext);
        for (int k = 2; f.exists(); k++) f = new File(dir, safe + "_" + k + ext);
        FileOutputStream o = new FileOutputStream(f);
        o.write(d);
        o.close();
        Typeface t = null;
        try { t = Typeface.createFromFile(f); } catch (Throwable ignored) {}
        if (t == null || t == Typeface.DEFAULT) { f.delete(); return false; }
        synchronized (MyStyles.class) { cache.put(f.getName(), t); }
        return true;
    }
}
