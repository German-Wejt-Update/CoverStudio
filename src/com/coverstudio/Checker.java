package com.coverstudio;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Checkerboard background that marks transparency. */
public class Checker extends Drawable {
    final Paint p = new Paint();

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float s = Ui.dp(8);
        c.save();
        c.clipRect(b);
        for (float y = b.top; y < b.bottom; y += s)
            for (float x = b.left; x < b.right; x += s) {
                boolean odd = ((((int) ((x - b.left) / s)) + ((int) ((y - b.top) / s))) & 1) == 0;
                p.setColor(odd ? 0xFF2A2F3B : 0xFF1C2029);
                c.drawRect(x, y, x + s, y + s, p);
            }
        c.restore();
    }

    @Override
    public void setAlpha(int a) {}

    @Override
    public void setColorFilter(ColorFilter f) {}

    @Override
    public int getOpacity() { return -1; }
}
