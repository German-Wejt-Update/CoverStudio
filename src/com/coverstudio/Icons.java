package com.coverstudio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Line icons for the section rail, drawn in code (no resources). */
public final class Icons {
    private Icons() {}

    public static final int GAMES = 0, ADD = 1, EDIT = 2, LIB = 3, CHAT = 4, EXPORT = 5, PROFILE = 6, SETTINGS = 7;

    /** Draws icon id inside a square of size s at (x, y). */
    public static void draw(Canvas c, int id, float x, float y, float s, int color) {
        Paint p = new Paint(1);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.085f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(color);
        Paint f = new Paint(1);
        f.setColor(color);
        float u = s / 24f;
        c.save();
        c.translate(x, y);
        c.scale(u, u);
        p.setStrokeWidth(2f);
        switch (id) {
            case GAMES: {
                c.drawRoundRect(new RectF(2, 7, 22, 18), 5, 5, p);
                c.drawLine(7, 10.5f, 7, 14.5f, p);
                c.drawLine(5, 12.5f, 9, 12.5f, p);
                c.drawCircle(15.5f, 11, 1.2f, f);
                c.drawCircle(18, 13.8f, 1.2f, f);
                break;
            }
            case ADD: {
                c.drawCircle(12, 12, 9.5f, p);
                c.drawLine(12, 7.5f, 12, 16.5f, p);
                c.drawLine(7.5f, 12, 16.5f, 12, p);
                break;
            }
            case EDIT: {
                Path t = new Path();
                t.moveTo(12, 3); t.lineTo(21.5f, 8); t.lineTo(12, 13); t.lineTo(2.5f, 8); t.close();
                c.drawPath(t, p);
                Path m = new Path();
                m.moveTo(2.5f, 12.5f); m.lineTo(12, 17.5f); m.lineTo(21.5f, 12.5f);
                c.drawPath(m, p);
                Path b = new Path();
                b.moveTo(2.5f, 16.8f); b.lineTo(12, 21.8f); b.lineTo(21.5f, 16.8f);
                c.drawPath(b, p);
                break;
            }
            case LIB: {
                c.drawRoundRect(new RectF(3, 3, 10.5f, 10.5f), 2, 2, p);
                c.drawRoundRect(new RectF(13.5f, 3, 21, 10.5f), 2, 2, p);
                c.drawRoundRect(new RectF(3, 13.5f, 10.5f, 21), 2, 2, p);
                c.drawRoundRect(new RectF(13.5f, 13.5f, 21, 21), 2, 2, p);
                break;
            }
            case CHAT: {
                Path b = new Path();
                b.addRoundRect(new RectF(2.5f, 4, 21.5f, 17), 4, 4, Path.Direction.CW);
                c.drawPath(b, p);
                Path t = new Path();
                t.moveTo(7, 17); t.lineTo(6, 21.5f); t.lineTo(11.5f, 17);
                c.drawPath(t, p);
                c.drawCircle(8, 10.5f, 1.2f, f);
                c.drawCircle(12, 10.5f, 1.2f, f);
                c.drawCircle(16, 10.5f, 1.2f, f);
                break;
            }
            case EXPORT: {
                c.drawLine(12, 3, 12, 14.5f, p);
                Path a = new Path();
                a.moveTo(7.5f, 10); a.lineTo(12, 14.5f); a.lineTo(16.5f, 10);
                c.drawPath(a, p);
                Path t = new Path();
                t.moveTo(3, 14); t.lineTo(3, 20.5f); t.lineTo(21, 20.5f); t.lineTo(21, 14);
                c.drawPath(t, p);
                break;
            }
            case PROFILE: {
                c.drawCircle(12, 8, 4.2f, p);
                c.drawArc(new RectF(4, 14, 20, 30), 180, 180, false, p);
                break;
            }
            default: {
                c.drawCircle(12, 12, 3.2f, p);
                for (int i = 0; i < 8; i++) {
                    double an = i * Math.PI / 4;
                    c.drawLine(12 + (float) Math.cos(an) * 6.6f, 12 + (float) Math.sin(an) * 6.6f, 12 + (float) Math.cos(an) * 9.6f, 12 + (float) Math.sin(an) * 9.6f, p);
                }
                c.drawCircle(12, 12, 6.6f, p);
            }
        }
        c.restore();
    }

    /** A view that shows one icon. */
    public static final class IconView extends View {
        int id, color;

        public IconView(Context c, int id, int color) {
            super(c);
            this.id = id;
            this.color = color;
        }

        public void setColor(int col) { color = col; invalidate(); }

        @Override
        protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight());
            Icons.draw(c, id, (getWidth() - s) / 2, (getHeight() - s) / 2, s, color);
        }
    }
}
