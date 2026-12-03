package com.coverstudio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Shows the whole photo with a crop window of the target proportions; drag to move, pinch to zoom. */
public class CropView extends View {
    public interface Listener { void changed(); }

    Bitmap src;
    float aspect = 1;
    public final Img.Crop crop = new Img.Crop();
    public Listener listener;
    final Paint p = new Paint(2 | 1), dim = new Paint(), line = new Paint(1);
    float lastX, lastY, lastDist;
    int pointers;

    public CropView(Context c) {
        super(c);
        dim.setColor(0xA6000000);
        line.setStyle(Paint.Style.STROKE);
    }

    public void set(Bitmap b, float aspect, float[] focus) {
        src = b;
        this.aspect = aspect;
        crop.cx = focus[0];
        crop.cy = focus[1];
        crop.zoom = 1;
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        int h = src == null ? w * 2 / 3 : (int) Math.min(w * src.getHeight() / (float) src.getWidth(), Ui.dp(420));
        setMeasuredDimension(w, h);
    }

    RectF imgRect() {
        float k = Math.min(getWidth() / (float) src.getWidth(), getHeight() / (float) src.getHeight());
        float w = src.getWidth() * k, h = src.getHeight() * k;
        return new RectF((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (src == null) return;
        RectF ir = imgRect();
        c.drawBitmap(src, new Rect(0, 0, src.getWidth(), src.getHeight()), ir, p);
        RectF cr = Img.cropRect(src.getWidth(), src.getHeight(), aspect, crop);
        float k = ir.width() / src.getWidth();
        RectF v = new RectF(ir.left + cr.left * k, ir.top + cr.top * k, ir.left + cr.right * k, ir.top + cr.bottom * k);
        c.drawRect(ir.left, ir.top, ir.right, v.top, dim);
        c.drawRect(ir.left, v.bottom, ir.right, ir.bottom, dim);
        c.drawRect(ir.left, v.top, v.left, v.bottom, dim);
        c.drawRect(v.right, v.top, ir.right, v.bottom, dim);
        line.setColor(0xFFFFFFFF);
        line.setStrokeWidth(Ui.dp(2));
        c.drawRect(v, line);
        line.setStrokeWidth(Ui.dp(0.8f));
        line.setColor(0x88FFFFFF);
        for (int i = 1; i < 3; i++) {
            c.drawLine(v.left + v.width() * i / 3, v.top, v.left + v.width() * i / 3, v.bottom, line);
            c.drawLine(v.left, v.top + v.height() * i / 3, v.right, v.top + v.height() * i / 3, line);
        }
        Paint h = new Paint(1);
        h.setColor(0xFFFFFFFF);
        float hs = Ui.dp(5);
        for (float[] q : new float[][]{{v.left, v.top}, {v.right, v.top}, {v.left, v.bottom}, {v.right, v.bottom}})
            c.drawRect(q[0] - hs, q[1] - hs, q[0] + hs, q[1] + hs, h);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (src == null) return true;
        int act = e.getActionMasked();
        getParent().requestDisallowInterceptTouchEvent(true);
        RectF ir = imgRect();
        if (act == 0 || act == 5 || act == 6) {
            pointers = e.getPointerCount() - (act == 6 ? 1 : 0);
            int keep = act == 6 && e.getActionIndex() == 0 ? 1 : 0;
            lastX = e.getX(keep);
            lastY = e.getY(keep);
            if (e.getPointerCount() >= 2) lastDist = dist(e);
            return true;
        }
        if (act == 2) {
            if (e.getPointerCount() >= 2 && pointers >= 2) {
                float d = dist(e);
                if (lastDist > 0) crop.zoom = Math.max(1f, Math.min(6f, crop.zoom * d / lastDist));
                lastDist = d;
            } else {
                float dx = e.getX() - lastX, dy = e.getY() - lastY;
                crop.cx += dx / ir.width();
                crop.cy += dy / ir.height();
                lastX = e.getX();
                lastY = e.getY();
            }
            // keep the centre consistent with the clamped window
            RectF cr = Img.cropRect(src.getWidth(), src.getHeight(), aspect, crop);
            crop.cx = cr.centerX() / src.getWidth();
            crop.cy = cr.centerY() / src.getHeight();
            invalidate();
            return true;
        }
        if (act == 1 || act == 3) {
            pointers = 0;
            if (listener != null) listener.changed();
        }
        return true;
    }

    static float dist(MotionEvent e) {
        float dx = e.getX(0) - e.getX(1), dy = e.getY(0) - e.getY(1);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
}
