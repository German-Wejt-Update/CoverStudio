package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Image helpers: safe decoding, high-quality Lanczos-3 resampling (premultiplied alpha, no stretching),
 * smart fit / crop / blurred-fill conversion and a simple automatic focus point.
 */
public final class Img {
    private Img() {}

    public static final int MAX_SIDE = 4096;

    public static byte[] readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[65536];
        for (int n; (n = in.read(b)) > 0; ) bo.write(b, 0, n);
        in.close();
        return bo.toByteArray();
    }

    /** Decodes to ARGB_8888 with the longest side limited to maxSide (power-of-two subsampling, then exact). */
    public static Bitmap decode(byte[] data, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        int s = 1;
        while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2;
        BitmapFactory.Options d = new BitmapFactory.Options();
        d.inSampleSize = s;
        d.inPreferredConfig = Bitmap.Config.ARGB_8888;
        d.inMutable = true;
        Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, d);
        if (b == null) return null;
        if (b.getConfig() != Bitmap.Config.ARGB_8888) {
            Bitmap c = b.copy(Bitmap.Config.ARGB_8888, true);
            b.recycle();
            b = c;
        }
        int m = Math.max(b.getWidth(), b.getHeight());
        if (m > maxSide) {
            float k = maxSide / (float) m;
            Bitmap r = resize(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k));
            b.recycle();
            b = r;
        }
        return b;
    }

    public static boolean isAnimated(byte[] d) {
        if (d == null || d.length < 40) return false;
        // APNG: acTL chunk before IDAT
        if ((d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') {
            int lim = Math.min(d.length - 4, 1 << 16);
            for (int i = 8; i < lim; i++)
                if (d[i] == 'a' && d[i + 1] == 'c' && d[i + 2] == 'T' && d[i + 3] == 'L') return true;
            return false;
        }
        // WebP with ANIM chunk
        if (d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F' && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') {
            int lim = Math.min(d.length - 4, 1 << 16);
            for (int i = 12; i < lim; i++)
                if (d[i] == 'A' && d[i + 1] == 'N' && d[i + 2] == 'I' && d[i + 3] == 'M') return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ resampling

    public static Bitmap resize(Bitmap src, int w, int h) {
        return resample(src, 0, 0, src.getWidth(), src.getHeight(), w, h);
    }

    static double lanczos(double x) {
        if (x == 0) return 1;
        if (x <= -3 || x >= 3) return 0;
        double px = Math.PI * x;
        return 3 * Math.sin(px) * Math.sin(px / 3) / (px * px);
    }

    /** contributions for one axis: for every output pixel -> first source index + weights */
    static final class Contrib {
        int[] start;
        float[][] w;
    }

    static Contrib contrib(int dst, double s0, double sLen, int srcN) {
        Contrib c = new Contrib();
        c.start = new int[dst];
        c.w = new float[dst][];
        double scale = sLen / dst;
        double support = 3 * Math.max(1, scale);
        double fs = Math.max(1, scale);
        for (int i = 0; i < dst; i++) {
            double center = s0 + (i + 0.5) * scale - 0.5;
            int a = (int) Math.floor(center - support), b = (int) Math.ceil(center + support);
            a = Math.max(a, 0);
            b = Math.min(b, srcN - 1);
            if (b < a) { a = b = Math.max(0, Math.min(srcN - 1, (int) Math.round(center))); }
            float[] w = new float[b - a + 1];
            double sum = 0;
            for (int j = a; j <= b; j++) { double v = lanczos((j - center) / fs); w[j - a] = (float) v; sum += v; }
            if (sum == 0) { w = new float[]{1}; a = Math.max(0, Math.min(srcN - 1, (int) Math.round(center))); sum = 1; }
            for (int j = 0; j < w.length; j++) w[j] /= sum;
            c.start[i] = a;
            c.w[i] = w;
        }
        return c;
    }

    static int clamp255(float v) { return v <= 0 ? 0 : v >= 255 ? 255 : (int) (v + 0.5f); }

    /**
     * Resamples the source rectangle (sx,sy,sw,sh — may be fractional and partly outside) to w x h with Lanczos-3.
     * Big reductions are first box-averaged to at most 2x the target so memory stays small and quality stays high.
     */
    public static Bitmap resample(Bitmap src, double sx, double sy, double sw, double sh, int w, int h) {
        w = Math.max(1, w);
        h = Math.max(1, h);
        // pre-reduce by an integer box filter
        int f = (int) Math.floor(Math.min(sw / w, sh / h) / 2);
        if (f >= 2) {
            Bitmap r = boxReduce(src, f);
            Bitmap out = resample(r, sx / f, sy / f, sw / f, sh / f, w, h);
            r.recycle();
            return out;
        }
        int SW = src.getWidth(), SH = src.getHeight();
        int y0 = Math.max(0, (int) Math.floor(sy) - 8), y1 = Math.min(SH, (int) Math.ceil(sy + sh) + 8);
        int rows = Math.max(1, y1 - y0);
        int[] line = new int[SW];
        Contrib cx = contrib(w, sx, sw, SW);
        // horizontal pass into premultiplied float planes (rows x w x 4)
        float[] tmp = new float[rows * w * 4];
        for (int y = 0; y < rows; y++) {
            src.getPixels(line, 0, SW, 0, y0 + y, SW, 1);
            int o = y * w * 4;
            for (int x = 0; x < w; x++) {
                float a = 0, r = 0, g = 0, b = 0;
                int st = cx.start[x];
                float[] wt = cx.w[x];
                for (int k = 0; k < wt.length; k++) {
                    int p = line[st + k];
                    float al = (p >>> 24) / 255f, kw = wt[k];
                    a += al * kw;
                    r += ((p >> 16) & 255) * al * kw;
                    g += ((p >> 8) & 255) * al * kw;
                    b += (p & 255) * al * kw;
                }
                tmp[o++] = a; tmp[o++] = r; tmp[o++] = g; tmp[o++] = b;
            }
        }
        Contrib cy = contrib(h, sy - y0, sh, rows);
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            int st = cy.start[y];
            float[] wt = cy.w[y];
            for (int x = 0; x < w; x++) {
                float a = 0, r = 0, g = 0, b = 0;
                for (int k = 0; k < wt.length; k++) {
                    int o = ((st + k) * w + x) * 4;
                    float kw = wt[k];
                    a += tmp[o] * kw; r += tmp[o + 1] * kw; g += tmp[o + 2] * kw; b += tmp[o + 3] * kw;
                }
                int A = clamp255(a * 255);
                if (A == 0) { out[y * w + x] = 0; continue; }
                float inv = 1f / Math.min(1f, Math.max(a, 1e-4f));
                out[y * w + x] = (A << 24) | (clamp255(r * inv) << 16) | (clamp255(g * inv) << 8) | clamp255(b * inv);
            }
        }
        Bitmap res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        res.setPixels(out, 0, w, 0, 0, w, h);
        return res;
    }

    /** Area-average reduction by an integer factor (alpha-aware). */
    static Bitmap boxReduce(Bitmap src, int f) {
        int W = src.getWidth(), H = src.getHeight();
        int w = Math.max(1, W / f), h = Math.max(1, H / f);
        int[] line = new int[W * f];
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            int rows = Math.min(f, H - y * f);
            src.getPixels(line, 0, W, 0, y * f, W, rows);
            for (int x = 0; x < w; x++) {
                long a = 0, r = 0, g = 0, b = 0;
                int n = 0;
                for (int yy = 0; yy < rows; yy++) {
                    int base = yy * W + x * f;
                    for (int xx = 0; xx < f && x * f + xx < W; xx++) {
                        int p = line[base + xx];
                        int al = p >>> 24;
                        a += al;
                        r += ((p >> 16) & 255) * al;
                        g += ((p >> 8) & 255) * al;
                        b += (p & 255) * al;
                        n++;
                    }
                }
                if (a == 0) { out[y * w + x] = 0; continue; }
                out[y * w + x] = ((int) (a / n) << 24) | ((int) (r / a) << 16) | ((int) (g / a) << 8) | (int) (b / a);
            }
        }
        Bitmap res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        res.setPixels(out, 0, w, 0, 0, w, h);
        return res;
    }

    // ------------------------------------------------------------------ conversion

    public static final int MODE_WHOLE = 0, MODE_CROP = 1, MODE_COLOR = 2;

    /** Crop window parameters (in source pixels) for CROP mode: centre + zoom (1 = largest window). */
    public static final class Crop {
        public float cx = 0.5f, cy = 0.5f, zoom = 1f;
    }

    /** Largest window of the target aspect inside the source, zoomed and centred at (cx,cy) fractions, clamped. */
    public static RectF cropRect(int sw, int sh, float aspect, Crop c) {
        float w = sw, h = sw / aspect;
        if (h > sh) { h = sh; w = sh * aspect; }
        w /= c.zoom;
        h /= c.zoom;
        float x = c.cx * sw - w / 2, y = c.cy * sh - h / 2;
        x = Math.max(0, Math.min(sw - w, x));
        y = Math.max(0, Math.min(sh - h, y));
        return new RectF(x, y, x + w, y + h);
    }

    /** Converts without distortion. Returns the result; warn[0] receives the enlargement factor (>1 = upscaled). */
    public static Bitmap convert(Bitmap src, int w, int h, int mode, Crop crop, int bgColor, float[] warn) {
        int sw = src.getWidth(), sh = src.getHeight();
        float aspect = w / (float) h;
        if (mode == MODE_CROP) {
            RectF r = cropRect(sw, sh, aspect, crop);
            if (warn != null) warn[0] = w / r.width();
            return resample(src, r.left, r.top, r.width(), r.height(), w, h);
        }
        // whole picture inside, keep proportions
        float k = Math.min(w / (float) sw, h / (float) sh);
        int iw = Math.max(1, Math.round(sw * k)), ih = Math.max(1, Math.round(sh * k));
        if (warn != null) warn[0] = k;
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        if (mode == MODE_WHOLE && (iw < w - 1 || ih < h - 1)) {
            Bitmap bg = blurCover(src, w, h);
            c.drawBitmap(bg, 0, 0, null);
            c.drawColor(0x38000000);
            bg.recycle();
        } else if (mode == MODE_COLOR) {
            c.drawColor(bgColor);
        }
        Bitmap in = resize(src, iw, ih);
        if (mode == MODE_WHOLE && (iw < w - 1 || ih < h - 1)) feather(in, iw < w - 1, ih < h - 1);
        c.drawBitmap(in, (w - iw) / 2f, (h - ih) / 2f, null);
        in.recycle();
        return out;
    }

    /** Fades the edges that meet the blurred fill so there is no hard seam (only a thin band, the picture stays whole). */
    static void feather(Bitmap b, boolean sides, boolean topBottom) {
        int w = b.getWidth(), h = b.getHeight();
        int f = Math.max(2, Math.round(Math.min(w, h) * 0.025f));
        int[] line = new int[w];
        for (int y = 0; y < h; y++) {
            b.getPixels(line, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                float k = 1;
                if (sides) k = Math.min(k, Math.min(x + 0.5f, w - x - 0.5f) / f);
                if (topBottom) k = Math.min(k, Math.min(y + 0.5f, h - y - 0.5f) / f);
                if (k < 1) {
                    k = k * k * (3 - 2 * k);
                    int a = (int) ((line[x] >>> 24) * k);
                    line[x] = (a << 24) | (line[x] & 0xFFFFFF);
                }
            }
            b.setPixels(line, 0, w, 0, y, w, 1);
        }
    }

    /** Soft blurred "continuation" of the picture covering w x h. */
    public static Bitmap blurCover(Bitmap src, int w, int h) {
        int sw = src.getWidth(), sh = src.getHeight();
        float k = Math.max(w / (float) sw, h / (float) sh);
        float cw = w / k, ch = h / k;
        int tw = Math.max(4, w / 24), th = Math.max(4, h / 24);
        Bitmap tiny = resample(src, (sw - cw) / 2, (sh - ch) / 2, cw, ch, tw, th);
        // two cheap box passes on the tiny image, then smooth bilinear upscale
        Bitmap t2 = boxBlur(tiny, 2);
        tiny.recycle();
        Bitmap big = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(big);
        Paint p = new Paint(2 | 1);
        c.drawBitmap(t2, new Rect(0, 0, t2.getWidth(), t2.getHeight()), new RectF(0, 0, w, h), p);
        t2.recycle();
        return big;
    }

    static Bitmap boxBlur(Bitmap b, int r) {
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h], o = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    int a = 0, rr = 0, g = 0, bb = 0, n = 0;
                    for (int d = -r; d <= r; d++) {
                        int xx = pass == 0 ? Math.max(0, Math.min(w - 1, x + d)) : x;
                        int yy = pass == 1 ? Math.max(0, Math.min(h - 1, y + d)) : y;
                        int p = px[yy * w + xx];
                        a += p >>> 24; rr += (p >> 16) & 255; g += (p >> 8) & 255; bb += p & 255; n++;
                    }
                    o[y * w + x] = ((a / n) << 24) | ((rr / n) << 16) | ((g / n) << 8) | (bb / n);
                }
            int[] t = px; px = o; o = t;
        }
        Bitmap res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        res.setPixels(px, 0, w, 0, 0, w, h);
        return res;
    }

    /** Automatic focus: weighted centre of detail + colourfulness on a small copy. Returns {fx, fy}. */
    public static float[] focus(Bitmap src) {
        int w = 64, h = Math.max(8, Math.round(64f * src.getHeight() / src.getWidth()));
        Bitmap s = resize(src, w, h);
        int[] p = new int[w * h];
        s.getPixels(p, 0, w, 0, 0, w, h);
        s.recycle();
        double sx = 0, sy = 0, sum = 0;
        for (int y = 1; y < h - 1; y++)
            for (int x = 1; x < w - 1; x++) {
                int c = p[y * w + x];
                int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                int l = (r * 3 + g * 6 + b) / 10;
                int lx = lum(p[y * w + x + 1]) - lum(p[y * w + x - 1]);
                int ly = lum(p[(y + 1) * w + x]) - lum(p[(y - 1) * w + x]);
                double edge = Math.sqrt(lx * lx + ly * ly);
                double sat = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
                // mild preference for the centre so plain pictures stay centred
                double cxd = (x - w / 2.0) / w, cyd = (y - h / 2.0) / h;
                double wgt = (edge + 0.35 * sat + 0.1 * l) * Math.exp(-(cxd * cxd + cyd * cyd) * 2.5);
                sx += x * wgt; sy += y * wgt; sum += wgt;
            }
        if (sum <= 0) return new float[]{0.5f, 0.5f};
        return new float[]{(float) (sx / sum / w), (float) (sy / sum / h)};
    }

    static int lum(int c) { return (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255)) / 10; }

    /** Average colour of the picture border (for "colour background"). */
    public static int edgeColor(Bitmap src) {
        Bitmap s = resize(src, 32, 32);
        int[] p = new int[32 * 32];
        s.getPixels(p, 0, 32, 0, 0, 32, 32);
        s.recycle();
        long r = 0, g = 0, b = 0;
        int n = 0;
        for (int i = 0; i < 32; i++)
            for (int j : new int[]{0, 31}) {
                int[] q = {p[i * 32 + j], p[j * 32 + i]};
                for (int c : q) { r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255; n++; }
            }
        return 0xFF000000 | ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n);
    }

    /** Removes fully transparent margins (for logos). */
    /** The logo in one colour («Цвет лого»): transparency and shading stay, the lightest part gets the colour itself. */
    public static Bitmap tint(Bitmap src, int col) {
        int w = src.getWidth(), h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        int max = 1;
        for (int p : px) if ((p >>> 24) > 32) { int l = lum(p); if (l > max) max = l; }
        int cr = (col >> 16) & 255, cg = (col >> 8) & 255, cb = col & 255;
        for (int i = 0; i < px.length; i++) {
            int p = px[i], al = p >>> 24;
            if (al == 0) continue;
            float k = Math.min(1f, lum(p) / (float) max);
            px[i] = (al << 24) | (Math.round(cr * k) << 16) | (Math.round(cg * k) << 8) | Math.round(cb * k);
        }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.setPixels(px, 0, w, 0, 0, w, h);
        return b;
    }

    public static Bitmap trim(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] p = new int[w * h];
        b.getPixels(p, 0, w, 0, 0, w, h);
        int x0 = w, y0 = h, x1 = -1, y1 = -1;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if ((p[y * w + x] >>> 24) > 8) {
                    if (x < x0) x0 = x;
                    if (x > x1) x1 = x;
                    if (y < y0) y0 = y;
                    if (y > y1) y1 = y;
                }
        if (x1 < 0) return b;
        if (x0 == 0 && y0 == 0 && x1 == w - 1 && y1 == h - 1) return b;
        return Bitmap.createBitmap(b, x0, y0, x1 - x0 + 1, y1 - y0 + 1);
    }

    public static boolean hasAlpha(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] line = new int[w];
        for (int y = 0; y < h; y += Math.max(1, h / 64)) {
            b.getPixels(line, 0, w, 0, y, w, 1);
            for (int v : line) if ((v >>> 24) < 250) return true;
        }
        return false;
    }

    public static byte[] png(Bitmap b) {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, bo);
        return bo.toByteArray();
    }

    public static byte[] jpeg(Bitmap b, int q) {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, q, bo);
        return bo.toByteArray();
    }
}
