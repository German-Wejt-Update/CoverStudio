package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.Canvas;

/**
 * An own frame (PNG) whose opaque part closes in a ring around a window — like a console or a device with rounded
 * corners, or a frame smaller than the cover. For such a frame the photo goes into the window by itself, and
 * whatever is transparent outside the frame's outline stays transparent (the photo no longer sticks out there).
 * Plates, strips, corners and spines are not rings (their transparent part reaches the cover's edge) — they are left
 * exactly as before.
 */
final class FrameRing {
    final int W, H, left, top, right, bottom;
    final boolean[] outside;

    private FrameRing(int W, int H, boolean[] outside, int l, int t, int r, int b) {
        this.W = W; this.H = H; this.outside = outside;
        left = l; top = t; right = r; bottom = b;
    }

    /** null — not a ring (plates and the like): nothing changes for them */
    static FrameRing of(Bitmap f) {
        if (f == null) return null;
        int W = f.getWidth(), H = f.getHeight(), n = W * H;
        int[] px = new int[n];
        f.getPixels(px, 0, W, 0, 0, W, H);
        boolean[] clear = new boolean[n];
        for (int i = 0; i < n; i++) clear[i] = (px[i] >>> 24) < 40;
        // transparent area reachable from the cover's edge = outside the frame
        boolean[] out = new boolean[n];
        int[] q = new int[n];
        int qt = 0;
        for (int x = 0; x < W; x++) { qt = seed(x, clear, out, q, qt); qt = seed((H - 1) * W + x, clear, out, q, qt); }
        for (int y = 0; y < H; y++) { qt = seed(y * W, clear, out, q, qt); qt = seed(y * W + W - 1, clear, out, q, qt); }
        flood(q, 0, qt, W, H, clear, out);
        // transparent areas closed in by the frame: the biggest is the window
        boolean[] seen = new boolean[n];
        int best = 0, bl = 0, bt = 0, br = 0, bb = 0;
        for (int i = 0; i < n; i++) {
            if (!clear[i] || out[i] || seen[i]) continue;
            seen[i] = true;
            int h = 0, t = 1, cnt = 0, l = W, tp = H, r = -1, b = -1;
            q[0] = i;
            while (h < t) {
                int p = q[h++], x = p % W, y = p / W;
                cnt++;
                if (x < l) l = x;
                if (x > r) r = x;
                if (y < tp) tp = y;
                if (y > b) b = y;
                if (x > 0 && clear[p - 1] && !out[p - 1] && !seen[p - 1]) { seen[p - 1] = true; q[t++] = p - 1; }
                if (x < W - 1 && clear[p + 1] && !out[p + 1] && !seen[p + 1]) { seen[p + 1] = true; q[t++] = p + 1; }
                if (y > 0 && clear[p - W] && !out[p - W] && !seen[p - W]) { seen[p - W] = true; q[t++] = p - W; }
                if (y < H - 1 && clear[p + W] && !out[p + W] && !seen[p + W]) { seen[p + W] = true; q[t++] = p + W; }
            }
            if (cnt > best) { best = cnt; bl = l; bt = tp; br = r; bb = b; }
        }
        if (best < n * 0.03f) return null;                 // no real window (small holes in letters etc.) — not a ring
        return new FrameRing(W, H, out, bl, bt, br, bb);
    }

    private static int seed(int p, boolean[] clear, boolean[] out, int[] q, int qt) {
        if (clear[p] && !out[p]) { out[p] = true; q[qt++] = p; }
        return qt;
    }

    private static void flood(int[] q, int h, int t, int W, int H, boolean[] clear, boolean[] out) {
        while (h < t) {
            int p = q[h++], x = p % W, y = p / W;
            if (x > 0 && clear[p - 1] && !out[p - 1]) { out[p - 1] = true; q[t++] = p - 1; }
            if (x < W - 1 && clear[p + 1] && !out[p + 1]) { out[p + 1] = true; q[t++] = p + 1; }
            if (y > 0 && clear[p - W] && !out[p - W]) { out[p - W] = true; q[t++] = p - W; }
            if (y < H - 1 && clear[p + W] && !out[p + W]) { out[p + W] = true; q[t++] = p + W; }
        }
    }

    /**
     * The picture under the frame: the photo fills the window by itself (cropped to its focus, never stretched),
     * dark under the frame itself, transparent outside the frame's outline.
     */
    Bitmap base(Bitmap src) { return base(src, Compose.centre(src)); }

    /** the same with the photo placed by hand in the window */
    Bitmap base(Bitmap src, Img.Crop crop) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(0xFF000000);
        int ww = right - left + 1, wh = bottom - top + 1;
        Bitmap inner = Img.convert(src, ww, wh, Img.MODE_CROP, crop, 0, null);
        c.drawBitmap(inner, left, top, null);
        if (inner != src) inner.recycle();
        int[] px = new int[W * H];
        b.getPixels(px, 0, W, 0, 0, W, H);
        for (int i = 0; i < px.length; i++) if (outside[i]) px[i] = 0;
        b.setPixels(px, 0, W, 0, 0, W, H);
        return b;
    }
}
