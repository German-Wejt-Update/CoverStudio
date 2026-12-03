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

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * The user's own frame / plate templates made in Конструктор → Рамка → Свой шаблон. Like the built-in drawn
 * templates they are described by parameters (type, colours, thickness, text, badge) and drawn for any format:
 * a top band turns into a left spine on landscape covers and into a corner on Hero. Frame id: "tpl:&lt;id&gt;".
 * Stored in files/templates/templates.json (+ badge pictures next to it).
 */
public final class UserTpl {
    public static final String[] TYPES = {"top", "bottom", "spine", "right", "plate", "corner", "frame", "frametop"};
    public static final String[] TYPE_NAMES = {"Полоса сверху", "Полоса снизу", "Корешок слева", "Корешок справа", "Узкая плашка", "Уголок", "Рамка", "Рамка + полоса"};

    public String id = "", name = "Мой шаблон", cat = "Мои", type = "top", label = "MY CONSOLE";
    public int band = 0xFF10968C, text = 0xFFFFFFFF, edge = 0xFFFFD250;
    public boolean kant = true, grad = true, italic, narrow, center;
    public boolean bold = true, badgeEnd;
    public float thick = 0.35f;            // 0..1
    public String badge = "";              // file name inside the templates folder

    public UserTpl copy() {
        UserTpl t = new UserTpl();
        try { t.read(json()); } catch (Exception ignored) {}
        return t;
    }

    JSONObject json() throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", id); o.put("name", name); o.put("cat", cat); o.put("type", type); o.put("label", label);
        o.put("band", band); o.put("text", text); o.put("edge", edge);
        o.put("kant", kant); o.put("grad", grad); o.put("italic", italic); o.put("narrow", narrow); o.put("center", center);
        o.put("bold", bold); o.put("badgeEnd", badgeEnd); o.put("thick", (double) thick); o.put("badge", badge);
        return o;
    }

    void read(JSONObject o) {
        id = o.optString("id", id); name = o.optString("name", name); cat = o.optString("cat", cat); type = o.optString("type", type);
        label = o.optString("label", label);
        band = o.optInt("band", band); text = o.optInt("text", text); edge = o.optInt("edge", edge);
        kant = o.optBoolean("kant", kant); grad = o.optBoolean("grad", grad); italic = o.optBoolean("italic", false);
        narrow = o.optBoolean("narrow", false); center = o.optBoolean("center", false); bold = o.optBoolean("bold", true);
        badgeEnd = o.optBoolean("badgeEnd", false); thick = (float) o.optDouble("thick", thick); badge = o.optString("badge", "");
    }

    // ------------------------------------------------------------------ storage

    static List<UserTpl> cache;
    static File cacheDir;

    public static File dir(File filesDir) { File d = new File(filesDir, "templates"); d.mkdirs(); return d; }

    public static synchronized List<UserTpl> all(File filesDir) {
        if (cache != null && filesDir.equals(cacheDir)) return cache;
        List<UserTpl> l = new ArrayList<>();
        try {
            File f = new File(dir(filesDir), "templates.json");
            if (f.exists()) {
                JSONArray a = new JSONArray(new String(Img.readAll(new FileInputStream(f)), "UTF-8"));
                for (int i = 0; i < a.length(); i++) { UserTpl t = new UserTpl(); t.read(a.getJSONObject(i)); if (!t.id.isEmpty()) l.add(t); }
            }
        } catch (Exception ignored) {}
        cache = l;
        cacheDir = filesDir;
        return l;
    }

    public static UserTpl byId(File filesDir, String frameId) {
        String id = frameId != null && frameId.startsWith("tpl:") ? frameId.substring(4) : frameId;
        for (UserTpl t : all(filesDir)) if (t.id.equals(id)) return t;
        return null;
    }

    static synchronized void write(File filesDir, List<UserTpl> l) throws Exception {
        JSONArray a = new JSONArray();
        for (UserTpl t : l) a.put(t.json());
        FileOutputStream o = new FileOutputStream(new File(dir(filesDir), "templates.json"));
        o.write(a.toString().getBytes("UTF-8"));
        o.close();
        cache = new ArrayList<>(l);
        cacheDir = filesDir;
        badges.clear();
    }

    /** Saves (adds or replaces) a template; a new one gets an id. */
    public static synchronized void save(File filesDir, UserTpl t) throws Exception {
        List<UserTpl> l = new ArrayList<>(all(filesDir));
        if (t.id.isEmpty()) t.id = Long.toString(System.currentTimeMillis(), 36);
        boolean put = false;
        for (int i = 0; i < l.size(); i++) if (l.get(i).id.equals(t.id)) { l.set(i, t.copy()); put = true; }
        if (!put) l.add(t.copy());
        write(filesDir, l);
    }

    public static synchronized void delete(File filesDir, String id) throws Exception {
        List<UserTpl> l = new ArrayList<>(all(filesDir));
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id.equals(id)) {
            if (!l.get(i).badge.isEmpty()) new File(dir(filesDir), l.get(i).badge).delete();
            l.remove(i);
        }
        write(filesDir, l);
    }

    static final java.util.Map<String, Bitmap> badges = new java.util.HashMap<>();

    Bitmap badgeBmp(File filesDir) {
        if (badge.isEmpty() || filesDir == null) return null;
        synchronized (badges) {
            Bitmap b = badges.get(badge);
            if (b == null) {
                b = BitmapFactory.decodeFile(new File(dir(filesDir), badge).getAbsolutePath());
                if (b != null) badges.put(badge, b);
            }
            return b;
        }
    }

    // ------------------------------------------------------------------ drawing

    /** what the type becomes on this canvas shape */
    String eff(int w, int h) {
        float ar = w / (float) h;
        if (type.equals("top")) return ar > 2.4f ? "corner" : ar > 1.2f ? "spine" : "top";
        if (type.equals("frametop")) return ar > 1.2f ? "framespine" : "frametop";
        return type;
    }

    public Bitmap render(File filesDir, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        draw(new Canvas(b), w, h, badgeBmp(filesDir));
        return b;
    }

    public void draw(Canvas c, int w, int h, Bitmap bdg) {
        float u = Math.min(w, h), t = Math.max(0f, Math.min(1f, thick));
        float bandT = u * (0.07f + 0.25f * t), plate = u * (0.035f + 0.09f * t), border = u * (0.02f + 0.10f * t), leg = u * (0.22f + 0.4f * t);
        float k = Math.max(1f, u * 0.008f);
        Paint p = new Paint(1);
        switch (eff(w, h)) {
            case "top":
                fill(c, p, 0, 0, w, bandT, false);
                if (kant) edgeLine(c, p, 0, bandT - k, w, bandT);
                strip(c, new RectF(u * 0.04f, bandT * 0.14f, w - u * 0.04f, bandT * 0.86f), bdg, false);
                break;
            case "bottom":
                fill(c, p, 0, h - bandT, w, h, false);
                if (kant) edgeLine(c, p, 0, h - bandT, w, h - bandT + k);
                strip(c, new RectF(u * 0.04f, h - bandT * 0.86f, w - u * 0.04f, h - bandT * 0.14f), bdg, false);
                break;
            case "spine":
                fill(c, p, 0, 0, bandT, h, true);
                if (kant) edgeLine(c, p, bandT - k, 0, bandT, h);
                strip(c, new RectF(bandT * 0.14f, u * 0.04f, bandT * 0.86f, h - u * 0.04f), bdg, true);
                break;
            case "right":
                fill(c, p, w - bandT, 0, w, h, true);
                if (kant) edgeLine(c, p, w - bandT, 0, w - bandT + k, h);
                strip(c, new RectF(w - bandT * 0.86f, u * 0.04f, w - bandT * 0.14f, h - u * 0.04f), bdg, true);
                break;
            case "plate":
                fill(c, p, 0, 0, plate, h, true);
                if (kant) edgeLine(c, p, plate - k, 0, plate, h);
                strip(c, new RectF(plate * 0.12f, u * 0.03f, plate * 0.88f, h - u * 0.03f), bdg, true);
                break;
            case "corner": {
                Path tri = new Path();
                tri.moveTo(0, 0); tri.lineTo(leg, 0); tri.lineTo(0, leg); tri.close();
                p.setColor(0xFF000000);
                p.setShader(grad ? new LinearGradient(0, 0, leg * 0.6f, leg * 0.6f, lighter(band, 0.15f), darker(band, 0.8f), Shader.TileMode.CLAMP) : null);
                if (!grad) p.setColor(band);
                c.drawPath(tri, p);
                p.setShader(null);
                if (kant) { Paint e = new Paint(1); e.setColor(edge); e.setStrokeWidth(k * 1.4f); c.drawLine(leg, 0, 0, leg, e); }
                RectF slot = new RectF(leg * 0.06f, leg * 0.06f, leg * 0.52f, leg * 0.36f);
                if (bdg != null) fit(c, bdg, slot);
                else if (!label.trim().isEmpty()) textIn(c, label.trim(), slot, false, Paint.Align.LEFT);
                break;
            }
            case "frame":
                ring(c, p, w, h, border, border);
                if (kant) innerEdge(c, w, h, border, border, k);
                break;
            case "frametop":
                ring(c, p, w, h, border, Math.max(bandT, border));
                if (kant) innerEdge(c, w, h, border, Math.max(bandT, border), k);
                strip(c, new RectF(border + u * 0.02f, bandT * 0.14f, w - border - u * 0.02f, bandT * 0.86f), bdg, false);
                break;
            case "framespine": {
                ring(c, p, w, h, border, border);
                fill(c, p, 0, 0, bandT, h, true);
                if (kant) { innerEdge(c, w, h, border, border, k); edgeLine(c, p, bandT - k, border, bandT, h - border); }
                strip(c, new RectF(bandT * 0.14f, u * 0.04f, bandT * 0.86f, h - u * 0.04f), bdg, true);
                break;
            }
        }
    }

    void fill(Canvas c, Paint p, float l, float t, float r, float b, boolean vertical) {
        p.setShader(null);
        if (grad) {
            p.setColor(0xFF000000);
            p.setShader(vertical ? new LinearGradient(l, 0, r, 0, new int[]{lighter(band, 0.14f), band, darker(band, 0.8f)}, new float[]{0, 0.5f, 1}, Shader.TileMode.CLAMP)
                    : new LinearGradient(0, t, 0, b, new int[]{lighter(band, 0.14f), band, darker(band, 0.8f)}, new float[]{0, 0.5f, 1}, Shader.TileMode.CLAMP));
        } else p.setColor(band);
        c.drawRect(l, t, r, b, p);
        p.setShader(null);
    }

    /** a band all around with a hole: four rectangles (no path, so the hole always stays open) */
    void ring(Canvas c, Paint p, int w, int h, float side, float top) {
        fill(c, p, 0, 0, w, top, false);
        fill(c, p, 0, h - side, w, h, false);
        fill(c, p, 0, top, side, h - side, true);
        fill(c, p, w - side, top, w, h - side, true);
    }

    void innerEdge(Canvas c, int w, int h, float side, float top, float k) {
        Paint e = new Paint(1);
        e.setColor(edge);
        c.drawRect(side - k, top - k, w - side + k, top, e);
        c.drawRect(side - k, h - side, w - side + k, h - side + k, e);
        c.drawRect(side - k, top, side, h - side, e);
        c.drawRect(w - side, top, w - side + k, h - side, e);
    }

    void edgeLine(Canvas c, Paint p, float l, float t, float r, float b) {
        Paint e = new Paint(1);
        e.setColor(edge);
        c.drawRect(l, t, r, b, e);
    }

    /** badge + label inside a band (vertical: rotated, reading bottom to top) */
    void strip(Canvas c, RectF r, Bitmap bdg, boolean vertical) {
        String s = label == null ? "" : label.trim();
        if (vertical) {
            c.save();
            c.translate(r.left, r.bottom);
            c.rotate(-90);
            RectF rr = new RectF(0, 0, r.height(), r.width());
            stripH(c, rr, bdg, s);
            c.restore();
        } else stripH(c, r, bdg, s);
    }

    void stripH(Canvas c, RectF r, Bitmap bdg, String s) {
        float bh = r.height();
        RectF txt = new RectF(r);
        if (bdg != null) {
            float bw = Math.min(r.width() * 0.4f, bh * bdg.getWidth() / (float) Math.max(1, bdg.getHeight()));
            RectF slot = badgeEnd ? new RectF(r.right - bw, r.top, r.right, r.bottom) : new RectF(r.left, r.top, r.left + bw, r.bottom);
            fit(c, bdg, slot);
            if (badgeEnd) txt.right = slot.left - bh * 0.25f; else txt.left = slot.right + bh * 0.25f;
        }
        if (!s.isEmpty() && txt.width() > bh * 0.5f) textIn(c, s, txt, true, center ? Paint.Align.CENTER : Paint.Align.LEFT);
    }

    void textIn(Canvas c, String s, RectF r, boolean upper, Paint.Align al) {
        Paint t = new Paint(1);
        t.setColor(text);
        int style = bold && italic ? 3 : bold ? 1 : italic ? 2 : 0;     // Typeface BOLD_ITALIC / BOLD / ITALIC / NORMAL
        t.setTypeface(Typeface.create(narrow ? "sans-serif-condensed" : "sans-serif", style));
        if (narrow) t.setTextScaleX(0.86f);
        float size = r.height() * 0.62f;
        t.setTextSize(size);
        float tw = t.measureText(s);
        if (tw > r.width()) { size *= r.width() / tw; t.setTextSize(size); }
        float y = r.centerY() - (t.ascent() + t.descent()) / 2;
        t.setTextAlign(al);
        float x = al == Paint.Align.CENTER ? r.centerX() : r.left;
        Paint sh = new Paint(t);
        sh.setColor(0x66000000);
        c.drawText(s, x + size * 0.04f, y + size * 0.05f, sh);
        c.drawText(s, x, y, t);
    }

    static void fit(Canvas c, Bitmap b, RectF slot) {
        float k = Math.min(slot.width() / b.getWidth(), slot.height() / b.getHeight());
        float w = b.getWidth() * k, h = b.getHeight() * k;
        float x = slot.left, y = slot.centerY() - h / 2;
        c.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), new RectF(x, y, x + w, y + h), new Paint(2 | 1));
    }

    static int lighter(int c, float f) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        return 0xFF000000 | (Math.round(r + (255 - r) * f) << 16) | (Math.round(g + (255 - g) * f) << 8) | Math.round(b + (255 - b) * f);
    }

    static int darker(int c, float f) {
        return 0xFF000000 | (Math.round(((c >> 16) & 255) * f) << 16) | (Math.round(((c >> 8) & 255) * f) << 8) | Math.round((c & 255) * f);
    }
}
