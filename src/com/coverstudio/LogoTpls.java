package com.coverstudio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

/**
 * Templates of game logos («Сделать шаблон»): the logo picture + its animation and colour,
 * kept on the device and sorted by console (like frames, they can be moved and deleted).
 */
final class LogoTpls {
    static final String PC = "ПК / Steam";
    /** new templates land here; from «Мои» they are moved to their consoles */
    static final String MINE = "Мои";
    static final String[] CONSOLES = {"PS1", "PS2", "PS3", "PS4", "PSP", "Vita", "NES", "SNES", "N64", "GameCube", "Wii", "Wii U", "Switch",
            "GB/GBA", "DS/3DS", "Master System", "Mega Drive", "Saturn", "Dreamcast", "Xbox", "Xbox 360", "Xbox One/Series", PC};

    static final class T {
        String id, name, fx, console;
        int acc, tint;
        File png;
    }

    private LogoTpls() {}

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "logo_tpl");
        d.mkdirs();
        return d;
    }

    /** All templates, newest first. */
    static List<T> all(Context c) {
        List<T> out = new ArrayList<>();
        File[] fs = dir(c).listFiles();
        if (fs == null) return out;
        Arrays.sort(fs, (x, y) -> y.getName().compareTo(x.getName()));
        for (File f : fs) {
            if (!f.getName().endsWith(".txt")) continue;
            T t = read(f);
            if (t != null && t.png.exists()) out.add(t);
        }
        return out;
    }

    static List<T> of(Context c, String console) {
        List<T> out = new ArrayList<>();
        for (T t : all(c)) if (console == null || console.equals(t.console)) out.add(t);
        return out;
    }

    static T read(File f) {
        try {
            Properties p = new Properties();
            FileInputStream in = new FileInputStream(f);
            p.load(new java.io.InputStreamReader(in, "UTF-8"));
            in.close();
            T t = new T();
            t.id = f.getName().replace(".txt", "");
            t.name = p.getProperty("name", "");
            t.fx = p.getProperty("fx", "none");
            t.console = p.getProperty("console", MINE);
            try { t.acc = (int) Long.parseLong(p.getProperty("acc", "0")); } catch (Exception e) { t.acc = 0; }
            try { t.tint = (int) Long.parseLong(p.getProperty("tint", "0")); } catch (Exception e) { t.tint = 0; }
            t.png = new File(f.getParentFile(), t.id + ".png");
            return t;
        } catch (Exception e) { return null; }
    }

    static void write(Context c, T t) throws Exception {
        Properties p = new Properties();
        p.setProperty("name", t.name == null ? "" : t.name);
        p.setProperty("fx", t.fx == null ? "none" : t.fx);
        p.setProperty("console", t.console == null ? MINE : t.console);
        p.setProperty("acc", String.valueOf(t.acc & 0xFFFFFFFFL));
        p.setProperty("tint", String.valueOf(t.tint & 0xFFFFFFFFL));
        FileOutputStream o = new FileOutputStream(new File(dir(c), t.id + ".txt"));
        java.io.Writer w = new java.io.OutputStreamWriter(o, "UTF-8");
        p.store(w, null);
        w.close();
    }

    static T save(Context c, Bitmap logo, String name, String fx, int acc, int tint, String console) throws Exception {
        T t = new T();
        t.id = "t" + System.currentTimeMillis();
        t.name = name;
        t.fx = fx;
        t.acc = acc;
        t.tint = tint;
        t.console = console;
        t.png = new File(dir(c), t.id + ".png");
        FileOutputStream o = new FileOutputStream(t.png);
        logo.compress(Bitmap.CompressFormat.PNG, 100, o);
        o.close();
        write(c, t);
        return t;
    }

    static void move(Context c, String id, String console) {
        T t = read(new File(dir(c), id + ".txt"));
        if (t == null) return;
        t.console = console;
        try { write(c, t); } catch (Exception ignored) {}
    }

    static void delete(Context c, String id) {
        new File(dir(c), id + ".txt").delete();
        new File(dir(c), id + ".png").delete();
    }

    static Bitmap bitmap(T t) { return BitmapFactory.decodeFile(t.png.getAbsolutePath()); }

    /** the template as it looks on a cover: the logo in its colour */
    static Bitmap look(T t) {
        Bitmap b = bitmap(t);
        return b == null || t.tint == 0 ? b : Img.tint(b, t.tint);
    }

    /** The console a new template goes to: from the frame on the cover, otherwise «ПК / Steam». */
    static String consoleFor(String frameId) {
        if (frameId == null) return PC;
        String f = frameId;
        if (f.startsWith("wiiu")) return "Wii U";
        if (f.startsWith("vita")) return "Vita";
        if (f.startsWith("psp")) return "PSP";
        if (f.startsWith("ps1")) return "PS1";
        if (f.startsWith("ps2")) return "PS2";
        if (f.startsWith("ps3")) return "PS3";
        if (f.startsWith("ps4")) return "PS4";
        if (f.startsWith("switch")) return "Switch";
        if (f.startsWith("x360")) return "Xbox 360";
        if (f.startsWith("xone") || f.startsWith("xs")) return "Xbox One/Series";
        if (f.startsWith("xbox")) return "Xbox";
        if (f.equals("wii")) return "Wii";
        if (f.equals("gc")) return "GameCube";
        if (f.equals("n64")) return "N64";
        if (f.equals("snes")) return "SNES";
        if (f.equals("nes")) return "NES";
        if (f.startsWith("gb")) return "GB/GBA";
        if (f.equals("ds") || f.equals("3ds")) return "DS/3DS";
        if (f.equals("md")) return "Mega Drive";
        if (f.equals("saturn")) return "Saturn";
        if (f.equals("dc")) return "Dreamcast";
        return PC;
    }
}
