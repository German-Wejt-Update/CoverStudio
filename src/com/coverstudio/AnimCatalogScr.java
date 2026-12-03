package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The animation catalog inside the app: text — Magic.css, game logos — Animate.css. Every animation plays at once on
 * the user's own logo; «+ В «Мои»» adds it to the own animations. The «Откуда:» row on top: the catalog itself,
 * «Мои сайты» (★), «+ Другой сайт» and «⋮» to delete saved sites.
 */
public class AnimCatalogScr extends Scr {
    /** files/csslib: the downloaded catalogs (set when the app starts) */
    static File cache;

    static final String MAGIC = "https://cdnjs.cloudflare.com/ajax/libs/magic/1.4.8/magic.min.css";
    static final String ANIMATE = "https://cdnjs.cloudflare.com/ajax/libs/animate.css/4.1.1/animate.min.css";

    static final String[] CATS_TEXT = {"Появление", "Исчезновение", "Возврат", "Магия"};
    static final String[] CATS_LOGO = {"Внимание", "Появление", "Исчезновение", "Отскоки", "Повороты", "Скольжение", "Зум", "Другие"};

    /** one animation of a catalog */
    static final class Entry {
        String name, css, tf = "ease", cat;
        float dur = 1f;
        CssAnims.Anim anim;
    }

    /** the parsed catalogs, kept while the app runs */
    static final Map<String, List<Entry>> libs = new HashMap<>();

    final boolean text;
    final Bitmap logo;
    /** text: 0 — «Эффекты текста» (made for text, the letters move by themselves), 1 — Magic.css */
    int src;
    LogoFx.Prep prep;
    String cat;
    SiteRow sites;
    LinearLayout cats, grid;
    TextView status;
    final List<TextView> adds = new ArrayList<>();
    final List<Entry> shown = new ArrayList<>();

    public AnimCatalogScr(App a, boolean text, Bitmap logo) {
        super(a);
        this.text = text;
        this.logo = logo;
    }

    @Override
    protected String title() { return text ? "Анимации для текста" : "Анимации для лого игр"; }

    @Override
    protected String subtitle() { return text ? "Эффекты текста и Magic.css · все анимации сразу играют на вашем тексте" : "Каталог Animate.css · все анимации сразу играют на вашем лого"; }

    @Override
    protected boolean rebuildOnShow() { return false; }

    @Override
    public void onShow() {
        // back from a site: a saved site shows up in the row, taken animations get «✓ В «Моих»»
        if (sites != null) sites.render();
        updateAdds();
    }

    @Override
    protected View build() {
        LinearLayout l = Ui.col(a);
        l.setPadding(Ui.dp(Ui.wide() ? 24 : 16), Ui.dp(4), Ui.dp(Ui.wide() ? 24 : 16), 0);
        LinearLayout top = Ui.row(a);
        top.setGravity(Ui.G_CENTER_V);
        sites = new SiteRow(a, text ? MySites.ANIM_TEXT : MySites.ANIM_LOGO, text ? "текст" : "лого игр",
                text ? new String[]{"Эффекты текста", "Magic.css"} : new String[]{"Animate.css"}, 0, i -> {
                    int k = Integer.parseInt(i);
                    if (!text || k == src) return;
                    src = k;
                    cat = null;
                    sites.builtOn = src;
                    sites.render();
                    load();
                },
                u -> a.push(new WebGrabScr(a, text ? WebGrabScr.CSS_TEXT : WebGrabScr.CSS_LOGO, u)));
        top.addView(sites, Ui.lp(0, Ui.WRAP, 1));
        TextView done = Ui.small(a, "Готово", true);
        done.setOnClickListener(v -> a.pop());
        Ui.addGapped(top, done, 12);
        l.addView(top, Ui.lp(Ui.MATCH, Ui.WRAP));
        cats = Ui.row(a);
        l.addView(Ui.strip(a, cats), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
        status = Ui.text(a, "Загружаю каталог…", 13, Ui.SUB, false);
        l.addView(status, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
        ScrollView sv = new ScrollView(a);
        grid = Ui.col(a);
        grid.setPadding(0, Ui.dp(4), 0, Ui.dp(24));
        sv.addView(grid);
        l.addView(sv, Ui.lp(Ui.MATCH, 0, 1));
        load();
        return l;
    }

    void load() {
        if (text && src == 0) { status.setVisibility(Ui.GONE); showTfx(); return; }
        status.setVisibility(Ui.VISIBLE);
        final String url = text ? MAGIC : ANIMATE;
        List<Entry> have = libs.get(url);
        if (have != null) { show(have); return; }
        status.setText(L.t("Загружаю каталог…"));
        status.setTextColor(Ui.SUB);
        Net.IO.execute(() -> {
            List<Entry> es = null;
            try { es = parseLib(readLib(url), text); } catch (Exception ignored) {}
            final List<Entry> got = es;
            Net.UI.post(() -> {
                if (got == null || got.isEmpty()) {
                    status.setText(L.t("Не удалось загрузить каталог — проверьте интернет и нажмите ещё раз"));
                    status.setTextColor(Ui.WARN);
                    status.setOnClickListener(v -> { status.setOnClickListener(null); load(); });
                    return;
                }
                libs.put(url, got);
                show(got);
            });
        });
    }

    /** the catalog's CSS: from the phone if it was downloaded before, otherwise from the CDN (then kept) */
    static String readLib(String url) throws Exception {
        File f = new File(cache, url.substring(url.lastIndexOf('/') + 1));
        if (f.exists() && f.length() > 1000) return new String(Img.readAll(new java.io.FileInputStream(f)), "UTF-8");
        Map<String, String> h = new HashMap<>();
        h.put("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36");
        Net.Resp r = Net.request("GET", url, h, null, null, 15000, 60000, new Net.Call());
        if (r.code != 200 || r.body == null) throw new Exception();
        cache.mkdirs();
        File part = new File(cache, f.getName() + ".part");
        FileOutputStream o = new FileOutputStream(part);
        o.write(r.body);
        o.close();
        part.renameTo(f);
        return new String(r.body, "UTF-8");
    }

    /** every @keyframes of the catalog, with the duration / easing its class gives it */
    static List<Entry> parseLib(String css, boolean text) {
        List<Entry> out = new ArrayList<>();
        Map<String, Boolean> seen = new LinkedHashMap<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("@(?:-webkit-|-moz-)?keyframes\\s+([A-Za-z0-9_\\-]+)").matcher(css);
        while (m.find()) {
            String n = m.group(1);
            if (seen.containsKey(n)) continue;
            seen.put(n, true);
            String body = CssAnims.keyframesBody(css, n);
            if (body == null) continue;
            Entry e = new Entry();
            e.name = n;
            e.css = "@keyframes " + n + "{" + body + "}";
            classTiming(css, n, e);
            e.anim = CssAnims.parse(e.css, n, e.dur, e.tf, 100);
            if (e.anim == null || e.anim.keys.length < 2) continue;
            e.cat = text ? catText(n) : catLogo(n);
            out.add(e);
        }
        return out;
    }

    /** «animation-duration» / «animation-timing-function» of the class that plays this animation */
    static void classTiming(String css, String name, Entry e) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[;{]\\s*animation-name\\s*:\\s*" + java.util.regex.Pattern.quote(name) + "\\s*[;}]").matcher(css);
        if (!m.find()) return;
        int ob = css.lastIndexOf('{', m.start() + 1), cb = css.indexOf('}', m.end() - 1);
        if (ob < 0 || cb < 0) return;
        String blk = css.substring(ob + 1, cb);
        java.util.regex.Matcher c = java.util.regex.Pattern.compile("calc\\(\\s*var\\(--animate-duration\\)\\s*\\*\\s*([\\d.]+)\\s*\\)").matcher(blk);
        if (c.find()) e.dur = CssAnims.num(c.group(1), 1);
        else {
            java.util.regex.Matcher d = java.util.regex.Pattern.compile("(?<![-\\w])animation-duration\\s*:\\s*([\\d.]+)(ms|s)").matcher(blk);
            if (d.find()) e.dur = CssAnims.num(d.group(1), 1) / (d.group(2).equals("ms") ? 1000f : 1f);
        }
        java.util.regex.Matcher t = java.util.regex.Pattern.compile("(?<![-\\w])animation-timing-function\\s*:\\s*([^;}]+)").matcher(blk);
        if (t.find()) e.tf = t.group(1).trim();
        if (e.dur < 0.1f || e.dur > 10f) e.dur = 1f;
    }

    static String catLogo(String n) {
        String l = n.toLowerCase(java.util.Locale.US);
        if (l.startsWith("bounce") && !l.equals("bounce")) return "Отскоки";
        if (l.startsWith("rotate") || l.startsWith("flip") || l.startsWith("roll") || l.equals("hinge")) return "Повороты";
        if (l.startsWith("slide") || l.startsWith("back") || l.startsWith("lightspeed")) return "Скольжение";
        if (l.startsWith("zoom") || l.equals("jackinthebox")) return "Зум";
        if (n.contains("In")) return "Появление";
        if (n.contains("Out")) return "Исчезновение";
        return "Внимание";
    }

    /** Magic.css by what the animation really does on the cover */
    static String catText(String n) {
        String l = n.toLowerCase(java.util.Locale.US);
        if (n.contains("Return")) return "Возврат";
        if (n.contains("In")) return "Появление";
        if (n.contains("Out") || l.startsWith("perspective") || l.startsWith("slide") || l.startsWith("open")) return "Исчезновение";
        return "Магия";
    }

    /** «Эффекты текста»: the sections and the tiles playing on the user's text */
    void showTfx() {
        if (prep == null) prep = new LogoFx.Prep(logo);
        cats.removeAllViews();
        if (cat == null || cat(cat) < 0) cat = TextFx.CATS[0];
        for (int i = 0; i < TextFx.CATS.length; i++) {
            final String c = TextFx.CATS[i];
            TextView t = Ui.chip(a, c, c.equals(cat));
            t.setOnClickListener(v -> { cat = c; showTfx(); });
            Ui.addGapped(cats, t, i == 0 ? 0 : 8);
        }
        grid.removeAllViews();
        adds.clear();
        shown.clear();
        String[] ids = TextFx.IDS[cat(cat)];
        int per = Ui.wide() ? 4 : 2;
        LinearLayout row = null;
        for (int i = 0; i < ids.length; i++) {
            if (i % per == 0) { row = Ui.row(a); grid.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP)); }
            final String id = ids[i];
            LinearLayout cell = Ui.col(a);
            cell.setBackground(Ui.round(Ui.CARD, 14, Ui.STROKE, 1));
            cell.setPadding(Ui.dp(10), Ui.dp(8), Ui.dp(10), Ui.dp(10));
            LogoAnimScr.Tile t = new LogoAnimScr.Tile(a, prep, false);
            t.fx = "tfx:" + id;
            t.setBackground(Ui.round(0xFF0D0F15, 10, 0, 0));
            cell.addView(t, Ui.lp(Ui.MATCH, Ui.dp(96)));
            TextView nm = Ui.text(a, TextFx.name(id), 14, Ui.TXT, true);
            nm.setSingleLine(true);
            cell.addView(nm, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 6));
            final TextView add = Ui.small(a, "+ В «Мои»", true);
            add.setTag("tfx:" + id);
            add.setOnClickListener(v -> {
                if (TextFx.isMine(id)) return;
                TextFx.addMine(id);
                a.toast(L.t("Добавлено в «Мои»: ") + L.t(TextFx.name(id)));
                updateAdds();
            });
            adds.add(add);
            cell.addView(add, Ui.lp(Ui.WRAP, Ui.WRAP));
            LinearLayout.LayoutParams p = Ui.lp(0, Ui.WRAP, 1);
            p.setMargins(Ui.dp(5), Ui.dp(5), Ui.dp(5), Ui.dp(5));
            row.addView(cell, p);
        }
        if (row != null) for (int k = ids.length % per; k > 0 && k < per; k++) row.addView(new View(a), Ui.lp(0, 1, 1));
        updateAdds();
    }

    static int cat(String c) {
        for (int i = 0; i < TextFx.CATS.length; i++) if (TextFx.CATS[i].equals(c)) return i;
        return -1;
    }

    void show(final List<Entry> all) {
        status.setVisibility(Ui.GONE);
        cats.removeAllViews();
        List<String> have = new ArrayList<>();
        for (String c : text ? CATS_TEXT : CATS_LOGO)
            for (Entry e : all) if (c.equals(e.cat)) { have.add(c); break; }
        if (cat == null || !have.contains(cat)) cat = have.isEmpty() ? null : have.get(0);
        for (int i = 0; i < have.size(); i++) {
            final String c = have.get(i);
            TextView t = Ui.chip(a, c, c.equals(cat));
            t.setOnClickListener(v -> { cat = c; show(all); });
            Ui.addGapped(cats, t, i == 0 ? 0 : 8);
        }
        grid.removeAllViews();
        adds.clear();
        shown.clear();
        for (Entry e : all) if (e.cat.equals(cat)) shown.add(e);
        int per = Ui.wide() ? 4 : 2;
        LinearLayout row = null;
        for (int i = 0; i < shown.size(); i++) {
            if (i % per == 0) { row = Ui.row(a); grid.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP)); }
            final Entry e = shown.get(i);
            LinearLayout cell = Ui.col(a);
            cell.setBackground(Ui.round(Ui.CARD, 14, Ui.STROKE, 1));
            cell.setPadding(Ui.dp(10), Ui.dp(8), Ui.dp(10), Ui.dp(10));
            Tile t = new Tile(a, logo, e.anim);
            cell.addView(t, Ui.lp(Ui.MATCH, Ui.dp(96)));
            TextView nm = Ui.plain(a, e.name, 14, Ui.TXT, true);
            nm.setSingleLine(true);
            cell.addView(nm, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 6));
            final TextView add = Ui.small(a, "+ В «Мои»", true);
            add.setTag(e);
            add.setOnClickListener(v -> addMine(e));
            adds.add(add);
            cell.addView(add, Ui.lp(Ui.WRAP, Ui.WRAP));
            LinearLayout.LayoutParams p = Ui.lp(0, Ui.WRAP, 1);
            p.setMargins(Ui.dp(5), Ui.dp(5), Ui.dp(5), Ui.dp(5));
            row.addView(cell, p);
        }
        if (row != null) for (int k = shown.size() % per; k > 0 && k < per; k++) row.addView(new View(a), Ui.lp(0, 1, 1));
        updateAdds();
    }

    void addMine(Entry e) {
        if (CssAnims.byName(text, e.name) != null) return;
        try {
            CssAnims.add(text, e.name, e.css, e.dur, e.tf, 100);
            a.toast(L.t("Добавлено в «Мои»: ") + e.name);
        } catch (Exception x) { a.toast(L.t(String.valueOf(x.getMessage()))); }
        updateAdds();
    }

    /** «+ В «Мои»» green, «✓ В «Моих»» once it is there */
    void updateAdds() {
        for (TextView b : adds) {
            Object tag = b.getTag();
            boolean in = tag instanceof String ? TextFx.isMine(((String) tag).substring(4)) : CssAnims.byName(text, ((Entry) tag).name) != null;
            b.setText(L.t(in ? "✓ В «Моих»" : "+ В «Мои»"));
            b.setBackground(in ? Ui.round(Ui.CHIP, 18, 0xFF22C55E, 1.5f) : Ui.round(0xFF22C55E, 18, 0, 0));
            b.setTextColor(in ? 0xFF78E6A0 : 0xFF06200F);
        }
    }

    /** a tile playing the animation on the logo, round and round */
    static final class Tile extends View {
        final Bitmap logo;
        final CssAnims.Anim an;
        final float cycle;
        final RectF r = new RectF();

        Tile(App a, Bitmap logo, CssAnims.Anim an) {
            super(a);
            this.logo = logo;
            this.an = an;
            cycle = an.loop ? Math.max(0.6f, an.dur) : an.dur + 1.0f;      // once, a short hold, again
            setBackground(Ui.round(0xFF0D0F15, 10, 0, 0));
        }

        @Override
        protected void onDraw(Canvas c) {
            if (logo == null || an == null) return;
            float w = getWidth(), h = getHeight();
            float bw = w * 0.62f, bh = h * 0.56f, s = Math.min(bw / logo.getWidth(), bh / logo.getHeight());
            float lw = logo.getWidth() * s, lh = logo.getHeight() * s;
            r.set((w - lw) / 2, (h - lh) / 2, (w + lw) / 2, (h + lh) / 2);
            long ms = (long) (cycle * 1000);
            float ph = (SystemClock.uptimeMillis() % ms) / (float) ms;
            c.save();
            c.clipRect(0, 0, w, h);
            CssAnims.draw(c, logo, an, r, ph, 1f, cycle);
            c.restore();
            postInvalidateOnAnimation();
        }
    }
}
