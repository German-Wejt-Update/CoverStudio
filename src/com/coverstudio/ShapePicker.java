package com.coverstudio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/**
 * Format chooser: every format is drawn as a plain geometric shape in true relative scale (one scale for all),
 * with its tag inside and name + size below. Nothing is selected until the user taps a shape.
 */
public class ShapePicker extends View {
    public interface Listener { void picked(Fmt f); }

    public Listener listener;
    public Fmt selected;
    final Fmt[][] rows;
    final Paint fill = new Paint(1), stroke = new Paint(1), text = new Paint(1), check = new Paint(1);
    final RectF[] boxes = new RectF[6];
    final Fmt[] order = new Fmt[6];
    float K;

    public ShapePicker(Context c, Fmt[][] rows) {
        super(c);
        this.rows = rows;
        stroke.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER);
    }

    public static ShapePicker standard(Context c) {
        return new ShapePicker(c, new Fmt[][]{{Fmt.GRID, Fmt.WIDE, Fmt.SQUARE}, {Fmt.HERO, Fmt.LOGO, Fmt.ICON}});
    }

    float dp(float v) { return v * Ui.density; }

    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        layout(w);
        float h = 0;
        for (Fmt[] r : rows) h += rowH(r);
        setMeasuredDimension(w, (int) h);
    }

    float minSide() { return dp(24); }

    float shapeW(Fmt f) { return Math.max(f.w * K, minSide()); }

    float shapeH(Fmt f) { return Math.max(f.h * K, minSide()); }

    float rowH(Fmt[] r) {
        float m = 0;
        for (Fmt f : r) m = Math.max(m, shapeH(f));
        return m + dp(64);
    }

    void layout(int w) {
        // one scale for all shapes so they compare honestly; widest row must fit
        K = 1e9f;
        for (Fmt[] r : rows) {
            float sum = 0;
            for (Fmt f : r) sum += f.w;
            float avail = w - dp(16) - dp(18) * (r.length - 1);
            K = Math.min(K, avail / sum);
        }
        K = Math.min(K, dp(0.11f) * 1.25f);
        int i = 0;
        float y = 0;
        for (Fmt[] r : rows) {
            float rh = rowH(r);
            float base = y + rh - dp(52);
            float total = 0;
            for (Fmt f : r) total += Math.max(shapeW(f), dp(70));
            float gap = r.length > 1 ? (w - dp(16) - total) / (r.length - 1) : 0;
            float x = dp(8);
            for (Fmt f : r) {
                float cw = Math.max(shapeW(f), dp(70));
                float sw = shapeW(f), sh = shapeH(f);
                float cx = x + cw / 2;
                boxes[i] = new RectF(cx - sw / 2, base - sh, cx + sw / 2, base);
                order[i++] = f;
                x += cw + gap;
            }
            y += rh;
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        if (boxes[0] == null) layout(getWidth());
        for (int i = 0; i < order.length && order[i] != null; i++) {
            Fmt f = order[i];
            RectF b = boxes[i];
            boolean on = f == selected;
            int out = on ? Ui.ACC : 0xFF96AAC8;
            if (f.isLogo()) {
                // checkerboard = transparency
                float s = dp(6);
                for (float yy = b.top; yy < b.bottom; yy += s)
                    for (float xx = b.left; xx < b.right; xx += s) {
                        boolean odd = (((int) ((xx - b.left) / s) + (int) ((yy - b.top) / s)) & 1) == 0;
                        fill.setColor(odd ? 0xFF262B37 : 0xFF1E222C);
                        c.drawRect(xx, yy, Math.min(xx + s, b.right), Math.min(yy + s, b.bottom), fill);
                    }
                stroke.setPathEffect(new DashPathEffect(new float[]{dp(5), dp(4)}, 0));
            } else {
                fill.setColor(on ? 0xFF1E386E : 0xFF1E2430);
                c.drawRoundRect(b, dp(f.isIcon() ? 6 : 4), dp(f.isIcon() ? 6 : 4), fill);
                stroke.setPathEffect(null);
            }
            stroke.setColor(out);
            stroke.setStrokeWidth(dp(on ? 2.5f : 1.5f));
            c.drawRoundRect(b, dp(4), dp(4), stroke);
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setColor(on ? 0xFFFFFFFF : 0xFFBECDE6);
            float ts = Math.min(dp(13), Math.min(b.width() / (f.tag.length() * 0.68f), b.height() * 0.45f));
            if (f.isIcon() || ts < dp(8)) {
                text.setTextSize(dp(10));
                c.drawText(L.t(f.tag), b.centerX(), b.top - dp(5), text);
            } else {
                text.setTextSize(ts);
                c.drawText(L.t(f.tag), b.centerX(), b.centerY() + ts * 0.36f, text);
            }
            text.setTypeface(Typeface.DEFAULT);
            text.setTextSize(dp(14));
            text.setColor(on ? Ui.TXT : Ui.SUB);
            c.drawText(L.t(f.name), b.centerX(), b.bottom + dp(20), text);
            text.setTextSize(dp(12));
            text.setColor(Ui.SUB);
            c.drawText(L.t(f.size), b.centerX(), b.bottom + dp(37), text);
            if (on) {
                check.setColor(Ui.ACC);
                c.drawCircle(b.right, b.top, dp(10), check);
                check.setColor(0xFFFFFFFF);
                check.setStrokeWidth(dp(2));
                check.setStyle(Paint.Style.STROKE);
                c.drawLine(b.right - dp(4.5f), b.top, b.right - dp(1), b.top + dp(3.5f), check);
                c.drawLine(b.right - dp(1), b.top + dp(3.5f), b.right + dp(5), b.top - dp(3.5f), check);
                check.setStyle(Paint.Style.FILL);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == 0) return true;
        if (e.getAction() != 1) return true;
        float x = e.getX(), y = e.getY();
        int best = -1;
        float bd = 1e9f;
        for (int i = 0; i < order.length && order[i] != null; i++) {
            RectF b = boxes[i];
            RectF hit = new RectF(Math.min(b.left, b.centerX() - dp(40)), b.top - dp(16), Math.max(b.right, b.centerX() + dp(40)), b.bottom + dp(44));
            if (hit.contains(x, y)) {
                float d = Math.abs(x - b.centerX()) + Math.abs(y - b.centerY()) * 0.5f;
                if (d < bd) { bd = d; best = i; }
            }
        }
        if (best >= 0) {
            selected = order[best];
            invalidate();
            if (listener != null) listener.picked(selected);
        }
        return true;
    }
}
