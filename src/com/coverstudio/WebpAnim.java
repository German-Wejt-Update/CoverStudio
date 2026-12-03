package com.coverstudio;

import android.graphics.Bitmap;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Animated WebP (what SteamGridDB accepts for animated grids, heroes and logos).
 * Each frame is compressed by Android's own WebP encoder, then the frames are packed into one animated file
 * (RIFF / VP8X / ANIM / ANMF), looping forever.
 */
public final class WebpAnim {
    private WebpAnim() {}

    /** Compresses one picture as a still WebP (lossy; transparency kept). */
    public static byte[] still(Bitmap b, int quality) {
        Bitmap.CompressFormat f;
        try { f = Bitmap.CompressFormat.valueOf(android.os.Build.VERSION.SDK_INT >= 30 ? "WEBP_LOSSY" : "WEBP"); }
        catch (Exception e) { f = Bitmap.CompressFormat.valueOf("WEBP"); }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(f, quality, o);
        return o.toByteArray();
    }

    /** Packs still WebP files (all the same size) into an endless animation, frameMs per frame. */
    public static byte[] mux(List<byte[]> stills, int w, int h, int frameMs) throws Exception {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        boolean alpha = false;
        List<byte[]> frames = new ArrayList<>();
        for (byte[] s : stills) {
            byte[] data = frameData(s);
            if (data == null) throw new Exception("кадр WebP не распознан");
            if (hasAlpha(data)) alpha = true;
            frames.add(data);
        }
        // VP8X: animation (+ alpha), canvas size
        byte[] vp8x = new byte[10];
        vp8x[0] = (byte) (0x02 | (alpha ? 0x10 : 0));
        put24(vp8x, 4, w - 1);
        put24(vp8x, 7, h - 1);
        chunk(body, "VP8X", vp8x);
        // ANIM: transparent background, loop forever
        chunk(body, "ANIM", new byte[]{0, 0, 0, 0, 0, 0});
        for (byte[] f : frames) {
            ByteArrayOutputStream a = new ByteArrayOutputStream();
            byte[] hd = new byte[16];
            put24(hd, 0, 0);                 // x / 2
            put24(hd, 3, 0);                 // y / 2
            put24(hd, 6, w - 1);
            put24(hd, 9, h - 1);
            put24(hd, 12, frameMs);
            hd[15] = 0x02;                   // do not blend with the previous frame, no disposal
            a.write(hd);
            a.write(f);
            chunk(body, "ANMF", a.toByteArray());
        }
        byte[] b = body.toByteArray();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{'R', 'I', 'F', 'F'});
        le32(out, b.length + 4);
        out.write(new byte[]{'W', 'E', 'B', 'P'});
        out.write(b);
        return out.toByteArray();
    }

    /** The image chunks of a still WebP (ALPH + VP8, or VP8L), as stored inside an ANMF frame. */
    static byte[] frameData(byte[] s) {
        if (s == null || s.length < 20 || s[0] != 'R' || s[8] != 'W') return null;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int p = 12;
        while (p + 8 <= s.length) {
            String cc = new String(s, p, 4, java.nio.charset.StandardCharsets.US_ASCII);
            int size = (s[p + 4] & 255) | (s[p + 5] & 255) << 8 | (s[p + 6] & 255) << 16 | (s[p + 7] & 255) << 24;
            int total = 8 + size + (size & 1);
            if (p + 8 + size > s.length) return null;
            if (cc.equals("ALPH") || cc.equals("VP8 ") || cc.equals("VP8L")) o.write(s, p, Math.min(total, s.length - p));
            p += total;
        }
        byte[] r = o.toByteArray();
        return r.length == 0 ? null : r;
    }

    static boolean hasAlpha(byte[] data) {
        String cc = new String(data, 0, 4, java.nio.charset.StandardCharsets.US_ASCII);
        if (cc.equals("ALPH")) return true;
        if (cc.equals("VP8L") && data.length > 12) return (data[12] & 0x10) != 0;   // alpha_is_used bit of the VP8L header
        return false;
    }

    static void chunk(ByteArrayOutputStream o, String cc, byte[] d) throws Exception {
        o.write(cc.getBytes("US-ASCII"));
        le32(o, d.length);
        o.write(d);
        if ((d.length & 1) == 1) o.write(0);
    }

    static void le32(ByteArrayOutputStream o, int v) { o.write(v & 255); o.write((v >> 8) & 255); o.write((v >> 16) & 255); o.write((v >>> 24) & 255); }

    static void put24(byte[] b, int at, int v) { b[at] = (byte) v; b[at + 1] = (byte) (v >> 8); b[at + 2] = (byte) (v >> 16); }
}
