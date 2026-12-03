package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/** Text-logo templates drawn from scratch: type a title, get a transparent PNG logo. */
public final class LogoTpl {
    private LogoTpl() {}

    public static final String[] IDS = {"metal", "neon", "pixel", "gold", "comic", "arcade", "horror", "minimal"};
    public static final String[] NAMES = {"Металл", "Неон", "Пиксель 8-bit", "Золото", "Комикс", "Аркада", "Хоррор", "Минимал"};

    /** Renders the title in a style; accent = custom main colour (0 = style default). */
    public static Bitmap render(String title, String style, int size, int accent) {
        String s = title == null || title.trim().isEmpty() ? "MY GAME" : title.trim();
        if (style.startsWith("font:")) return own(s, MyStyles.typeface(style.substring(5)), size, accent);
        if (!style.equals("minimal")) s = s.toUpperCase();
        if (style.equals("pixel")) return pixel(s, size, accent);
        Paint p = new Paint(1);
        Typeface tf;
        switch (style) {
            case "horror": tf = Typeface.create(Typeface.SERIF, 1); break;
            case "minimal": tf = Typeface.create("sans-serif-light", 0); break;
            default: tf = Typeface.create(Typeface.SANS_SERIF, 1);
        }
        p.setTypeface(tf);
        p.setTextSize(size);
        if (style.equals("minimal")) p.setLetterSpacing(0.35f);
        if (style.equals("comic")) p.setTextSkewX(-0.18f);
        float tw = p.measureText(s);
        int pad = (int) (size * 0.45f);
        int W = (int) tw + pad * 2, H = (int) (size * 1.6f) + pad;
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float x = pad, y = H / 2f - (p.descent() + p.ascent()) / 2f;
        float top = y + p.ascent(), bot = y + p.descent();
        Paint st = new Paint(p);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeJoin(Paint.Join.ROUND);
        switch (style) {
            case "metal":
                st.setColor(0xFF14101E); st.setStrokeWidth(size * 0.09f);
                c.drawText(s, x, y, st);
                // the chosen colour turns the chrome into a metal of that colour (none chosen — silver, as before)
                p.setShader(new LinearGradient(0, top, 0, bot, accent != 0 ? new int[]{mix(accent, 0xFFFFFFFF, 0.85f), mix(accent, 0xFFFFFFFF, 0.3f), mix(accent, 0xFF000000, 0.5f), mix(accent, 0xFFFFFFFF, 0.6f)}
                        : new int[]{0xFFFAFAFF, 0xFFB4BCC8, 0xFF5A5F6E, 0xFFDCE1EB},
                        new float[]{0f, 0.48f, 0.52f, 1f}, Shader.TileMode.CLAMP));
                c.drawText(s, x, y, p);
                break;
            case "gold":
                st.setColor(accent != 0 ? mix(accent, 0xFF000000, 0.85f) : 0xFF2A1606); st.setStrokeWidth(size * 0.09f);
                c.drawText(s, x, y, st);
                p.setShader(new LinearGradient(0, top, 0, bot, accent != 0 ? new int[]{mix(accent, 0xFFFFFFFF, 0.7f), accent, mix(accent, 0xFF000000, 0.4f), mix(accent, 0xFFFFFFFF, 0.45f)}
                        : new int[]{0xFFFFF0AA, 0xFFDCA028, 0xFF965A14, 0xFFFFD26E},
                        new float[]{0f, 0.5f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                c.drawText(s, x, y, p);
                break;
            case "arcade":
                Paint sh = new Paint(p);
                sh.setColor(0xFF1A0A2A);
                c.drawText(s, x + size * 0.06f, y + size * 0.06f, sh);
                st.setColor(0xFF1A0A2A); st.setStrokeWidth(size * 0.08f);
                c.drawText(s, x, y, st);
                p.setShader(new LinearGradient(0, top, 0, bot, accent != 0 ? new int[]{accent, mix(accent, 0xFFFFFFFF, 0.6f)} : new int[]{0xFFFF5AC8, 0xFFFF8C3C, 0xFFFFE65A},
                        null, Shader.TileMode.CLAMP));
                c.drawText(s, x, y, p);
                break;
            case "neon": {
                int col = accent != 0 ? accent : 0xFF00E6FF;
                Paint g = new Paint(p);
                g.setColor(col);
                g.setStyle(Paint.Style.FILL_AND_STROKE);
                g.setStrokeWidth(size * 0.05f);
                g.setMaskFilter(new BlurMaskFilter(size * 0.16f, BlurMaskFilter.Blur.NORMAL));
                c.drawText(s, x, y, g);
                g.setMaskFilter(new BlurMaskFilter(size * 0.06f, BlurMaskFilter.Blur.NORMAL));
                c.drawText(s, x, y, g);
                p.setColor(mix(col, 0xFFFFFFFF, accent != 0 ? 0.35f : 0.75f));   // the letters take the chosen colour too
                c.drawText(s, x, y, p);
                break;
            }
            case "comic":
                Paint sd = new Paint(p);
                sd.setColor(0xFF000000);
                sd.setStyle(Paint.Style.FILL_AND_STROKE);
                sd.setStrokeWidth(size * 0.09f);
                c.drawText(s, x + size * 0.07f, y + size * 0.07f, sd);
                st.setColor(0xFF0F0F0F); st.setStrokeWidth(size * 0.09f);
                c.drawText(s, x, y, st);
                p.setColor(accent != 0 ? accent : 0xFFFFDC28);
                c.drawText(s, x, y, p);
                break;
            case "horror": {
                Paint g = new Paint(p);
                g.setColor(accent != 0 ? mix(accent, 0xFF000000, 0.3f) : 0xFFB40000);
                g.setMaskFilter(new BlurMaskFilter(size * 0.1f, BlurMaskFilter.Blur.NORMAL));
                c.drawText(s, x, y, g);
                p.setShader(new LinearGradient(0, top, 0, bot, new int[]{accent != 0 ? accent : 0xFFE62828, accent != 0 ? mix(accent, 0xFF000000, 0.65f) : 0xFF5A0000}, null, Shader.TileMode.CLAMP));
                c.drawText(s, x, y, p);
                // drips under some letters
                Paint d = new Paint(1);
                d.setColor(accent != 0 ? mix(accent, 0xFF000000, 0.4f) : 0xFF8A0606);
                java.util.Random r = new java.util.Random(s.hashCode());
                float[] adv = new float[s.length()];
                p.getTextWidths(s, adv);
                float cx = x;
                for (int i = 0; i < s.length(); i++) {
                    if (s.charAt(i) != ' ' && r.nextFloat() < 0.45f) {
                        float dx = cx + adv[i] * (0.3f + 0.4f * r.nextFloat()), len = size * (0.1f + 0.25f * r.nextFloat()), dw = size * 0.075f;
                        c.drawRoundRect(new RectF(dx - dw / 2, y - size * 0.12f, dx + dw / 2, y + len), dw / 2, dw / 2, d);
                        c.drawCircle(dx, y + len, dw * 0.75f, d);
                    }
                    cx += adv[i];
                }
                break;
            }
            default: // minimal
                p.setColor(accent != 0 ? accent : 0xFFFFFFFF);
                c.drawText(s, x, y, p);
        }
        return Img.trim(b);
    }

    /** an own style (a font added by the user): the letters in the chosen colour with a dark outline and a soft shadow */
    static Bitmap own(String s, Typeface tf, int size, int accent) {
        Paint p = new Paint(1);
        p.setTypeface(tf == null ? Typeface.DEFAULT_BOLD : tf);
        p.setTextSize(size);
        float tw = p.measureText(s);
        int pad = (int) (size * 0.45f);
        int W = Math.max(1, (int) tw + pad * 2), H = (int) (size * 1.7f) + pad;
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float x = pad, y = H / 2f - (p.descent() + p.ascent()) / 2f;
        Paint sh = new Paint(p);
        sh.setColor(0x99000000);
        sh.setMaskFilter(new BlurMaskFilter(size * 0.06f, BlurMaskFilter.Blur.NORMAL));
        c.drawText(s, x + size * 0.04f, y + size * 0.06f, sh);
        Paint st = new Paint(p);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeJoin(Paint.Join.ROUND);
        st.setStrokeWidth(size * 0.07f);
        st.setColor(0xFF111015);
        c.drawText(s, x, y, st);
        p.setColor(accent != 0 ? accent : 0xFFFFFFFF);
        c.drawText(s, x, y, p);
        return Img.trim(b);
    }

    static Bitmap pixel(String s, int size, int accent) {
        int ps = Math.max(10, size / 7);              // tiny glyph height in "pixels"
        Paint p = new Paint(0);                        // no anti-aliasing: hard pixels
        p.setTypeface(Typeface.create(Typeface.MONOSPACE, 1));
        p.setTextSize(ps);
        int tw = (int) p.measureText(s) + 4, th = (int) (ps * 1.5f);
        Bitmap small = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(small);
        float y = th / 2f - (p.descent() + p.ascent()) / 2f;
        p.setColor(0xFF1E143C);
        c.drawText(s, 3, y + 1, p);
        p.setColor(accent != 0 ? accent : 0xFF78FF8C);
        c.drawText(s, 2, y, p);
        // hard threshold of alpha to keep pixels crisp
        int[] px = new int[tw * th];
        small.getPixels(px, 0, tw, 0, 0, tw, th);
        for (int i = 0; i < px.length; i++) px[i] = (px[i] >>> 24) > 110 ? (px[i] | 0xFF000000) : 0;
        small.setPixels(px, 0, tw, 0, 0, tw, th);
        int k = Math.max(2, size / ps * 1);
        Bitmap big = Bitmap.createBitmap(tw * k, th * k, Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(big);
        Paint np = new Paint(0);
        np.setFilterBitmap(false);
        bc.drawBitmap(small, new Rect(0, 0, tw, th), new RectF(0, 0, tw * k, th * k), np);
        small.recycle();
        return Img.trim(big);
    }

    static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
