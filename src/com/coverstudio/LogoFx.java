package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.Random;

/**
 * Logo animations: any logo picture (a game logo, the user's own photo of a logo with the background removed) is
 * animated by a template. Every animation loops seamlessly over phase 0..1, so it exports as an endless APNG.
 */
public final class LogoFx {
    private LogoFx() {}

    public static final String[] IDS = {"none", "pulse", "shine", "gold", "neon", "glitch", "holo", "appear", "sparks", "fire", "wave", "flip", "float", "impact"};
    public static final String[] NAMES = {"Без анимации", "Пульс свечения", "Блик", "Золотой перелив", "Неон-мерцание", "Глитч", "Голограмма",
            "Появление", "Сборка из искр", "Огонь", "Волна", "3D-поворот", "Парение", "Удар"};
    /** default accent colour per animation (glow / neon / particles) */
    static final int[] ACCENT = {0, 0xFFFFE2A8, 0xFFFFFFFF, 0xFFFFC94A, 0xFF2EE6FF, 0xFFFF2E6E, 0xFF41E0FF, 0xFFFFFFFF, 0xFFFFC870, 0xFFFF7A1E, 0xFF8FB8FF, 0xFFFFFFFF, 0xFF9FC3FF, 0xFFFFE6A0};

    public static String name(String id) {
        if (id != null && id.startsWith("own:")) return "★ " + OwnAnims.display(id.substring(4));
        if (id != null && id.startsWith("css:")) return "★ " + CssAnims.display(id.substring(4));
        if (id != null && id.startsWith("tfx:")) return "★ " + L.t(TextFx.name(id.substring(4)));
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return NAMES[i];
        return NAMES[0];
    }

    public static int defAccent(String id) {
        if (id != null && id.startsWith("tfx:")) return TextFx.defAccent(id.substring(4));
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return ACCENT[i];
        return 0xFFFFFFFF;
    }

    /** A logo prepared for animating (derived pictures are made once). */
    public static final class Prep {
        public final Bitmap logo;
        final int w, h;
        final int[] px, work;
        final Bitmap tmp, mask, glow, red, cyan;
        final float pad;          // glow padding in logo pixels
        final float[] pts;        // opaque points (x, y pairs) for particles
        final float[] lum;

        public Prep(Bitmap logo) {
            this.logo = logo;
            w = logo.getWidth();
            h = logo.getHeight();
            px = new int[w * h];
            logo.getPixels(px, 0, w, 0, 0, w, h);
            work = new int[w * h];
            tmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            mask = logo.extractAlpha();
            lum = new float[w * h];
            int[] rp = new int[w * h], cp = new int[w * h];
            for (int i = 0; i < px.length; i++) {
                int v = px[i], a = v >>> 24;
                int r = (v >> 16) & 255, g = (v >> 8) & 255, b = v & 255;
                lum[i] = (r * 0.3f + g * 0.59f + b * 0.11f) / 255f;
                rp[i] = (a << 24) | 0xFF2850;
                cp[i] = (a << 24) | 0x20E8FF;
            }
            red = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            red.setPixels(rp, 0, w, 0, 0, w, h);
            cyan = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            cyan.setPixels(cp, 0, w, 0, 0, w, h);
            // soft glow around the shape
            float r = Math.max(2, Math.min(w, h) * 0.09f);
            pad = r * 3;
            glow = Bitmap.createBitmap(w + (int) (pad * 2), h + (int) (pad * 2), Bitmap.Config.ARGB_8888);
            Paint gp = new Paint(1);
            gp.setColor(0xFF000000);
            gp.setMaskFilter(new BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL));
            new Canvas(glow).drawBitmap(mask, pad, pad, gp);
            // particle anchors
            int step = Math.max(1, (int) Math.sqrt(w * h / 700.0));
            java.util.ArrayList<float[]> l = new java.util.ArrayList<>();
            for (int y = step / 2; y < h; y += step)
                for (int x = step / 2; x < w; x += step) if ((px[y * w + x] >>> 24) > 140) l.add(new float[]{x / (float) w, y / (float) h});
            if (l.isEmpty()) l.add(new float[]{0.5f, 0.5f});
            java.util.Collections.shuffle(l, new Random(7));
            int n = Math.min(l.size(), 360);
            pts = new float[n * 2];
            for (int i = 0; i < n; i++) { pts[i * 2] = l.get(i)[0]; pts[i * 2 + 1] = l.get(i)[1]; }
        }
    }

    /** Whole APNG-friendly frame: the animated logo centred on a transparent W x H canvas with room for effects. */
    public static void frame(Canvas c, Prep p, String fx, int accent, int W, int H, float ph) {
        float k = Math.min(W * 0.8f / p.w, H * 0.72f / p.h);
        float lw = p.w * k, lh = p.h * k;
        draw(c, p, fx, accent, new RectF((W - lw) / 2, (H - lh) / 2, (W + lw) / 2, (H + lh) / 2), ph, 1f);
    }

    static float ease(float x) { x = clamp(x); return x * x * (3 - 2 * x); }

    static float easeOutBack(float x) { x = clamp(x); float s = 1.7f; x -= 1; return x * x * ((s + 1) * x + s) + 1; }

    static float clamp(float x) { return x < 0 ? 0 : x > 1 ? 1 : x; }

    static float wave(float ph, float n) { return 0.5f - 0.5f * (float) Math.cos(ph * 2 * Math.PI * n); }

    /** Draws the logo into r (axis aligned, before any canvas rotation) at loop phase ph. */
    public static void draw(Canvas c, Prep p, String fx, int accent, RectF r, float ph, float opacity) { draw(c, p, fx, accent, r, ph, opacity, 0); }

    /**
     * rot — how the logo is turned on the cover (degrees, the canvas is already turned): fire rises and the floating
     * logo bobs straight up on the screen, not along the turned logo.
     */
    public static void draw(Canvas c, Prep p, String fx, int accent, RectF r, float ph, float opacity, float rot) {
        synchronized (p) { draw0(c, p, fx == null ? "none" : fx, accent == 0 ? defAccent(fx) : accent, r, ph, opacity, rot); }
    }

    /** the chosen colour mixed with white (t = 0 — the colour, 1 — white) */
    static int light(int col, float t) {
        int r = (col >> 16) & 255, g = (col >> 8) & 255, b = col & 255;
        return 0xFF000000 | (lerp(r, 255, t) << 16) | (lerp(g, 255, t) << 8) | lerp(b, 255, t);
    }

    /** the chosen colour darkened (t = 0 — the colour, 1 — black) */
    static int dark(int col, float t) {
        int r = (col >> 16) & 255, g = (col >> 8) & 255, b = col & 255;
        return 0xFF000000 | (lerp(r, 0, t) << 16) | (lerp(g, 0, t) << 8) | lerp(b, 0, t);
    }

    static void draw0(Canvas c, Prep p, String fx, int acc, RectF r, float ph, float op, float turn) {
        float k = r.width() / p.w;
        // a colour picked by the user (not the effect's own one) recolours the effect
        final boolean own = (acc | 0xFF000000) != (defAccent(fx) | 0xFF000000);
        double ra = Math.toRadians(turn);
        final float sn = (float) Math.sin(ra), cs = (float) Math.cos(ra);
        Paint lp = new Paint(2 | 1);
        lp.setAlpha((int) (255 * op));
        if (fx.startsWith("css:")) {
            // an own CSS animation: the whole logo moves / scales / turns / fades as the keyframes say
            CssAnims.draw(c, p.logo, fx.substring(4), r, ph, op);
            return;
        }
        if (fx.startsWith("tfx:")) {
            // «Эффекты текста»: the letters move by themselves
            TextFx.draw(c, p, fx.substring(4), acc, r, ph, op);
            return;
        }
        if (fx.startsWith("own:")) {
            // an own animation (GIF / APNG) plays over the logo
            img(c, p.logo, r, lp);
            OwnAnims.draw(c, fx.substring(4), r, ph, op, acc);
            return;
        }
        switch (fx) {
            case "pulse": {
                float g = wave(ph, 1);
                glow(c, p, r, acc, op * (0.35f + 0.65f * g), 1f + 0.08f * g);
                glow(c, p, r, acc, op * 0.5f * g, 1.02f);
                float s = 1f + 0.025f * g;
                img(c, p.logo, scaled(r, s), lp);
                break;
            }
            case "shine": {
                img(c, p.logo, r, lp);
                float q = ph / 0.5f;
                if (q < 1) {
                    float pos = -0.3f + q * 1.9f;
                    overlay(p, (x, y, i) -> {
                        float d = Math.abs((x + y * 0.45f) - pos * 1.45f);
                        float v = d < 0.13f ? 1 - d / 0.13f : 0;
                        return v * v;
                    }, own ? acc : 0xFFFFFFFF, 0.9f);
                    img(c, p.tmp, r, lp);
                }
                // small twinkle where the sweep ends
                float tw = (ph - 0.5f) / 0.12f;
                if (tw > 0 && tw < 1) star(c, r.right - r.width() * 0.08f, r.top + r.height() * 0.2f, r.height() * 0.28f * (float) Math.sin(tw * Math.PI), acc, op);
                break;
            }
            case "gold": {
                final float pos = ph;
                int[] o = p.work;
                for (int y = 0, i = 0; y < p.h; y++)
                    for (int x = 0; x < p.w; x++, i++) {
                        int a = p.px[i] >>> 24;
                        if (a == 0) { o[i] = 0; continue; }
                        float L = p.lum[i];
                        float g = (x / (float) p.w) * 0.8f + (y / (float) p.h) * 0.5f;
                        float q = g - pos * 1.3f;
                        float band = BAND[(int) ((q - (float) Math.floor(q)) * 1023)];
                        float t = clamp(0.25f + L * 0.75f);
                        int cr, cg, cb;
                        if (own) {
                            int d0 = dark(acc, 0.6f), l0 = light(acc, 0.35f), h0 = light(acc, 0.85f);
                            cr = lerp((d0 >> 16) & 255, (l0 >> 16) & 255, t); cg = lerp((d0 >> 8) & 255, (l0 >> 8) & 255, t); cb = lerp(d0 & 255, l0 & 255, t);
                            cr = lerp(cr, (h0 >> 16) & 255, band * 0.9f); cg = lerp(cg, (h0 >> 8) & 255, band * 0.9f); cb = lerp(cb, h0 & 255, band * 0.9f);
                        } else {
                        cr = lerp(0x6B, 0xFF, t); cg = lerp(0x3E, 0xDA, t); cb = lerp(0x0C, 0x7E, t);
                        cr = lerp(cr, 0xFF, band * 0.9f); cg = lerp(cg, 0xF8, band * 0.9f); cb = lerp(cb, 0xDC, band * 0.9f);
                        }
                        o[i] = (a << 24) | (cr << 16) | (cg << 8) | cb;
                    }
                p.tmp.setPixels(o, 0, p.w, 0, 0, p.w, p.h);
                glow(c, p, r, own ? acc : 0xFFFFB43C, op * (0.3f + 0.25f * wave(ph, 1)), 1.04f);
                img(c, p.tmp, r, lp);
                float s = (ph * 3) % 1;
                for (int j = 0; j < 3; j++) {
                    float sp = (ph * 3 + j * 0.37f) % 1;
                    float sx = p.pts[(j * 37 % (p.pts.length / 2)) * 2], sy = p.pts[(j * 37 % (p.pts.length / 2)) * 2 + 1];
                    star(c, r.left + sx * r.width(), r.top + sy * r.height(), r.height() * 0.16f * (float) Math.sin(sp * Math.PI), own ? light(acc, 0.7f) : 0xFFFFF4D0, op);
                }
                break;
            }
            case "neon": {
                float f = flicker(ph);
                glow(c, p, r, acc, op * 0.9f * f, 1.12f);
                glow(c, p, r, acc, op * f, 1.03f);
                lp.setColorFilter(null);
                lp.setAlpha((int) (255 * op * (0.45f + 0.55f * f)));
                img(c, p.logo, r, lp);
                Paint wp = new Paint(2);
                wp.setColorFilter(new PorterDuffColorFilter((((int) (110 * f)) << 24) | 0xFFFFFF, PorterDuff.Mode.SRC_IN));
                wp.setAlpha((int) (110 * f * op));
                img(c, p.logo, r, wp);
                break;
            }
            case "glitch": {
                float g = glitchAmt(ph);
                float dx = r.width() * (0.006f + 0.035f * g);
                Paint cp = new Paint(2);
                cp.setAlpha((int) (200 * op));
                if (own) {
                    Paint ap = new Paint(2);
                    ap.setColorFilter(new PorterDuffColorFilter(acc | 0xFF000000, PorterDuff.Mode.SRC_IN));
                    ap.setAlpha((int) (200 * op));
                    img(c, p.red, off(r, -dx, 0), ap);
                } else img(c, p.red, off(r, -dx, 0), cp);
                img(c, p.cyan, off(r, dx, 0), cp);
                if (g < 0.05f) { img(c, p.logo, r, lp); break; }
                Random rnd = new Random((int) (ph * 40) * 31 + 5);
                int bands = 9;
                for (int b = 0; b < bands; b++) {
                    float y0 = b / (float) bands, y1 = (b + 1) / (float) bands;
                    float sh = rnd.nextFloat() < 0.45f ? (rnd.nextFloat() - 0.5f) * r.width() * 0.12f * g : 0;
                    Rect sr = new Rect(0, (int) (y0 * p.h), p.w, Math.max((int) (y0 * p.h) + 1, (int) (y1 * p.h)));
                    RectF dr = new RectF(r.left + sh, r.top + y0 * r.height(), r.right + sh, r.top + y1 * r.height());
                    c.drawBitmap(p.logo, sr, dr, lp);
                }
                break;
            }
            case "holo": {
                final float sc = ph;
                int[] o = p.work;
                for (int y = 0, i = 0; y < p.h; y++) {
                    float line = 0.55f + 0.45f * (float) Math.sin((y / (float) p.h) * 70 - sc * 2 * Math.PI * 6);
                    float sweep = (float) Math.exp(-Math.pow(((y / (float) p.h) - ((sc * 1.6f) % 1.6f - 0.3f)) / 0.06f, 2));
                    for (int x = 0; x < p.w; x++, i++) {
                        int a = p.px[i] >>> 24;
                        if (a == 0) { o[i] = 0; continue; }
                        float L = p.lum[i];
                        int cr = lerp(0x10, 0xC8, L * 0.6f + sweep * 0.4f), cg = lerp(0x9C, 0xFF, L), cb = 0xFF;
                        if (own) {
                            int d0 = dark(acc, 0.35f), l0 = light(acc, 0.6f);
                            float tt = clamp(L * 0.8f + sweep * 0.4f);
                            cr = lerp((d0 >> 16) & 255, (l0 >> 16) & 255, tt); cg = lerp((d0 >> 8) & 255, (l0 >> 8) & 255, tt); cb = lerp(d0 & 255, l0 & 255, tt);
                        }
                        float al = a / 255f * clamp(0.5f + 0.4f * line + sweep * 0.5f);
                        o[i] = ((int) (al * 255) << 24) | (cr << 16) | (cg << 8) | cb;
                    }
                }
                p.tmp.setPixels(o, 0, p.w, 0, 0, p.w, p.h);
                glow(c, p, r, acc, op * 0.55f, 1.05f);
                float jit = ((int) (ph * 24) % 7 == 3) ? r.width() * 0.012f : 0;
                img(c, p.tmp, off(r, jit, 0), lp);
                break;
            }
            case "appear": {
                float q = ph / 0.32f;
                float a = clamp(q * 1.6f), s = 0.72f + 0.28f * easeOutBack(q);
                if (ph > 0.9f) a *= 1 - (ph - 0.9f) / 0.1f;
                glow(c, p, r, acc, op * a * 0.5f * (1 - clamp((q - 1) * 2)), 1.06f);
                lp.setAlpha((int) (255 * op * a));
                img(c, p.logo, scaled(r, s), lp);
                float sw = (ph - 0.34f) / 0.28f;
                if (sw > 0 && sw < 1) {
                    final float pos = -0.3f + sw * 1.9f;
                    overlay(p, (x, y, i) -> { float d = Math.abs((x + y * 0.45f) - pos * 1.45f); return d < 0.1f ? 1 - d / 0.1f : 0; }, own ? acc : 0xFFFFFFFF, 0.75f * a);
                    img(c, p.tmp, r, lp);
                }
                break;
            }
            case "sparks": {
                float in = ease(ph / 0.42f), out = ease((ph - 0.82f) / 0.18f);
                float la = clamp((ph - 0.25f) / 0.2f) * (1 - out);
                glow(c, p, r, acc, op * la * (0.35f + 0.2f * wave(ph, 2)), 1.05f);
                lp.setAlpha((int) (255 * op * la));
                img(c, p.logo, r, lp);
                Random rnd = new Random(11);
                Paint sp = new Paint(1);
                int n = p.pts.length / 2;
                float u = Math.max(r.width(), r.height());
                for (int i = 0; i < n; i += 2) {
                    float tx = r.left + p.pts[i * 2] * r.width(), ty = r.top + p.pts[i * 2 + 1] * r.height();
                    double ang = rnd.nextFloat() * Math.PI * 2;
                    float dist = u * (0.4f + rnd.nextFloat() * 0.6f);
                    float delay = rnd.nextFloat() * 0.35f;
                    float qi = clamp((in - delay) / (1 - delay));
                    float t = out > 0 ? out : 1 - qi;
                    float x = tx + (float) Math.cos(ang) * dist * t, y = ty + (float) Math.sin(ang) * dist * t;
                    float a = (out > 0 ? 1 - out : clamp(qi * 3)) * (qi >= 1 && out == 0 ? 0.0f : 1f);
                    if (a <= 0.02f) continue;
                    float rad = u * 0.012f * (0.6f + rnd.nextFloat());
                    dot(c, sp, x, y, rad, acc, a * op);
                }
                break;
            }
            case "fire": {
                float fl = 0.75f + 0.25f * (float) Math.sin(ph * 2 * Math.PI * 5) * (float) Math.sin(ph * 2 * Math.PI * 3 + 1);
                glow(c, p, r, own ? acc : 0xFFFF6A00, op * 0.7f * fl, 1.1f);
                int[] pal = own ? new int[]{light(acc, 0.6f), acc | 0xFF000000, dark(acc, 0.45f)} : null;
                flames(c, p, r, ph, op, false, pal, sn, cs);
                img(c, p.logo, r, lp);
                Paint hp = new Paint(2);
                hp.setColorFilter(new PorterDuffColorFilter(own ? light(acc, 0.4f) : 0xFFFFB050, PorterDuff.Mode.SRC_IN));
                hp.setAlpha((int) (60 * fl * op));
                img(c, p.logo, r, hp);
                flames(c, p, r, ph, op * 0.7f, true, pal, sn, cs);
                break;
            }
            case "wave": {
                int strips = Math.max(12, Math.min(90, p.w / 4));
                float amp = r.height() * 0.16f;
                glow(c, p, r, acc, op * 0.3f, 1.04f);
                for (int s = 0; s < strips; s++) {
                    float x0 = s / (float) strips, x1 = (s + 1) / (float) strips;
                    float dy = amp * (float) Math.sin((x0 * 1.4f - ph) * 2 * Math.PI);
                    Rect sr = new Rect((int) (x0 * p.w), 0, Math.max((int) (x0 * p.w) + 1, (int) Math.ceil(x1 * p.w)), p.h);
                    RectF dr = new RectF(r.left + x0 * r.width(), r.top + dy, r.left + x1 * r.width() + 0.6f, r.bottom + dy);
                    c.drawBitmap(p.logo, sr, dr, lp);
                }
                break;
            }
            case "flip": {
                float q = ease((ph - 0.12f) / 0.55f);
                double ang = q * 2 * Math.PI;
                float sx = (float) Math.cos(ang);
                float lift = (float) Math.sin(q * Math.PI);
                c.save();
                c.translate(r.centerX(), r.centerY() - r.height() * 0.06f * lift);
                c.scale(Math.abs(sx) < 0.02f ? 0.02f : sx, 1 + 0.05f * lift);
                RectF lr = new RectF(-r.width() / 2, -r.height() / 2, r.width() / 2, r.height() / 2);
                img(c, p.logo, lr, lp);
                float dark = (1 - Math.abs(sx)) * 0.55f + (sx < 0 ? 0.2f : 0);
                Paint dp = new Paint(2);
                dp.setColor(((int) (255 * dark * op) << 24));
                img(c, p.mask, lr, dp);
                if (Math.abs(sx) > 0.6f && lift > 0.05f) {
                    Paint hp = new Paint(2);
                    hp.setColor(((int) (90 * lift * op) << 24) | (own ? acc & 0xFFFFFF : 0xFFFFFF));
                    img(c, p.mask, lr, hp);
                }
                c.restore();
                break;
            }
            case "float": {
                // the logo's size as seen on the screen (it may be turned)
                float ws = r.width() * Math.abs(cs) + r.height() * Math.abs(sn), hs = r.height() * Math.abs(cs) + r.width() * Math.abs(sn);
                float bob = (float) Math.sin(ph * 2 * Math.PI) * hs * 0.08f;
                float rot = (float) Math.sin(ph * 2 * Math.PI + 0.8) * 2.2f;
                float sh = 0.5f + 0.5f * (float) Math.sin(ph * 2 * Math.PI);
                Paint so = new Paint(1);
                float down = hs / 2 + hs * 0.12f;
                float ex = r.centerX() + sn * down, ey = r.centerY() + cs * down, erx = ws * (0.42f - 0.08f * sh), ery = hs * 0.07f;
                so.setShader(new RadialGradient(0, 0, erx, new int[]{((int) (110 * op * (1 - 0.5f * sh))) << 24, 0}, null, Shader.TileMode.CLAMP));
                c.save();
                c.translate(ex, ey);
                c.rotate(-(float) Math.toDegrees(ra));
                c.scale(1, ery / erx);
                c.drawCircle(0, 0, erx, so);
                c.restore();
                c.save();
                c.translate(-sn * bob, -cs * bob);
                c.rotate(rot, r.centerX(), r.centerY());
                glow(c, p, r, acc, op * 0.35f, 1.04f);
                img(c, p.logo, r, lp);
                c.restore();
                break;
            }
            case "impact": {
                float q = ph / 0.12f;
                float a = clamp(q * 1.5f);
                if (ph > 0.9f) a *= 1 - (ph - 0.9f) / 0.1f;
                float s = q < 1 ? 2.3f - 1.3f * q * q : 1f;
                float shake = ph > 0.12f && ph < 0.32f ? (1 - (ph - 0.12f) / 0.2f) : 0;
                float sx = shake * r.width() * 0.03f * (float) Math.sin(ph * 260), sy = shake * r.height() * 0.05f * (float) Math.cos(ph * 310);
                // shockwave
                float w = (ph - 0.12f) / 0.25f;
                if (w > 0 && w < 1) {
                    Paint rp = new Paint(1);
                    rp.setStyle(Paint.Style.STROKE);
                    rp.setStrokeWidth(r.height() * 0.08f * (1 - w));
                    rp.setColor(((int) (200 * (1 - w) * op) << 24) | (acc & 0xFFFFFF));
                    c.save();
                    c.translate(r.centerX(), r.centerY());
                    c.scale(1, 0.45f);
                    c.drawCircle(0, 0, r.width() * (0.3f + 0.7f * w), rp);
                    c.restore();
                    Random rnd = new Random(3);
                    Paint dp = new Paint(1);
                    for (int i = 0; i < 26; i++) {
                        double an = rnd.nextFloat() * Math.PI * 2;
                        float d = r.width() * (0.3f + 0.6f * rnd.nextFloat()) * ease(w);
                        dot(c, dp, r.centerX() + (float) Math.cos(an) * d, r.centerY() + (float) Math.sin(an) * d * 0.5f, r.height() * 0.035f * (1 - w), acc, op * (1 - w));
                    }
                }
                lp.setAlpha((int) (255 * op * a));
                RectF dr = off(scaled(r, s), sx, sy);
                img(c, p.logo, dr, lp);
                float flash = ph > 0.1f && ph < 0.24f ? 1 - (ph - 0.1f) / 0.14f : 0;
                if (flash > 0) {
                    Paint fp = new Paint(2);
                    fp.setColor(((int) (230 * flash * op) << 24) | 0xFFFFFF);
                    img(c, p.mask, dr, fp);
                }
                break;
            }
            default:
                img(c, p.logo, r, lp);
        }
    }

    // ------------------------------------------------------------------ helpers

    interface Field { float at(float x, float y, int i); }

    /** tmp = colour masked by the logo alpha × field(x, y) */
    static void overlay(Prep p, Field f, int col, float strength) {
        int[] o = p.work;
        int rgb = col & 0xFFFFFF;
        for (int y = 0, i = 0; y < p.h; y++) {
            float fy = y / (float) p.h;
            for (int x = 0; x < p.w; x++, i++) {
                int a = p.px[i] >>> 24;
                if (a == 0) { o[i] = 0; continue; }
                float v = f.at(x / (float) p.w, fy, i) * strength;
                o[i] = v <= 0 ? 0 : ((int) (a * clamp(v)) << 24) | rgb;
            }
        }
        p.tmp.setPixels(o, 0, p.w, 0, 0, p.w, p.h);
    }

    static void glow(Canvas c, Prep p, RectF r, int col, float a, float scale) {
        if (a <= 0.01f) return;
        float k = r.width() / p.w;
        float gw = p.glow.getWidth() * k * scale, gh = p.glow.getHeight() * k * scale;
        Paint gp = new Paint(2);
        gp.setColorFilter(new PorterDuffColorFilter(col | 0xFF000000, PorterDuff.Mode.SRC_IN));
        gp.setAlpha((int) (255 * clamp(a)));
        img(c, p.glow, new RectF(r.centerX() - gw / 2, r.centerY() - gh / 2, r.centerX() + gw / 2, r.centerY() + gh / 2), gp);
    }

    static void flames(Canvas c, Prep p, RectF r, float ph, float op, boolean front) { flames(c, p, r, ph, op, front, null, 0, 1); }

    /** pal — light, middle, outer colour (null — the usual fire); sn, cs — sin / cos of the logo's turn: flames rise up the screen */
    static void flames(Canvas c, Prep p, RectF r, float ph, float op, boolean front, int[] pal, float sn, float cs) {
        Random rnd = new Random(front ? 21 : 9);
        Paint fp = new Paint(1);
        int n = Math.min(p.pts.length / 2, front ? 60 : 140);
        float u = Math.max(r.height(), r.width() * 0.25f);
        for (int i = 0; i < n; i++) {
            float bx = r.left + p.pts[i * 2] * r.width(), by = r.top + p.pts[i * 2 + 1] * r.height();
            int laps = 1 + rnd.nextInt(3);
            float life = (ph * laps + rnd.nextFloat()) % 1f;
            float rise = u * (0.7f + rnd.nextFloat() * 0.9f);
            float sway = (float) Math.sin(life * 7 + i) * u * 0.05f;
            float x = bx + cs * sway - sn * life * rise, y = by - sn * sway - cs * life * rise;
            float rad = u * (front ? 0.13f : 0.22f) * (1 - life * 0.8f) * (0.6f + rnd.nextFloat() * 0.6f);
            if (rad < 0.5f) continue;
            int col = pal != null ? (life < 0.25f ? pal[0] : life < 0.55f ? pal[1] : pal[2]) & 0xFFFFFF
                    : life < 0.25f ? 0xFFE6A0 : life < 0.55f ? 0xFF9A2A : 0xE0401A;
            dot(c, fp, x, y, rad, 0xFF000000 | col, op * (1 - life) * (front ? 0.3f : 0.85f));
        }
    }

    static void dot(Canvas c, Paint p, float x, float y, float rad, int col, float a) {
        if (rad <= 0.3f || a <= 0.01f) return;
        int rgb = col & 0xFFFFFF;
        p.setShader(new RadialGradient(x, y, rad, new int[]{((int) (255 * clamp(a))) << 24 | 0xFFFFFF, ((int) (200 * clamp(a))) << 24 | rgb, rgb}, new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, rad, p);
        p.setShader(null);
    }

    /** four-point star sparkle */
    static void star(Canvas c, float x, float y, float s, int col, float op) {
        if (s <= 0.5f) return;
        Paint p = new Paint(1);
        dot(c, p, x, y, s * 0.45f, col, op);
        android.graphics.Path st = new android.graphics.Path();
        float w = s * 0.12f;
        st.moveTo(x, y - s); st.lineTo(x + w, y - w); st.lineTo(x + s, y); st.lineTo(x + w, y + w);
        st.lineTo(x, y + s); st.lineTo(x - w, y + w); st.lineTo(x - s, y); st.lineTo(x - w, y - w); st.close();
        p.setColor(((int) (240 * op)) << 24 | 0xFFFFFF);
        c.drawPath(st, p);
    }

    /** (0.5 + 0.5 cos 2πx)^6 over one period */
    static final float[] BAND = new float[1024];

    static {
        for (int i = 0; i < 1024; i++) { double v = 0.5 + 0.5 * Math.cos(i / 1023.0 * 2 * Math.PI); BAND[i] = (float) (v * v * v * v * v * v); }
    }

    static float flicker(float ph) {
        // mostly on, two quick stutters per loop
        float[][] cuts = {{0.18f, 0.2f, 0.25f}, {0.215f, 0.235f, 0.6f}, {0.62f, 0.64f, 0.1f}, {0.655f, 0.67f, 0.45f}, {0.69f, 0.7f, 0.2f}};
        for (float[] k : cuts) if (ph >= k[0] && ph < k[1]) return k[2];
        return 0.92f + 0.08f * (float) Math.sin(ph * 2 * Math.PI * 9);
    }

    static float glitchAmt(float ph) {
        float[][] win = {{0.08f, 0.14f}, {0.42f, 0.45f}, {0.47f, 0.52f}, {0.8f, 0.83f}};
        for (float[] k : win) if (ph >= k[0] && ph < k[1]) return 1f;
        return 0;
    }

    static RectF scaled(RectF r, float s) {
        float w = r.width() * s / 2, h = r.height() * s / 2;
        return new RectF(r.centerX() - w, r.centerY() - h, r.centerX() + w, r.centerY() + h);
    }

    static RectF off(RectF r, float dx, float dy) { return new RectF(r.left + dx, r.top + dy, r.right + dx, r.bottom + dy); }

    static int lerp(int a, int b, float t) { return (int) (a + (b - a) * clamp(t)); }

    static void img(Canvas c, Bitmap b, RectF r, Paint p) { c.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), r, p); }
}
