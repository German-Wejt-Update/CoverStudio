package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.io.File;

/**
 * Platform box templates drawn from scratch: top band, diagonal corner, left spine, game case, cartridge, poster.
 * They copy the layout of real boxes but never the official logos: the badge slot shows a plain-text label, or a
 * picture the user adds for that template (files/badges/&lt;id&gt;.png). Landscape sizes (Wide, Hero) automatically turn
 * a top band into a left spine with vertical text, like the wide covers on SteamGridDB.
 */
public final class Frames {
    private Frames() {}

    public static final int BAND = 0, SPINE = 1, BOTTOM = 2, BORDER = 3, CART = 4, CORNER = 5, CASE = 6, POSTER = 7, CINEMA = 8, BADGE = 9, IMG_TOP = 10, IMG_SIDE = 11, IMG_CORNER = 12, IMG_FRAME = 13, IMG_SLIM = 14;
    /** old ids from version 1.x */
    public static final int TOP = BAND;

    public static final class Style {
        public final String id, name, cat, label;
        public final int band, text, border, layout;
        /** italic label (PS2 / Xbox-like boxes) */
        boolean italic;
        /** thin accent line under the band */
        int accent;

        Style(String id, String name, String cat, int layout, int band, int text, int border, String label) {
            this.id = id; this.name = name; this.cat = cat; this.layout = layout; this.band = band; this.text = text;
            this.border = border; this.label = label;
        }

        Style it() { italic = true; return this; }

        Style acc(int c) { accent = c; return this; }

        /** box-art strip pictures (assets plat/<img>_h.png, _v.png) */
        String img;

        Style img(String n) { img = n; return this; }

        public boolean isArt() { return img != null; }
    }

    public static final String[] CATS = {"Все", "Sony", "Nintendo", "Sega", "Xbox", "ПК / Steam", "Постеры", "Мои"};

    public static final Style[] ALL = {
            // Sony — box-art strips, corner and frame with the platform icon
            new Style("ps1t", "PS1 · полоса", "Sony", IMG_TOP, 0xFF0A0A0A, 0, 0, "").img("ps1"),
            new Style("ps1", "PS1 · корешок", "Sony", IMG_SIDE, 0xFF0A0A0A, 0, 0, "").img("ps1"),
            new Style("ps1c", "PS1 · уголок", "Sony", IMG_CORNER, 0xFF0A0A0A, 0, 0, "").img("ps1"),
            new Style("ps1f", "PS1 · рамка", "Sony", IMG_FRAME, 0xFF0A0A0A, 0, 0, "").img("ps1"),
            new Style("ps1v", "PS1 · плашка", "Sony", IMG_SLIM, 0, 0, 0, "").img("ps1"),
            new Style("ps2", "PS2 · полоса", "Sony", IMG_TOP, 0xFF1C2D5E, 0, 0, "").img("ps2"),
            new Style("ps2b", "PS2 · чёрный кейс", "Sony", IMG_TOP, 0xFF0B0B0D, 0, 0, "").img("ps2"),
            new Style("ps2s", "PS2 · корешок", "Sony", IMG_SIDE, 0xFF1C2D5E, 0, 0, "").img("ps2"),
            new Style("ps2c", "PS2 · уголок", "Sony", IMG_CORNER, 0xFF1C2D5E, 0, 0, "").img("ps2"),
            new Style("ps2f", "PS2 · рамка", "Sony", IMG_FRAME, 0xFF1C2D5E, 0, 0, "").img("ps2"),
            new Style("ps2v", "PS2 · плашка", "Sony", IMG_SLIM, 0, 0, 0, "").img("ps2"),
            new Style("ps3", "PS3 · полоса", "Sony", IMG_TOP, 0xFF101012, 0, 0, "").img("ps3"),
            new Style("ps3s", "PS3 · корешок", "Sony", IMG_SIDE, 0xFF101012, 0, 0, "").img("ps3"),
            new Style("ps3c", "PS3 · уголок", "Sony", IMG_CORNER, 0xFF101012, 0, 0, "").img("ps3"),
            new Style("ps3f", "PS3 · рамка", "Sony", IMG_FRAME, 0xFF101012, 0, 0, "").img("ps3"),
            new Style("ps3v", "PS3 · плашка", "Sony", IMG_SLIM, 0, 0, 0, "").img("ps3"),
            new Style("ps4", "PS4 · полоса", "Sony", IMG_TOP, 0xFF0F3E96, 0, 0, "").img("ps4"),
            new Style("ps4s", "PS4 · корешок", "Sony", IMG_SIDE, 0xFF0F3E96, 0, 0, "").img("ps4"),
            new Style("ps4c", "PS4 · уголок", "Sony", IMG_CORNER, 0xFF0F3E96, 0, 0, "").img("ps4"),
            new Style("ps4f", "PS4 · рамка", "Sony", IMG_FRAME, 0xFF0F3E96, 0, 0, "").img("ps4"),
            new Style("ps4v", "PS4 · плашка", "Sony", IMG_SLIM, 0, 0, 0, "").img("ps4"),
            new Style("psp", "PSP · полоса", "Sony", IMG_TOP, 0xFFC9CCD2, 0, 0, "").img("psp"),
            new Style("psps", "PSP · корешок", "Sony", IMG_SIDE, 0xFF2A2A2E, 0, 0, "").img("psp"),
            new Style("pspc", "PSP · уголок", "Sony", IMG_CORNER, 0xFF1E1E22, 0, 0, "").img("psp"),
            new Style("pspf", "PSP · рамка", "Sony", IMG_FRAME, 0xFF1E1E22, 0, 0, "").img("psp"),
            new Style("pspv", "PSP · плашка", "Sony", IMG_SLIM, 0, 0, 0, "").img("psp"),
            new Style("vita", "PS Vita · полоса", "Sony", IMG_TOP, 0xFF1F63C4, 0, 0, "").img("vita"),
            new Style("vitas", "PS Vita · корешок", "Sony", IMG_SIDE, 0xFF1F63C4, 0, 0, "").img("vita"),
            new Style("vitac", "PS Vita · уголок", "Sony", IMG_CORNER, 0xFF1F63C4, 0, 0, "").img("vita"),
            new Style("vitaf", "PS Vita · рамка", "Sony", IMG_FRAME, 0xFF1F63C4, 0, 0, "").img("vita"),
            new Style("vitav", "PS Vita · плашка", "Sony", IMG_SLIM, 0, 0, 0, "").img("vita"),
            // Nintendo — box-art strips, corner and frame with the platform icon
            new Style("switch", "Switch · полоса", "Nintendo", IMG_TOP, 0xFFE4E6EA, 0, 0, "").img("switch"),
            new Style("switchs", "Switch · корешок", "Nintendo", IMG_SIDE, 0xFFE4E6EA, 0, 0, "").img("switch"),
            new Style("switchc", "Switch · уголок", "Nintendo", IMG_CORNER, 0xFFE60012, 0, 0, "").img("switch"),
            new Style("switchf", "Switch · рамка", "Nintendo", IMG_FRAME, 0xFFE60012, 0, 0, "").img("switch"),
            new Style("switchv", "Switch · плашка", "Nintendo", IMG_SLIM, 0, 0, 0, "").img("switch"),
            new Style("wiiu", "Wii U · полоса", "Nintendo", IMG_TOP, 0xFF139BD3, 0, 0, "").img("wiiu"),
            new Style("wiius", "Wii U · корешок", "Nintendo", IMG_SIDE, 0xFF139BD3, 0, 0, "").img("wiiu"),
            new Style("wiiuc", "Wii U · уголок", "Nintendo", IMG_CORNER, 0xFF139BD3, 0, 0, "").img("wiiu"),
            new Style("wiiuf", "Wii U · рамка", "Nintendo", IMG_FRAME, 0xFF139BD3, 0, 0, "").img("wiiu"),
            new Style("wiiuv", "Wii U · плашка", "Nintendo", IMG_SLIM, 0, 0, 0, "").img("wiiu"),
            // Xbox — box-art strips, corner and frame with the platform icon
            new Style("xbox", "Xbox · полоса", "Xbox", IMG_TOP, 0xFF5FB52A, 0, 0, "").img("xbox"),
            new Style("xboxs", "Xbox · корешок", "Xbox", IMG_SIDE, 0xFF5FB52A, 0, 0, "").img("xbox"),
            new Style("xboxc", "Xbox · уголок", "Xbox", IMG_CORNER, 0xFF5FB52A, 0, 0, "").img("xbox"),
            new Style("xboxf", "Xbox · рамка", "Xbox", IMG_FRAME, 0xFF5FB52A, 0, 0, "").img("xbox"),
            new Style("x360", "Xbox 360 · полоса", "Xbox", IMG_TOP, 0xFF5DB82E, 0, 0, "").img("x360"),
            new Style("x360s", "Xbox 360 · корешок", "Xbox", IMG_SIDE, 0xFFF2F2F2, 0, 0, "").img("x360"),
            new Style("x360c", "Xbox 360 · уголок", "Xbox", IMG_CORNER, 0xFF5DB82E, 0, 0, "").img("x360"),
            new Style("x360f", "Xbox 360 · рамка", "Xbox", IMG_FRAME, 0xFF5DB82E, 0, 0, "").img("x360"),
            new Style("x360v", "Xbox 360 · плашка", "Xbox", IMG_SLIM, 0, 0, 0, "").img("x360"),
            // Steam
            new Style("steam", "Steam · рамка", "ПК / Steam", IMG_FRAME, 0xFF2A5A9A, 0, 0, "").img("steam"),
            new Style("steamc", "Steam · уголок", "ПК / Steam", IMG_CORNER, 0xFF2A5A9A, 0, 0, "").img("steam"),
            new Style("steamd", "Steam · тёмная рамка", "ПК / Steam", IMG_FRAME, 0xFF171A21, 0, 0, "").img("steam"),
            // drawn templates (no official logos inside — the badge slot takes your own picture)
            new Style("ps5", "PS5", "Sony", BAND, 0xFFF6F7F9, 0xFF101114, 0, "PS5").acc(0xFFD6D8DE),
            new Style("switch2", "Switch 2", "Nintendo", BAND, 0xFF131316, 0xFFFFFFFF, 0, "SWITCH 2").acc(0xFFE60012),
            new Style("wii", "Wii · кейс", "Nintendo", CASE, 0xFFF2F3F5, 0xFF8E9198, 0xFFDADCE0, "Wii"),
            new Style("gc", "GameCube", "Nintendo", BAND, 0xFF4E3A8E, 0xFFFFFFFF, 0, "GAMECUBE").acc(0xFF0C0C0C),
            new Style("n64", "N64", "Nintendo", BORDER, 0xFF0D0D0D, 0xFFFFFFFF, 0xFFD4202A, "NINTENDO 64"),
            new Style("snes", "SNES", "Nintendo", BOTTOM, 0xFFBEBEC6, 0xFF4B3592, 0, "SUPER NES").acc(0xFF4B3592),
            new Style("nes", "NES", "Nintendo", BOTTOM, 0xFF141414, 0xFFE8E8E8, 0, "NES").acc(0xFFD8262E),
            new Style("gb", "Game Boy", "Nintendo", CART, 0xFFA9ACA4, 0xFF2E3230, 0xFF8F928A, "GAME BOY"),
            new Style("gbc", "GB Color", "Nintendo", CART, 0xFF6A3FA0, 0xFFFFFFFF, 0xFF55308A, "GAME BOY COLOR"),
            new Style("gba", "GBA", "Nintendo", CART, 0xFF3E3482, 0xFFFFFFFF, 0xFF2F2766, "GAME BOY ADVANCE"),
            new Style("ds", "DS · корешок", "Nintendo", SPINE, 0xFFF4F4F6, 0xFF2A2A2E, 0, "NINTENDO DS"),
            new Style("3ds", "3DS", "Nintendo", BAND, 0xFFF4F4F6, 0xFFD3202A, 0, "3DS").acc(0xFFD3202A),
            // Sega
            new Style("md", "Mega Drive", "Sega", BAND, 0xFF101010, 0xFFF0F0F0, 0, "MEGA DRIVE").acc(0xFFD52B2B),
            new Style("saturn", "Saturn", "Sega", SPINE, 0xFF15151A, 0xFFC4C8D4, 0, "SATURN"),
            new Style("dc", "Dreamcast", "Sega", SPINE, 0xFFF6F6F6, 0xFFE8641E, 0, "DREAMCAST"),
            new Style("xone", "Xbox One", "Xbox", BAND, 0xFF107C10, 0xFFFFFFFF, 0, "XBOX ONE"),
            new Style("xs", "Xbox Series", "Xbox", BAND, 0xFF0B0B0B, 0xFFFFFFFF, 0, "XBOX SERIES X|S").acc(0xFF107C10),
            // PC
            new Style("deck", "Steam Deck", "ПК / Steam", CORNER, 0xFF1A9FFF, 0xFFFFFFFF, 0, "DECK"),
            new Style("pc", "ПК", "ПК / Steam", BAND, 0xFF0E0E10, 0xFFFFFFFF, 0, "PC").acc(0xFF3D8BFF),
            new Style("arcade", "Аркада", "ПК / Steam", BORDER, 0xFFD21E8C, 0xFFFFFFFF, 0xFFFFD23C, "ARCADE"),
            // posters
            new Style("poster", "Постер · белый", "Постеры", POSTER, 0xFFFFFFFF, 0xFF111111, 0, ""),
            new Style("posterb", "Постер · чёрный", "Постеры", POSTER, 0xFF0B0B0C, 0xFFFFFFFF, 0, ""),
            new Style("cinema", "Кино", "Постеры", CINEMA, 0xFF000000, 0xFFFFFFFF, 0, ""),
            new Style("badge", "Только значок", "Постеры", BADGE, 0xE6101216, 0xFFFFFFFF, 0, "PC"),
    };

    public static Style byId(String id) {
        if (id == null) return null;
        for (Style s : ALL) if (s.id.equals(id)) return s;
        return null;
    }

    /** landscape covers (wide / hero) get a left spine instead of a top band */
    static boolean land(int w, int h) { return w > h * 1.15f; }

    static int effLayout(Style s, int w, int h) {
        if (s.layout == IMG_TOP) return land(w, h) ? IMG_SIDE : IMG_TOP;
        if (land(w, h) && (s.layout == BAND || s.layout == BOTTOM || s.layout == CART)) return SPINE;
        return s.layout;
    }

    static float bandH(int w, int h) { return Math.min(w, h) * 0.115f; }

    static float spineW(int w, int h) { return Math.min(w, h) * (land(w, h) ? 0.15f : 0.105f); }

    /** Area of the picture left free by the frame (the "window"). */
    public static RectF window(Style s, int w, int h) {
        float u = Math.min(w, h), bh = bandH(w, h);
        switch (effLayout(s, w, h)) {
            case IMG_TOP: return new RectF(0, artBand(s, w), w, h);
            case IMG_SIDE: return new RectF(artSpine(s, h), 0, w, h);
            case IMG_FRAME: { float t = frameT(w, h); return new RectF(t, t, w - t, h - t); }
            case IMG_CORNER: return new RectF(0, 0, w, h);
            case IMG_SLIM: return new RectF(slimW(w, h), 0, w, h);
            case BAND: return new RectF(0, bh, w, h);
            case BOTTOM: return new RectF(0, 0, w, h - bh);
            case SPINE: return new RectF(spineW(w, h), 0, w, h);
            case CART: { float m = u * 0.07f; return new RectF(m, bh * 1.35f, w - m, h - m); }
            case CASE: { float r = u * 0.045f; return new RectF(r * 1.6f, r + bh, w - r, h - r); }
            case POSTER: { float m = u * 0.04f; return new RectF(m, m, w - u * 0.13f, h - m); }
            case CINEMA: return new RectF(0, h * 0.1f, w, h * 0.9f);
            case BORDER: { float m = u * 0.035f; return new RectF(m, m, w - m, h - m); }
            default: return new RectF(0, 0, w, h);
        }
    }

    public static void draw(Canvas c, Style s, int w, int h, int bandColor, int textColor, String label) {
        draw(c, s, w, h, bandColor, textColor, label, null);
    }

    /**
     * Draws the frame over a w x h canvas. band/text colours and label may be overridden (0 / null = default).
     * badge: the user's own picture for the badge slot (null = text label).
     */
    public static void draw(Canvas c, Style s, int w, int h, int bandColor, int textColor, String label, Bitmap badge) {
        int band = bandColor != 0 ? bandColor : s.band, txt = textColor != 0 ? textColor : s.text;
        String lab = label != null && label.length() > 0 ? label : s.label;
        float u = Math.min(w, h), bh = bandH(w, h);
        Paint p = new Paint(1);
        Paint t = textPaint(s, txt);
        int accent = bandColor != 0 ? 0 : s.accent;
        switch (effLayout(s, w, h)) {
            case IMG_TOP: case IMG_SIDE: {
                drawArt(c, s, w, h, effLayout(s, w, h) == IMG_SIDE);
                break;
            }
            case IMG_CORNER: {
                drawCorner(c, s, w, h);
                break;
            }
            case IMG_SLIM: {
                drawSlim(c, s, w, h);
                break;
            }
            case IMG_FRAME: {
                drawIconFrame(c, s, w, h);
                break;
            }
            case BAND: {
                shade(c, p, 0, 0, w, bh, band);
                if (accent != 0) { p.setShader(null); p.setColor(accent); c.drawRect(0, bh - u * 0.008f, w, bh, p); }
                shadowUnder(c, p, 0, bh, w, u * 0.03f);
                slot(c, t, lab, badge, new RectF(u * 0.045f, bh * 0.16f, w * 0.8f, bh * 0.84f), 0, false);
                break;
            }
            case BOTTOM: {
                shade(c, p, 0, h - bh, w, h, band);
                if (accent != 0) { p.setShader(null); p.setColor(accent); c.drawRect(0, h - bh, w, h - bh + u * 0.008f, p); }
                slot(c, t, lab, badge, new RectF(u * 0.045f, h - bh * 0.84f, w * 0.8f, h - bh * 0.16f), 0, false);
                break;
            }
            case SPINE: {
                float sw = spineW(w, h);
                p.setColor(0xFF000000);
                p.setShader(new LinearGradient(0, 0, sw, 0, new int[]{lighter(band, 0.12f), band, darker(band, 0.82f)}, new float[]{0, 0.55f, 1}, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, sw, h, p);
                p.setShader(null);
                p.setColor(accent != 0 ? accent : darker(band, 0.6f));
                c.drawRect(sw - u * 0.006f, 0, sw, h, p);
                shadowRight(c, p, sw, 0, u * 0.03f, h);
                // vertical text, read bottom → top, starting near the bottom like a real spine
                float pad = sw * 0.17f;
                if (badge != null) slot(c, t, lab, badge, new RectF(pad, h * 0.05f, sw - pad, h * 0.5f), -90, true);
                else slot(c, t, lab, null, new RectF(pad, h * 0.04f, sw - pad, h * 0.96f), -90, true);
                break;
            }
            case CORNER: {
                float k = u * 0.42f;
                Path tri = new Path();
                tri.moveTo(0, 0); tri.lineTo(k * 1.25f, 0); tri.lineTo(0, k * 1.25f); tri.close();
                p.setColor(0x40000000);
                c.save(); c.translate(u * 0.008f, u * 0.008f); c.drawPath(tri, p); c.restore();
                p.setColor(0xFF000000);
                p.setShader(new LinearGradient(0, 0, k, k, lighter(band, 0.1f), darker(band, 0.85f), Shader.TileMode.CLAMP));
                c.drawPath(tri, p);
                p.setShader(null);
                // the label follows the diagonal
                c.save();
                c.translate(k * 0.36f, k * 0.36f);
                c.rotate(-45);
                slot(c, t, lab, badge, new RectF(-k * 0.42f, -k * 0.13f, k * 0.42f, k * 0.13f), 0, true);
                c.restore();
                break;
            }
            case CASE: {
                RectF win = window(s, w, h);
                int rim = s.border != 0 && bandColor == 0 ? s.border : darker(band, 0.85f);
                Path fr = new Path();
                fr.setFillType(Path.FillType.EVEN_ODD);
                fr.addRect(0, 0, w, h, Path.Direction.CW);
                fr.addRoundRect(win, u * 0.018f, u * 0.018f, Path.Direction.CW);
                p.setColor(0xFF000000);
                p.setShader(new LinearGradient(0, 0, w, 0, new int[]{lighter(rim, 0.18f), rim, darker(rim, 0.9f)}, new float[]{0, 0.1f, 1}, Shader.TileMode.CLAMP));
                c.drawPath(fr, p);
                p.setShader(null);
                // hinge on the left edge
                p.setColor(0x33000000);
                c.drawRect(win.left * 0.42f, 0, win.left * 0.52f, h, p);
                p.setColor(0x33FFFFFF);
                c.drawRect(win.left * 0.3f, 0, win.left * 0.38f, h, p);
                // coloured band inside the case
                shade(c, p, win.left, win.top - bh * 0.02f, win.right, win.top + bh * 0.78f, band);
                slot(c, t, lab, badge, new RectF(win.left + u * 0.035f, win.top + bh * 0.13f, win.right - u * 0.2f, win.top + bh * 0.63f), 0, false);
                // window rim highlight
                Paint st = new Paint(1);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(Math.max(1, u * 0.004f));
                st.setColor(0x66FFFFFF);
                c.drawRoundRect(win, u * 0.018f, u * 0.018f, st);
                break;
            }
            case CART: {
                float m = u * 0.07f;
                RectF win = window(s, w, h);
                Path fr = new Path();
                fr.setFillType(Path.FillType.EVEN_ODD);
                fr.addRect(0, 0, w, h, Path.Direction.CW);
                fr.addRoundRect(win, m * 0.5f, m * 0.5f, Path.Direction.CW);
                p.setColor(0xFF000000);
                p.setShader(new LinearGradient(0, 0, 0, h, lighter(band, 0.08f), darker(band, 0.88f), Shader.TileMode.CLAMP));
                c.drawPath(fr, p);
                p.setShader(null);
                // grip ridges at the top
                p.setColor(s.border != 0 ? s.border : darker(band, 0.8f));
                for (int i = 0; i < 5; i++) c.drawRect(w * 0.18f, m * 0.25f + i * m * 0.16f, w * 0.82f, m * 0.25f + i * m * 0.16f + m * 0.07f, p);
                slot(c, t, lab, badge, new RectF(m, m * 1.15f, w - m, win.top - m * 0.25f), 0, true);
                break;
            }
            case POSTER: {
                RectF win = window(s, w, h);
                Path fr = new Path();
                fr.setFillType(Path.FillType.EVEN_ODD);
                fr.addRect(0, 0, w, h, Path.Direction.CW);
                fr.addRect(win, Path.Direction.CCW);
                p.setColor(band);
                c.drawPath(fr, p);
                p.setColor(0x22000000);
                c.drawRect(win.left, win.top, win.right, win.top + u * 0.006f, p);
                // small square badge in the top-right corner, vertical title under it
                float sx = win.right + (w - win.right - u * 0.09f) / 2f;
                RectF sq = new RectF(sx, win.top, sx + u * 0.09f, win.top + u * 0.09f);
                if (badge != null) fit(c, badge, sq, 0);
                else {
                    p.setColor(txt);
                    c.drawRect(sq, p);
                    p.setColor(band);
                    float k = sq.width() * 0.22f;
                    c.drawRect(sq.left + k, sq.top + k, sq.right - k, sq.bottom - k, p);
                }
                if (lab.length() > 0) {
                    float cx = (win.right + w) / 2f;
                    t.setTextAlign(Paint.Align.LEFT);
                    c.save();
                    c.translate(cx, h - u * 0.05f);
                    c.rotate(-90);
                    t.setTextSize((w - win.right) * 0.6f);
                    fitText(t, lab, h - sq.bottom - u * 0.1f);
                    c.drawText(lab, 0, -(t.descent() + t.ascent()) / 2f, t);
                    c.restore();
                }
                break;
            }
            case CINEMA: {
                p.setColor(band);
                c.drawRect(0, 0, w, h * 0.1f, p);
                c.drawRect(0, h * 0.9f, w, h, p);
                if (lab.length() > 0) slot(c, t, lab, badge, new RectF(w * 0.1f, h * 0.915f, w * 0.9f, h * 0.985f), 0, true);
                else if (badge != null) slot(c, t, "", badge, new RectF(w * 0.3f, h * 0.915f, w * 0.7f, h * 0.985f), 0, true);
                break;
            }
            case BORDER: {
                float m = u * 0.035f;
                Path fr = new Path();
                fr.setFillType(Path.FillType.EVEN_ODD);
                fr.addRect(0, 0, w, h, Path.Direction.CW);
                fr.addRect(m, m, w - m, h - m, Path.Direction.CCW);
                p.setColor(band);
                c.drawPath(fr, p);
                if (s.border != 0 && bandColor == 0) {
                    p.setColor(s.border);
                    c.drawRect(m, m, w - m, m + u * 0.008f, p);
                }
                float bw2 = Math.min(w * 0.6f, u * 0.5f), bh2 = bh * 0.72f;
                RectF r = new RectF(m, h - m - bh2, m + bw2, h - m);
                p.setColor(band);
                c.drawRect(r, p);
                slot(c, t, lab, badge, new RectF(r.left + u * 0.02f, r.top + bh2 * 0.18f, r.right - u * 0.02f, r.bottom - bh2 * 0.12f), 0, false);
                break;
            }
            default: { // BADGE: a rounded pill in the top-left corner
                t.setTextSize(bh * 0.4f);
                float tw = badge != null ? bh * 0.5f * badge.getWidth() / Math.max(1f, badge.getHeight()) : t.measureText(lab);
                tw = Math.min(tw, w * 0.6f);
                RectF r = new RectF(u * 0.04f, u * 0.04f, u * 0.04f + tw + bh * 0.5f, u * 0.04f + bh * 0.7f);
                p.setColor(band);
                c.drawRoundRect(r, bh * 0.35f, bh * 0.35f, p);
                slot(c, t, lab, badge, new RectF(r.left + bh * 0.25f, r.top + bh * 0.1f, r.right - bh * 0.25f, r.bottom - bh * 0.1f), 0, true);
            }
        }
    }

    static Paint textPaint(Style s, int col) {
        Paint t = new Paint(1);
        t.setColor(col);
        t.setTypeface(Typeface.create(Typeface.SANS_SERIF, s.italic ? 3 : 1));
        t.setLetterSpacing(s.label.length() > 6 ? 0.08f : 0.03f);
        return t;
    }

    /**
     * Fills the badge slot: the user's picture (kept in proportion) or the text label.
     * rot = -90 draws along a vertical slot (reads bottom to top). centre=false aligns to the start of the slot.
     */
    static void slot(Canvas c, Paint t, String lab, Bitmap badge, RectF r, int rot, boolean centre) {
        c.save();
        if (rot != 0) {
            c.translate(r.centerX(), r.centerY());
            c.rotate(rot);
            float hw = r.height() / 2, hh = r.width() / 2;
            r = new RectF(-hw, -hh, hw, hh);
            centre = badge != null ? true : false;
        }
        if (badge != null) fit(c, badge, r, centre ? 0 : -1);
        else if (lab != null && lab.length() > 0) {
            t.setTextSize(r.height() * 0.9f);
            fitText(t, lab, r.width());
            float y = r.centerY() - (t.descent() + t.ascent()) / 2f;
            if (rot != 0) { t.setTextAlign(Paint.Align.LEFT); c.drawText(lab, r.left, y, t); }
            else if (centre) { t.setTextAlign(Paint.Align.CENTER); c.drawText(lab, r.centerX(), y, t); }
            else { t.setTextAlign(Paint.Align.LEFT); c.drawText(lab, r.left, y, t); }
        }
        c.restore();
    }

    /** Draws a picture inside a box without stretching. align: -1 start, 0 centre. */
    static void fit(Canvas c, Bitmap b, RectF r, int align) {
        float k = Math.min(r.width() / b.getWidth(), r.height() / b.getHeight());
        float bw = b.getWidth() * k, bh = b.getHeight() * k;
        float x = align < 0 ? r.left : r.centerX() - bw / 2, y = r.centerY() - bh / 2;
        c.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), new RectF(x, y, x + bw, y + bh), new Paint(2 | 1));
    }

    static void shade(Canvas c, Paint p, float l, float t, float r, float b, int col) {
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, t, 0, b, new int[]{lighter(col, 0.1f), col, darker(col, 0.86f)}, new float[]{0, 0.45f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(l, t, r, b, p);
        p.setShader(null);
    }

    static void shadowUnder(Canvas c, Paint p, float l, float t, float r, float hgt) {
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, t, 0, t + hgt, 0x55000000, 0x00000000, Shader.TileMode.CLAMP));
        c.drawRect(l, t, r, t + hgt, p);
        p.setShader(null);
    }

    static void shadowRight(Canvas c, Paint p, float l, float t, float wdt, float b) {
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(l, 0, l + wdt, 0, 0x55000000, 0x00000000, Shader.TileMode.CLAMP));
        c.drawRect(l, t, l + wdt, b, p);
        p.setShader(null);
    }

    static void fitText(Paint t, String s, float maxW) {
        float m = t.measureText(s);
        if (m > maxW && m > 0) t.setTextSize(t.getTextSize() * maxW / m);
    }

    static int darker(int c) { return darker(c, 0.7f); }

    static int darker(int c, float k) {
        int r = (int) (((c >> 16) & 255) * k), g = (int) (((c >> 8) & 255) * k), b = (int) ((c & 255) * k);
        return (c & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    static int lighter(int c, float k) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        r += (int) ((255 - r) * k); g += (int) ((255 - g) * k); b += (int) ((255 - b) * k);
        return (c & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------------ box-art strips

    /** Loads strip pictures (set by the app: assets/plat/&lt;name&gt;.png). */
    public interface Loader { Bitmap load(String name); }

    public static Loader loader;
    static final java.util.Map<String, Bitmap> art = new java.util.HashMap<>();

    static synchronized Bitmap art(String name) {
        if (art.containsKey(name)) return art.get(name);
        Bitmap b = null;
        try { if (loader != null) b = loader.load(name); } catch (Throwable ignored) {}
        art.put(name, b);
        return b;
    }

    static float rim(int w, int h) { return Math.max(2, Math.min(w, h) * 0.028f); }

    /** height of the top strip at width w (keeps the picture's proportions) */
    static float artBand(Style s, int w) {
        Bitmap b = art(s.img + "_h");
        return b == null ? w * 0.18f : w * b.getHeight() / (float) b.getWidth();
    }

    /** width of the side strip at height h */
    static float artSpine(Style s, int h) {
        Bitmap v = art(s.img + "_v");
        if (v != null) return h * v.getWidth() / (float) v.getHeight();
        Bitmap b = art(s.img + "_h");
        return b == null ? h * 0.14f : h * b.getHeight() / (float) b.getWidth();
    }

    static void drawArt(Canvas c, Style s, int w, int h, boolean side) {
        float u = Math.min(w, h);
        // no case rim: the photo goes right to the edges, only the strip / spine and its shadow are drawn
        RectF win = side ? new RectF(artSpine(s, h), 0, w, h) : new RectF(0, artBand(s, w), w, h);
        Paint p = new Paint(1);
        Paint bp = new Paint(2 | 1);
        if (!side) {
            Bitmap b = art(s.img + "_h");
            if (b != null) c.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), new RectF(0, 0, w, win.top), bp);
            shadowUnder(c, p, win.left, win.top, win.right, u * 0.025f);
        } else {
            Bitmap v = art(s.img + "_v");
            if (v != null) c.drawBitmap(v, new Rect(0, 0, v.getWidth(), v.getHeight()), new RectF(0, 0, win.left, h), bp);
            else {
                Bitmap b = art(s.img + "_h");
                if (b != null) {
                    c.save();
                    c.translate(0, h);
                    c.rotate(-90);
                    c.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), new RectF(0, 0, h, win.left), bp);
                    c.restore();
                }
            }
            shadowRight(c, p, win.left, win.top, u * 0.025f, win.bottom);
        }
    }

    /** rows of each strip (fractions of its height) that hold logos and must not be stretched */
    static final java.util.Map<String, float[]> FIXED = new java.util.HashMap<>();

    static {
        FIXED.put("ps1", new float[]{0, 0.13f, 0.64f, 1});
        FIXED.put("ps2", new float[]{0, 0.13f, 0.61f, 1});
        FIXED.put("ps3", new float[]{0, 0.13f, 0.69f, 1});
        FIXED.put("ps4", new float[]{0, 0.13f, 0.71f, 1});
        FIXED.put("psp", new float[]{0, 0.13f, 0.63f, 1});
        FIXED.put("vita", new float[]{0, 0.13f, 0.67f, 1});
        FIXED.put("switch", new float[]{0, 0.135f, 0.655f, 1});
        FIXED.put("wiiu", new float[]{0.37f, 0.63f});
        FIXED.put("x360", new float[]{0, 0.14f, 0.66f, 1});
    }

    static float slimW(int w, int h) { return Math.max(8, Math.min(w, h) * 0.1f); }

    /**
     * Thin vertical plate at the left edge (for covers with a big game logo): the strip keeps its logos in
     * proportion and only the plain parts between them are stretched to the full height. No rim.
     */
    static void drawSlim(Canvas c, Style s, int w, int h) {
        Bitmap v = art(s.img + "_v");
        if (v == null) return;
        float sw = slimW(w, h), k = sw / v.getWidth();
        int vh = v.getHeight();
        float[] fx = FIXED.containsKey(s.img) ? FIXED.get(s.img) : new float[0];
        float fixedPx = 0;
        for (int i = 0; i + 1 < fx.length; i += 2) fixedPx += (fx[i + 1] - fx[i]) * vh * k;
        float gapSrc = vh * k - fixedPx, gapDst = h - fixedPx;
        Paint bp = new Paint(2 | 1);
        Paint p = new Paint(1);
        if (gapDst <= 0 || gapSrc <= 1) {
            c.drawBitmap(v, new Rect(0, 0, v.getWidth(), vh), new RectF(0, 0, sw, h), bp);
        } else {
            float g = gapDst / gapSrc, y = 0, src = 0;
            java.util.List<float[]> parts = new java.util.ArrayList<>();   // {srcFrom, srcTo, stretch}
            for (int i = 0; i + 1 < fx.length; i += 2) {
                if (fx[i] > src) parts.add(new float[]{src, fx[i], 1});
                parts.add(new float[]{fx[i], fx[i + 1], 0});
                src = fx[i + 1];
            }
            if (src < 1) parts.add(new float[]{src, 1, 1});
            for (float[] pt : parts) {
                int s0 = Math.round(pt[0] * vh), s1 = Math.max(s0 + 1, Math.round(pt[1] * vh));
                float dh = (s1 - s0) * k * (pt[2] > 0 ? g : 1);
                c.drawBitmap(v, new Rect(0, s0, v.getWidth(), s1), new RectF(0, y, sw, y + dh + 0.6f), bp);
                y += dh;
            }
        }
        if (!"wiiu".equals(s.img)) shadowRight(c, p, sw, 0, Math.min(w, h) * 0.02f, h);
    }

    static float frameT(int w, int h) { return Math.max(3, Math.min(w, h) * 0.04f); }

    /** Draws the platform icon inside a box, upright and in proportion. */
    static void icon(Canvas c, Style s, RectF box) {
        Bitmap b = art(s.img + "_i");
        if (b != null) fit(c, b, box, 0);
    }

    /** Diagonal corner in the platform colour with its icon (like Switch boxes), top-left. */
    static void drawCorner(Canvas c, Style s, int w, int h) {
        float u = Math.min(w, h), L = u * 0.34f, line = Math.max(1.5f, u * 0.012f);
        Paint p = new Paint(1);
        // white edge stripe along the diagonal, then the coloured triangle
        Path edge = new Path();
        float e = L + line * 2.2f;
        edge.moveTo(0, 0); edge.lineTo(e, 0); edge.lineTo(0, e); edge.close();
        p.setColor(0x40000000);
        c.save(); c.translate(u * 0.006f, u * 0.006f); c.drawPath(edge, p); c.restore();
        p.setColor(0xF2FFFFFF);
        c.drawPath(edge, p);
        Path tri = new Path();
        tri.moveTo(0, 0); tri.lineTo(L, 0); tri.lineTo(0, L); tri.close();
        p.setShader(new LinearGradient(0, 0, L * 0.7f, L * 0.7f, lighter(s.band, 0.12f), darker(s.band, 0.82f), Shader.TileMode.CLAMP));
        c.drawPath(tri, p);
        p.setShader(null);
        // icon sits in the corner, clear of the diagonal
        Bitmap b = art(s.img + "_i");
        float wide = b == null ? 1 : b.getWidth() / (float) b.getHeight();
        float bh = wide > 2 ? L * 0.16f : L * 0.36f, bw = Math.min(L * 0.5f, bh * wide);
        float m = L * 0.1f;
        icon(c, s, new RectF(m, m, m + bw, m + bh));
    }

    /** Coloured frame around the picture with the platform icon on the top-left corner (like Steam covers). */
    static void drawIconFrame(Canvas c, Style s, int w, int h) {
        float t = frameT(w, h), u = Math.min(w, h);
        Paint p = new Paint(1);
        Path fr = new Path();
        fr.setFillType(Path.FillType.EVEN_ODD);
        fr.addRect(0, 0, w, h, Path.Direction.CW);
        fr.addRect(t, t, w - t, h - t, Path.Direction.CCW);
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, 0, w * 0.3f, h, new int[]{lighter(s.band, 0.12f), s.band, darker(s.band, 0.78f)}, new float[]{0, 0.5f, 1}, Shader.TileMode.CLAMP));
        c.drawPath(fr, p);
        p.setShader(null);
        // thin dark line where the picture starts
        Paint st = new Paint(1);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeWidth(Math.max(1, u * 0.006f));
        st.setColor(0x99000000);
        c.drawRect(t, t, w - t, h - t, st);
        Bitmap b = art(s.img + "_i");
        float wide = b == null ? 1 : b.getWidth() / (float) b.getHeight();
        float bh = wide > 2 ? u * 0.065f : u * 0.14f, bw = bh * wide;
        icon(c, s, new RectF(t * 0.35f, t * 0.35f, t * 0.35f + bw, t * 0.35f + bh));
    }

    // ------------------------------------------------------------------ user badges (their own platform pictures)

    public static File badgeFile(File dir, String id) { return new File(new File(dir, "badges"), id + ".png"); }

    public static Bitmap loadBadge(File dir, String id) {
        if (dir == null || id == null) return null;
        File f = badgeFile(dir, id);
        return f.exists() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
    }
}
