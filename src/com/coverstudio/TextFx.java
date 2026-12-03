package com.coverstudio;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/**
 * «Эффекты текста»: animations made for the text logo. The letters are found in the logo picture itself (columns
 * without paint between them), so every letter can move by itself — for any style and any own font.
 * An effect is called "tfx:&lt;id&gt;"; the ones the user took from the catalog are kept in «Мои».
 */
final class TextFx {
    private TextFx() {}

    // (the stub jar lacks some modes — taken by name, they exist on every Android)
    static final PorterDuff.Mode DST_IN = PorterDuff.Mode.valueOf("DST_IN"), SRC_ATOP = PorterDuff.Mode.valueOf("SRC_ATOP");

    static final String[] CATS = {"Буквы по одной", "Сборка и рассыпание", "Цвет", "Разрез и шторки", "Объём и контур", "Свечение", "Блики", "Взрывы"};
    static final String[][] IDS = {
            {"type", "wave", "drop", "pop"},
            {"scatter", "domino", "crumble", "jitter"},
            {"rainbow", "flow"},
            {"split", "blinds", "wipe", "pixels"},
            {"extrude", "reflect", "outline", "swing"},
            {"runlight", "rays", "trace", "ring", "stage"},
            {"sheen2", "stars", "flashl", "chrome", "flare"},
            {"explode", "shock", "glass", "firework", "dust", "blast"}};
    static final String[][] NAMES = {
            {"Печатная машинка", "Волна букв", "Буквы падают по одной", "Пружинки по очереди"},
            {"Сборка из разлёта", "Домино", "Рассыпание", "Дрожь букв"},
            {"Радуга по буквам", "Перелив цвета"},
            {"Разрез пополам", "Жалюзи", "Шторка", "Из пикселей"},
            {"Выдавливание 3D", "Отражение", "Контур рисуется", "Качели букв"},
            {"Бегущий огонёк", "Лучи из-за текста", "Световой контур", "Кольцо света", "Подсветка снизу"},
            {"Двойной блик", "Звёздочки-искорки", "Блик по буквам", "Хромовый отлив", "Вспышка объектива"},
            {"Взрыв букв", "Ударная волна", "Осколки стекла", "Салют", "Из облака пыли", "Вспышка взрыва"}};

    static String name(String id) {
        for (int i = 0; i < IDS.length; i++) for (int j = 0; j < IDS[i].length; j++) if (IDS[i][j].equals(id)) return NAMES[i][j];
        return id;
    }

    static String cat(String id) {
        for (int i = 0; i < IDS.length; i++) for (String s : IDS[i]) if (s.equals(id)) return CATS[i];
        return "";
    }

    /** the effect's own colour (the colour circles change it) */
    static int defAccent(String id) {
        switch (id) {
            case "rays": return 0xFFFFD27A;
            case "flare": case "blast": return 0xFFFFE0A0;
            case "explode": return 0xFFFF9A3C;
            case "firework": return 0xFFFFC94A;
            case "dust": return 0xFFC8BEC8;
            case "stars": case "sheen2": case "flashl": case "chrome": case "shock": case "type": case "wipe": case "flow": return 0xFFFFFFFF;
            case "extrude": return EXTRUDE_OWN;
            default: return 0xFF2EE6FF;
        }
    }

    /** «Выдавливание 3D» with no colour chosen: the sides are the letters themselves, darkened */
    static final int EXTRUDE_OWN = 0xFF000001;

    // ------------------------------------------------------------------ «Мои»

    static SharedPreferences prefs;

    /** ids with the time they were taken, in the order taken (new at the bottom) */
    static List<String[]> mine() {
        List<String[]> l = new ArrayList<>();
        if (prefs == null) return l;
        for (String s : prefs.getString("tfx_mine", "").split(",")) {
            int k = s.indexOf('@');
            if (k > 0) l.add(new String[]{s.substring(0, k), s.substring(k + 1)});
        }
        return l;
    }

    static boolean isMine(String id) {
        for (String[] s : mine()) if (s[0].equals(id)) return true;
        return false;
    }

    static void addMine(String id) {
        if (prefs == null || isMine(id)) return;
        String v = prefs.getString("tfx_mine", "");
        prefs.edit().putString("tfx_mine", (v.isEmpty() ? "" : v + ",") + id + "@" + System.currentTimeMillis()).apply();
    }

    static void removeMine(String id) {
        if (prefs == null) return;
        StringBuilder b = new StringBuilder();
        for (String[] s : mine()) if (!s[0].equals(id)) b.append(b.length() == 0 ? "" : ",").append(s[0]).append('@').append(s[1]);
        prefs.edit().putString("tfx_mine", b.toString()).apply();
    }

    // ------------------------------------------------------------------ what is found in the picture once

    static final class Ex {
        int[] x0, x1;              // letters: columns from x0 to x1 (logo pixels)
        Bitmap edge;               // the outline around the letters (white, alpha)
        Bitmap edgeGlow;           // the outline, blurred, with room around (pad)
        float pad;
        Bitmap[] pix;              // smaller and smaller copies for «Из пикселей»
        float[][] shards;          // «Осколки стекла»: polygons in 0..1
    }

    static final Map<Bitmap, Ex> cache = new WeakHashMap<>();

    static Ex ex(LogoFx.Prep p) {
        synchronized (cache) {
            Ex e = cache.get(p.logo);
            if (e != null) return e;
            e = new Ex();
            letters(p, e);
            cache.put(p.logo, e);
            return e;
        }
    }

    /** letters = runs of columns with paint; tiny gaps don't split, tiny pieces join a neighbour */
    static void letters(LogoFx.Prep p, Ex e) {
        int w = p.w, h = p.h;
        boolean[] on = new boolean[w];
        for (int x = 0; x < w; x++)
            for (int y = 0; y < h; y++) if ((p.px[y * w + x] >>> 24) > 48) { on[x] = true; break; }
        List<int[]> s = new ArrayList<>();
        int gapMin = Math.max(1, Math.round(h * 0.012f));
        for (int x = 0; x < w; ) {
            if (!on[x]) { x++; continue; }
            int a = x;
            while (x < w && on[x]) x++;
            if (!s.isEmpty() && a - s.get(s.size() - 1)[1] < gapMin) s.get(s.size() - 1)[1] = x;
            else s.add(new int[]{a, x});
        }
        // letters that touch (thick outlines, glow): a wide piece is cut where the least paint is in a column
        int[] cov = new int[w];
        for (int x = 0; x < w; x++) {
            int k = 0;
            for (int y = 0; y < h; y++) if ((p.px[y * w + x] >>> 24) > 48) k++;
            cov[x] = k;
        }
        List<int[]> cut = new ArrayList<>();
        for (int[] g : s) split(g[0], g[1], cov, h, cut);
        s = cut;
        // dots and specks join the nearer neighbour
        for (int i = 0; i < s.size() && s.size() > 1; ) {
            int[] g = s.get(i);
            if (g[1] - g[0] < h * 0.06f) {
                int j = i == 0 ? 1 : i == s.size() - 1 ? i - 1 : (g[0] - s.get(i - 1)[1] <= s.get(i + 1)[0] - g[1] ? i - 1 : i + 1);
                int[] n = s.get(j);
                n[0] = Math.min(n[0], g[0]);
                n[1] = Math.max(n[1], g[1]);
                s.remove(i);
                continue;
            }
            i++;
        }
        // not too many pieces (a picture logo can have lots): the nearest join
        while (s.size() > 28) {
            int best = 0, bg = Integer.MAX_VALUE;
            for (int i = 0; i + 1 < s.size(); i++) { int gp = s.get(i + 1)[0] - s.get(i)[1]; if (gp < bg) { bg = gp; best = i; } }
            s.get(best)[1] = s.get(best + 1)[1];
            s.remove(best + 1);
        }
        if (s.isEmpty()) s.add(new int[]{0, w});
        int n = s.size();
        e.x0 = new int[n];
        e.x1 = new int[n];
        // the borders go to the middle of the gaps, so soft edges of the letters stay with them
        for (int i = 0; i < n; i++) {
            e.x0[i] = i == 0 ? 0 : (s.get(i - 1)[1] + s.get(i)[0]) / 2;
            e.x1[i] = i == n - 1 ? w : (s.get(i)[1] + s.get(i + 1)[0]) / 2;
            if (e.x1[i] <= e.x0[i]) e.x1[i] = Math.min(w, e.x0[i] + 1);
        }
    }

    /** a piece wider than a letter is cut at the thinnest column (a narrow joint between two letters) */
    static void split(int a, int b, int[] cov, int h, List<int[]> out) {
        int wid = b - a, min = Math.max(2, Math.round(h * 0.3f));
        if (wid < h * 0.8f) { out.add(new int[]{a, b}); return; }
        int max = 0;
        for (int x = a; x < b; x++) max = Math.max(max, cov[x]);
        int best = -1, bv = Integer.MAX_VALUE;
        for (int x = a + min; x < b - min; x++) {
            // the joint: little paint, less than around it
            if (cov[x] < bv) { bv = cov[x]; best = x; }
        }
        if (best < 0 || bv > max * 0.42f) { out.add(new int[]{a, b}); return; }
        // the middle of a run of equally thin columns
        int l = best, r = best;
        while (l - 1 > a + min && cov[l - 1] <= bv + 1) l--;
        while (r + 1 < b - min && cov[r + 1] <= bv + 1) r++;
        int m = (l + r) / 2;
        split(a, m, cov, h, out);
        split(m, b, cov, h, out);
    }

    static void edges(LogoFx.Prep p, Ex e) {
        if (e.edge != null) return;
        int w = p.w, h = p.h, rad = Math.max(1, Math.round(h / 36f));
        int[] a = new int[w * h], t = new int[w * h];
        for (int i = 0; i < a.length; i++) a[i] = p.px[i] >>> 24;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int m = 0;
                for (int k = Math.max(0, x - rad); k <= Math.min(w - 1, x + rad); k++) m = Math.max(m, a[y * w + k]);
                t[y * w + x] = m;
            }
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int m = 0;
                for (int k = Math.max(0, y - rad); k <= Math.min(h - 1, y + rad); k++) m = Math.max(m, t[k * w + x]);
                int v = Math.max(0, Math.min(255, m - (a[y * w + x] * 7) / 10));
                out[y * w + x] = (v << 24) | 0xFFFFFF;
            }
        e.edge = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        e.edge.setPixels(out, 0, w, 0, 0, w, h);
        float r = Math.max(2, h * 0.05f);
        e.pad = r * 3;
        e.edgeGlow = Bitmap.createBitmap(w + (int) (e.pad * 2), h + (int) (e.pad * 2), Bitmap.Config.ARGB_8888);
        Paint gp = new Paint(1);
        gp.setMaskFilter(new BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL));
        Canvas gc = new Canvas(e.edgeGlow);
        Bitmap al = e.edge.extractAlpha();
        gc.drawBitmap(al, e.pad, e.pad, gp);
        gc.drawBitmap(al, e.pad, e.pad, gp);
    }

    static void pixels(LogoFx.Prep p, Ex e) {
        if (e.pix != null) return;
        int[] div = {5, 8, 12, 18, 28, 44};
        e.pix = new Bitmap[div.length];
        for (int i = 0; i < div.length; i++) {
            int b = Math.max(1, p.h / div[i]);
            e.pix[i] = Bitmap.createScaledBitmap(p.logo, Math.max(1, p.w / b), Math.max(1, p.h / b), true);
        }
    }

    static void shards(Ex e) {
        if (e.shards != null) return;
        Random rnd = new Random(5);
        int n = 7;
        float[] t = new float[n];
        for (int i = 0; i < n; i++) t[i] = (i + 0.2f + rnd.nextFloat() * 0.6f) * 4f / n;
        float cx = 0.56f, cy = 0.46f;
        e.shards = new float[n][];
        for (int i = 0; i < n; i++) {
            float a = t[i], b = i + 1 < n ? t[i + 1] : t[0] + 4;
            List<Float> pts = new ArrayList<>();
            pts.add(cx); pts.add(cy);
            float[] q = border(a); pts.add(q[0]); pts.add(q[1]);
            for (int c = (int) Math.floor(a) + 1; c < b; c++) { float[] k = border(c); pts.add(k[0]); pts.add(k[1]); }
            q = border(b); pts.add(q[0]); pts.add(q[1]);
            float[] f = new float[pts.size()];
            for (int k = 0; k < f.length; k++) f[k] = pts.get(k);
            e.shards[i] = f;
        }
    }

    /** a point on the border of the 0..1 square: 0 top-left, 1 top-right, 2 bottom-right, 3 bottom-left */
    static float[] border(float t) {
        t = ((t % 4) + 4) % 4;
        int s = (int) t;
        float f = t - s;
        switch (s) {
            case 0: return new float[]{f, 0};
            case 1: return new float[]{1, f};
            case 2: return new float[]{1 - f, 1};
            default: return new float[]{0, 1 - f};
        }
    }

    // ------------------------------------------------------------------ helpers

    static float cl(float x) { return x < 0 ? 0 : x > 1 ? 1 : x; }

    static float in(float ph, float a, float b) { return cl((ph - a) / (b - a)); }

    /** entrance effects fade away at the very end of the loop and come in again */
    static float endFade(float ph) { return 1 - in(ph, 0.92f, 1f); }

    /** letter i of n gets its turn inside [a, b]; each letter takes «each» of the loop */
    static float stag(float ph, int i, int n, float a, float b, float each) {
        float s = a + (b - a - each) * (n > 1 ? i / (float) (n - 1) : 0);
        return cl((ph - s) / each);
    }

    static float eOut(float x) { x = cl(x); return 1 - (1 - x) * (1 - x) * (1 - x); }

    static float eBack(float x) { x = cl(x); float s = 1.9f; x -= 1; return x * x * ((s + 1) * x + s) + 1; }

    static float eBounce(float x) {
        x = cl(x);
        if (x < 1 / 2.75f) return 7.5625f * x * x;
        if (x < 2 / 2.75f) { x -= 1.5f / 2.75f; return 7.5625f * x * x + 0.75f; }
        if (x < 2.5 / 2.75) { x -= 2.25f / 2.75f; return 7.5625f * x * x + 0.9375f; }
        x -= 2.625f / 2.75f;
        return 7.5625f * x * x + 0.984375f;
    }

    static float bump(float x) { return x <= 0 || x >= 1 ? 0 : (float) Math.sin(Math.PI * x); }

    static float hash(int a, int b) {
        int h = a * 73856093 ^ b * 19349663;
        h ^= h >>> 13; h *= 0x5bd1e995; h ^= h >>> 15;
        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    static Paint alpha(float a) {
        Paint p = new Paint(2 | 1);
        p.setAlpha(Math.round(255 * cl(a)));
        return p;
    }

    /** the letters' light parts take the colour, the dark outline stays dark */
    static ColorMatrixColorFilter tint(int col, float bright) {
        float r = ((col >> 16) & 255) / 255f * bright, g = ((col >> 8) & 255) / 255f * bright, b = (col & 255) / 255f * bright;
        return new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                .3f * r, .59f * r, .11f * r, 0, 0,
                .3f * g, .59f * g, .11f * g, 0, 0,
                .3f * b, .59f * b, .11f * b, 0, 0,
                0, 0, 0, 1, 0}));
    }

    static int hsv(float hue, float s, float v) {
        return android.graphics.Color.HSVToColor(new float[]{((hue % 1 + 1) % 1) * 360f, s, v});
    }

    static int withA(int col, float a) { return (Math.round(255 * cl(a)) << 24) | (col & 0xFFFFFF); }

    /** one letter, moved (dx, dy in pixels), turned and scaled around a point of the letter (px, py 0..1) */
    static void letter(Canvas c, Bitmap src, Ex e, int i, RectF r, float k, float dx, float dy, float rot, float sx, float sy, float pvx, float pvy, Paint pt) {
        float L = r.left + e.x0[i] * k, R = r.left + e.x1[i] * k;
        float ax = L + (R - L) * pvx, ay = r.top + r.height() * pvy;
        c.save();
        c.translate(dx, dy);
        if (rot != 0) c.rotate(rot, ax, ay);
        if (sx != 1 || sy != 1) c.scale(sx, sy, ax, ay);
        int sh = src.getHeight(), sw = src.getWidth();
        float fx = sw / (float) Math.max(1, (int) (r.width() / k));
        c.drawBitmap(src, new Rect(Math.round(e.x0[i] * fx), 0, Math.round(e.x1[i] * fx), sh), new RectF(L, r.top, R, r.bottom), pt);
        c.restore();
    }

    static RectF letterBox(Ex e, int i, RectF r, float k) { return new RectF(r.left + e.x0[i] * k, r.top, r.left + e.x1[i] * k, r.bottom); }

    static void img(Canvas c, Bitmap b, RectF r, Paint p) { c.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), r, p); }

    static void star(Canvas c, float x, float y, float s, Paint p) {
        Path pa = new Path();
        pa.moveTo(x, y - s);
        pa.lineTo(x + s * .2f, y - s * .2f);
        pa.lineTo(x + s, y);
        pa.lineTo(x + s * .2f, y + s * .2f);
        pa.lineTo(x, y + s);
        pa.lineTo(x - s * .2f, y + s * .2f);
        pa.lineTo(x - s, y);
        pa.lineTo(x - s * .2f, y - s * .2f);
        pa.close();
        c.drawPath(pa, p);
    }

    // ------------------------------------------------------------------ drawing

    static void draw(Canvas c, LogoFx.Prep p, String id, int acc, RectF r, float ph, float op) {
        Ex e = ex(p);
        int n = e.x0.length;
        float k = r.width() / p.w, H = r.height(), W = r.width();
        Bitmap lg = p.logo;
        switch (id) {
            // -------------------------------------------------- letters one by one
            case "type": {
                float q = in(ph, 0.02f, 0.62f), a = op * endFade(ph);
                int shown = Math.min(n, (int) Math.floor(q * n + 0.0001f));
                for (int i = 0; i < shown; i++) letter(c, lg, e, i, r, k, 0, 0, 0, 1, 1, .5f, .5f, alpha(a));
                boolean blink = ((int) (ph * 10)) % 2 == 0 || q < 1;
                if (blink) {
                    float x = shown == 0 ? r.left + e.x0[0] * k : r.left + e.x1[shown - 1] * k;
                    Paint cp = new Paint(1);
                    cp.setColor(withA(acc, a));
                    c.drawRect(x + H * 0.03f, r.top + H * 0.12f, x + H * 0.09f, r.bottom - H * 0.12f, cp);
                }
                return;
            }
            case "wave": {
                for (int i = 0; i < n; i++) {
                    float s = (float) Math.sin(2 * Math.PI * ph * 2 - i * 0.75f);
                    float dy = -H * 0.2f * Math.max(0, s);
                    letter(c, lg, e, i, r, k, 0, dy, 0, 1, 1 + 0.06f * Math.max(0, s), .5f, 1f, alpha(op));
                }
                return;
            }
            case "drop": {
                float a = op * endFade(ph);
                for (int i = 0; i < n; i++) {
                    float q = stag(ph, i, n, 0.02f, 0.66f, 0.26f);
                    if (q <= 0) continue;
                    float dy = -(1 - eBounce(q)) * (r.bottom + H * 0.3f - r.top + H);
                    letter(c, lg, e, i, r, k, 0, dy * 0.6f, 0, 1, 1, .5f, .5f, alpha(a * cl(q * 4)));
                }
                return;
            }
            case "pop": {
                float a = op * endFade(ph);
                for (int i = 0; i < n; i++) {
                    float q = stag(ph, i, n, 0.02f, 0.62f, 0.22f);
                    if (q <= 0) continue;
                    float s = eBack(q);
                    letter(c, lg, e, i, r, k, 0, 0, 0, s, s, .5f, .6f, alpha(a * cl(q * 3)));
                }
                return;
            }
            // -------------------------------------------------- assembling and falling apart
            case "scatter": {
                float a = op * endFade(ph);
                for (int i = 0; i < n; i++) {
                    float q = eOut(stag(ph, i, n, 0.02f, 0.62f, 0.42f)), u = 1 - q;
                    float dx = (hash(i, 1) - .5f) * W * 0.9f * u, dy = (hash(i, 2) - .5f) * H * 2.2f * u, rot = (hash(i, 3) - .5f) * 300 * u;
                    letter(c, lg, e, i, r, k, dx, dy, rot, 1, 1, .5f, .5f, alpha(a * cl(q * 2.5f)));
                }
                return;
            }
            case "domino": {
                float a = op * endFade(ph);
                for (int i = 0; i < n; i++) {
                    float q = stag(ph, i, n, 0.02f, 0.62f, 0.2f);
                    float rot = -90 * (1 - eBack(q));
                    if (q <= 0) continue;
                    letter(c, lg, e, i, r, k, 0, 0, rot, 1, 1, 0f, 1f, alpha(a * cl(q * 3)));
                }
                return;
            }
            case "crumble": {
                float back = in(ph, 0.8f, 0.98f);
                for (int i = 0; i < n; i++) {
                    float q = stag(ph, i, n, 0.3f, 0.78f, 0.24f);
                    float f = q * q;
                    float dy = f * H * 1.6f, rot = (hash(i, 7) - .5f) * 120 * f, dx = (hash(i, 8) - .5f) * H * 0.5f * f;
                    float a = q < 1 ? 1 - cl((q - 0.5f) * 2) : back;
                    if (q >= 1) { dy = 0; rot = 0; dx = 0; }
                    letter(c, lg, e, i, r, k, dx, dy, rot, 1, 1, .5f, .5f, alpha(op * a));
                }
                return;
            }
            case "jitter": {
                int t = (int) (ph * 28);
                for (int i = 0; i < n; i++) {
                    float dx = (hash(i, t) - .5f) * H * 0.07f, dy = (hash(i + 31, t) - .5f) * H * 0.09f, rot = (hash(i + 57, t) - .5f) * 9;
                    letter(c, lg, e, i, r, k, dx, dy, rot, 1, 1, .5f, .5f, alpha(op));
                }
                return;
            }
            // -------------------------------------------------- colour
            case "rainbow": {
                for (int i = 0; i < n; i++) {
                    Paint pt = alpha(op);
                    pt.setColorFilter(tint(hsv(i / (float) Math.max(1, n) - ph, 0.85f, 1f), 1.45f));
                    letter(c, lg, e, i, r, k, 0, 0, 0, 1, 1, .5f, .5f, pt);
                }
                return;
            }
            case "flow": {
                img(c, lg, r, alpha(op));
                int sc = c.saveLayer(r.left - 2, r.top - 2, r.right + 2, r.bottom + 2, null);
                Paint tp = alpha(op);
                tp.setColorFilter(tint(acc, 1.5f));
                img(c, lg, r, tp);
                float pos = r.left - W * 0.6f + (W * 2.2f) * ph;
                Paint m = new Paint(1);
                m.setShader(new LinearGradient(pos - W * 0.35f, 0, pos + W * 0.35f, 0, new int[]{0, 0xFF000000, 0}, null, Shader.TileMode.CLAMP));
                m.setXfermode(new PorterDuffXfermode(DST_IN));
                c.drawRect(r.left - 2, r.top - 2, r.right + 2, r.bottom + 2, m);
                c.restoreToCount(sc);
                return;
            }
            // -------------------------------------------------- cuts and blinds
            case "split": {
                float q = eOut(in(ph, 0.02f, 0.45f)), a = op * endFade(ph) * cl(q * 2);
                float d = (1 - q) * (W * 0.8f);
                c.save();
                c.clipRect(r.left - W, r.top - H, r.right + W, r.centerY());
                img(c, lg, LogoFx.off(r, -d, 0), alpha(a));
                c.restore();
                c.save();
                c.clipRect(r.left - W, r.centerY(), r.right + W, r.bottom + H);
                img(c, lg, LogoFx.off(r, d, 0), alpha(a));
                c.restore();
                return;
            }
            case "blinds": {
                int bands = 8;
                float a = op * endFade(ph), bh = H / bands;
                for (int b = 0; b < bands; b++) {
                    float q = eOut(stag(ph, b, bands, 0.02f, 0.55f, 0.3f));
                    if (q <= 0) continue;
                    float top = r.top + b * bh;
                    c.save();
                    c.clipRect(r.left - 4, top, r.right + 4, top + bh * q + 0.5f);
                    img(c, lg, r, alpha(a));
                    c.restore();
                }
                return;
            }
            case "wipe": {
                float q = eOut(in(ph, 0.02f, 0.5f)), a = op * endFade(ph);
                float x = r.left - 2 + (W + 4) * q;
                c.save();
                c.clipRect(r.left - 4, r.top - 4, x, r.bottom + 4);
                img(c, lg, r, alpha(a));
                c.restore();
                if (q > 0 && q < 1) {
                    Paint lp = new Paint(1);
                    lp.setColor(withA(acc, a * 0.9f));
                    c.drawRect(x - H * 0.025f, r.top - H * 0.08f, x + H * 0.025f, r.bottom + H * 0.08f, lp);
                }
                return;
            }
            case "pixels": {
                pixels(p, e);
                float q = in(ph, 0.02f, 0.5f), a = op * endFade(ph);
                if (q >= 1) { img(c, lg, r, alpha(a)); return; }
                int lvl = Math.min(e.pix.length - 1, (int) (q * e.pix.length));
                Paint pp = alpha(a * cl(0.4f + q * 1.5f));
                pp.setFilterBitmap(false);
                img(c, e.pix[lvl], r, pp);
                return;
            }
            // -------------------------------------------------- depth and outline
            case "extrude": {
                float d = H * 0.14f * (0.5f - 0.5f * (float) Math.cos(2 * Math.PI * ph));
                int steps = 12;
                Paint sp = alpha(op);
                if (acc == EXTRUDE_OWN) {
                    ColorMatrix dm = new ColorMatrix();
                    dm.setScale(0.38f, 0.38f, 0.38f, 1);
                    sp.setColorFilter(new ColorMatrixColorFilter(dm));
                } else sp.setColorFilter(new PorterDuffColorFilter(LogoFx.dark(acc, 0.35f), PorterDuff.Mode.SRC_IN));
                for (int s = steps; s >= 1; s--) {
                    float o = d * s / steps;
                    img(c, lg, LogoFx.off(r, o * 0.8f, o), sp);
                }
                img(c, lg, LogoFx.off(r, -d * 0.15f, -d * 0.15f), alpha(op));
                return;
            }
            case "reflect": {
                float lift = H * 0.12f;
                RectF top = LogoFx.off(r, 0, -lift);
                RectF rf = new RectF(top.left, top.bottom + H * 0.02f, top.right, top.bottom + H * 0.02f + H);
                int sc = c.saveLayer(rf.left - 2, rf.top, rf.right + 2, rf.bottom, null);
                c.save();
                c.scale(1, -1, rf.centerX(), rf.centerY());
                float sway = (float) Math.sin(2 * Math.PI * ph) * H * 0.02f;
                img(c, lg, LogoFx.off(rf, sway, 0), alpha(op * (0.38f + 0.08f * (float) Math.sin(2 * Math.PI * ph * 2))));
                c.restore();
                Paint m = new Paint(1);
                m.setShader(new LinearGradient(0, rf.top, 0, rf.top + H * 0.75f, 0xFF000000, 0, Shader.TileMode.CLAMP));
                m.setXfermode(new PorterDuffXfermode(DST_IN));
                c.drawRect(rf, m);
                c.restoreToCount(sc);
                img(c, lg, top, alpha(op));
                return;
            }
            case "outline": {
                edges(p, e);
                float q = in(ph, 0.02f, 0.45f), f = in(ph, 0.45f, 0.62f), a = op * endFade(ph);
                Paint ep = alpha(a);
                ep.setColorFilter(new PorterDuffColorFilter(acc | 0xFF000000, PorterDuff.Mode.SRC_IN));
                c.save();
                c.clipRect(r.left - 4, r.top - 4, r.left + (W + 8) * q, r.bottom + 4);
                img(c, e.edge, r, ep);
                c.restore();
                if (f > 0) img(c, lg, r, alpha(a * f));
                return;
            }
            case "swing": {
                for (int i = 0; i < n; i++) {
                    float rot = 8f * (float) Math.sin(2 * Math.PI * ph + (i % 2 == 0 ? 0 : Math.PI));
                    letter(c, lg, e, i, r, k, 0, 0, rot, 1, 1, .5f, 0.05f, alpha(op));
                }
                return;
            }
            // -------------------------------------------------- glow
            case "runlight": {
                float pos = ph * (n + 1.5f) - 0.75f;
                Paint dim = alpha(op);
                ColorMatrix dm = new ColorMatrix();
                dm.setScale(0.45f, 0.45f, 0.45f, 1);
                dim.setColorFilter(new ColorMatrixColorFilter(dm));
                for (int i = 0; i < n; i++) {
                    float hot = cl(1 - Math.abs(i - pos) / 1.3f);
                    if (hot > 0.02f) {
                        c.save();
                        RectF b = letterBox(e, i, r, k);
                        c.clipRect(b.left - H * 0.35f, r.top - H, b.right + H * 0.35f, r.bottom + H);
                        LogoFx.glow(c, p, r, acc, op * hot, 1.04f);
                        c.restore();
                    }
                    letter(c, lg, e, i, r, k, 0, 0, 0, 1, 1, .5f, .5f, dim);
                    if (hot > 0.02f) {
                        Paint hp = alpha(op * hot);
                        hp.setColorFilter(tint(LogoFx.light(acc, 0.55f), 1.5f));
                        letter(c, lg, e, i, r, k, 0, 0, 0, 1, 1, .5f, .5f, hp);
                    }
                }
                return;
            }
            case "rays": {
                float cx = r.centerX(), cy = r.centerY(), len = Math.max(W, H) * 0.95f;
                float pulse = 0.75f + 0.25f * (float) Math.sin(2 * Math.PI * ph * 2);
                Paint rp = new Paint(1);
                rp.setShader(new RadialGradient(cx, cy, len, new int[]{withA(acc, 0.55f * op * pulse), withA(acc, 0)}, null, Shader.TileMode.CLAMP));
                Path pa = new Path();
                int rays = 14;
                double base = ph * Math.PI * 2 / rays * 2;
                for (int i = 0; i < rays; i++) {
                    double an = base + i * 2 * Math.PI / rays;
                    pa.moveTo(cx, cy);
                    pa.lineTo(cx + len * (float) Math.cos(an - 0.07), cy + len * 0.62f * (float) Math.sin(an - 0.07));
                    pa.lineTo(cx + len * (float) Math.cos(an + 0.07), cy + len * 0.62f * (float) Math.sin(an + 0.07));
                    pa.close();
                }
                c.drawPath(pa, rp);
                LogoFx.glow(c, p, r, acc, op * 0.45f * pulse, 1.02f);
                img(c, lg, r, alpha(op));
                return;
            }
            case "trace": {
                edges(p, e);
                img(c, lg, r, alpha(op));
                float pos = r.left - W * 0.3f + (W * 1.6f) * ph, win = W * 0.32f;
                RectF gr = new RectF(r.left - e.pad * k, r.top - e.pad * k, r.right + e.pad * k, r.bottom + e.pad * k);
                int sc = c.saveLayer(gr.left, gr.top, gr.right, gr.bottom, null);
                Paint gp = alpha(op);
                gp.setColorFilter(new PorterDuffColorFilter(acc | 0xFF000000, PorterDuff.Mode.SRC_IN));
                img(c, e.edgeGlow, gr, gp);
                Paint ep = alpha(op);
                ep.setColorFilter(new PorterDuffColorFilter(LogoFx.light(acc, 0.6f), PorterDuff.Mode.SRC_IN));
                img(c, e.edge, r, ep);
                Paint m = new Paint(1);
                m.setShader(new LinearGradient(pos - win, 0, pos + win, 0, new int[]{0, 0xFF000000, 0}, null, Shader.TileMode.CLAMP));
                m.setXfermode(new PorterDuffXfermode(DST_IN));
                c.drawRect(gr, m);
                c.restoreToCount(sc);
                return;
            }
            case "ring": {
                Paint rp = new Paint(1);
                rp.setStyle(Paint.Style.STROKE);
                for (int j = 0; j < 2; j++) {
                    float q = (ph + j * 0.5f) % 1f;
                    float s = 0.35f + q * 1.1f, a = op * (1 - q) * cl(q * 6);
                    rp.setStrokeWidth(H * (0.09f * (1 - q) + 0.02f));
                    rp.setColor(withA(acc, a));
                    rp.setMaskFilter(new BlurMaskFilter(H * 0.05f, BlurMaskFilter.Blur.NORMAL));
                    c.drawOval(new RectF(r.centerX() - W * 0.55f * s, r.centerY() - H * 0.9f * s, r.centerX() + W * 0.55f * s, r.centerY() + H * 0.9f * s), rp);
                }
                img(c, lg, r, alpha(op));
                return;
            }
            case "stage": {
                float pulse = 0.7f + 0.3f * (float) Math.sin(2 * Math.PI * ph);
                Paint sp = new Paint(1);
                float cx = r.centerX(), cy = r.bottom + H * 0.2f;
                sp.setShader(new RadialGradient(cx, cy, W * 0.55f, new int[]{withA(acc, 0.85f * op * pulse), withA(acc, 0.25f * op * pulse), withA(acc, 0)}, new float[]{0, 0.5f, 1}, Shader.TileMode.CLAMP));
                c.save();
                c.scale(1, 0.45f, cx, cy);
                c.drawCircle(cx, cy, W * 0.55f, sp);
                c.restore();
                img(c, lg, r, alpha(op));
                // the light falls on the letters from below
                int sc = c.saveLayer(r.left - 2, r.top - 2, r.right + 2, r.bottom + 2, null);
                Paint tp = alpha(op * 0.75f * pulse);
                tp.setColorFilter(tint(acc, 1.6f));
                img(c, lg, r, tp);
                Paint m = new Paint(1);
                m.setShader(new LinearGradient(0, r.bottom, 0, r.top + H * 0.35f, 0xFF000000, 0, Shader.TileMode.CLAMP));
                m.setXfermode(new PorterDuffXfermode(DST_IN));
                c.drawRect(r.left - 2, r.top - 2, r.right + 2, r.bottom + 2, m);
                c.restoreToCount(sc);
                return;
            }
            // -------------------------------------------------- shine
            case "sheen2": {
                img(c, lg, r, alpha(op));
                float q = in(ph, 0.05f, 0.55f);
                if (q <= 0 || q >= 1) return;
                int sc = c.saveLayer(r.left - 2, r.top - 2, r.right + 2, r.bottom + 2, null);
                img(c, lg, r, alpha(1));
                Paint bp = new Paint(1);
                bp.setXfermode(new PorterDuffXfermode(SRC_ATOP));
                float x = r.left - W * 0.3f + (W * 1.6f) * q, sl = H * 0.5f;
                bp.setColor(withA(acc, 0.85f * op));
                Path a1 = new Path();
                a1.moveTo(x, r.top - 2); a1.lineTo(x + H * 0.32f, r.top - 2); a1.lineTo(x + H * 0.32f - sl, r.bottom + 2); a1.lineTo(x - sl, r.bottom + 2); a1.close();
                c.drawPath(a1, bp);
                bp.setColor(withA(acc, 0.65f * op));
                float x2 = x + H * 0.55f;
                Path a2 = new Path();
                a2.moveTo(x2, r.top - 2); a2.lineTo(x2 + H * 0.1f, r.top - 2); a2.lineTo(x2 + H * 0.1f - sl, r.bottom + 2); a2.lineTo(x2 - sl, r.bottom + 2); a2.close();
                c.drawPath(a2, bp);
                // the plain logo shows through the dark parts again: only light paint shines
                c.restoreToCount(sc);
                return;
            }
            case "stars": {
                img(c, lg, r, alpha(op));
                Paint sp = new Paint(1);
                Paint gp = new Paint(1);
                gp.setMaskFilter(new BlurMaskFilter(H * 0.06f, BlurMaskFilter.Blur.NORMAL));
                int cnt = Math.min(7, p.pts.length / 2);
                for (int j = 0; j < cnt; j++) {
                    float t = (ph * 2 + j * 0.37f) % 1f, s = bump(t / 0.45f);
                    if (s <= 0) continue;
                    float x = r.left + p.pts[j * 2] * W, y = r.top + p.pts[j * 2 + 1] * H, size = H * (0.16f + 0.12f * hash(j, 3)) * s;
                    gp.setColor(withA(acc, 0.6f * op * s));
                    c.drawCircle(x, y, size * 0.55f, gp);
                    sp.setColor(withA(LogoFx.light(acc, 0.5f), op * s));
                    star(c, x, y, size, sp);
                }
                return;
            }
            case "flashl": {
                img(c, lg, r, alpha(op));
                for (int i = 0; i < n; i++) {
                    float f = bump((ph * 1.25f - i / (float) Math.max(1, n) * 0.8f) / 0.22f);
                    if (f <= 0) continue;
                    RectF b = letterBox(e, i, r, k);
                    int sc = c.saveLayer(b.left - 1, b.top - 2, b.right + 1, b.bottom + 2, null);
                    letter(c, lg, e, i, r, k, 0, 0, 0, 1, 1, .5f, .5f, alpha(1));
                    Paint wp = new Paint(1);
                    wp.setXfermode(new PorterDuffXfermode(SRC_ATOP));
                    wp.setColor(withA(acc, 0.85f * op * f));
                    c.drawRect(b.left - 1, b.top - 2, b.right + 1, b.bottom + 2, wp);
                    c.restoreToCount(sc);
                }
                return;
            }
            case "chrome": {
                img(c, lg, r, alpha(op));
                float y = r.top - H * 0.3f + (H * 1.6f) * (0.5f - 0.5f * (float) Math.cos(2 * Math.PI * ph));
                int sc = c.saveLayer(r.left - 2, r.top - 2, r.right + 2, r.bottom + 2, null);
                img(c, lg, r, alpha(1));
                Paint bp = new Paint(1);
                bp.setShader(new LinearGradient(0, y - H * 0.14f, 0, y + H * 0.14f, new int[]{0, withA(acc, 0.9f * op), 0}, null, Shader.TileMode.CLAMP));
                bp.setXfermode(new PorterDuffXfermode(SRC_ATOP));
                c.drawRect(r.left - 2, r.top - 2, r.right + 2, r.bottom + 2, bp);
                c.restoreToCount(sc);
                return;
            }
            case "flare": {
                img(c, lg, r, alpha(op));
                float q = in(ph, 0.05f, 0.6f);
                if (q <= 0 || q >= 1) return;
                float a = op * bump(q);
                float x = r.left - W * 0.1f + W * 1.2f * q, y = r.top + H * 0.3f;
                Paint lp = new Paint(1);
                lp.setShader(new LinearGradient(x - W * 0.6f, y, x + W * 0.6f, y, new int[]{0, withA(acc, 0.8f * a), 0}, null, Shader.TileMode.CLAMP));
                c.drawRect(x - W * 0.6f, y - H * 0.012f, x + W * 0.6f, y + H * 0.012f, lp);
                Paint cp = new Paint(1);
                cp.setShader(new RadialGradient(x, y, H * 0.32f, new int[]{withA(0xFFFFFFFF, a), withA(acc, 0.6f * a), withA(acc, 0)}, new float[]{0, 0.3f, 1}, Shader.TileMode.CLAMP));
                c.drawCircle(x, y, H * 0.32f, cp);
                // ghosts on the other side of the middle
                Paint gp = new Paint(1);
                float mx = r.centerX(), my = r.centerY();
                float[] at = {0.6f, 1.2f, 1.7f};
                float[] sz = {0.09f, 0.05f, 0.13f};
                for (int j = 0; j < at.length; j++) {
                    float gx = x + (mx - x) * at[j] * 1.4f, gy = y + (my - y) * at[j] * 1.4f;
                    gp.setColor(withA(acc, 0.28f * a));
                    c.drawCircle(gx, gy, H * sz[j], gp);
                }
                return;
            }
            // -------------------------------------------------- explosions
            case "explode": {
                float out = eOut(in(ph, 0.3f, 0.48f)), back = in(ph, 0.55f, 0.85f);
                float u = back > 0 ? 1 - eOut(back) : out;
                for (int i = 0; i < n; i++) {
                    float lx = (r.left + (e.x0[i] + e.x1[i]) / 2f * k - r.centerX()) / Math.max(1, W);
                    float dx = lx * W * 1.1f * u, dy = (hash(i, 11) - .55f) * H * 2.2f * u, rot = (hash(i, 12) - .5f) * 240 * u;
                    letter(c, lg, e, i, r, k, dx, dy, rot, 1 - 0.3f * u, 1 - 0.3f * u, .5f, .5f, alpha(op * (1 - 0.65f * u)));
                }
                // sparks fly from the letters
                float sq = in(ph, 0.3f, 0.62f);
                if (sq > 0 && sq < 1) {
                    Paint sp = new Paint(1);
                    int cnt = Math.min(60, p.pts.length / 2);
                    for (int j = 0; j < cnt; j++) {
                        float sx = r.left + p.pts[j * 2] * W, sy = r.top + p.pts[j * 2 + 1] * H;
                        float an = (float) (hash(j, 21) * Math.PI * 2), sp0 = (0.6f + hash(j, 22)) * H * 1.6f;
                        float x = sx + (float) Math.cos(an) * sp0 * sq, y = sy + (float) Math.sin(an) * sp0 * sq * 0.7f + H * 0.5f * sq * sq;
                        sp.setColor(withA(hash(j, 23) < 0.5f ? acc : LogoFx.light(acc, 0.6f), op * (1 - sq)));
                        float s = H * (0.02f + 0.03f * hash(j, 24));
                        c.drawRect(x - s, y - s, x + s, y + s, sp);
                    }
                }
                return;
            }
            case "shock": {
                float hit = in(ph, 0.08f, 0.2f), settle = in(ph, 0.2f, 0.4f);
                float s = 1 + 0.14f * bump(hit * 0.5f + settle * 0.5f);
                float shake = (ph > 0.08f && ph < 0.32f) ? (float) Math.sin(ph * 180) * H * 0.04f * (1 - settle) : 0;
                Paint rp = new Paint(1);
                rp.setStyle(Paint.Style.STROKE);
                for (int j = 0; j < 2; j++) {
                    float q = in(ph, 0.1f + j * 0.06f, 0.55f + j * 0.06f);
                    if (q <= 0 || q >= 1) continue;
                    float rs = 0.4f + q * 1.3f;
                    rp.setStrokeWidth(H * 0.06f * (1 - q) + 1);
                    rp.setColor(withA(j == 0 ? 0xFFFFFFFF : acc, op * (1 - q)));
                    c.drawOval(new RectF(r.centerX() - W * 0.55f * rs, r.centerY() - H * 0.8f * rs, r.centerX() + W * 0.55f * rs, r.centerY() + H * 0.8f * rs), rp);
                }
                img(c, lg, LogoFx.off(LogoFx.scaled(r, s), shake, 0), alpha(op));
                return;
            }
            case "glass": {
                shards(e);
                float crack = in(ph, 0.25f, 0.33f), fall = in(ph, 0.4f, 0.72f), back = in(ph, 0.78f, 0.96f);
                if (fall <= 0 || back > 0) {
                    img(c, lg, r, alpha(op * (back > 0 ? back : 1)));
                    if (crack > 0 && back <= 0) {
                        Paint lp = new Paint(1);
                        lp.setStyle(Paint.Style.STROKE);
                        lp.setStrokeWidth(Math.max(1, H * 0.018f));
                        lp.setColor(withA(LogoFx.light(acc, 0.7f), op * crack));
                        for (float[] sh : e.shards) {
                            float cx = r.left + sh[0] * W, cy = r.top + sh[1] * H, ex = r.left + sh[2] * W, ey = r.top + sh[3] * H;
                            c.drawLine(cx, cy, cx + (ex - cx) * crack, cy + (ey - cy) * crack, lp);
                        }
                    }
                    return;
                }
                for (int j = 0; j < e.shards.length; j++) {
                    float[] sh = e.shards[j];
                    Path pa = new Path();
                    float gx = 0, gy = 0;
                    for (int q = 0; q < sh.length; q += 2) {
                        float x = r.left + sh[q] * W, y = r.top + sh[q + 1] * H;
                        if (q == 0) pa.moveTo(x, y); else pa.lineTo(x, y);
                        gx += x; gy += y;
                    }
                    pa.close();
                    gx /= sh.length / 2f; gy /= sh.length / 2f;
                    float f = fall * fall;
                    float dx = (gx - r.centerX()) * 0.5f * fall, dy = f * H * 1.8f, rot = (hash(j, 41) - .5f) * 70 * fall;
                    c.save();
                    c.translate(dx, dy);
                    c.rotate(rot, gx, gy);
                    c.clipPath(pa);
                    img(c, lg, r, alpha(op * (1 - fall)));
                    c.restore();
                }
                return;
            }
            case "firework": {
                float[][] bursts = {{0.08f, 0.15f, 0.2f}, {0.35f, 0.85f, 0.1f}, {0.6f, 0.5f, -0.25f}};
                Paint sp = new Paint(1);
                sp.setStrokeCap(Paint.Cap.ROUND);
                for (int b = 0; b < bursts.length; b++) {
                    float q = in(ph, bursts[b][0], bursts[b][0] + 0.38f);
                    if (q <= 0 || q >= 1) continue;
                    float bx = r.left + bursts[b][1] * W, by = r.top + bursts[b][2] * H;
                    int col = b == 0 ? acc : b == 1 ? LogoFx.light(acc, 0.5f) : hsv(hash(b, 3), 0.7f, 1f);
                    float rad = H * 0.95f * eOut(q), a = op * (1 - q);
                    sp.setStrokeWidth(Math.max(1, H * 0.022f));
                    for (int j = 0; j < 18; j++) {
                        double an = j * Math.PI * 2 / 18;
                        float x1 = bx + (float) Math.cos(an) * rad, y1 = by + (float) Math.sin(an) * rad + H * 0.25f * q * q;
                        float x0 = bx + (float) Math.cos(an) * rad * 0.7f, y0 = by + (float) Math.sin(an) * rad * 0.7f + H * 0.2f * q * q;
                        sp.setColor(withA(col, a));
                        c.drawLine(x0, y0, x1, y1, sp);
                        sp.setColor(withA(0xFFFFFFFF, a));
                        c.drawCircle(x1, y1, H * 0.018f, sp);
                    }
                }
                img(c, lg, r, alpha(op));
                return;
            }
            case "dust": {
                float q = in(ph, 0.02f, 0.5f), a = op * endFade(ph);
                img(c, lg, r, alpha(a * eOut(q)));
                if (q >= 1) return;
                Paint dp = new Paint(1);
                int puffs = Math.max(5, Math.min(12, n + 3));
                for (int j = 0; j < puffs; j++) {
                    float x = r.left + W * (j + 0.5f) / puffs + (hash(j, 51) - .5f) * W * 0.08f, y = r.centerY() + (hash(j, 52) - .5f) * H * 0.5f;
                    float rad = H * (0.35f + 0.45f * q) * (0.8f + 0.4f * hash(j, 53));
                    dp.setShader(new RadialGradient(x, y, rad, new int[]{withA(acc, 0.7f * a * (1 - q)), withA(acc, 0)}, null, Shader.TileMode.CLAMP));
                    c.drawCircle(x + (hash(j, 54) - .5f) * H * 0.6f * q, y - H * 0.2f * q, rad, dp);
                }
                return;
            }
            case "blast": {
                float q = in(ph, 0.06f, 0.3f), fl = in(ph, 0.04f, 0.4f);
                float s = 1 + 0.35f * (1 - eOut(q));
                img(c, lg, LogoFx.scaled(r, s), alpha(op * cl(q * 3)));
                if (fl > 0 && fl < 1) {
                    Paint fp = new Paint(1);
                    float rad = Math.max(W, H) * (0.4f + 0.8f * fl);
                    fp.setShader(new RadialGradient(r.centerX(), r.centerY(), rad, new int[]{withA(0xFFFFFFFF, op * (1 - fl)), withA(acc, 0.5f * op * (1 - fl)), withA(acc, 0)}, new float[]{0, 0.35f, 1}, Shader.TileMode.CLAMP));
                    c.drawCircle(r.centerX(), r.centerY(), rad, fp);
                    Paint dp = new Paint(1);
                    for (int j = 0; j < 36; j++) {
                        float an = (float) (hash(j, 61) * Math.PI * 2), sp0 = (0.3f + hash(j, 62)) * W * 0.8f;
                        float x = r.centerX() + (float) Math.cos(an) * sp0 * fl, y = r.centerY() + (float) Math.sin(an) * sp0 * fl * 0.6f;
                        dp.setColor(withA(j % 3 == 0 ? 0xFFFFFFFF : acc, op * (1 - fl)));
                        float d = H * (0.015f + 0.025f * hash(j, 63));
                        c.drawRect(x - d, y - d, x + d, y + d, dp);
                    }
                }
                return;
            }
            default:
                img(c, lg, r, alpha(op));
        }
    }
}
