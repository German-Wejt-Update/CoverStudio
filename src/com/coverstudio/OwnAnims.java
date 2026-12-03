package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Own logo animations («Анимация» → «+ Анимация с сайта» / «+ Свой файл»): an animated picture with a transparent
 * background (GIF or APNG) that plays over the logo, at the logo's size, in the cover's loop. The animation id is
 * "own:&lt;file&gt;" (the same place as the built-in LogoFx ids).
 */
final class OwnAnims {
    private OwnAnims() {}

    /** files/anims (set when the app starts) */
    static File dir;
    /** the cover's loop in seconds: the picture's own loop is fitted into it a whole number of times (no jump) */
    static volatile float cycleSec = 2f;

    static final class Clip {
        Bitmap[] frames;
        int[] ends;          // ms at the end of each frame
        int dur;
    }

    static final Map<String, Clip> cache = new LinkedHashMap<String, Clip>(4, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Clip> e) { return size() > 3; }
    };

    static List<String> list() {
        List<String> l = new ArrayList<>();
        File[] fs = dir == null ? null : dir.listFiles();
        if (fs == null) return l;
        Arrays.sort(fs, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        for (File f : fs) { String n = f.getName().toLowerCase(); if (n.endsWith(".gif") || n.endsWith(".png")) l.add(f.getName()); }
        return l;
    }

    static String display(String file) {
        String n = file.replaceFirst("^a\\d+_", "");
        return n.length() > 24 ? n.substring(0, 24) + "…" : n;
    }

    static void delete(String file) {
        new File(dir, file).delete();
        synchronized (cache) { cache.remove(file); }
    }

    /** Saves a downloaded / picked animation; throws with a message for the user when the format doesn't fit. */
    static String add(String name, byte[] d) throws Exception {
        if (d == null || d.length < 16) throw new Exception("Пустой файл");
        boolean gif = d[0] == 'G' && d[1] == 'I' && d[2] == 'F';
        boolean png = (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G';
        boolean webp = d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F';
        if (webp) throw new Exception("WebP не подходит — нужен GIF или APNG (на GIPHY берётся GIF сам)");
        if (!gif && !png) throw new Exception("Нужен GIF или APNG с прозрачным фоном (видео и Lottie не подходят)");
        if (png && !Img.isAnimated(d)) throw new Exception("Это обычная картинка, а не анимация — нужен анимированный PNG или GIF");
        dir.mkdirs();
        String base = (name == null ? "anim" : name).replaceAll("\\.(gif|png|apng|GIF|PNG|APNG)$", "").replaceAll("[^A-Za-z0-9А-Яа-я_\\- ]+", "_").trim();
        if (base.isEmpty()) base = "anim";
        if (base.length() > 30) base = base.substring(0, 30);
        File f = new File(dir, "a" + System.currentTimeMillis() + "_" + base + (gif ? ".gif" : ".png"));
        FileOutputStream o = new FileOutputStream(f);
        o.write(d);
        o.close();
        if (get(f.getName()) == null) { f.delete(); throw new Exception("Анимация не открылась"); }
        return f.getName();
    }

    static Clip get(String file) {
        synchronized (cache) {
            Clip c = cache.get(file);
            if (c != null) return c;
        }
        Clip c = null;
        try {
            File f = new File(dir, file);
            if (!f.exists()) return null;
            byte[] d = Img.readAll(new java.io.FileInputStream(f));
            c = d[0] == 'G' ? gif(d) : apng(d);
        } catch (Throwable ignored) {}
        if (c != null) synchronized (cache) { cache.put(file, c); }
        return c;
    }

    static final int MAX = 320, MAXF = 48;

    static Bitmap fit(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        float k = Math.min(1f, MAX / (float) Math.max(w, h));
        if (k >= 0.999f) return b.copy(Bitmap.Config.ARGB_8888, false);
        return Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), true);
    }

    @SuppressWarnings("deprecation")
    static Clip gif(byte[] d) {
        android.graphics.Movie m = android.graphics.Movie.decodeByteArray(d, 0, d.length);
        if (m == null || m.width() <= 0 || m.height() <= 0) return null;
        int dur = m.duration() <= 0 ? 1000 : m.duration();
        int n = Math.max(1, Math.min(MAXF, dur / 60));
        float k = Math.min(1f, MAX / (float) Math.max(m.width(), m.height()));
        int w = Math.max(1, Math.round(m.width() * k)), h = Math.max(1, Math.round(m.height() * k));
        Clip c = new Clip();
        c.frames = new Bitmap[n];
        c.ends = new int[n];
        c.dur = dur;
        for (int i = 0; i < n; i++) {
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            cv.scale(k, k);
            m.setTime(i * dur / n);
            m.draw(cv, 0, 0);
            c.frames[i] = b;
            c.ends[i] = (i + 1) * dur / n;
        }
        return c;
    }

    // ------------------------------------------------------------------ APNG

    static final class Fr {
        int w, h, x, y, delay, dispose, blend;
        final List<byte[]> data = new ArrayList<>();
    }

    static int i32(byte[] d, int p) { return ((d[p] & 0xFF) << 24) | ((d[p + 1] & 0xFF) << 16) | ((d[p + 2] & 0xFF) << 8) | (d[p + 3] & 0xFF); }

    static int i16(byte[] d, int p) { return ((d[p] & 0xFF) << 8) | (d[p + 1] & 0xFF); }

    static void chunk(ByteArrayOutputStream o, String type, byte[] data) {
        byte[] t = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        int n = data.length;
        o.write(n >>> 24); o.write(n >>> 16); o.write(n >>> 8); o.write(n);
        o.write(t, 0, 4);
        o.write(data, 0, n);
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(t);
        crc.update(data);
        long v = crc.getValue();
        o.write((int) (v >>> 24)); o.write((int) (v >>> 16)); o.write((int) (v >>> 8)); o.write((int) v);
    }

    static Clip apng(byte[] d) {
        byte[] ihdr = null;
        List<String> sharedT = new ArrayList<>();
        List<byte[]> shared = new ArrayList<>();
        List<Fr> frs = new ArrayList<>();
        Fr cur = null;
        boolean seenIdat = false, idatIsFrame = false;
        int pos = 8;
        while (pos + 8 <= d.length) {
            int len = i32(d, pos);
            if (len < 0 || pos + 12 + len > d.length) break;
            String type = new String(d, pos + 4, 4, java.nio.charset.StandardCharsets.US_ASCII);
            byte[] data = Arrays.copyOfRange(d, pos + 8, pos + 8 + len);
            pos += 12 + len;
            switch (type) {
                case "IHDR": ihdr = data; break;
                case "fcTL": {
                    cur = new Fr();
                    cur.w = i32(data, 4); cur.h = i32(data, 8); cur.x = i32(data, 12); cur.y = i32(data, 16);
                    int num = i16(data, 20), den = i16(data, 22);
                    cur.delay = Math.max(20, Math.round(1000f * num / (den == 0 ? 100 : den)));
                    cur.dispose = data[24]; cur.blend = data[25];
                    frs.add(cur);
                    if (!seenIdat) idatIsFrame = true;
                    break;
                }
                case "IDAT":
                    seenIdat = true;
                    if (idatIsFrame && cur != null && frs.size() == 1) cur.data.add(data);
                    break;
                case "fdAT": if (cur != null) cur.data.add(Arrays.copyOfRange(data, 4, data.length)); break;
                case "IEND": pos = d.length; break;
                default:
                    if (!seenIdat && !type.equals("acTL")) { sharedT.add(type); shared.add(data); }
            }
        }
        if (ihdr == null || frs.isEmpty()) return null;
        int W = i32(ihdr, 0), H = i32(ihdr, 4);
        if (W <= 0 || H <= 0 || W > 4096 || H > 4096) return null;
        Bitmap canvasB = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(canvasB);
        Paint src = new Paint();
        src.setXfermode(new android.graphics.PorterDuffXfermode(PorterDuff.Mode.valueOf("SRC")));
        Paint clear = new Paint();
        clear.setXfermode(new android.graphics.PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        int step = Math.max(1, (frs.size() + MAXF - 1) / MAXF);
        List<Bitmap> out = new ArrayList<>();
        List<Integer> ends = new ArrayList<>();
        int t = 0, acc = 0;
        for (int i = 0; i < frs.size(); i++) {
            Fr f = frs.get(i);
            if (f.data.isEmpty() || f.w <= 0 || f.h <= 0) continue;
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            o.write(0x89); o.write('P'); o.write('N'); o.write('G'); o.write(0x0D); o.write(0x0A); o.write(0x1A); o.write(0x0A);
            byte[] ih = ihdr.clone();
            ih[0] = (byte) (f.w >>> 24); ih[1] = (byte) (f.w >>> 16); ih[2] = (byte) (f.w >>> 8); ih[3] = (byte) f.w;
            ih[4] = (byte) (f.h >>> 24); ih[5] = (byte) (f.h >>> 16); ih[6] = (byte) (f.h >>> 8); ih[7] = (byte) f.h;
            chunk(o, "IHDR", ih);
            for (int k = 0; k < shared.size(); k++) chunk(o, sharedT.get(k), shared.get(k));
            for (byte[] part : f.data) chunk(o, "IDAT", part);
            chunk(o, "IEND", new byte[0]);
            byte[] png = o.toByteArray();
            Bitmap fb = BitmapFactory.decodeByteArray(png, 0, png.length);
            if (fb == null) continue;
            Bitmap prev = f.dispose == 2 ? canvasB.copy(Bitmap.Config.ARGB_8888, true) : null;
            RectF r = new RectF(f.x, f.y, f.x + f.w, f.y + f.h);
            cv.drawBitmap(fb, null, r, f.blend == 0 ? src : null);
            fb.recycle();
            t += f.delay;
            acc += f.delay;
            if (i % step == 0 || i == frs.size() - 1) { out.add(fit(canvasB)); ends.add(t); }
            if (f.dispose == 1) cv.drawRect(r, clear);
            else if (prev != null) { cv.drawBitmap(prev, 0, 0, src); prev.recycle(); }
        }
        canvasB.recycle();
        if (out.isEmpty()) return null;
        Clip c = new Clip();
        c.frames = out.toArray(new Bitmap[0]);
        c.ends = new int[ends.size()];
        for (int i = 0; i < c.ends.length; i++) c.ends[i] = ends.get(i);
        c.dur = Math.max(1, t);
        return c;
    }

    // ------------------------------------------------------------------ drawing

    /** The animation over the logo drawn into r: a bit larger than the logo, its proportions kept, in the logo's loop. */
    static void draw(Canvas cv, String file, RectF r, float ph, float op, int acc) {
        Clip c = get(file);
        if (c == null) return;
        int n = Math.max(1, Math.round(cycleSec * 1000f / c.dur));
        float tm = (ph * n * c.dur) % c.dur;
        int i = 0;
        while (i < c.ends.length - 1 && c.ends[i] <= tm) i++;
        Bitmap b = c.frames[i];
        float bw = r.width() * 1.25f, bh = r.height() * 1.25f;
        float k = Math.min(bw / b.getWidth(), bh / b.getHeight());
        float w = b.getWidth() * k, h = b.getHeight() * k;
        RectF dst = new RectF(r.centerX() - w / 2, r.centerY() - h / 2, r.centerX() + w / 2, r.centerY() + h / 2);
        Paint p = new Paint(2);
        p.setAlpha(Math.round(255 * Math.max(0, Math.min(1, op))));
        if (acc != 0 && (acc | 0xFF000000) != 0xFFFFFFFF) p.setColorFilter(new PorterDuffColorFilter(acc, PorterDuff.Mode.valueOf("MULTIPLY")));
        cv.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), dst, p);
    }
}
