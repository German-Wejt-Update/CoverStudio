package com.coverstudio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Mock of the Steam Deck game-mode home: hero with logo on top, a row of grid capsules, the selected one outlined. */
public class DeckPreview extends View {
    final Proj p;
    Bitmap hero, grid;
    final long t0 = System.nanoTime();

    public DeckPreview(Context c, Proj p) {
        super(c);
        this.p = p;
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        setMeasuredDimension(w, (int) (w * 0.62f));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        final int hw = w, hh = (int) (h * 0.46f);
        final int gh = (int) (h * 0.40f), gw = (int) (gh * 600f / 900f);
        Net.WORK.execute(() -> {
            Bitmap he = null, gr = null;
            try {
                Proj.Item hi = p.item(Fmt.HERO), gi = p.item(Fmt.GRID);
                if (hi != null) he = new Compose.Job(hi, p.logo, p.textLogo, Math.max(16, hw), Math.max(16, Math.round(hw * 620f / 1920f)), Proj.userFrameDir(getContext())).frame(0, 0);
                else if (gi != null) he = Img.convert(gi.src, Math.max(16, hw / 2), Math.max(16, hh / 2), Img.MODE_CROP, new Img.Crop(), 0, null);
                if (gi != null) gr = new Compose.Job(gi, p.logo, p.textLogo, Math.max(16, gw), Math.max(16, gh), Proj.userFrameDir(getContext())).frame(0, 0);
            } catch (Throwable ignored) {}
            final Bitmap fh = he, fg = gr;
            post(() -> { hero = fh; grid = fg; invalidate(); });
        });
    }

    @Override
    protected void onDraw(Canvas c) {
        float W = getWidth(), H = getHeight(), d = Ui.density;
        Paint pt = new Paint(1 | 2);
        pt.setColor(0xFF08090C);
        c.drawRoundRect(new RectF(0, 0, W, H), 14 * d, 14 * d, pt);
        float m = 6 * d;
        RectF scr = new RectF(m, m, W - m, H - m);
        c.save();
        c.clipRect(scr);
        pt.setColor(0xFF171A21);
        c.drawRect(scr, pt);
        float hh = scr.height() * 0.46f;
        RectF hr = new RectF(scr.left, scr.top, scr.right, scr.top + hh);
        if (hero != null) {
            // cover-fit the hero across the top area
            float k = Math.max(hr.width() / hero.getWidth(), hr.height() / hero.getHeight());
            float w = hero.getWidth() * k, h = hero.getHeight() * k;
            Compose.drawFit(c, hero, new RectF(hr.centerX() - w / 2, hr.top, hr.centerX() + w / 2, hr.top + h), pt);
        } else {
            pt.setShader(new LinearGradient(0, hr.top, 0, hr.bottom, 0xFF2A3245, 0xFF171A21, Shader.TileMode.CLAMP));
            c.drawRect(hr, pt);
            pt.setShader(null);
        }
        if (p.item(Fmt.HERO) == null && p.logo != null) {
            float lw = hr.width() * 0.32f, lh = lw * p.logo.getHeight() / p.logo.getWidth();
            if (lh > hh * 0.5f) { lh = hh * 0.5f; lw = lh * p.logo.getWidth() / p.logo.getHeight(); }
            Compose.drawFit(c, p.logo, new RectF(hr.left + 12 * d, hr.bottom - lh - 10 * d, hr.left + 12 * d + lw, hr.bottom - 10 * d), pt);
        }
        // fade to the shelf
        pt.setShader(new LinearGradient(0, hr.bottom - hh * 0.3f, 0, hr.bottom, 0x00171A21, 0xFF171A21, Shader.TileMode.CLAMP));
        c.drawRect(hr.left, hr.bottom - hh * 0.3f, hr.right, hr.bottom, pt);
        pt.setShader(null);
        Paint t = new Paint(1);
        t.setColor(0xFFD2D8E2);
        t.setTextSize(10 * d);
        t.setFakeBoldText(true);
        c.drawText(L.t("Недавние игры"), scr.left + 12 * d, hr.bottom + 12 * d, t);
        float gh = scr.height() * 0.40f, gw = gh * 600f / 900f, x = scr.left + 12 * d, y = scr.bottom - gh - 8 * d;
        for (int i = 0; i < 7; i++) {
            float k = i == 0 ? 1f : 0.78f;
            float w = gw * k, h = gh * k, yy = y + (gh - h);
            RectF r = new RectF(x, yy, x + w, yy + h);
            if (i == 0 && grid != null) Compose.drawFit(c, grid, r, pt);
            else {
                pt.setColor(i == 0 ? 0xFF2C3444 : 0xFF232835 + (i * 0x030304));
                c.drawRoundRect(r, 3 * d, 3 * d, pt);
            }
            if (i == 0) {
                Paint o = new Paint(1);
                o.setStyle(Paint.Style.STROKE);
                o.setStrokeWidth(2.5f * d);
                o.setColor(0xFFFFFFFF);
                c.drawRoundRect(new RectF(r.left - 2 * d, r.top - 2 * d, r.right + 2 * d, r.bottom + 2 * d), 4 * d, 4 * d, o);
            }
            x += w + 8 * d;
        }
        c.restore();
        if (grid == null && hero == null) {
            Paint n = new Paint(1);
            n.setColor(Ui.SUB);
            n.setTextSize(12 * d);
            n.setTextAlign(Paint.Align.CENTER);
            c.drawText(L.t("Добавьте Grid и Hero — здесь появится превью"), W / 2, H * 0.3f, n);
        }
    }
}
