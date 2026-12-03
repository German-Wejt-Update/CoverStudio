package com.coverstudio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * Minimal animated PNG (APNG) writer, pure Java. Frames are given as ARGB int arrays of the full size.
 * After the first frame only the changed rectangle is stored and unchanged pixels inside it become transparent
 * (blend OVER), which keeps light effects (sparkles, glow, shine) small.
 */
public final class Apng {
    final OutputStream out;
    final int w, h, frames, delayNum, delayDen;
    int seq = 0, written = 0;
    int[] prev;

    public Apng(OutputStream out, int w, int h, int frames, int fps) throws IOException {
        this.out = out; this.w = w; this.h = h; this.frames = frames;
        this.delayNum = 1; this.delayDen = fps;
        out.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        byte[] ihdr = new byte[13];
        be(ihdr, 0, w); be(ihdr, 4, h);
        ihdr[8] = 8; ihdr[9] = 6; // 8-bit RGBA
        chunk("IHDR", ihdr);
        if (frames > 1) {
            byte[] ac = new byte[8];
            be(ac, 0, frames); be(ac, 4, 0); // loop forever
            chunk("acTL", ac);
        }
    }

    public void add(int[] px) throws IOException {
        int x0 = 0, y0 = 0, x1 = w - 1, y1 = h - 1;
        int[] data = px;
        int fw = w, fh = h;
        byte blend = 0; // SOURCE
        if (prev != null) {
            x0 = w; y0 = h; x1 = -1; y1 = -1;
            for (int y = 0; y < h; y++) {
                int o = y * w;
                for (int x = 0; x < w; x++)
                    if (px[o + x] != prev[o + x]) {
                        if (x < x0) x0 = x;
                        if (x > x1) x1 = x;
                        if (y < y0) y0 = y;
                        if (y > y1) y1 = y;
                    }
            }
            if (x1 < 0) { x0 = y0 = 0; x1 = y1 = 0; }
            fw = x1 - x0 + 1; fh = y1 - y0 + 1;
            data = new int[fw * fh];
            boolean opaqueSrc = true;
            for (int y = 0; y < fh; y++)
                for (int x = 0; x < fw; x++) {
                    int i = (y0 + y) * w + x0 + x;
                    int v = px[i];
                    if ((v >>> 24) != 255) opaqueSrc = false;
                    data[y * fw + x] = v == prev[i] ? 0 : v;
                }
            // transparency trick only works when the new pixels are opaque
            if (opaqueSrc) blend = 1;
            else for (int y = 0; y < fh; y++)
                for (int x = 0; x < fw; x++) data[y * fw + x] = px[(y0 + y) * w + x0 + x];
        }
        if (frames > 1) {
            byte[] fc = new byte[26];
            be(fc, 0, seq++);
            be(fc, 4, fw); be(fc, 8, fh); be(fc, 12, x0); be(fc, 16, y0);
            fc[20] = (byte) (delayNum >> 8); fc[21] = (byte) delayNum;
            fc[22] = (byte) (delayDen >> 8); fc[23] = (byte) delayDen;
            fc[24] = 0;      // dispose: none
            fc[25] = blend;  // 0 source, 1 over
            chunk("fcTL", fc);
        }
        byte[] z = deflate(data, fw, fh);
        if (written == 0) chunk("IDAT", z);
        else {
            byte[] fd = new byte[z.length + 4];
            be(fd, 0, seq++);
            System.arraycopy(z, 0, fd, 4, z.length);
            chunk("fdAT", fd);
        }
        written++;
        prev = px.clone();
    }

    public void finish() throws IOException {
        chunk("IEND", new byte[0]);
        out.flush();
    }

    /** Per-row adaptive filter (None/Sub/Up/Paeth by minimum sum) + max deflate. */
    static byte[] deflate(int[] px, int w, int h) {
        int stride = w * 4;
        byte[] raw = new byte[(stride + 1) * h];
        byte[] cur = new byte[stride], up = new byte[stride], best = new byte[stride], tmp = new byte[stride];
        int o = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int v = px[y * w + x];
                cur[x * 4] = (byte) (v >> 16); cur[x * 4 + 1] = (byte) (v >> 8); cur[x * 4 + 2] = (byte) v; cur[x * 4 + 3] = (byte) (v >>> 24);
            }
            int bestType = 0;
            long bestSum = Long.MAX_VALUE;
            for (int type = 0; type < 5; type++) {
                if (type == 3) continue; // skip Average, rarely the winner
                long sum = 0;
                for (int i = 0; i < stride; i++) {
                    int a = i >= 4 ? cur[i - 4] & 255 : 0, b = y > 0 ? up[i] & 255 : 0, c = (i >= 4 && y > 0) ? up[i - 4] & 255 : 0;
                    int pr;
                    switch (type) {
                        case 0: pr = 0; break;
                        case 1: pr = a; break;
                        case 2: pr = b; break;
                        default: pr = paeth(a, b, c);
                    }
                    byte f = (byte) ((cur[i] & 255) - pr);
                    tmp[i] = f;
                    sum += Math.abs((int) f);
                }
                if (sum < bestSum) { bestSum = sum; bestType = type; byte[] t = best; best = tmp; tmp = t; }
            }
            raw[o++] = (byte) bestType;
            System.arraycopy(best, 0, raw, o, stride);
            o += stride;
            byte[] t = up; up = cur; cur = t;
        }
        Deflater d = new Deflater(9);
        d.setInput(raw);
        d.finish();
        ByteArrayOutputStream bo = new ByteArrayOutputStream(raw.length / 3 + 64);
        byte[] buf = new byte[65536];
        while (!d.finished()) { int n = d.deflate(buf); bo.write(buf, 0, n); }
        d.end();
        return bo.toByteArray();
    }

    static int paeth(int a, int b, int c) {
        int p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
        if (pa <= pb && pa <= pc) return a;
        return pb <= pc ? b : c;
    }

    void chunk(String type, byte[] data) throws IOException {
        byte[] len = new byte[4];
        be(len, 0, data.length);
        out.write(len);
        byte[] t = type.getBytes("US-ASCII");
        out.write(t);
        out.write(data);
        CRC32 crc = new CRC32();
        crc.update(t);
        crc.update(data);
        byte[] c = new byte[4];
        be(c, 0, (int) crc.getValue());
        out.write(c);
    }

    static void be(byte[] b, int o, int v) {
        b[o] = (byte) (v >>> 24); b[o + 1] = (byte) (v >>> 16); b[o + 2] = (byte) (v >>> 8); b[o + 3] = (byte) v;
    }
}
