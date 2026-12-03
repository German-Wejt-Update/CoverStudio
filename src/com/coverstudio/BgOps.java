package com.coverstudio;

import java.util.List;

/**
 * Background removal for the user's own frames and plates («Удалить фон»): ready shapes (by the picture's colours or
 * by form) and manual fills like a paint bucket. Works on ARGB pixel arrays; manual fills are stored with relative
 * coordinates, so the same edit can be replayed on the picture fitted to any other cover format.
 */
public final class BgOps {
    private BgOps() {}

    public static final String[] SHAPES = {"color_both", "color_mid", "color_out",
            "rect", "under_band", "right_of_spine", "above_bottom", "two_bands",
            "corner", "ribbon", "edges", "oval", "keep"};
    public static final String[] SHAPE_NAMES = {"Середину и фон вокруг", "Только середину", "Только фон вокруг",
            "Прямоугольное окно", "Под полосой сверху", "Справа от корешка", "Над полосой снизу", "Между двумя полосами",
            "Только уголок", "Лента в углу", "Только тонкие края", "Овальное окно", "Оставить как есть"};
    /** 0 = by the picture's colours, 1 = window for the photo by form, 2 = keep only a part */
    public static final int[] GROUP = {0, 0, 0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2};

    public static final int REMOVE = 0, RECOLOR = 1, RESTORE = 2;

    /** one tap of the manual fill */
    public static final class Op {
        public int tool;
        public float x, y;          // 0..1 of the picture
        public int tol;             // 0..100
        public boolean global;      // this colour over the whole picture instead of the connected area
        public int color;           // for RECOLOR

        public Op(int tool, float x, float y, int tol, boolean global, int color) {
            this.tool = tool; this.x = x; this.y = y; this.tol = tol; this.global = global; this.color = color;
        }
    }

    /** colour distance limit for a tolerance 0..100 */
    static int lim(int tol) { return Math.round(6 + tol * 2.2f); }

    static int dist(int a, int b) {
        int dr = ((a >> 16) & 255) - ((b >> 16) & 255), dg = ((a >> 8) & 255) - ((b >> 8) & 255), db = (a & 255) - (b & 255);
        return (int) Math.sqrt(dr * dr * 0.3 + dg * dg * 0.59 + db * db * 0.11) * 2;
    }

    /** The finished picture: the shape first, then every manual fill in order, then the edge smoothing. */
    public static int[] apply(int[] orig, int w, int h, String shape, List<Op> ops, int smooth) {
        int[] out = orig.clone();
        boolean[] rm = shapeMask(orig, w, h, shape);
        for (int i = 0; i < out.length; i++) if (rm[i]) out[i] = out[i] & 0x00FFFFFF;
        if (ops != null)
            for (Op op : ops) {
                boolean[] reg = region(orig, w, h, op);
                for (int i = 0; i < out.length; i++) {
                    if (!reg[i]) continue;
                    if (op.tool == REMOVE) out[i] = out[i] & 0x00FFFFFF;
                    else if (op.tool == RESTORE) out[i] = orig[i];
                    else out[i] = 0xFF000000 | (op.color & 0xFFFFFF);
                }
            }
        if (smooth > 0) smoothEdges(out, w, h, smooth);
        return out;
    }

    /** the area a tap fills: connected pixels of a similar colour (or that colour everywhere) */
    static boolean[] region(int[] px, int w, int h, Op op) {
        boolean[] r = new boolean[w * h];
        int sx = Math.max(0, Math.min(w - 1, Math.round(op.x * (w - 1)))), sy = Math.max(0, Math.min(h - 1, Math.round(op.y * (h - 1))));
        int seed = px[sy * w + sx], lim = lim(op.tol);
        if (op.global) {
            for (int i = 0; i < px.length; i++) r[i] = dist(px[i], seed) <= lim;
            return r;
        }
        int[] st = new int[w * h];
        int sp = 0;
        st[sp++] = sy * w + sx;
        r[sy * w + sx] = true;
        while (sp > 0) {
            int i = st[--sp], x = i % w, y = i / w;
            if (x > 0 && !r[i - 1] && dist(px[i - 1], seed) <= lim) { r[i - 1] = true; st[sp++] = i - 1; }
            if (x < w - 1 && !r[i + 1] && dist(px[i + 1], seed) <= lim) { r[i + 1] = true; st[sp++] = i + 1; }
            if (y > 0 && !r[i - w] && dist(px[i - w], seed) <= lim) { r[i - w] = true; st[sp++] = i - w; }
            if (y < h - 1 && !r[i + w] && dist(px[i + w], seed) <= lim) { r[i + w] = true; st[sp++] = i + w; }
        }
        return r;
    }

    /** true = becomes transparent */
    public static boolean[] shapeMask(int[] px, int w, int h, String shape) {
        boolean[] m = new boolean[w * h];
        float u = Math.min(w, h);
        switch (shape) {
            case "color_mid": or(m, region(px, w, h, new Op(REMOVE, 0.5f, 0.55f, 18, false, 0))); break;
            case "color_out": or(m, outside(px, w, h)); break;
            case "color_both": or(m, outside(px, w, h)); or(m, region(px, w, h, new Op(REMOVE, 0.5f, 0.55f, 18, false, 0))); break;
            case "keep": break;
            default:
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w; x++) {
                        boolean r;
                        switch (shape) {
                            case "rect": r = x >= w * 0.18f && x <= w * 0.82f && y >= h * 0.24f && y <= h * 0.82f; break;
                            case "under_band": r = y >= h * 0.16f; break;
                            case "right_of_spine": r = x >= u * 0.16f; break;
                            case "above_bottom": r = y <= h * 0.84f; break;
                            case "two_bands": r = y >= h * 0.14f && y <= h * 0.86f; break;
                            case "corner": r = x + y >= u * 0.42f; break;
                            case "ribbon": { float s = (w - 1 - x) + y; r = s < u * 0.36f || s > u * 0.62f; break; }
                            case "edges": { float e = u * 0.05f; r = x >= e && x < w - e && y >= e && y < h - e; break; }
                            case "oval": { float dx = (x - w * 0.5f) / (w * 0.38f), dy = (y - h * 0.53f) / (h * 0.35f); r = dx * dx + dy * dy <= 1f; break; }
                            default: r = false;
                        }
                        m[y * w + x] = r;
                    }
        }
        return m;
    }

    static void or(boolean[] a, boolean[] b) { for (int i = 0; i < a.length; i++) a[i] |= b[i]; }

    /** the background around the picture: filled in from every edge pixel of the edge colour */
    static boolean[] outside(int[] px, int w, int h) {
        int bg = edgeColor(px, w, h), lim = lim(18);
        boolean[] r = new boolean[w * h];
        int[] st = new int[w * h];
        int sp = 0;
        for (int x = 0; x < w; x++) for (int i : new int[]{x, (h - 1) * w + x}) if (!r[i] && dist(px[i], bg) <= lim) { r[i] = true; st[sp++] = i; }
        for (int y = 0; y < h; y++) for (int i : new int[]{y * w, y * w + w - 1}) if (!r[i] && dist(px[i], bg) <= lim) { r[i] = true; st[sp++] = i; }
        while (sp > 0) {
            int i = st[--sp], x = i % w, y = i / w;
            if (x > 0 && !r[i - 1] && dist(px[i - 1], bg) <= lim) { r[i - 1] = true; st[sp++] = i - 1; }
            if (x < w - 1 && !r[i + 1] && dist(px[i + 1], bg) <= lim) { r[i + 1] = true; st[sp++] = i + 1; }
            if (y > 0 && !r[i - w] && dist(px[i - w], bg) <= lim) { r[i - w] = true; st[sp++] = i - w; }
            if (y < h - 1 && !r[i + w] && dist(px[i + w], bg) <= lim) { r[i + w] = true; st[sp++] = i + w; }
        }
        return r;
    }

    /** the most common colour along the edges (coarse buckets) */
    static int edgeColor(int[] px, int w, int h) {
        java.util.HashMap<Integer, int[]> n = new java.util.HashMap<>();
        int best = px[0], bc = 0;
        for (int k = 0; k < 2 * (w + h); k++) {
            int i = k < w ? k : k < 2 * w ? (h - 1) * w + (k - w) : k < 2 * w + h ? (k - 2 * w) * w : (k - 2 * w - h) * w + w - 1;
            int c = px[i], key = ((c >> 20) & 15) << 8 | ((c >> 12) & 15) << 4 | ((c >> 4) & 15);
            int[] v = n.get(key);
            if (v == null) { v = new int[]{0, c}; n.put(key, v); }
            if (++v[0] > bc) { bc = v[0]; best = v[1]; }
        }
        return best;
    }

    /** softens the transparent edges by r pixels (only makes edge pixels more transparent, never fills holes) */
    static void smoothEdges(int[] out, int w, int h, int r) {
        int[] a = new int[w * h], t = new int[w * h];
        for (int i = 0; i < a.length; i++) a[i] = out[i] >>> 24;
        // box blur, horizontal then vertical
        for (int y = 0; y < h; y++) {
            int s = 0, row = y * w;
            for (int x = -r; x <= r; x++) s += a[row + Math.max(0, Math.min(w - 1, x))];
            for (int x = 0; x < w; x++) {
                t[row + x] = s / (2 * r + 1);
                s += a[row + Math.min(w - 1, x + r + 1)] - a[row + Math.max(0, x - r)];
            }
        }
        for (int x = 0; x < w; x++) {
            int s = 0;
            for (int y = -r; y <= r; y++) s += t[Math.max(0, Math.min(h - 1, y)) * w + x];
            for (int y = 0; y < h; y++) {
                int b = s / (2 * r + 1), i = y * w + x;
                if (b < a[i]) out[i] = (b << 24) | (out[i] & 0xFFFFFF);
                s += t[Math.min(h - 1, y + r + 1) * w + x] - t[Math.max(0, y - r) * w + x];
            }
        }
    }

    /** how the result is shown while editing: transparent parts as pink stripes, a checkerboard, or over a photo */
    public static final int SHOW_PINK = 0, SHOW_CHECKER = 1, SHOW_PHOTO = 2;

    public static int[] display(int[] out, int w, int h, int mode, int[] photo) {
        int[] d = new int[w * h];
        int s = Math.max(4, Math.min(w, h) / 30);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int i = y * w + x, c = out[i], al = c >>> 24;
                int under;
                if (mode == SHOW_PHOTO && photo != null) under = photo[i];
                else if (mode == SHOW_CHECKER) under = ((x / s + y / s) & 1) == 0 ? 0xFF3A3A3A : 0xFF4E4E4E;
                else under = (((x + y) / s) & 1) == 0 ? 0xFFFF3D7F : 0xFFFF96BE;
                if (al == 255) { d[i] = c; continue; }
                int r = (((c >> 16) & 255) * al + ((under >> 16) & 255) * (255 - al)) / 255;
                int g = (((c >> 8) & 255) * al + ((under >> 8) & 255) * (255 - al)) / 255;
                int b = ((c & 255) * al + (under & 255) * (255 - al)) / 255;
                d[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
        return d;
    }
}
