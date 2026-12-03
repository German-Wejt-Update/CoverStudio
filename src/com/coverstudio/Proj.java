package com.coverstudio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/** The current cover project (one game): an item per format + a shared logo. Saved to app storage on every change. */
public final class Proj {
    public static final class Place {
        public String preset = "bc";
        public float cx = 0.5f, cy = 0.85f, size = 0.8f, rot = 0f, opacity = 1f, glow = 0.35f, margin = 0.04f;
        public boolean onTop = true;

        JSONObject json() throws Exception {
            JSONObject o = new JSONObject();
            o.put("preset", preset); o.put("cx", cx); o.put("cy", cy); o.put("size", size); o.put("rot", rot);
            o.put("op", opacity); o.put("glow", glow); o.put("m", margin); o.put("top", onTop);
            return o;
        }

        static Place from(JSONObject o) {
            Place p = new Place();
            if (o == null) return p;
            p.preset = o.optString("preset", "bc");
            p.cx = (float) o.optDouble("cx", 0.5); p.cy = (float) o.optDouble("cy", 0.85); p.size = (float) o.optDouble("size", 0.8);
            p.rot = (float) o.optDouble("rot", 0); p.opacity = (float) o.optDouble("op", 1); p.glow = (float) o.optDouble("glow", 0.35);
            p.margin = (float) o.optDouble("m", 0.04); p.onTop = o.optBoolean("top", true);
            return p;
        }
    }

    public static final class Item {
        public final Fmt fmt;
        public Bitmap src;                 // picture at the format size (logo format: the logo itself)
        public byte[] raw;                 // original animated file from SteamGridDB (exported as is while untouched)
        public String frameId;             // null = no frame
        public int frameBand, frameText, frameFit = 1;
        public String frameLabel;
        public boolean logoOn;
        public Place place = new Place();
        public String effect = "none";
        /** logo animation template (LogoFx id) and its colour (0 = template default) */
        public String logoFx = "none";
        public int logoAcc;
        /** «Цвет лого»: the game logo in one colour (0 = its own colours) */
        public int logoTint;
        public String sourceNote = "";
        /** «Лого»: the text logo — a layer of its own on the cover (its place, animation, on/off) next to the game logo */
        public Item tx;
        /** which logo lies on top where they overlap: the one moved last ("text" or "game") */
        public String logoTop = "text";
        /** the photo in a frame's window moved / zoomed by hand (pcx < 0 — automatic, as before) */
        public float pcx = -1, pcy = -1, pz = 1;

        Item(Fmt f) { fmt = f; }

        /** the text logo layer (made on first use; the text logo stands at the top by default) */
        public Item text() {
            if (tx == null) { tx = new Item(fmt); defaultPlace(tx); tx.place.preset = "tc"; }
            return tx;
        }

        public boolean textOn() { return tx != null && tx.logoOn; }

        public boolean textAnimated() { return tx != null && tx.logoAnimated(); }

        public boolean rawUsable() { return raw != null && frameId == null && !logoOn && "none".equals(effect) && "none".equals(logoFx) && logoTint == 0 && !textOn(); }

        /** an example picture (not saved) */
        public boolean demo;

        /** Takes over frame, logo and animation settings tried on the example picture. */
        public void copyLook(Item d) {
            if (d == null) return;
            if (frameId == null) { frameId = d.frameId; frameFit = d.frameFit; frameBand = d.frameBand; frameText = d.frameText; frameLabel = d.frameLabel; pcx = d.pcx; pcy = d.pcy; pz = d.pz; }
            if ("none".equals(effect)) effect = d.effect;
            if ("none".equals(logoFx)) { logoFx = d.logoFx; logoAcc = d.logoAcc; }
            if (logoTint == 0) logoTint = d.logoTint;
            if (d.logoOn && !logoOn) { logoOn = true; place = d.place; }
            if (d.textOn() && !textOn()) { Item t = text(); t.logoOn = true; t.place = d.tx.place; t.logoFx = d.tx.logoFx; t.logoAcc = d.tx.logoAcc; logoTop = d.logoTop; }
        }

        public boolean logoAnimated() { return !"none".equals(logoFx) && (logoOn || fmt.isLogo()); }

        public boolean animated() { return rawUsable() ? Img.isAnimated(raw) : (!"none".equals(effect) || logoAnimated() || textAnimated()); }
    }

    public String game = "";
    public int gameId = 0;
    /** the user's own name for the project (empty = called by its game); the SteamGridDB game stays the same */
    public String title = "";

    /** how the project is called on screen */
    public String shownName() { return !title.isEmpty() ? title : game; }

    /** Renames a saved (not open) project: only its own name changes, not the game it uploads to. */
    public static void setTitle(File d, String t) {
        try {
            File pf = new File(d, "project.json");
            JSONObject o = new JSONObject(new String(read(pf), "UTF-8"));
            o.put("title", t == null ? "" : t.trim());
            write(pf, o.toString().getBytes("UTF-8"));
        } catch (Exception ignored) {}
    }
    public final Map<String, Item> items = new LinkedHashMap<>();
    public Bitmap logo;
    public String logoNote = "";
    /** the text logo («Лого» → «Текст») and the template it was drawn with */
    public Bitmap textLogo;
    public String textNote = "";

    File dir;
    final File root;
    /** what is already on disk (by object identity) so unchanged pictures are not re-encoded */
    final Map<String, Object> saved = new java.util.HashMap<>();

    public Proj(Context c) {
        root = new File(c.getFilesDir(), "projects");
        root.mkdirs();
        String cur = c.getSharedPreferences("cs", 0).getString("cur_proj", "");
        dir = cur.isEmpty() ? new File(c.getFilesDir(), "project") : new File(cur);
        dir.mkdirs();
        prefs = c.getSharedPreferences("cs", 0);
    }

    final android.content.SharedPreferences prefs;

    /** A saved project opened only for reading (export); it does not become the current project. */
    Proj(Context c, File d) {
        root = new File(c.getFilesDir(), "projects");
        dir = d;
        prefs = c.getSharedPreferences("cs", 0);
    }

    public static Proj peek(Context c, File d) {
        Proj p = new Proj(c, d);
        p.load();
        return p;
    }

    public File dir() { return dir; }

    /** Links the open project to a SteamGridDB game, keeping its pictures (its folder takes the game's name when free). */
    public synchronized void linkGame(String name, int id) {
        game = name;
        gameId = id;
        save();
        File t = new File(root, key(name, id));
        if (!t.equals(dir) && !t.exists() && root.equals(dir.getParentFile()) && dir.renameTo(t)) {
            dir = t;
            prefs.edit().putString("cur_proj", t.getAbsolutePath()).apply();
        }
    }

    /** Links a saved (not open) project to a SteamGridDB game. Returns its folder (renamed after the game when free). */
    public static File linkGame(Context c, File d, String name, int id) {
        try {
            File pf = new File(d, "project.json");
            JSONObject o = new JSONObject(new String(read(pf), "UTF-8"));
            o.put("game", name);
            o.put("gameId", id);
            write(pf, o.toString().getBytes("UTF-8"));
            File root = new File(c.getFilesDir(), "projects");
            File t = new File(root, key(name, id));
            if (!t.equals(d) && !t.exists() && root.equals(d.getParentFile()) && d.renameTo(t)) return t;
        } catch (Exception ignored) {}
        return d;
    }

    static String key(String name, int id) { return id > 0 ? "g" + id : "n" + Integer.toHexString(name.toLowerCase().trim().hashCode()); }

    /** One saved project per game (most recent first): {dir, game, time}. */
    public java.util.List<Object[]> recent() {
        java.util.List<Object[]> l = new java.util.ArrayList<>();
        java.util.List<File> ds = new java.util.ArrayList<>();
        File[] fs = root.listFiles();
        if (fs != null) for (File f : fs) ds.add(f);
        File legacy = new File(root.getParentFile(), "project");
        if (!ds.contains(legacy)) ds.add(legacy);
        for (File d : ds) {
            File pj = new File(d, "project.json");
            if (!pj.exists()) continue;
            try {
                JSONObject o = new JSONObject(new String(read(pj), "UTF-8"));
                String g = o.optString("game", "");
                if (g.isEmpty() && !d.equals(dir)) continue;
                l.add(new Object[]{d, g.isEmpty() ? "Без названия" : g, pj.lastModified(), o.optInt("gameId", 0), o.optString("title", "")});
            } catch (Exception ignored) {}
        }
        java.util.Collections.sort(l, (x, y) -> Long.compare((Long) y[2], (Long) x[2]));
        return l;
    }

    /** Switches to another saved project. */
    public synchronized void open(File d) {
        if (d.equals(dir)) return;
        save();
        items.clear(); saved.clear(); logo = null; logoNote = ""; textLogo = null; textNote = ""; game = ""; gameId = 0;
        dir = d;
        prefs.edit().putString("cur_proj", d.getAbsolutePath()).apply();
        load();
    }

    /** Deletes the open project: a new empty project takes its place, so the constructor starts clean. */
    public synchronized void deleteOpen() {
        File old = dir;
        items.clear(); saved.clear(); logo = null; logoNote = ""; textLogo = null; textNote = ""; game = ""; gameId = 0; title = "";
        File fresh = new File(root, "new_" + System.currentTimeMillis());
        fresh.mkdirs();
        dir = fresh;
        prefs.edit().putString("cur_proj", fresh.getAbsolutePath()).apply();
        delete(old);
    }

    public void delete(File d) {
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) f.delete();
        d.delete();
    }

    /** Small preview picture of a saved project (the first saved cover). */
    public static File thumb(File d) {
        for (String id : new String[]{"grid", "wide", "hero", "square", "icon", "logo"}) {
            File f = new File(d, id + ".png");
            if (f.exists()) return f;
        }
        return null;
    }

    public Item item(Fmt f) { return items.get(f.id); }

    public Item getOrCreate(Fmt f) {
        Item it = items.get(f.id);
        if (it == null) { it = new Item(f); items.put(f.id, it); }
        return it;
    }

    public void clear() {
        items.clear();
        saved.clear();
        logo = null;
        logoNote = "";
        textLogo = null;
        textNote = "";
        game = "";
        gameId = 0;
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) f.delete();
    }

    public synchronized void setGame(String name, int id) {
        if (!name.equals(game) || id != gameId) {
            // every game has its own project; an existing one is reopened
            File d = new File(root, key(name, id));
            if (!d.equals(dir)) {
                if (!game.isEmpty() || !items.isEmpty()) save();
                boolean keepUnnamed = game.isEmpty() && !items.isEmpty();
                java.util.Map<String, Item> carry = keepUnnamed ? new LinkedHashMap<>(items) : null;
                Bitmap carryLogo = keepUnnamed ? logo : null, carryText = keepUnnamed ? textLogo : null;
                String carryNote = textNote;
                items.clear(); saved.clear(); logo = null; logoNote = ""; textLogo = null; textNote = "";
                dir = d;
                dir.mkdirs();
                prefs.edit().putString("cur_proj", d.getAbsolutePath()).apply();
                load();
                if (carry != null && items.isEmpty()) { items.putAll(carry); if (logo == null) logo = carryLogo; if (textLogo == null && carryText != null) { textLogo = carryText; textNote = carryNote; } }   // work started before picking a game moves along
            }
            game = name;
            gameId = id;
        }
        save();
    }

    /** Applies the default logo position for a format the first time a logo is placed on it. */
    public static void defaultPlace(Item it) {
        Place p = it.place;
        if (it.fmt == Fmt.HERO) { p.preset = "bl"; p.size = 0.32f; }
        else if (it.fmt == Fmt.WIDE) { p.preset = "cc"; p.size = 0.55f; }
        else if (it.fmt == Fmt.ICON || it.fmt == Fmt.SQUARE) { p.preset = "bc"; p.size = 0.8f; }
        else { p.preset = "bc"; p.size = 0.8f; }
    }

    // ------------------------------------------------------------------ persistence

    public synchronized void save() {
        dir.mkdirs();
        try {
            JSONObject o = new JSONObject();
            o.put("game", game);
            o.put("gameId", gameId);
            o.put("title", title);
            o.put("logoNote", logoNote);
            o.put("textNote", textNote);
            JSONObject its = new JSONObject();
            for (Item it : new java.util.ArrayList<>(items.values())) {
                JSONObject j = new JSONObject();
                j.put("frame", it.frameId == null ? "" : it.frameId);
                j.put("fb", it.frameBand); j.put("ft", it.frameText); j.put("ff", it.frameFit);
                j.put("fl", it.frameLabel == null ? "" : it.frameLabel);
                j.put("logo", it.logoOn);
                j.put("place", it.place.json());
                j.put("fx", it.effect);
                j.put("lfx", it.logoFx);
                j.put("lac", it.logoAcc);
                j.put("ltn", it.logoTint);
                if (it.tx != null) {
                    JSONObject t = new JSONObject();
                    t.put("logo", it.tx.logoOn);
                    t.put("place", it.tx.place.json());
                    t.put("lfx", it.tx.logoFx);
                    t.put("lac", it.tx.logoAcc);
                    j.put("tx", t);
                }
                j.put("ltop", it.logoTop);
                if (it.pcx >= 0) { j.put("pcx", (double) it.pcx); j.put("pcy", (double) it.pcy); j.put("pz", (double) it.pz); }
                j.put("note", it.sourceNote);
                its.put(it.fmt.id, j);
                if (it.src != null && saved.get(it.fmt.id) != it.src) { writeBmp(new File(dir, it.fmt.id + ".png"), it.src); saved.put(it.fmt.id, it.src); }
                File rf = new File(dir, it.fmt.id + ".raw");
                if (it.raw != null) { if (saved.get(it.fmt.id + ".raw") != it.raw) { write(rf, it.raw); saved.put(it.fmt.id + ".raw", it.raw); } }
                else { rf.delete(); saved.remove(it.fmt.id + ".raw"); }
            }
            o.put("items", its);
            if (logo != null) { if (saved.get("logo") != logo) { writeBmp(new File(dir, "logo.png"), logo); saved.put("logo", logo); } }
            else if (!items.containsKey("logo")) { new File(dir, "logo.png").delete(); saved.remove("logo"); }   // the «Лого» format keeps its file
            if (textLogo != null) { if (saved.get("tlogo") != textLogo) { writeBmp(new File(dir, "tlogo.png"), textLogo); saved.put("tlogo", textLogo); } }
            else { new File(dir, "tlogo.png").delete(); saved.remove("tlogo"); }
            // pictures of removed formats
            for (Fmt f : Fmt.ALL) if (!items.containsKey(f.id)) { new File(dir, f.id + ".png").delete(); new File(dir, f.id + ".raw").delete(); saved.remove(f.id); }
            write(new File(dir, "project.json"), o.toString().getBytes("UTF-8"));
        } catch (Throwable ignored) {
        }
    }

    public void load() {
        try {
            File pf = new File(dir, "project.json");
            if (!pf.exists()) return;
            JSONObject o = new JSONObject(new String(read(pf), "UTF-8"));
            game = o.optString("game", "");
            gameId = o.optInt("gameId", 0);
            title = o.optString("title", "");
            logoNote = o.optString("logoNote", "");
            textNote = o.optString("textNote", "");
            JSONObject its = o.optJSONObject("items");
            if (its != null) {
                java.util.Iterator<String> k = its.keys();
                while (k.hasNext()) {
                    String id = k.next();
                    Fmt f = Fmt.byId(id);
                    if (f == null) continue;
                    JSONObject j = its.getJSONObject(id);
                    Item it = new Item(f);
                    String fr = j.optString("frame", "");
                    it.frameId = fr.isEmpty() ? null : fr;
                    it.frameBand = j.optInt("fb", 0); it.frameText = j.optInt("ft", 0); it.frameFit = j.optInt("ff", 1);
                    String fl = j.optString("fl", "");
                    it.frameLabel = fl.isEmpty() ? null : fl;
                    it.logoOn = j.optBoolean("logo", false);
                    it.place = Place.from(j.optJSONObject("place"));
                    it.effect = j.optString("fx", "none");
                    it.logoFx = j.optString("lfx", "none");
                    it.logoAcc = j.optInt("lac", 0);
                    it.logoTint = j.optInt("ltn", 0);
                    JSONObject t = j.optJSONObject("tx");
                    if (t != null) {
                        Item x = it.text();
                        x.logoOn = t.optBoolean("logo", false);
                        x.place = Place.from(t.optJSONObject("place"));
                        x.logoFx = t.optString("lfx", "none");
                        x.logoAcc = t.optInt("lac", 0);
                    }
                    it.logoTop = j.optString("ltop", "text");
                    if (j.has("pcx")) { it.pcx = (float) j.optDouble("pcx", -1); it.pcy = (float) j.optDouble("pcy", 0.5); it.pz = (float) j.optDouble("pz", 1); }
                    it.sourceNote = j.optString("note", "");
                    File bf = new File(dir, id + ".png");
                    if (bf.exists()) it.src = readBmp(bf);
                    File rf = new File(dir, id + ".raw");
                    if (rf.exists()) it.raw = read(rf);
                    if (it.src != null) { items.put(id, it); saved.put(id, it.src); if (it.raw != null) saved.put(id + ".raw", it.raw); }
                }
            }
            File lf = new File(dir, "logo.png");
            Item li = items.get("logo");
            boolean liText = li != null && !textNote.isEmpty() && textNote.equals(li.sourceNote);
            if (liText) { /* the «Лого» format holds the text logo: there is no game logo */ }
            else if (li != null && li.src != null) { logo = li.src; saved.put("logo", logo); }   // the same file: one picture
            else if (lf.exists()) { logo = readBmp(lf); saved.put("logo", logo); }
            File tf = new File(dir, "tlogo.png");
            if (tf.exists()) { textLogo = readBmp(tf); saved.put("tlogo", textLogo); }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Written to a side file first and then put in place in one step: a picture is never read half-written
     * (the app restarting on a language change used to read the logo while it was being saved — cut at the bottom).
     */
    static void writeBmp(File f, Bitmap b) throws Exception {
        File tmp = new File(f.getParentFile(), f.getName() + ".part");
        FileOutputStream o = new FileOutputStream(tmp);
        b.compress(Bitmap.CompressFormat.PNG, 100, o);
        o.close();
        if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) throw new java.io.IOException("rename"); }
    }

    static Bitmap readBmp(File f) {
        BitmapFactory.Options op = new BitmapFactory.Options();
        op.inMutable = true;
        op.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), op);
    }

    static void write(File f, byte[] d) throws Exception {
        File tmp = new File(f.getParentFile(), f.getName() + ".part");
        FileOutputStream o = new FileOutputStream(tmp);
        o.write(d);
        o.close();
        if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) throw new java.io.IOException("rename"); }
    }

    static byte[] read(File f) throws Exception {
        return Img.readAll(new FileInputStream(f));
    }

    /** User frames ("Мои"): stored as PNG files per format. */
    public static File userFrameDir(Context c) {
        File d = new File(c.getFilesDir(), "frames");
        d.mkdirs();
        return d;
    }
}
