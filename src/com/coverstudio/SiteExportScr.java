package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Экспорт → Проекты → SteamGridDB. Saved projects as sets (what was made in the constructor), a Steam Deck preview,
 * and every picture going straight to its own section of the site. Everything the site asks for is filled in
 * automatically (game, section, style, file format, flashing tag), so one button uploads all checked projects.
 */
public class SiteExportScr extends Scr {
    /** one job at a time: preparing projects and uploading run in order */
    static final ExecutorService Q = Executors.newSingleThreadExecutor();

    static final class Entry {
        File dir;
        String name;
        int gameId;
        boolean cur, on = true, prepared, searched, humor, nsfw, epi, epiAuto;
        final List<String> fmtIds = new ArrayList<>();
        final Map<String, Boolean> pick = new HashMap<>();
        final Map<String, Boolean> onSite = new HashMap<>();
        final Map<String, String> style = new HashMap<>();
        final Map<String, String> kind = new HashMap<>();     // "анимация · WebP" / "PNG"
        boolean extraLogo;                                      // logo made for covers, offered for «Logos» too
        List<Sgdb.Game> found;
        String logoAnimFrom;
        String title = "";                                      // the project's own name (Игры → Недавние → Переименовать)                                    // logo animation taken from the covers
        Bitmap thumb;
        Proj proj;
    }

    final List<Entry> entries = new ArrayList<>();
    int sel;
    boolean running;

    /** The site refused the saved key (made again on the site, expired): forget it and show the sign-in here — the new key is picked up by itself. */
    static boolean keyRefused(String m) {
        if (m == null) return false;
        String l = m.toLowerCase();
        return l.contains("ключ steamgriddb не подходит") || l.contains("unauthor") || l.contains("forbidden") || l.contains("invalid api key")
                || l.contains("ошибка 401") || l.contains("ошибка 403") || l.contains("(401)") || l.contains("(403)");
    }

    void keyLost() {
        a.prefs.edit().remove("sgdb_key").apply();
        a.toast("Сайт не принял сохранённый ключ — войдите заново, новый ключ подхватится сам");
        if (!running) Net.UI.post(() -> { if (a.current() == this) a.refresh(); else cached = null; });
    }
    LinearLayout list, detail, log;
    TextView status, btn, count;
    AccountScr site;

    public SiteExportScr(App a) { super(a); }

    @Override
    protected boolean rebuildOnShow() { return !running; }

    @Override
    public void onHide() { if (site != null) site.onHide(); }

    @Override
    public boolean onBack() { return site != null && site.onBack(); }

    // ------------------------------------------------------------------ layout

    @Override
    protected View build() {
        LinearLayout outer = Ui.col(a);
        if (!a.sgdb().hasKey()) {
            LinearLayout top = Ui.col(a);
            top.setPadding(Ui.dp(20), Ui.dp(10), Ui.dp(20), Ui.dp(6));
            top.addView(Ui.text(a, "Сначала войдите в аккаунт SteamGridDB", 16, Ui.TXT, true));
            top.addView(Ui.text(a, "Ниже — вход на сайт через Steam. Ключ подхватится сам, и здесь появятся ваши проекты для загрузки.", 13, Ui.SUB, false));
            outer.addView(top);
            site = new AccountScr(a, AccountScr.PROFILE);
            site.embedded = true;
            outer.addView(site.view(), Ui.lp(Ui.MATCH, 0, 1));
            return outer;
        }
        site = null;
        scan();
        if (entries.isEmpty()) {
            ScrollView[] sv = new ScrollView[1];
            LinearLayout l = page(sv);
            outer.addView(sv[0], Ui.lp(Ui.MATCH, 0, 1));
            LinearLayout c = Ui.card(a, "Пока нет проектов", null);
            c.addView(Ui.text(a, "Соберите обложку в «Конструкторе» или найдите игру в «Игры» — проект появится здесь, и его можно будет загрузить на сайт одной кнопкой.", 14, Ui.SUB, false));
            l.addView(c);
            return outer;
        }
        if (sel >= entries.size()) sel = 0;
        list = Ui.col(a);
        detail = Ui.col(a);
        if (Ui.wide()) {
            LinearLayout body = Ui.row(a);
            ScrollView ls = new ScrollView(a), ds = new ScrollView(a);
            list.setPadding(Ui.dp(20), Ui.dp(10), Ui.dp(10), Ui.dp(20));
            detail.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(20), Ui.dp(20));
            ls.addView(list);
            ds.addView(detail);
            body.addView(ls, Ui.lp(0, Ui.MATCH, 0.36f));
            body.addView(ds, Ui.lp(0, Ui.MATCH, 0.64f));
            outer.addView(body, Ui.lp(Ui.MATCH, 0, 1));
        } else {
            ScrollView sv = new ScrollView(a);
            LinearLayout both = Ui.col(a);
            both.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(20));
            both.addView(list);
            both.addView(detail, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 14, 0, 0));
            sv.addView(both);
            outer.addView(sv, Ui.lp(Ui.MATCH, 0, 1));
        }
        // bottom: what happens + one button
        LinearLayout bottom = Ui.col(a);
        bottom.setPadding(Ui.dp(20), Ui.dp(6), Ui.dp(20), Ui.dp(14));
        log = Ui.col(a);
        bottom.addView(log);
        status = Ui.text(a, "", 13, Ui.SUB, false);
        bottom.addView(status, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 4, 0, 4));
        LinearLayout br = Ui.row(a);
        br.setGravity(Ui.G_CENTER_V);
        count = Ui.text(a, "", 13, Ui.SUB, false);
        br.addView(count, Ui.lp(0, Ui.WRAP, 1));
        TextView prof = Ui.small(a, "Мой профиль на сайте", false);
        prof.setOnClickListener(v -> a.push(new AccountScr(a, AccountScr.PROFILE)));
        br.addView(prof, Ui.lpm(Ui.WRAP, Ui.WRAP, 8, 0, 8, 0));
        btn = Ui.button(a, "Загрузить на SteamGridDB", Ui.OK);
        btn.setOnClickListener(v -> uploadAll());
        br.addView(btn, Ui.lp(0, Ui.WRAP, Ui.wide() ? 1.2f : 1.4f));
        bottom.addView(br);
        outer.addView(bottom);
        drawList();
        drawDetail();
        prepareAll();
        return outer;
    }

    /** Saved projects (the open one first saved, so the list shows what is on screen). */
    void scan() {
        entries.clear();
        try { a.proj.save(); } catch (Throwable ignored) {}
        File curDir = a.proj.dir();
        for (Object[] r : a.proj.recent()) {
            Entry e = new Entry();
            e.dir = (File) r[0];
            e.cur = e.dir.equals(curDir);
            e.name = (String) r[1];
            e.title = r.length > 4 ? (String) r[4] : "";
            e.gameId = (Integer) r[3];
            if (e.cur) {
                e.name = a.proj.game.isEmpty() ? "Без названия" : a.proj.game;
                e.title = a.proj.title;
                e.gameId = a.proj.gameId;
                for (Fmt f : Fmt.ALL) { Proj.Item it = a.proj.item(f); if (it != null && it.src != null) e.fmtIds.add(f.id); }
            } else {
                try {
                    JSONObject o = new JSONObject(new String(Proj.read(new File(e.dir, "project.json")), "UTF-8"));
                    JSONObject its = o.optJSONObject("items");
                    for (Fmt f : Fmt.ALL) if (its != null && its.has(f.id) && new File(e.dir, f.id + ".png").exists()) e.fmtIds.add(f.id);
                } catch (Exception ignored) {}
            }
            if (e.fmtIds.isEmpty()) continue;
            entries.add(e);
        }
    }

    static String files(int n) {
        int m = n % 100;
        if (m >= 11 && m <= 14) return n + " файлов";
        switch (n % 10) { case 1: return n + " файл"; case 2: case 3: case 4: return n + " файла"; default: return n + " файлов"; }
    }

    /** the project's own name if it was renamed, else its game */
    static String label(Entry e) { return e.title != null && !e.title.isEmpty() ? e.title : shown(e.name); }

    static String shown(String name) { return "Без названия".equals(name) ? L.t(name) : name; }

    void drawList() {
        if (list == null) return;
        list.removeAllViews();
        LinearLayout h = Ui.row(a);
        h.setGravity(Ui.G_CENTER_V);
        h.addView(Ui.text(a, "Мои проекты", 17, Ui.TXT, true), Ui.lp(0, Ui.WRAP, 1));
        TextView all = Ui.chip(a, "Все", false), none = Ui.chip(a, "Снять", false);
        all.setOnClickListener(v -> { for (Entry e : entries) e.on = true; drawList(); });
        none.setOnClickListener(v -> { for (Entry e : entries) e.on = false; drawList(); });
        h.addView(all);
        Ui.addGapped(h, none, 6);
        list.addView(h);
        for (int i = 0; i < entries.size(); i++) {
            final int k = i;
            final Entry e = entries.get(i);
            LinearLayout c = Ui.row(a);
            c.setGravity(Ui.G_CENTER_V);
            c.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(12), Ui.dp(10));
            c.setBackground(Ui.round(i == sel ? 0xFF162035 : Ui.CARD, 16, i == sel ? Ui.ACC : Ui.STROKE, i == sel ? 2 : 1));
            CheckBox cb = new CheckBox(a);
            cb.setChecked(e.on);
            cb.setOnCheckedChangeListener((b, v) -> { e.on = v; updateCount(); });
            c.addView(cb);
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.round(0xFF0B0E14, 6, 0, 0));
            if (e.thumb != null) iv.setImageBitmap(e.thumb);
            c.addView(iv, Ui.lpm(Ui.dp(46), Ui.dp(69), 4, 0, 12, 0));
            LinearLayout tx = Ui.col(a);
            tx.addView(Ui.plain(a, label(e), 16, Ui.TXT, true));
            StringBuilder sb = new StringBuilder();
            for (String id : e.fmtIds) { if (sb.length() > 0) sb.append(" · "); sb.append(Fmt.byId(id).name); }
            int n = e.prepared ? picked(e) : e.fmtIds.size();
            tx.addView(Ui.text(a, sb + " — " + files(n), 12, Ui.SUB, false));
            String gs = e.gameId > 0 ? "✓ игра на сайте" : !e.searched ? "ищу игру на сайте…" : "⚠ выберите игру";
            tx.addView(Ui.text(a, gs, 12, e.gameId > 0 ? Ui.OK : !e.searched ? Ui.SUB : Ui.WARN, false));
            c.addView(tx, Ui.lp(0, Ui.WRAP, 1));
            c.setOnClickListener(v -> select(k));
            list.addView(c, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
        }
        updateCount();
    }

    int picked(Entry e) {
        int n = 0;
        for (Map.Entry<String, Boolean> x : e.pick.entrySet()) if (x.getValue()) n++;
        return n;
    }

    void updateCount() {
        if (count == null) return;
        int p = 0, f = 0;
        for (Entry e : entries) if (e.on) { int n = e.prepared ? picked(e) : e.fmtIds.size(); if (n > 0) { p++; f += n; } }
        count.setText(L.t("Отмечено: " + p + " " + (p == 1 ? "проект" : p >= 2 && p <= 4 ? "проекта" : "проектов") + " · " + files(f)));
        if (btn != null && !running) Ui.setEnabledLook(btn, f > 0, Ui.OK);
    }

    void select(int k) {
        if (k == sel) return;
        Entry old = entries.get(sel);
        if (!old.cur) old.proj = null;          // keep only the shown project in memory
        sel = k;
        drawList();
        drawDetail();
    }

    Proj proj(Entry e) {
        if (e.cur) return a.proj;
        if (e.proj == null) e.proj = Proj.peek(a, e.dir);
        return e.proj;
    }

    void drawDetail() {
        if (detail == null || entries.isEmpty()) return;
        detail.removeAllViews();
        final Entry e = entries.get(sel);
        if (!e.cur && e.proj == null) {
            detail.addView(Ui.text(a, "Открываю проект…", 14, Ui.SUB, false));
            Q.execute(() -> {
                final Proj p = Proj.peek(a, e.dir);
                Net.UI.post(() -> { if (entries.indexOf(e) == sel) { e.proj = p; drawDetail(); } });
            });
            return;
        }
        final Proj p = proj(e);
        prepare(e, p);
        LinearLayout head = Ui.row(a);
        head.setGravity(Ui.G_CENTER_V);
        head.addView(Ui.plain(a, label(e), 22, Ui.TXT, true), Ui.lp(0, Ui.WRAP, 1));
        detail.addView(head);
        gameBox(e);
        // how it will look on the Deck
        detail.addView(Ui.text(a, "Как будет на Steam Deck", 13, Ui.SUB, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 12, 0, 6));
        DeckPreview dp = new DeckPreview(a, p);
        detail.addView(dp, Ui.lp(Ui.wide() ? Math.min(Ui.dp(560), Math.round(Ui.screenDp * Ui.density * 0.5f)) : Ui.MATCH, Ui.WRAP));
        // every picture and where it goes
        detail.addView(Ui.text(a, "Что и куда загрузится", 16, Ui.TXT, true), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 16, 0, 4));
        List<View> tiles = new ArrayList<>();
        for (final Proj.Item it : items(e, p)) tiles.add(tile(e, p, it));
        detail.addView(Ui.flow(a, tiles.toArray(new View[0]), Ui.wide() ? 4 : 2));
        // tags
        detail.addView(Ui.text(a, "Метки для сайта", 16, Ui.TXT, true), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 16, 0, 6));
        LinearLayout tr = Ui.row(a);
        final TextView te = Ui.chip(a, "Вспышки (эпилепсия)", e.epi), th = Ui.chip(a, "Юмор", e.humor), tn = Ui.chip(a, "18+", e.nsfw);
        te.setOnClickListener(v -> { e.epi = !e.epi; Ui.setChip(te, e.epi); });
        th.setOnClickListener(v -> { e.humor = !e.humor; Ui.setChip(th, e.humor); });
        tn.setOnClickListener(v -> { e.nsfw = !e.nsfw; Ui.setChip(tn, e.nsfw); });
        tr.addView(te);
        Ui.addGapped(tr, th, 6);
        Ui.addGapped(tr, tn, 6);
        detail.addView(Ui.strip(a, tr));
        if (e.epiAuto) detail.addView(Ui.text(a, "«Вспышки» отмечены сами: в анимации есть мерцание — так требует сайт.", 12, Ui.SUB, false), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
        detail.addView(Ui.text(a, "Всё заполнено автоматически: игра, раздел, стиль, формат файла и метки. Достаточно нажать «Загрузить на SteamGridDB». Если сайт не примет файл из‑за веса, приложение само пережмёт его и отправит ещё раз.", 12, Ui.SUB, false), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
    }

    /** The game on SteamGridDB: found automatically, or a search right here. */
    void gameBox(final Entry e) {
        LinearLayout box = Ui.col(a);
        box.setBackground(Ui.round(0xFF0F141D, 14, Ui.STROKE, 1));
        box.setPadding(Ui.dp(14), Ui.dp(10), Ui.dp(14), Ui.dp(10));
        if (e.gameId > 0 && e.found == null) {
            LinearLayout r = Ui.row(a);
            r.setGravity(Ui.G_CENTER_V);
            r.addView(Ui.text(a, "Игра на SteamGridDB:", 14, Ui.SUB, false));
            r.addView(Ui.plain(a, "  " + e.name, 15, Ui.TXT, true), Ui.lp(0, Ui.WRAP, 1));
            TextView ch = Ui.small(a, "Сменить", false);
            ch.setOnClickListener(v -> { e.found = new ArrayList<>(); drawDetail(); });
            r.addView(ch);
            box.addView(r);
        } else {
            box.addView(Ui.text(a, e.gameId > 0 ? "Выберите другую игру" : !e.searched ? "Ищу игру на сайте по названию проекта…" : "⚠ Игра не указана — выберите, к какой игре загрузить", 14, e.gameId > 0 || !e.searched ? Ui.SUB : Ui.WARN, false));
            LinearLayout r = Ui.row(a);
            r.setGravity(Ui.G_CENTER_V);
            final EditText q = Ui.input(a, "Название игры", false);
            if (!"Без названия".equals(e.name)) q.setText(e.name);
            r.addView(q, Ui.lp(0, Ui.WRAP, 1));
            TextView go = Ui.small(a, "Найти", true);
            go.setOnClickListener(v -> search(e, q.getText().toString()));
            r.addView(go, Ui.lpm(Ui.WRAP, Ui.WRAP, 8, 0, 0, 0));
            box.addView(r, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
            if (e.found != null) for (final Sgdb.Game g : e.found) {
                LinearLayout gr = Ui.row(a);
                gr.setGravity(Ui.G_CENTER_V);
                gr.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
                gr.addView(Ui.plain(a, "🎮  " + g.name + (g.year.isEmpty() ? "" : "  ·  " + g.year), 15, Ui.TXT, false), Ui.lp(0, Ui.WRAP, 1));
                TextView pick = Ui.small(a, "Выбрать", true);
                pick.setOnClickListener(v -> link(e, g));
                gr.addView(pick);
                box.addView(gr);
            }
        }
        detail.addView(box, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
    }

    void search(final Entry e, final String q) {
        if (q.trim().isEmpty()) return;
        final Sgdb api = a.sgdb();
        status.setText(L.t("Ищу «") + q.trim() + "»…");
        Net.IO.execute(() -> {
            List<Sgdb.Game> r;
            String err = null;
            try { r = api.search(q.trim()); } catch (Exception ex) { r = new ArrayList<>(); err = ex.getMessage(); }
            final List<Sgdb.Game> fr = r.size() > 8 ? r.subList(0, 8) : r;
            final String fe = err;
            if (keyRefused(err)) { Net.UI.post(this::keyLost); return; }
            Net.UI.post(() -> {
                e.found = new ArrayList<>(fr);
                e.searched = true;
                status.setText(fe != null ? fe : fr.isEmpty() ? L.t("Ничего не найдено — попробуйте по-английски, как в Steam") : "");
                if (entries.indexOf(e) == sel) drawDetail();
            });
        });
    }

    /** Links the project to the game (saved in the project, like picking the game in «Игры»). */
    void link(final Entry e, final Sgdb.Game g) {
        e.found = null;
        e.searched = true;
        if (e.cur) {
            a.proj.linkGame(g.name, g.id);
            e.dir = a.proj.dir();
            a.saveProject();
        } else {
            e.dir = Proj.linkGame(a, e.dir, g.name, g.id);
            if (e.proj != null) { e.proj.game = g.name; e.proj.gameId = g.id; e.proj.dir = e.dir; }
        }
        e.name = g.name;
        e.gameId = g.id;
        drawList();
        drawDetail();
    }

    // ------------------------------------------------------------------ what goes where

    /** Pictures of a project to offer: every format made, plus the cover logo for «Logos» when no logo format was made. */
    List<Proj.Item> items(Entry e, Proj p) {
        // the logo animation set on the covers: a logo without its own animation goes to the site with it
        Proj.Item anim = null;
        for (Fmt f : Fmt.ALL) {
            Proj.Item it = p.item(f);
            if (it != null && !f.isLogo() && it.logoOn && !"none".equals(it.logoFx)) { anim = it; break; }
        }
        e.logoAnimFrom = null;
        List<Proj.Item> l = new ArrayList<>();
        for (Fmt f : Fmt.ALL) {
            Proj.Item it = p.item(f);
            if (it == null || it.src == null) continue;
            if (f.isLogo() && anim != null && "none".equals(it.logoFx)) { l.add(animatedLogo(it.src, it.sourceNote, anim)); e.logoAnimFrom = anim.logoFx; }
            else l.add(it);
        }
        if (e.extraLogo && p.logo != null) {
            if (anim != null) { l.add(animatedLogo(p.logo, "", anim)); e.logoAnimFrom = anim.logoFx; }
            else { Proj.Item lg = new Proj.Item(Fmt.LOGO); lg.src = p.logo; l.add(lg); }
        }
        return l;
    }

    /** a copy of the logo with the covers' logo animation (the project itself is not changed) */
    static Proj.Item animatedLogo(Bitmap src, String note, Proj.Item from) {
        Proj.Item c = new Proj.Item(Fmt.LOGO);
        c.src = src;
        c.sourceNote = note == null ? "" : note;
        c.logoFx = from.logoFx;
        c.logoAcc = from.logoAcc;
        return c;
    }

    static String section(Fmt f) {
        return f.sgdbType.equals("grids") ? "Grids" : f.sgdbType.equals("heroes") ? "Heroes" : f.sgdbType.equals("logos") ? "Logos" : "Icons";
    }

    /** Fills everything the site asks for, once per project. */
    void prepare(Entry e, Proj p) {
        if (e.prepared) return;
        if (p.item(Fmt.LOGO) == null && p.logo != null) e.extraLogo = true;
        boolean flash = false;
        for (Proj.Item it : items(e, p)) {
            String id = it.fmt.id;
            boolean already = (it.rawUsable() && it.sourceNote.startsWith("SteamGridDB"))
                    || (it.fmt.isLogo() && p.logoNote.startsWith("SteamGridDB") && "none".equals(it.logoFx));
            e.onSite.put(id, already);
            e.pick.put(id, !already && !(e.extraLogo && it.fmt.isLogo()));
            e.style.put(id, autoStyle(it));
            e.kind.put(id, it.animated() && !(it.rawUsable() && it.raw != null) ? "анимация · WebP" : it.rawUsable() && it.raw != null ? "файл как есть" : "PNG");
            if (flashes(it)) flash = true;
        }
        e.epi = flash;
        e.epiAuto = flash;
        e.prepared = true;
    }

    /** Animations with flashes: the site wants the «epilepsy» tag on them. */
    static boolean flashes(Proj.Item it) {
        if ("flicker".equals(it.effect)) return true;
        if (!it.logoAnimated()) return false;
        return "neon".equals(it.logoFx) || "glitch".equals(it.logoFx) || "impact".equals(it.logoFx);
    }

    /** Style the site expects: covers and heroes made here are «Alternate»; a logo is White / Black by its colour, else Custom. */
    static String autoStyle(Proj.Item it) {
        String t = it.fmt.sgdbType;
        if (t.equals("grids") || t.equals("heroes")) return "alternate";
        if (t.equals("logos")) return it.src == null ? "custom" : logoTone(it.src);
        return "custom";
    }

    static String logoTone(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight(), step = Math.max(1, (int) Math.sqrt((double) w * h / 6000));
        int n = 0, white = 0, black = 0;
        for (int y = 0; y < h; y += step)
            for (int x = 0; x < w; x += step) {
                int c = b.getPixel(x, y);
                if ((c >>> 24) < 128) continue;
                int r = (c >> 16) & 255, g = (c >> 8) & 255, bl = c & 255;
                int mx = Math.max(r, Math.max(g, bl)), mn = Math.min(r, Math.min(g, bl));
                n++;
                if (mn > 205 && mx - mn < 30) white++;
                else if (mx < 50) black++;
            }
        if (n == 0) return "custom";
        if (white > n * 0.85f) return "white";
        if (black > n * 0.85f) return "black";
        return "custom";
    }

    View tile(final Entry e, final Proj p, final Proj.Item it) {
        final String id = it.fmt.id;
        final boolean already = Boolean.TRUE.equals(e.onSite.get(id));
        LinearLayout c = Ui.col(a);
        c.setPadding(Ui.dp(10), Ui.dp(8), Ui.dp(10), Ui.dp(10));
        final boolean on = Boolean.TRUE.equals(e.pick.get(id));
        c.setBackground(Ui.round(0xFF171E2B, 14, on ? Ui.ACC : Ui.STROKE, on ? 2 : 1));
        CheckBox cb = new CheckBox(a);
        cb.setText(L.t(it.fmt.name + (it.fmt.isLogo() ? "" : " " + it.fmt.size)));
        cb.setTextColor(Ui.TXT);
        cb.setChecked(on);
        cb.setOnCheckedChangeListener((b, v) -> { e.pick.put(id, v); c.setBackground(Ui.round(0xFF171E2B, 14, v ? Ui.ACC : Ui.STROKE, v ? 2 : 1)); drawListLater(); });
        c.addView(cb);
        ImageView iv = new ImageView(a);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageBitmap(it.src);
        iv.setBackground(it.fmt.isLogo() ? new Checker() : Ui.round(0xFF0B0E14, 8, 0, 0));
        c.addView(iv, Ui.lp(Ui.dp(Ui.wide() ? 170 : 150), Ui.dp(96)));
        c.addView(Ui.text(a, "→ раздел " + section(it.fmt), 13, Ui.TXT, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 6, 0, 0));
        if (already) c.addView(Ui.text(a, "уже есть на сайте", 12, Ui.SUB, false));
        else if (e.extraLogo && it.fmt.isLogo()) c.addView(Ui.text(a, "лого с ваших обложек", 12, Ui.SUB, false));
        if (it.fmt.isLogo() && e.logoAnimFrom != null) c.addView(Ui.text(a, "анимация как на обложке: " + LogoFx.name(e.logoAnimFrom), 12, Ui.SUB, false));
        final String[] st = it.fmt.sgdbStyles();
        final TextView sv = Ui.text(a, "", 12, 0xFF7FB2FF, false);
        sv.setText(L.t(e.kind.get(id) + " · стиль: ") + UploadScr.pretty(e.style.get(id)) + " ▸");
        sv.setOnClickListener(v -> {
            String s = e.style.get(id);
            int k = 0;
            for (int i = 0; i < st.length; i++) if (st[i].equals(s)) k = i;
            e.style.put(id, st[(k + 1) % st.length]);
            sv.setText(L.t(e.kind.get(id) + " · стиль: ") + UploadScr.pretty(e.style.get(id)) + " ▸");
        });
        c.addView(sv, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 2, 0, 0));
        return c;
    }

    void drawListLater() { Net.UI.post(this::drawList); }

    // ------------------------------------------------------------------ background: thumbnails, autofill

    /** Prepares every project (thumbnail, what to upload, styles) and finds games by project name. */
    void prepareAll() {
        final List<Entry> es = new ArrayList<>(entries);
        final Sgdb api = a.sgdb();
        Q.execute(() -> {
            // is the saved key still accepted? (a key made again on the site makes the old one invalid)
            try {
                Net.Resp kr = Net.get(Sgdb.BASE + "/search/autocomplete/portal", api.auth());
                if ((kr.code == 401 || kr.code == 403) && !Sgdb.blocked(kr)) { Net.UI.post(this::keyLost); return; }
            } catch (Exception ignored) {}           // no connection: carry on, the upload says what is wrong
            for (final Entry e : es) {
                Bitmap th = null;
                try {
                    File tf = Proj.thumb(e.dir);
                    if (tf != null) {
                        BitmapFactory.Options o = new BitmapFactory.Options();
                        o.inSampleSize = 4;
                        th = BitmapFactory.decodeFile(tf.getAbsolutePath(), o);
                    }
                } catch (Throwable ignored) {}
                final Bitmap fth = th;
                if (!e.prepared) {
                    try {
                        Proj p = e.cur ? a.proj : Proj.peek(a, e.dir);
                        final Entry tmp = new Entry();
                        tmp.dir = e.dir;
                        prepare(tmp, p);
                        Net.UI.post(() -> {
                            if (!e.prepared) {
                                e.extraLogo = tmp.extraLogo; e.pick.putAll(tmp.pick); e.onSite.putAll(tmp.onSite); e.style.putAll(tmp.style); e.kind.putAll(tmp.kind);
                                e.epi = tmp.epi; e.epiAuto = tmp.epiAuto; e.prepared = true;
                            }
                        });
                    } catch (Throwable ignored) {}
                }
                // the game: an exact match of the project name is taken automatically
                List<Sgdb.Game> found = null;
                int autoId = 0;
                String autoName = null;
                if (e.gameId == 0 && !"Без названия".equals(e.name)) {
                    try {
                        found = api.search(e.name);
                        for (Sgdb.Game g : found) if (norm(g.name).equals(norm(e.name))) { autoId = g.id; autoName = g.name; break; }
                    } catch (Exception ignored) {}
                }
                final List<Sgdb.Game> ff = found;
                final int fid = autoId;
                final String fname = autoName;
                Net.UI.post(() -> {
                    e.thumb = fth;
                    if (fid > 0 && e.gameId == 0) {
                        Sgdb.Game g = new Sgdb.Game();
                        g.id = fid;
                        g.name = fname;
                        link(e, g);
                    } else if (e.gameId == 0 && ff != null && !ff.isEmpty() && e.found == null) {
                        e.found = new ArrayList<>(ff.size() > 6 ? ff.subList(0, 6) : ff);
                    }
                    e.searched = true;
                    drawList();
                    if (entries.indexOf(e) == sel) drawDetail();
                });
            }
        });
    }

    static String norm(String s) { return s == null ? "" : s.toLowerCase().replaceAll("[^\\p{L}\\p{N}]+", ""); }

    // ------------------------------------------------------------------ upload

    void uploadAll() {
        if (running) return;
        final List<Entry> todo = new ArrayList<>();
        for (Entry e : entries) if (e.on && (e.prepared ? picked(e) : e.fmtIds.size()) > 0) todo.add(e);
        if (todo.isEmpty()) { status.setText(L.t("Ничего не отмечено")); return; }
        for (Entry e : todo)
            if (e.gameId == 0) {
                status.setTextColor(Ui.WARN);
                status.setText(L.t("Укажите игру для проекта «") + shown(e.name) + "» — без неё сайт не примет загрузку.");
                select(entries.indexOf(e));
                return;
            }
        running = true;
        Ui.setEnabledLook(btn, false, Ui.OK);
        status.setTextColor(Ui.SUB);
        log.removeAllViews();
        final Sgdb api = a.sgdb();
        final int selNow = sel;
        Q.execute(() -> {
            int ok = 0, all = 0, done = 0;
            for (Entry e : todo) all += e.prepared ? picked(e) : e.fmtIds.size();
            for (final Entry e : todo) {
                Proj p;
                try { p = e.cur ? a.proj : (e.proj != null ? e.proj : Proj.peek(a, e.dir)); } catch (Throwable t) { continue; }
                prepare(e, p);
                for (final Proj.Item it : items(e, p)) {
                    if (!Boolean.TRUE.equals(e.pick.get(it.fmt.id))) continue;
                    done++;
                    final String what = e.name + " · " + it.fmt.name;
                    final int fd = done, fa = all;
                    Net.UI.post(() -> status.setText(L.t("Загружаю ") + fd + L.t(" из ") + fa + ": " + what + "…"));
                    final String[] lastName = new String[1];
                    final byte[][] last = new byte[1][];
                    String r = send(api, e, p, it, last, lastName);
                    boolean good = "ok".equals(r);
                    if (!good && keyRefused(r)) { keyDead = true; }
                    if (good) { ok++; UploadsScr.log(a, e.name, e.gameId, it.fmt.name + (it.fmt.isLogo() ? "" : " " + it.fmt.size), Exporter.fileName(p, it, it.fmt.w, it.fmt.h)); }
                    final String line = (good ? "✓ " : "✗ ") + what + (good ? L.t(" → раздел ") + section(it.fmt) + L.t(" · появится после проверки сайтом") : ": " + r);
                    final boolean fg = good;
                    final int gid = e.gameId;
                    Net.UI.post(() -> {
                        if (fg || last[0] == null) { log.addView(Ui.plain(a, line, 13, fg ? Ui.OK : Ui.ERR, false)); return; }
                        LinearLayout lr = Ui.row(a);
                        lr.setGravity(Ui.G_CENTER_V);
                        lr.addView(Ui.plain(a, line, 13, Ui.ERR, false), Ui.lp(0, Ui.WRAP, 1));
                        TextView via = Ui.small(a, "Через сайт", true);
                        via.setOnClickListener(v -> viaSite(gid, last[0], lastName[0]));
                        lr.addView(via, Ui.lpm(Ui.WRAP, Ui.WRAP, 8, 0, 0, 0));
                        log.addView(lr);
                    });
                }
                if (!e.cur && entries.indexOf(e) != selNow) e.proj = null;
            }
            final int fo = ok, ft = done;
            final boolean kd = keyDead;
            keyDead = false;
            Net.UI.post(() -> {
                running = false;
                if (kd) { keyLost(); return; }
                Ui.setEnabledLook(btn, true, Ui.OK);
                status.setText(L.t(fo == ft ? "Готово: всё отправлено на SteamGridDB. Проверить — «Мой профиль на сайте»." : "Загружено " + fo + " из " + ft + ". Причины — в строках выше."));
            });
        });
    }

    /** Encodes and uploads one picture; a file the site finds too heavy is made lighter and sent again. */
    /**
     * When the API does not take a picture: the game's page on the site opens inside the app, and its upload form
     * gets this file straight from the app (nothing is saved to the tablet).
     */
    void viaSite(int gameId, byte[] d, String name) {
        try {
            File dir = new File(a.getCacheDir(), "to_site");
            dir.mkdirs();
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) f.delete();
            File f = new File(dir, name);
            java.io.FileOutputStream o = new java.io.FileOutputStream(f);
            o.write(d);
            o.close();
            a.offerToSite(f);
            a.toast("На сайте нажмите загрузку (Upload) и выберите раздел — файл подставится сам");
            a.push(new AccountScr(a, Sgdb.SITE + "/game/" + gameId));
        } catch (Exception ex) {
            a.toast("Не удалось подготовить файл для сайта");
        }
    }

    volatile boolean keyDead;

    String send(Sgdb api, Entry e, Proj p, Proj.Item it, byte[][] last, String[] lastName) {
        String style = e.style.get(it.fmt.id);
        String r = "";
        for (int attempt = 0; attempt < 3; attempt++) {
            byte[] d;
            try { d = encode(p, it, attempt); } catch (Throwable t) { return L.t("не удалось подготовить файл"); }
            String name = Exporter.fileName(p, it, it.fmt.w, it.fmt.h).replaceAll("\\.png$", "") + ext(d);
            last[0] = d;
            lastName[0] = name;
            try { r = api.upload(it.fmt.sgdbType, e.gameId, style, d, name, mime(d), e.nsfw, e.humor, e.epi); }
            catch (Exception ex) { r = ex.getMessage() == null ? "ошибка сети" : ex.getMessage(); }
            if ("ok".equals(r)) return r;
            if (keyRefused(r)) return r;
            String low = r.toLowerCase();
            if (low.contains("429") || low.contains("подождать")) { try { Thread.sleep(6000); } catch (InterruptedException ignored) {} continue; }
            if (!(low.contains("large") || low.contains("big") || low.contains("size") || low.contains("mb") || low.contains("exceed")
                    || low.contains("больш") || low.contains("размер") || low.contains("413"))) return r;
        }
        return r;
    }

    /** attempt 0: as usual; 1 and 2: lighter (WebP lower quality / fewer frames; JPEG for covers without transparency). */
    byte[] encode(Proj p, Proj.Item it, int attempt) throws Exception {
        if (attempt == 0) return Exporter.encodeForSite(a, p, it, it.fmt.w, it.fmt.h, null);
        if (it.animated() && !(it.rawUsable() && it.raw != null))
            return Exporter.encodeForSite(a, p, it, it.fmt.w, it.fmt.h, null, attempt == 1 ? 60 : 45, attempt == 1 ? 1 : 2);
        byte[] base = Exporter.encode(a, p, it, it.fmt.w, it.fmt.h, null);
        Bitmap b = Img.decode(base, 4096);
        if (b == null) return base;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        boolean alpha = it.fmt.isLogo() || it.fmt.sgdbType.equals("icons");
        if (alpha) return WebpAnim.still(b, attempt == 1 ? 90 : 75);
        b.compress(Bitmap.CompressFormat.JPEG, attempt == 1 ? 92 : 82, o);
        return o.toByteArray();
    }

    static String ext(byte[] d) { return Exporter.isWebp(d) ? ".webp" : isJpeg(d) ? ".jpg" : ".png"; }

    static String mime(byte[] d) { return Exporter.isWebp(d) ? "image/webp" : isJpeg(d) ? "image/jpeg" : "image/png"; }

    static boolean isJpeg(byte[] d) { return d != null && d.length > 3 && (d[0] & 255) == 0xFF && (d[1] & 255) == 0xD8; }
}
