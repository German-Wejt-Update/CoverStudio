package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** Example picture for trying frames, logos and animations before the user has their own. */
public final class Sample {
    private Sample() {}

    public static Bitmap scene(int w, int h, int seed) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(1);
        int[][] skies = {{0xFF1B1446, 0xFF7A2E6E, 0xFFF08A4B}, {0xFF071B33, 0xFF1E5A7A, 0xFF9ED6C9}, {0xFF190B2B, 0xFF5B2A86, 0xFFE05A8A}};
        int[] sk = skies[Math.abs(seed) % 3];
        p.setShader(new LinearGradient(0, 0, 0, h * 0.75f, sk, new float[]{0, 0.55f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        java.util.Random r = new java.util.Random(seed);
        float u = Math.min(w, h);
        for (int i = 0; i < 160; i++) {
            p.setColor(((60 + r.nextInt(190)) << 24) | 0xFFFFFF);
            c.drawCircle(r.nextFloat() * w, r.nextFloat() * h * 0.45f, Math.max(0.6f, u / 900f) * (0.6f + r.nextFloat() * 1.6f), p);
        }
        float sx = w * 0.62f, sy = h * 0.42f;
        p.setShader(new RadialGradient(sx, sy, u * 0.45f, new int[]{0x99FFE2A8, 0x33FF9A60, 0x00FF9A60}, new float[]{0, 0.4f, 1}, Shader.TileMode.CLAMP));
        c.drawCircle(sx, sy, u * 0.45f, p);
        p.setShader(null);
        p.setColor(0xFFFFE9C2);
        c.drawCircle(sx, sy, u * 0.11f, p);
        int[] layers = {0xFF4A2A63, 0xFF341E4E, 0xFF22143A, 0xFF120A22};
        for (int L = 0; L < 4; L++) {
            Path m = new Path();
            float base = h * (0.52f + L * 0.09f);
            m.moveTo(0, h);
            m.lineTo(0, base);
            float x = 0;
            java.util.Random rr = new java.util.Random(seed * 31L + L);
            while (x < w) {
                float step = u * (0.05f + rr.nextFloat() * 0.12f);
                float peak = base - u * (0.04f + rr.nextFloat() * (0.2f - L * 0.035f));
                m.lineTo(x + step / 2, peak);
                x += step;
                m.lineTo(x, base - u * 0.02f * rr.nextFloat());
            }
            m.lineTo(w, h);
            m.close();
            p.setColor(layers[L]);
            c.drawPath(m, p);
            p.setShader(new LinearGradient(0, base - u * 0.05f, 0, base + u * 0.08f, 0x33FFC8E0, 0x00FFC8E0, Shader.TileMode.CLAMP));
            c.drawRect(0, base - u * 0.05f, w, base + u * 0.08f, p);
            p.setShader(null);
        }
        float fx = w * 0.42f, fy = h * 0.83f, fs = u * 0.16f;
        p.setColor(0xFF07040E);
        Path rock = new Path();
        rock.moveTo(fx - fs * 1.4f, h); rock.lineTo(fx - fs * 0.9f, fy + fs * 0.05f); rock.lineTo(fx + fs * 0.6f, fy); rock.lineTo(fx + fs * 1.6f, h); rock.close();
        c.drawPath(rock, p);
        c.drawRect(fx - fs * 0.09f, fy - fs * 0.62f, fx + fs * 0.09f, fy, p);
        c.drawCircle(fx, fy - fs * 0.72f, fs * 0.1f, p);
        Path cape = new Path();
        cape.moveTo(fx - fs * 0.08f, fy - fs * 0.6f); cape.lineTo(fx - fs * 0.38f, fy - fs * 0.05f); cape.lineTo(fx - fs * 0.05f, fy - fs * 0.1f); cape.close();
        c.drawPath(cape, p);
        p.setStrokeWidth(fs * 0.03f);
        c.drawLine(fx + fs * 0.08f, fy - fs * 0.45f, fx + fs * 0.42f, fy - fs * 1.05f, p);
        return b;
    }
}
