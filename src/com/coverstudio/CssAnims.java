package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Own logo animations made of CSS keyframes (@keyframes) — taken from Animista (text) or Animate.css (game logos)
 * or from a .css file. Movement, scale, rotation, skew, opacity and blur of the whole logo are played; 3D turns are
 * drawn flat (as squeezing). The animation id is "css:&lt;file&gt;".
 * Files: files/cssanims/t_… (text logo) and l_… (game logo), JSON {name, dur, tf, h, css}.
 */
final class CssAnims {
    private CssAnims() {}

    static File dir;

    /** one keyframe: where it is (0..1), the state there and the easing to the next one */
    static final class Key {
        float at;
        float tx, txw, ty, sx = 1, sy = 1, rot, skx, sky, op = 1, blur;     // tx, ty — element heights; txw — element widths
        float[] ease;          // cubic-bezier of the segment starting here (null — the animation's own)
        int steps;
    }

    static final class Anim {
        String name;
        float dur = 1f;
        float[] ease = {0.25f, 0.1f, 0.25f, 1f};
        int steps;
        Key[] keys;
        boolean loop;          // starts and ends the same: plays round and round; otherwise plays once and holds
    }

    static final Map<String, Anim> cache = new HashMap<>();

    /** own animations of one tab, oldest first (new ones come at the bottom) */
    static List<String> list(boolean text) {
        List<String> l = new ArrayList<>();
        File[] fs = dir == null ? null : dir.listFiles();
        if (fs == null) return l;
        Arrays.sort(fs, (x, y) -> Long.compare(x.lastModified(), y.lastModified()));
        for (File f : fs) if (f.getName().startsWith(text ? "t_" : "l_") && f.getName().endsWith(".json")) l.add(f.getName());
        return l;
    }

    static String display(String file) {
        Anim a = get(file);
        String n = a != null && a.name != null ? a.name : file;
        return n.length() > 24 ? n.substring(0, 24) + "…" : n;
    }

    static void delete(String file) {
        new File(dir, file).delete();
        synchronized (cache) { cache.remove(file); }
    }

    // ------------------------------------------------------------------ adding

    /** Saves an animation taken from a page: its keyframes text and how the page played it. */
    static String add(boolean text, String name, String css, float dur, String tf, float h) throws Exception {
        Anim a = parse(css, name, dur, tf, h);
        if (a == null || a.keys.length < 2) throw new Exception("Не нашёл анимацию (@keyframes) — выберите анимацию на сайте, чтобы она проигралась, и нажмите ещё раз");
        dir.mkdirs();
        JSONObject o = new JSONObject();
        o.put("name", a.name);
        o.put("dur", (double) a.dur);
        o.put("tf", tf == null ? "ease" : tf);
        o.put("h", (double) (h > 0 ? h : 100));
        o.put("css", css);
        String safe = a.name.replaceAll("[^A-Za-z0-9_\\-]+", "_");
        if (safe.length() > 30) safe = safe.substring(0, 30);
        File f = new File(dir, (text ? "t_" : "l_") + System.currentTimeMillis() + "_" + safe + ".json");
        FileOutputStream out = new FileOutputStream(f);
        out.write(o.toString().getBytes("UTF-8"));
        out.close();
        return f.getName();
    }

    /** A .css file: every @keyframes in it becomes an animation (duration / easing taken from its «animation:» rule). */
    static int addFile(boolean text, String css) throws Exception {
        List<String> names = new ArrayList<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("@(?:-webkit-|-moz-)?keyframes\\s+([A-Za-z0-9_\\-]+)").matcher(css);
        while (m.find()) if (!names.contains(m.group(1))) names.add(m.group(1));
        if (names.isEmpty()) throw new Exception("В файле нет CSS-анимации (@keyframes)");
        int n = 0;
        for (String nm : names) {
            float dur = 1f;
            String tf = "ease";
            java.util.regex.Matcher a = java.util.regex.Pattern.compile("animation\\s*:\\s*([^;}]*\\b" + java.util.regex.Pattern.quote(nm) + "\\b[^;}]*)").matcher(css);
            if (a.find()) {
                String sh = a.group(1);
                java.util.regex.Matcher t = java.util.regex.Pattern.compile("(\\d*\\.?\\d+)(ms|s)\\b").matcher(sh);
                if (t.find()) dur = Float.parseFloat(t.group(1)) / (t.group(2).equals("ms") ? 1000f : 1f);
                java.util.regex.Matcher e = java.util.regex.Pattern.compile("(cubic-bezier\\([^)]*\\)|ease-in-out|ease-in|ease-out|linear|ease|steps\\([^)]*\\))").matcher(sh);
                if (e.find()) tf = e.group(1);
            }
            try { add(text, nm, css, dur, tf, 100); n++; } catch (Exception ignored) {}
        }
        if (n == 0) throw new Exception("Анимация из файла не прочиталась");
        return n;
    }

    /** the own animation of this tab with that name (already in «Мои»), or null */
    static String byName(boolean text, String name) {
        for (String f : list(text)) {
            Anim a = get(f);
            if (a != null && name.equals(a.name)) return f;
        }
        return null;
    }

    static Anim get(String file) {
        synchronized (cache) {
            Anim a = cache.get(file);
            if (a != null) return a;
        }
        Anim a = null;
        try {
            File f = new File(dir, file);
            if (!f.exists()) return null;
            JSONObject o = new JSONObject(new String(Img.readAll(new java.io.FileInputStream(f)), "UTF-8"));
            a = parse(o.optString("css", ""), o.optString("name", ""), (float) o.optDouble("dur", 1), o.optString("tf", "ease"), (float) o.optDouble("h", 100));
        } catch (Throwable ignored) {}
        if (a != null) synchronized (cache) { cache.put(file, a); }
        return a;
    }

    // ------------------------------------------------------------------ parsing

    static Anim parse(String css, String name, float dur, String tf, float h) {
        if (css == null) return null;
        String body = keyframesBody(css, name);
        if (body == null && (name == null || name.isEmpty())) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("@(?:-webkit-|-moz-)?keyframes\\s+([A-Za-z0-9_\\-]+)").matcher(css);
            if (m.find()) { name = m.group(1); body = keyframesBody(css, name); }
        }
        if (body == null) return null;
        Anim a = new Anim();
        a.name = name;
        a.dur = dur > 0.05f ? dur : 1f;
        float[] e = ease(tf);
        if (e != null) a.ease = e;
        a.steps = steps(tf);
        float H = h > 1 ? h : 100;
        // rules at the same place («0%,20%,to{…}» and «0%{…}») are one keyframe, like in a browser: later ones win
        Map<Float, StringBuilder> at = new java.util.LinkedHashMap<>();
        int i = 0;
        while (i < body.length()) {
            int ob = body.indexOf('{', i);
            if (ob < 0) break;
            int cb = body.indexOf('}', ob);
            if (cb < 0) break;
            String sel = body.substring(i, ob).trim();
            String decl = body.substring(ob + 1, cb);
            i = cb + 1;
            for (String s : sel.split(",")) {
                s = s.trim().toLowerCase(Locale.US);
                float pos;
                if (s.equals("from")) pos = 0;
                else if (s.equals("to")) pos = 1;
                else if (s.endsWith("%")) { try { pos = Float.parseFloat(s.substring(0, s.length() - 1)) / 100f; } catch (Exception x) { continue; } }
                else continue;
                StringBuilder sb = at.get(pos);
                if (sb == null) at.put(pos, sb = new StringBuilder());
                sb.append(decl).append(';');
            }
        }
        List<Key> keys = new ArrayList<>();
        for (Map.Entry<Float, StringBuilder> en : at.entrySet()) {
            Key k = new Key();
            k.at = en.getKey();
            decls(k, en.getValue().toString(), H);
            keys.add(k);
        }
        if (keys.size() < 1) return null;
        keys.sort((x, y) -> Float.compare(x.at, y.at));
        // a missing start / end is the element's own state
        if (keys.get(0).at > 0) { Key k = new Key(); k.at = 0; keys.add(0, k); }
        if (keys.get(keys.size() - 1).at < 1) { Key k = new Key(); k.at = 1; keys.add(k); }
        a.keys = keys.toArray(new Key[0]);
        Key f = a.keys[0], l = a.keys[a.keys.length - 1];
        a.loop = Math.abs(f.tx - l.tx) < 0.01f && Math.abs(f.txw - l.txw) < 0.01f && Math.abs(f.ty - l.ty) < 0.01f && Math.abs(f.sx - l.sx) < 0.01f && Math.abs(f.sy - l.sy) < 0.01f
                && Math.abs(f.rot - l.rot) < 0.5f && Math.abs(f.op - l.op) < 0.02f && Math.abs(f.blur - l.blur) < 0.01f;
        return a;
    }

    /** the inside of «@keyframes name { … }» (the unprefixed one if there are several) */
    static String keyframesBody(String css, String name) {
        if (name == null || name.isEmpty()) return null;
        String best = null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("@(-webkit-|-moz-)?keyframes\\s+" + java.util.regex.Pattern.quote(name) + "\\s*\\{").matcher(css);
        while (m.find()) {
            int depth = 1, j = m.end();
            while (j < css.length() && depth > 0) { char c = css.charAt(j++); if (c == '{') depth++; else if (c == '}') depth--; }
            String b = css.substring(m.end(), Math.max(m.end(), j - 1));
            if (m.group(1) == null || best == null) best = b;
        }
        return best;
    }

    static void decls(Key k, String decl, float H) {
        float ls = 1;                                   // letter-spacing stretch, put on top of the transform at the end
        for (String d : decl.split(";")) {
            int c = d.indexOf(':');
            if (c < 0) continue;
            String p = d.substring(0, c).trim().toLowerCase(Locale.US).replace("-webkit-", "");
            String v = d.substring(c + 1).trim().toLowerCase(Locale.US).replace("!important", "").trim();
            switch (p) {
                case "transform":
                    // «-webkit-transform» and «transform» say the same: the last one counts, they don't add up
                    k.tx = 0; k.txw = 0; k.ty = 0; k.sx = 1; k.sy = 1; k.rot = 0; k.skx = 0; k.sky = 0;
                    transform(k, v, H);
                    break;
                case "opacity": try { k.op = Float.parseFloat(v); } catch (Exception ignored) {} break;
                case "filter": {
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("blur\\(\\s*([-\\d.]+)(px|em|rem)?\\s*\\)").matcher(v);
                    if (m.find()) k.blur = len(Float.parseFloat(m.group(1)), m.group(2), H, false) ;
                    break;
                }
                case "letter-spacing": {
                    // the text gets wider / narrower: the whole logo is stretched along the line
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("([-\\d.]+)(px|em|rem)?").matcher(v);
                    if (m.find()) { float em = m.group(2) == null || m.group(2).equals("px") ? Float.parseFloat(m.group(1)) / (H * 0.8f) : Float.parseFloat(m.group(1)); ls = Math.max(0.15f, 1 + em * 0.55f); }
                    break;
                }
                case "animation-timing-function": k.ease = ease(v); k.steps = steps(v); break;
                default: break;
            }
        }
        k.sx *= ls;
    }

    /** a length in element heights (px are measured against the element the page showed, % against the element) */
    static float len(float v, String unit, float H, boolean pct) {
        if (unit == null || unit.isEmpty() || unit.equals("px")) return v / H;
        if (unit.equals("%")) return v / 100f;
        if (unit.equals("em") || unit.equals("rem")) return v * 0.8f;
        if (unit.equals("vh") || unit.equals("vw")) return v / 100f * 8f;
        return v / H;
    }

    static float ang(String s) {
        s = s.trim();
        try {
            if (s.endsWith("deg")) return Float.parseFloat(s.substring(0, s.length() - 3));
            if (s.endsWith("grad")) return Float.parseFloat(s.substring(0, s.length() - 4)) * 0.9f;
            if (s.endsWith("rad")) return (float) Math.toDegrees(Float.parseFloat(s.substring(0, s.length() - 3)));
            if (s.endsWith("turn")) return Float.parseFloat(s.substring(0, s.length() - 4)) * 360f;
            return Float.parseFloat(s);
        } catch (Exception e) { return 0; }
    }

    static float[] lens(String args, float H, boolean xAxisPercentOfWidth) {
        String[] p = args.split(",");
        float[] out = new float[p.length];
        for (int i = 0; i < p.length; i++) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("([-\\d.]+)\\s*(px|%|em|rem|vh|vw)?").matcher(p[i].trim());
            out[i] = m.find() ? len(Float.parseFloat(m.group(1)), m.group(2), H, true) : 0;
        }
        return out;
    }

    static float num(String s, float def) { try { return Float.parseFloat(s.trim()); } catch (Exception e) { return def; } }

    static void transform(Key k, String v, float H) {
        if (v.equals("none")) return;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("([a-z3]+)\\(([^)]*)\\)").matcher(v);
        while (m.find()) {
            String f = m.group(1), a = m.group(2);
            String[] p = a.split(",");
            switch (f) {
                case "translate": case "translate3d": { addX(k, p[0], H); if (p.length > 1) k.ty += lens(p[1], H, true)[0]; break; }
                case "translatex": addX(k, p[0], H); break;
                case "translatey": k.ty += lens(p[0], H, true)[0]; break;
                case "scale": { float x = num(p[0], 1), y = p.length > 1 ? num(p[1], 1) : x; k.sx *= x; k.sy *= y; break; }
                case "scale3d": { k.sx *= num(p[0], 1); if (p.length > 1) k.sy *= num(p[1], 1); break; }
                case "scalex": k.sx *= num(p[0], 1); break;
                case "scaley": k.sy *= num(p[0], 1); break;
                case "rotate": case "rotatez": k.rot += ang(p[0]); break;
                case "rotatex": k.sy *= (float) Math.cos(Math.toRadians(ang(p[0]))); break;    // a 3D turn drawn flat
                case "rotatey": k.sx *= (float) Math.cos(Math.toRadians(ang(p[0]))); break;
                case "rotate3d": {
                    if (p.length >= 4) {
                        float x = Math.abs(num(p[0], 0)), y = Math.abs(num(p[1], 0)), z = Math.abs(num(p[2], 0)), an = ang(p[3]);
                        if (z >= x && z >= y) k.rot += an * Math.signum(num(p[2], 1));
                        else if (x >= y) k.sy *= (float) Math.cos(Math.toRadians(an));
                        else k.sx *= (float) Math.cos(Math.toRadians(an));
                    }
                    break;
                }
                case "skew": { k.skx += ang(p[0]); if (p.length > 1) k.sky += ang(p[1]); break; }
                case "skewx": k.skx += ang(p[0]); break;
                case "skewy": k.sky += ang(p[0]); break;
                case "matrix": {
                    if (p.length >= 6) {
                        float A = num(p[0], 1), B = num(p[1], 0), C = num(p[2], 0), D = num(p[3], 1);
                        k.tx += num(p[4], 0) / H; k.ty += num(p[5], 0) / H;
                        float sx = (float) Math.hypot(A, B), r = (float) Math.toDegrees(Math.atan2(B, A));
                        float sy = sx == 0 ? 1 : (A * D - B * C) / sx;
                        k.sx *= sx; k.sy *= sy; k.rot += r;
                    }
                    break;
                }
                default: break;                         // perspective, translateZ: nothing to draw flat
            }
        }
    }

    /** a sideways move: % is of the element's width, other lengths of its height */
    static void addX(Key k, String arg, float H) {
        String s = arg.trim();
        if (s.endsWith("%")) k.txw += num(s.substring(0, s.length() - 1), 0) / 100f;
        else k.tx += lens(s, H, true)[0];
    }

    static float[] ease(String tf) {
        if (tf == null) return null;
        tf = tf.trim();
        switch (tf) {
            case "linear": return new float[]{0, 0, 1, 1};
            case "ease": return new float[]{0.25f, 0.1f, 0.25f, 1f};
            case "ease-in": return new float[]{0.42f, 0, 1, 1};
            case "ease-out": return new float[]{0, 0, 0.58f, 1};
            case "ease-in-out": return new float[]{0.42f, 0, 0.58f, 1};
            default:
                if (tf.startsWith("cubic-bezier(")) {
                    String[] p = tf.substring(13, tf.indexOf(')') < 0 ? tf.length() : tf.indexOf(')')).split(",");
                    if (p.length == 4) return new float[]{num(p[0], 0.25f), num(p[1], 0.1f), num(p[2], 0.25f), num(p[3], 1)};
                }
                return null;
        }
    }

    static int steps(String tf) {
        if (tf == null || !tf.trim().startsWith("steps(")) return 0;
        try { return Integer.parseInt(tf.trim().substring(6).split("[,)]")[0].trim()); } catch (Exception e) { return 0; }
    }

    /** CSS cubic-bezier easing: progress at x (0..1) */
    static float bezier(float[] e, float x) {
        if (e == null) return x;
        float lo = 0, hi = 1, t = x;
        for (int i = 0; i < 20; i++) {
            t = (lo + hi) / 2;
            float bx = 3 * (1 - t) * (1 - t) * t * e[0] + 3 * (1 - t) * t * t * e[2] + t * t * t;
            if (bx < x) lo = t; else hi = t;
        }
        return 3 * (1 - t) * (1 - t) * t * e[1] + 3 * (1 - t) * t * t * e[3] + t * t * t;
    }

    // ------------------------------------------------------------------ playing

    /** the state at the loop phase ph of the cover (cycle seconds long) */
    static Key at(Anim a, float ph, float cycle) {
        float T = Math.max(0.5f, cycle);
        float p;
        if (a.loop) {
            int n = Math.max(1, Math.round(T / a.dur));
            p = (ph * n) % 1f;                                  // whole rounds in the cover's loop: no jump
        } else {
            float d = Math.min(a.dur, T * 0.75f);              // plays once, then holds until the loop starts again
            p = Math.min(1f, ph * T / d);
        }
        Key[] ks = a.keys;
        int i = 0;
        while (i < ks.length - 2 && ks[i + 1].at <= p) i++;
        Key k0 = ks[i], k1 = ks[i + 1];
        float span = k1.at - k0.at;
        float x = span <= 0 ? 1 : (p - k0.at) / span;
        int st = k0.steps > 0 ? k0.steps : a.steps;
        if (st > 0) x = (float) Math.floor(x * st) / st;
        else x = bezier(k0.ease != null ? k0.ease : a.ease, Math.max(0, Math.min(1, x)));
        Key r = new Key();
        r.tx = k0.tx + (k1.tx - k0.tx) * x;
        r.txw = k0.txw + (k1.txw - k0.txw) * x;
        r.ty = k0.ty + (k1.ty - k0.ty) * x;
        r.sx = k0.sx + (k1.sx - k0.sx) * x;
        r.sy = k0.sy + (k1.sy - k0.sy) * x;
        r.rot = k0.rot + (k1.rot - k0.rot) * x;
        r.skx = k0.skx + (k1.skx - k0.skx) * x;
        r.sky = k0.sky + (k1.sky - k0.sky) * x;
        r.op = Math.max(0, Math.min(1, k0.op + (k1.op - k0.op) * x));
        r.blur = Math.max(0, k0.blur + (k1.blur - k0.blur) * x);
        return r;
    }

    /** blurred copies of a logo (made once per logo) */
    static final Map<Bitmap, Bitmap[]> blurs = new WeakHashMap<>();
    static final int[] LEVELS = {2, 4, 8, 16};

    static Bitmap blurred(Bitmap b, float radPx) {
        if (radPx < 1f) return b;
        Bitmap[] l;
        synchronized (blurs) {
            l = blurs.get(b);
            if (l == null) { l = new Bitmap[LEVELS.length]; blurs.put(b, l); }
        }
        int i = 0;
        while (i < LEVELS.length - 1 && LEVELS[i] * 1.4f < radPx) i++;
        if (l[i] == null) {
            int f = LEVELS[i];
            Bitmap small = Bitmap.createScaledBitmap(b, Math.max(1, b.getWidth() / f), Math.max(1, b.getHeight() / f), true);
            l[i] = Bitmap.createScaledBitmap(small, b.getWidth(), b.getHeight(), true);
        }
        return l[i];
    }

    /** The logo drawn into r with the animation's state at the cover's loop phase. */
    static void draw(Canvas c, Bitmap logo, String file, RectF r, float ph, float op) {
        draw(c, logo, get(file), r, ph, op, OwnAnims.cycleSec);
    }

    /** the same for an animation not saved yet (the catalog tiles), with its own loop length */
    static void draw(Canvas c, Bitmap logo, Anim a, RectF r, float ph, float op, float cycle) {
        Paint p = new Paint(2 | 1);
        if (a == null) {
            p.setAlpha(Math.round(255 * op));
            c.drawBitmap(logo, new Rect(0, 0, logo.getWidth(), logo.getHeight()), r, p);
            return;
        }
        Key k = at(a, ph, cycle);
        float h = r.height();
        float hw = r.width() / 2, hh = r.height() / 2;
        c.save();
        c.translate(r.centerX() + k.tx * h + k.txw * r.width(), r.centerY() + k.ty * h);
        if (k.rot != 0) c.rotate(k.rot);
        if (k.skx != 0 || k.sky != 0) c.skew((float) Math.tan(Math.toRadians(k.skx)), (float) Math.tan(Math.toRadians(k.sky)));
        c.scale(k.sx, k.sy);
        p.setAlpha(Math.round(255 * Math.max(0, Math.min(1, op * k.op))));
        float blurPx = k.blur * logo.getHeight();
        Bitmap b = blurred(logo, blurPx);
        c.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), new RectF(-hw, -hh, hw, hh), p);
        c.restore();
    }
}
