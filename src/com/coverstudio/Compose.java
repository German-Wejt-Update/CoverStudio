package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;

import java.io.File;

/** Renders an item (photo + frame + logo + animation effect) at any size and moment of the loop. */
public final class Compose {
    private Compose() {}

    public static final String[] FX = {"none", "sparkle", "embers", "rain", "snow", "shine", "glow", "flicker", "zoom"};
    public static final String[] FX_NAMES = {"Без анимации", "Блёстки", "Искры", "Дождь", "Снег", "Блик", "Свечение лого", "Мерцание", "Плавный зум"};
    /** effects that change the whole picture every frame (bigger files) */
    public static boolean heavy(String fx) { return fx.equals("flicker") || fx.equals("zoom") || fx.equals("rain"); }

    public static String fxName(String id) {
        for (int i = 0; i < FX.length; i++) if (FX[i].equals(id)) return FX_NAMES[i];
        return id;
    }

    private static Bitmap tintSrc, tintOut;
    private static int tintCol;

    /** The logo in the colour chosen in «Цвет лого» (0 = its own colours); the last one is kept. */
    public static synchronized Bitmap tinted(Bitmap logo, int col) {
        if (logo == null || col == 0) return logo;
        if (logo == tintSrc && col == tintCol && tintOut != null) return tintOut;
        tintOut = Img.tint(logo, col);
        tintSrc = logo;
        tintCol = col;
        return tintOut;
    }

    /** Context for rendering one item at one size (caches the scaled base, logo glow and frame overlay). */
    public static final class Job {
        final Proj.Item it;
        final int W, H;
        Bitmap base, frameBmp, logoBmp, glowBmp, badge;
        LogoFx.Prep fxPrep;
        RectF logoBox;
        final File userFrames;
        /** the text logo («Лого») — a layer of its own, drawn like the game logo */
        Job tj;
        /** the frame's window the photo fills (it can be moved there by hand); null — no window */
        RectF photoWin;
        public final Proj.Item item() { return it; }

        public Job(Proj.Item it, Bitmap logo, int W, int H, File userFrames) { this(it, logo, null, W, H, userFrames); }

        /** only the text logo layer */
        private Job(Proj.Item layer, Bitmap logo, int W, int H) {
            this.it = layer; this.W = W; this.H = H; this.userFrames = null;
            prepLogo(logo);
        }

        public Job(Proj.Item it, Bitmap logo, Bitmap textLogo, int W, int H, File userFrames) {
            this.it = it; this.W = W; this.H = H; this.userFrames = userFrames;
            if (!it.fmt.isLogo()) logo = tinted(logo, it.logoTint);
            base = it.fmt.isLogo() ? it.src : fitBase(it.src, W, H);
            if (it.frameId != null && it.frameId.startsWith("user:")) {
                Bitmap u = BitmapFactory.decodeFile(new File(userFrames, it.frameId.substring(5)).getAbsolutePath());
                if (u != null) { frameBmp = (u.getWidth() == W && u.getHeight() == H) ? u : Img.convert(u, W, H, Img.MODE_CROP, new Img.Crop(), 0, null); }
                // a frame closed in a ring around a window (rounded device, smaller frame): the photo fits the window
                // by itself and nothing sticks out past the frame's outline; plates are not rings and stay as they were
                if (frameBmp != null && it.src != null && !it.fmt.isLogo()) {
                    FrameRing ring = FrameRing.of(frameBmp);
                    if (ring != null) {
                        Bitmap b = ring.base(it.src, photoCrop(it));
                        if (base != null && base != it.src) base.recycle();
                        base = b;
                        photoWin = new RectF(ring.left, ring.top, ring.right + 1, ring.bottom + 1);
                    }
                }
            }
            // the user's own template made in the constructor: drawn for this size like the built-in ones
            if (it.frameId != null && it.frameId.startsWith("tpl:") && userFrames != null) {
                UserTpl t = UserTpl.byId(userFrames.getParentFile(), it.frameId);
                if (t != null) frameBmp = t.render(userFrames.getParentFile(), W, H);
            }
            // a framed picture shown inside the frame window
            if (it.frameId != null && !it.frameId.startsWith("user:") && it.frameFit == 1) {
                Frames.Style st = Frames.byId(it.frameId);
                if (st != null) {
                    RectF win = Frames.window(st, W, H);
                    Bitmap inner = Img.convert(it.src, Math.round(win.width()), Math.round(win.height()), Img.MODE_CROP, photoCrop(it), 0, null);
                    photoWin = new RectF(win);
                    Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
                    Canvas c = new Canvas(b);
                    c.drawColor(0xFF000000);
                    c.drawBitmap(inner, win.left, win.top, null);
                    inner.recycle();
                    if (base != it.src) base.recycle();
                    base = b;
                }
            }
            if (it.frameId != null && !it.frameId.startsWith("user:")) badge = Frames.loadBadge(userFrames.getParentFile(), it.frameId);
            if (it.fmt.isLogo() && it.logoTint != 0 && base == it.src) base = tinted(base, it.logoTint);
            if (it.fmt.isLogo() && !"none".equals(it.logoFx) && base != null) {
                // the logo itself is animated: prepare it at the size it is shown
                float k = Math.min(W * 0.8f / base.getWidth(), H * 0.72f / base.getHeight());
                Bitmap s = Img.resize(base, Math.max(1, Math.round(base.getWidth() * k)), Math.max(1, Math.round(base.getHeight() * k)));
                fxPrep = new LogoFx.Prep(s);
            }
            prepLogo(logo);
            if (!it.fmt.isLogo() && it.textOn() && textLogo != null) tj = new Job(it.tx, textLogo, W, H);
        }

        /** the logo at its place: scaled picture, its shadow / glow and its animation */
        void prepLogo(Bitmap logo) {
            if (it.logoOn && logo != null && !it.fmt.isLogo()) {
                relayout(logo);
                float lw = tw(), lh = th();
                int iw = Math.max(1, Math.round(lw)), ih = Math.max(1, Math.round(lh));
                logoBmp = (Math.abs(iw - logo.getWidth()) < 2 || iw > logo.getWidth()) ? logo : Img.resize(logo, iw, ih);
                float r = Math.max(2, Math.min(W, H) * 0.02f);
                float k = logoBmp.getWidth() / lw;             // glow is built at the logo bitmap's own resolution
                Bitmap a = logoBmp.extractAlpha();
                int pad = (int) (r * k * 3);
                glowPad = pad;
                glowBmp = Bitmap.createBitmap(logoBmp.getWidth() + pad * 2, logoBmp.getHeight() + pad * 2, Bitmap.Config.ARGB_8888);
                Canvas gc = new Canvas(glowBmp);
                Paint gp = new Paint(1);
                gp.setColor(0xFF000000);
                gp.setMaskFilter(new BlurMaskFilter(Math.max(1, r * k), BlurMaskFilter.Blur.NORMAL));
                gc.drawBitmap(a, pad, pad, gp);
                a.recycle();
                if (!"none".equals(it.logoFx)) fxPrep = new LogoFx.Prep(logoBmp);
            }
        }

        int glowPad;
        float logoAspect = 1;

        /** Recomputes the logo box after the placement changed (cheap, used while dragging). */
        public void relayout(Bitmap logo) {
            if (logo == null) return;
            if (!it.fmt.isLogo()) logo = tinted(logo, it.logoTint);
            logoAspect = logo.getWidth() / (float) logo.getHeight();
            logoBox = logoRect(it.place, logoAspect, W, H);
        }

        /** logo size before rotation */
        float tw() { return Math.abs(it.place.rot % 180) > 45 ? logoBox.height() : logoBox.width(); }

        float th() { return Math.abs(it.place.rot % 180) > 45 ? logoBox.width() : logoBox.height(); }

        public RectF logoBox() { return logoBox; }

        public void render(Canvas c, float t, float T) { draw(this, c, t, T); }

        /** while the photo is moved in the frame's window: that part of the photo (src) is drawn there at once */
        RectF live;

        public void renderLive(Canvas c, float t, float T, RectF src) {
            live = src;
            try { draw(this, c, t, T); } finally { live = null; }
        }

        public Bitmap frame(float t, float T) {
            Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            render(new Canvas(b), t, T);
            return b;
        }
    }

    /** where the photo stands in a frame's window: moved by hand, or by itself at the picture's focus */
    static Img.Crop photoCrop(Proj.Item it) {
        if (it.pcx < 0) return centre(it.src);
        Img.Crop c = new Img.Crop();
        c.cx = it.pcx;
        c.cy = it.pcy;
        c.zoom = Math.max(1f, it.pz);
        return c;
    }

    static Img.Crop centre(Bitmap b) {
        Img.Crop c = new Img.Crop();
        float[] f = Img.focus(b);
        c.cx = f[0];
        c.cy = f[1];
        return c;
    }

    /** Base picture at W x H: plain resize for the same proportions, otherwise a slight centred crop (never stretched). */
    public static Bitmap fitBase(Bitmap src, int W, int H) {
        if (src.getWidth() == W && src.getHeight() == H) return src;
        float a = src.getWidth() / (float) src.getHeight(), b = W / (float) H;
        if (Math.abs(a - b) / b < 0.01f) return Img.resize(src, W, H);
        return Img.convert(src, W, H, Img.MODE_CROP, new Img.Crop(), 0, null);
    }

    /** Logo box (axis aligned, after rotation) in canvas pixels for a placement. */
    public static RectF logoRect(Proj.Place p, float logoAspect, int W, int H) {
        boolean vert = Math.abs(p.rot % 180) > 45;
        float len = p.size * (vert ? H : W);                 // length along the edge it follows
        float thick = len / logoAspect;
        float maxThick = (vert ? W : H) * 0.45f;
        if (thick > maxThick) { thick = maxThick; len = thick * logoAspect; }
        float bw = vert ? thick : len, bh = vert ? len : thick;
        float M = p.margin * Math.min(W, H);
        float cx = p.cx * W, cy = p.cy * H;
        switch (p.preset) {
            case "bl": cx = M + bw / 2; cy = H - M - bh / 2; break;
            case "tc": cx = W / 2f; cy = M + bh / 2; break;
            case "cc": cx = W / 2f; cy = H / 2f; break;
            case "bc": cx = W / 2f; cy = H - M - bh / 2; break;
            case "l90": cx = M + bw / 2; cy = H / 2f; break;
            case "r90": cx = W - M - bw / 2; cy = H / 2f; break;
            case "lt90": cx = M + bw / 2; cy = M + bh / 2; break;
            default: break;
        }
        return new RectF(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2);
    }

    /** Applies a preset: sets rotation and stores the resulting centre so "free" editing continues from there. */
    public static void applyPreset(Proj.Place p, String preset, float logoAspect, int W, int H) {
        p.preset = preset;
        if (preset.equals("l90") || preset.equals("lt90")) p.rot = -90;
        else if (preset.equals("r90")) p.rot = 90;
        else if (!preset.equals("free")) p.rot = 0;
        if ((preset.endsWith("90")) && p.size < 0.5f) p.size = 0.75f;
        RectF r = logoRect(p, logoAspect, W, H);
        p.cx = r.centerX() / W;
        p.cy = r.centerY() / H;
    }

    static void draw(Job j, Canvas c, float t, float T) {
        Proj.Item it = j.it;
        int W = j.W, H = j.H;
        float ph = T > 0 ? t / T : 0;                    // 0..1 loop phase
        if (T > 0) OwnAnims.cycleSec = T;
        Paint bp = new Paint(2 | 1);
        String fx = it.effect;
        if (it.fmt.isLogo()) {
            c.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR);
            if (j.fxPrep != null) { LogoFx.frame(c, j.fxPrep, it.logoFx, it.logoAcc, W, H, ph); return; }
            float k = Math.min(W / (float) j.base.getWidth(), H / (float) j.base.getHeight());
            c.drawBitmap(j.base, null, centred(j.base.getWidth() * k, j.base.getHeight() * k, W, H), bp);
            return;
        }
        // base
        if (fx.equals("zoom")) {
            float z = 1.0f + 0.06f * (0.5f - 0.5f * (float) Math.cos(ph * 2 * Math.PI));
            Matrix m = new Matrix();
            m.setScale(z, z, W / 2f, H / 2f);
            c.drawBitmap(j.base, m, bp);
        } else c.drawBitmap(j.base, 0, 0, bp);
        if (j.live != null && j.photoWin != null && it.src != null) {
            // the photo being moved: the window shows its new part right away (the frame is drawn over it as usual)
            c.save();
            c.clipRect(j.photoWin);
            c.drawColor(0xFF000000);
            c.drawBitmap(it.src, new Rect(Math.round(j.live.left), Math.round(j.live.top), Math.round(j.live.right), Math.round(j.live.bottom)), j.photoWin, bp);
            c.restore();
        }
        if (fx.equals("flicker")) {
            float f = (float) (0.5 + 0.5 * Math.sin(ph * 2 * Math.PI * 3) * Math.sin(ph * 2 * Math.PI * 1));
            Paint fp = new Paint();
            fp.setColor(((int) (40 * f) << 24) | 0xFFE6B4);
            c.drawRect(0, 0, W, H, fp);
        }
        // particles under frame/logo
        particles(c, fx, ph, W, H);
        // two logos: the one moved last lies on top where they overlap
        Job[] ls = "game".equals(it.logoTop) ? new Job[]{j.tj, j} : new Job[]{j, j.tj};
        for (Job l : ls) if (l != null && !l.it.place.onTop) logo(l, c, ph, fx);
        // frame
        if (it.frameId != null) {
            if (j.frameBmp != null) c.drawBitmap(j.frameBmp, 0, 0, bp);
            else {
                Frames.Style st = Frames.byId(it.frameId);
                if (st != null) Frames.draw(c, st, W, H, it.frameBand, it.frameText, it.frameLabel, j.badge);
            }
        }
        for (Job l : ls) if (l != null && l.it.place.onTop) logo(l, c, ph, fx);
        if (fx.equals("shine")) shine(c, ph, W, H);
    }

    static RectF centred(float w, float h, int W, int H) { return new RectF((W - w) / 2, (H - h) / 2, (W + w) / 2, (H + h) / 2); }

    static void logo(Job j, Canvas c, float ph, String effect) {
        if (j.logoBmp == null || j.logoBox == null) return;
        Proj.Place p = j.it.place;
        RectF r = j.logoBox;
        float tw = j.tw(), th = j.th();
        float k = tw / j.logoBmp.getWidth();
        c.save();
        c.translate(r.centerX(), r.centerY());
        c.rotate(p.rot);
        if (j.fxPrep != null) {
            if (p.glow > 0.01f && j.glowBmp != null && !j.it.logoFx.startsWith("css:") && !j.it.logoFx.startsWith("tfx:")) {   // a moving logo leaves no shadow behind
                Paint gp = new Paint(2);
                gp.setColorFilter(new android.graphics.PorterDuffColorFilter(0xFF000000, android.graphics.PorterDuff.Mode.SRC_IN));
                gp.setAlpha((int) (255 * Math.min(1f, p.glow * 1.4f) * p.opacity * 0.8f));
                float gw = j.glowBmp.getWidth() * k, gh = j.glowBmp.getHeight() * k;
                drawFit(c, j.glowBmp, new RectF(-gw / 2, -gh / 2, gw / 2, gh / 2), gp);
            }
            LogoFx.draw(c, j.fxPrep, j.it.logoFx, j.it.logoAcc, new RectF(-tw / 2, -th / 2, tw / 2, th / 2), ph, p.opacity, p.rot);
            c.restore();
            return;
        }
        boolean glowFx = "glow".equals(effect);
        float g = p.glow;
        if (glowFx) g = Math.max(0.3f, g) * (0.45f + 0.55f * (0.5f - 0.5f * (float) Math.cos(ph * 2 * Math.PI)));
        if (j.glowBmp != null && g > 0.01f) {
            Paint gp = new Paint(2);
            gp.setColorFilter(new android.graphics.PorterDuffColorFilter(glowFx ? 0xFFFFE6B4 : 0xFF000000, android.graphics.PorterDuff.Mode.SRC_IN));
            gp.setAlpha((int) (255 * Math.min(1f, g * 1.4f) * p.opacity));
            float gw = j.glowBmp.getWidth() * k, gh = j.glowBmp.getHeight() * k;
            RectF gd = new RectF(-gw / 2, -gh / 2, gw / 2, gh / 2);
            for (int i = 0; i < (glowFx ? 2 : 1); i++) drawFit(c, j.glowBmp, gd, gp);
        }
        Paint lp = new Paint(2 | 1);
        lp.setAlpha((int) (255 * p.opacity));
        drawFit(c, j.logoBmp, new RectF(-tw / 2, -th / 2, tw / 2, th / 2), lp);
        c.restore();
    }

    // ------------------------------------------------------------------ effects (all loop seamlessly over the period)

    static void particles(Canvas c, String fx, float ph, int W, int H) {
        if (!(fx.equals("sparkle") || fx.equals("embers") || fx.equals("rain") || fx.equals("snow"))) return;
        java.util.Random r = new java.util.Random(fx.hashCode());
        float u = Math.min(W, H);
        int n = fx.equals("rain") ? 140 : fx.equals("snow") ? 110 : 90;
        Paint p = new Paint(1);
        for (int i = 0; i < n; i++) {
            float x0 = r.nextFloat() * W, y0 = r.nextFloat() * H, depth = r.nextFloat(), tw = r.nextFloat();
            int laps = 1 + (int) (depth * 2);                      // whole laps per loop keeps it seamless
            if (fx.equals("rain")) {
                float len = u * (0.04f + 0.05f * depth), span = H + len;
                float y = (y0 + ph * laps * 2 * span) % span - len;
                float x = x0 + (y + len) * 0.18f;
                x = ((x % W) + W) % W;
                p.setStrokeWidth(Math.max(1, u * (0.002f + 0.003f * depth)));
                p.setColor(((int) (70 + 90 * depth) << 24) | 0xC8DCFF);
                c.drawLine(x, y, x - len * 0.18f, y + len, p);
            } else if (fx.equals("snow")) {
                float rad = u * (0.003f + 0.008f * depth), span = H + rad * 4;
                float y = (y0 + ph * laps * span) % span - rad * 2;
                float x = x0 + (float) Math.sin(ph * 2 * Math.PI * laps + i) * u * 0.02f;
                p.setColor(((int) (150 + 100 * depth) << 24) | 0xFFFFFF);
                c.drawCircle(x, y, rad, p);
            } else {
                boolean emb = fx.equals("embers");
                float rad = u * (emb ? 0.004f + 0.009f * depth : 0.006f + 0.016f * depth * depth), span = H + rad * 4;
                float y = y0 - ph * laps * span;
                y = ((y % span) + span) % span - rad * 2;
                float x = x0 + (float) Math.sin(ph * 2 * Math.PI + i * 1.7) * u * 0.02f;
                float a = (0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(ph * 2 * Math.PI * (1 + (int) (tw * 3)) + i)));
                int col = emb ? (r.nextBoolean() ? 0xFF8A2A : 0xFFC23C) : (r.nextFloat() < 0.6f ? 0xFFC478 : 0xFFF0D2);
                p.setShader(new RadialGradient(x, y, rad, new int[]{(((int) (255 * a)) << 24) | col, (((int) (150 * a)) << 24) | col, col & 0xFFFFFF},
                        new float[]{0f, 0.4f, 1f}, Shader.TileMode.CLAMP));
                c.drawCircle(x, y, rad, p);
                p.setShader(null);
            }
        }
    }

    static void shine(Canvas c, float ph, int W, int H) {
        // one diagonal light sweep in the first 40% of the loop, then rest
        float k = ph / 0.4f;
        if (k > 1) return;
        float skew = 0.35f, bw = Math.min(W, H) * 0.22f;
        // band centre at the top edge travels from left of the picture to beyond the right (skewed band leans left)
        float cx = -bw + k * (W + skew * H + 2 * bw);
        Paint p = new Paint(1);
        p.setShader(new LinearGradient(cx - bw, 0, cx + bw, 0, new int[]{0x00FFFFFF, 0x66FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        c.save();
        c.skew(-skew, 0);
        c.drawRect(cx - bw, 0, cx + bw, H, p);
        c.restore();
    }

    /** Small helper to draw a bitmap scaled into a rect. */
    public static void drawFit(Canvas c, Bitmap b, RectF dst, Paint p) {
        c.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), dst, p);
    }
}
