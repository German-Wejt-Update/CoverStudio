package com.coverstudio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Library: smart game search (SteamGridDB), per-game tool list as geometric shapes, own photo, Steam Deck preview. */
public class LibraryScr extends Scr {
    EditText q;
    LinearLayout results, tools;
    TextView status;
    String filter = "all";
    int searchGen = 0;
    List<Sgdb.Game> last = new ArrayList<>();
    final TextView[] filterChips = new TextView[3];

    public LibraryScr(App a) { super(a); }

    @Override
    protected View build() {
        ScrollView[] sv = new ScrollView[1];
        LinearLayout l = page(sv);
        boolean key = a.sgdb().hasKey();

        LinearLayout[] sp = Ui.split(a, l, 1f, 1.1f, 0);
        LinearLayout L = sp[0];
        q = Ui.input(a, "Поиск игры: название, сокращение, по-русски…", false);
        L.addView(q, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
        LinearLayout fr = Ui.row(a);
        String[] ids = {"all", "steam", "other"}, names = {"Все", "Steam", "Не Steam / эмуляторы"};
        for (int i = 0; i < 3; i++) {
            final String id = ids[i];
            TextView t = Ui.chip(a, names[i], id.equals(filter));
            t.setOnClickListener(v -> { filter = id; for (int k = 0; k < 3; k++) Ui.setChip(filterChips[k], ids[k].equals(filter)); showResults(last); });
            filterChips[i] = t;
            Ui.addGapped(fr, t, i == 0 ? 0 : 6);
        }
        L.addView(Ui.strip(a, fr), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        status = Ui.text(a, key ? "Опечатки, сокращения («hk») и русские названия понимаются" : "", 12, Ui.SUB, false);
        L.addView(status, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
        results = Ui.col(a);
        L.addView(results);
        if (!key) {
            LinearLayout c = Ui.card(a);
            c.addView(Ui.text(a, "Поиск игр работает через ваш аккаунт SteamGridDB", 15, Ui.TXT, true));
            c.addView(Ui.text(a, "Вход — через Steam, отдельного пароля нет. Ключ подхватится сам.", 13, Ui.SUB, false));
            TextView b = Ui.small(a, "Войти в SteamGridDB", true);
            b.setOnClickListener(v -> a.go(App.PROFILE, 0));
            c.addView(b, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 10, 0, 0));
            L.addView(c, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        }
        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}

            public void onTextChanged(CharSequence s, int st, int b, int c) {}

            public void afterTextChanged(Editable e) { scheduleSearch(e.toString()); }
        });
        q.setOnEditorActionListener((v, act, ev) -> {
            String s = q.getText().toString().trim();
            if (!s.isEmpty() && !a.sgdb().hasKey()) pickGame(s, 0);
            return false;
        });

        // current game tools
        tools = Ui.col(a);
        sp[1].addView(tools);
        fillTools();

        TextView add = Ui.button(a, "+ Добавить своё фото, рамку или лого", Ui.ACC);
        add.setOnClickListener(v -> a.push(new AddScr(a, null, "photo", null)));
        l.addView(add, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 14, 0, 0));

        section(l, "Как будет на Steam Deck");
        DeckPreview dp = new DeckPreview(a, a.proj);
        l.addView(dp, Ui.lp(Ui.MATCH, Ui.WRAP));
        note(l, "Главная и страница игры в игровом режиме: Hero с лого сверху, обложки Grid в ряду.").setPadding(0, Ui.dp(6), 0, 0);
        return sv[0];
    }

    // ------------------------------------------------------------------ search

    final Runnable[] pending = new Runnable[1];

    void scheduleSearch(String s) {
        if (pending[0] != null) Net.UI.removeCallbacks(pending[0]);
        final String term = s.trim();
        if (term.length() < 2) { results.removeAllViews(); return; }
        pending[0] = () -> search(term);
        Net.UI.postDelayed(pending[0], 450);
    }

    void search(final String term) {
        final int my = ++searchGen;
        final Sgdb api = a.sgdb();
        if (!api.hasKey()) {
            // no account: offer the typed name and the recent games
            List<Sgdb.Game> loc = localMatches(term);
            Sgdb.Game g = new Sgdb.Game();
            g.id = 0;
            g.name = term;
            g.year = "без SteamGridDB";
            loc.add(0, g);
            showResults(loc);
            return;
        }
        status.setText("Ищу…");
        Net.IO.execute(() -> {
            List<Sgdb.Game> res = new ArrayList<>();
            String err = null;
            try {
                List<String> terms = new ArrayList<>();
                terms.add(term);
                String lat = translit(term);
                if (!lat.equals(term)) terms.add(lat);
                for (String t : terms) for (Sgdb.Game g : api.search(t)) if (!contains(res, g.id)) res.add(g);
                // abbreviations from previously seen games ("hk" → Hollow Knight)
                for (Sgdb.Game g : localMatches(term)) if (!contains(res, g.id)) res.add(0, g);
            } catch (Exception e) { err = e.getMessage(); }
            final String fe = err;
            Net.UI.post(() -> {
                if (my != searchGen) return;
                status.setText(fe != null ? fe : res.isEmpty() ? "Ничего не нашлось — попробуйте по-английски" : "Найдено: " + res.size());
                status.setTextColor(fe != null ? Ui.ERR : Ui.SUB);
                last = res;
                remember(res);
                showResults(res);
            });
        });
    }

    static boolean contains(List<Sgdb.Game> l, int id) {
        for (Sgdb.Game g : l) if (g.id == id && id != 0) return true;
        return false;
    }

    void showResults(List<Sgdb.Game> list) {
        results.removeAllViews();
        int n = 0;
        for (final Sgdb.Game g : list) {
            boolean steam = g.types.contains("steam");
            if (filter.equals("steam") && !steam && g.id != 0) continue;
            if (filter.equals("other") && steam) continue;
            if (n++ >= 12) break;
            LinearLayout r = Ui.row(a);
            r.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
            boolean cur = g.id != 0 && g.id == a.proj.gameId;
            r.setBackground(Ui.round(cur ? Ui.SEL : Ui.CARD, 14, cur ? Ui.ACC : Ui.STROKE, 1));
            LinearLayout tx = Ui.col(a);
            tx.addView(Ui.text(a, g.name + (g.verified ? "  ✓" : ""), 16, Ui.TXT, true));
            StringBuilder meta = new StringBuilder(g.year);
            for (String t : g.types) meta.append(meta.length() > 0 ? " · " : "").append(t);
            if (meta.length() > 0) tx.addView(Ui.text(a, meta.toString(), 13, Ui.SUB, false));
            r.addView(tx, Ui.lp(0, Ui.WRAP, 1));
            r.addView(Ui.text(a, "›", 22, Ui.SUB, false));
            r.setOnClickListener(v -> pickGame(g.name, g.id));
            results.addView(r, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
        }
    }

    void pickGame(String name, int id) {
        Runnable go = () -> {
            a.proj.setGame(name, id); a.updateHeader(); if (a.editor != null) a.editor.cached = null;
            results.removeAllViews();
            q.setText("");
            fillTools();
        };
        if (!a.proj.game.isEmpty() && !(a.proj.game.equals(name) && a.proj.gameId == id))
            a.toast("«" + a.proj.game + "» сохранён в «Игры → Недавние»");
        go.run();
    }

    // ------------------------------------------------------------------ recent games: abbreviations & offline search

    void remember(List<Sgdb.Game> res) {
        try {
            JSONArray arr = new JSONArray(a.prefs.getString("recent_games", "[]"));
            for (Sgdb.Game g : res) {
                boolean have = false;
                for (int i = 0; i < arr.length(); i++) if (arr.getJSONObject(i).optInt("id") == g.id) { have = true; break; }
                if (!have) arr.put(new JSONObject().put("id", g.id).put("name", g.name).put("year", g.year));
            }
            while (arr.length() > 300) arr.remove(0);
            a.prefs.edit().putString("recent_games", arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    List<Sgdb.Game> localMatches(String term) {
        List<Sgdb.Game> out = new ArrayList<>();
        String t = translit(term.toLowerCase().trim()).replace(" ", "");
        if (t.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(a.prefs.getString("recent_games", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String name = o.optString("name");
                StringBuilder ini = new StringBuilder();
                for (String w : name.toLowerCase().split("[^a-z0-9а-я]+")) if (!w.isEmpty()) ini.append(w.charAt(0));
                if (ini.toString().equals(t) || (t.length() >= 3 && ini.toString().startsWith(t))) {
                    Sgdb.Game g = new Sgdb.Game();
                    g.id = o.optInt("id");
                    g.name = name;
                    g.year = o.optString("year");
                    out.add(g);
                }
            }
        } catch (Exception ignored) {}
        return out;
    }

    static final String[][] TR = {{"а", "a"}, {"б", "b"}, {"в", "v"}, {"г", "g"}, {"д", "d"}, {"е", "e"}, {"ё", "e"}, {"ж", "zh"}, {"з", "z"},
            {"и", "i"}, {"й", "y"}, {"к", "k"}, {"л", "l"}, {"м", "m"}, {"н", "n"}, {"о", "o"}, {"п", "p"}, {"р", "r"}, {"с", "s"}, {"т", "t"},
            {"у", "u"}, {"ф", "f"}, {"х", "h"}, {"ц", "ts"}, {"ч", "ch"}, {"ш", "sh"}, {"щ", "sch"}, {"ъ", ""}, {"ы", "y"}, {"ь", ""},
            {"э", "e"}, {"ю", "yu"}, {"я", "ya"}};

    /** "холоу кнайт" → "holou knayt" (lets SteamGridDB's fuzzy search find "Hollow Knight"). */
    static String translit(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) {
            String c = String.valueOf(Character.toLowerCase(ch)), r = null;
            for (String[] p : TR) if (p[0].equals(c)) { r = p[1]; break; }
            b.append(r != null ? r : String.valueOf(ch));
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ tools for the chosen game

    void fillTools() {
        tools.removeAllViews();
        Proj p = a.proj;
        if (p.game.isEmpty()) return;
        LinearLayout c = Ui.card(a);
        LinearLayout h = Ui.row(a);
        h.addView(Ui.text(a, p.game + " — инструменты", 17, Ui.TXT, true), Ui.lp(0, Ui.WRAP, 1));
        c.addView(h);
        if (p.gameId == 0) c.addView(Ui.text(a, "Игра без SteamGridDB: можно делать свои обложки, загрузка на сайт недоступна", 12, Ui.WARN, false));
        Fmt[] fs = {Fmt.GRID, Fmt.WIDE, Fmt.HERO, Fmt.LOGO, Fmt.ICON, Fmt.SQUARE};
        final List<TextView> counts = new ArrayList<>();
        for (final Fmt f : fs) {
            LinearLayout r = Ui.row(a);
            r.setPadding(0, Ui.dp(10), 0, Ui.dp(10));
            ToolShape sh = new ToolShape(a, f);
            r.addView(sh, Ui.lp(Ui.dp(76), Ui.dp(44)));
            LinearLayout tx = Ui.col(a);
            tx.setPadding(Ui.dp(10), 0, 0, 0);
            Proj.Item it = p.item(f);
            tx.addView(Ui.text(a, f.name, 15, Ui.TXT, true));
            tx.addView(Ui.text(a, f.size + " · " + f.use, 12, Ui.SUB, false));
            TextView cnt = Ui.text(a, it != null ? "✓ готово — открыть конструктор" : p.gameId != 0 ? "на SGDB: …" : "", 12, it != null ? Ui.OK : Ui.SUB, false);
            cnt.setTag(f);
            if (it == null) counts.add(cnt);
            tx.addView(cnt);
            r.addView(tx, Ui.lp(0, Ui.WRAP, 1));
            if (it != null) r.setOnClickListener(v -> openFormat(f));
            c.addView(r);
            LinearLayout b = Ui.row(a);
            TextView sg = Ui.small(a, "С SGDB", true), ai = Ui.small(a, "ИИ", false), own = Ui.small(a, "Своё фото", false);
            if (p.gameId == 0) { sg.setEnabled(false); sg.setAlpha(0.4f); }
            sg.setOnClickListener(v -> a.push(f.isLogo() ? new LogoLibScr(a, Fmt.GRID) : new GalleryScr(a, f)));
            ai.setOnClickListener(v -> { a.prefs.edit().putString("ai_fmt", f.id).apply(); a.showTab(1); });
            own.setOnClickListener(v -> a.push(new AddScr(a, f, f.isLogo() ? "logo" : "photo", null)));
            b.addView(sg);
            Ui.addGapped(b, ai, 8);
            Ui.addGapped(b, own, 8);
            if (it != null) {
                TextView ed = Ui.small(a, "Конструктор", false);
                ed.setOnClickListener(v -> openFormat(f));
                Ui.addGapped(b, ed, 8);
            }
            c.addView(Ui.strip(a, b));
            View sep = new View(a);
            sep.setBackgroundColor(Ui.STROKE);
            c.addView(sep, Ui.lpm(Ui.MATCH, 1, 0, 10, 0, 0));
        }
        tools.addView(c, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
        if (p.gameId != 0 && a.sgdb().hasKey()) loadCounts(counts);
    }

    void openFormat(Fmt f) {
        if (f.isLogo()) {
            Proj.Item g = a.proj.item(Fmt.GRID);
            a.push(g != null ? new EditScr(a, Fmt.GRID) : new AddScr(a, Fmt.LOGO, "logo", null));
        } else a.push(new EditScr(a, f));
    }

    void loadCounts(final List<TextView> views) {
        final Sgdb api = a.sgdb();
        final int gid = a.proj.gameId;
        Net.IO.execute(() -> {
            for (final TextView v : views) {
                Fmt f = (Fmt) v.getTag();
                String dims = f.isLogo() || f.isIcon() ? null : f.sgdbDims();
                int all = api.count(f.sgdbType, gid, dims);
                int anim = f.isIcon() || all <= 0 ? 0 : countAnim(api, f, gid, dims);
                Net.UI.post(() -> {
                    if (all < 0) { v.setText("SteamGridDB не ответил"); return; }
                    String s = "на SGDB " + (all >= 50 ? "50+" : String.valueOf(all));
                    if (anim > 0) s += " · анимир. " + (anim >= 50 ? "50+" : anim);
                    v.setText(all == 0 ? "на SGDB пока нет — сделайте первым" : s);
                    v.setTextColor(all == 0 ? Ui.WARN : Ui.OK);
                });
            }
        });
    }

    static int countAnim(Sgdb api, Fmt f, int gid, String dims) {
        try { return api.assets(f.sgdbType, gid, dims, 2, 0).size(); } catch (Exception e) { return -1; }
    }

    /** Small geometric shape of a format with its tag (the "tool" icon). */
    static class ToolShape extends View {
        final Fmt f;
        final Paint p = new Paint(1), t = new Paint(1);

        ToolShape(Context c, Fmt f) {
            super(c);
            this.f = f;
            t.setTextAlign(Paint.Align.CENTER);
            t.setFakeBoldText(true);
        }

        @Override
        protected void onDraw(Canvas c) {
            float W = getWidth(), H = getHeight(), d = Ui.density;
            float a = f.aspect(), w = W - 2 * d, h = w / a;
            if (h > H - 2 * d) { h = H - 2 * d; w = h * a; }
            if (f.isIcon()) { w = h = Math.min(w, h) * 0.8f; }
            RectF r = new RectF((W - w) / 2, (H - h) / 2, (W + w) / 2, (H + h) / 2);
            if (f.isLogo()) {
                float s = 5 * d;
                for (float y = r.top; y < r.bottom; y += s)
                    for (float x = r.left; x < r.right; x += s) {
                        p.setStyle(Paint.Style.FILL);
                        p.setColor(((((int) ((x - r.left) / s)) + ((int) ((y - r.top) / s))) & 1) == 0 ? 0xFF262B37 : 0xFF1C2029);
                        c.drawRect(x, y, Math.min(x + s, r.right), Math.min(y + s, r.bottom), p);
                    }
                p.setPathEffect(new DashPathEffect(new float[]{4 * d, 3 * d}, 0));
            } else {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF1E2C46);
                c.drawRoundRect(r, 3 * d, 3 * d, p);
                p.setPathEffect(null);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f * d);
            p.setColor(0xFF96AAC8);
            c.drawRoundRect(r, 3 * d, 3 * d, p);
            t.setColor(0xFFBECDE6);
            t.setTextSize(Math.min(9.5f * d, r.width() / (f.tag.length() * 0.7f)));
            c.drawText(L.t(f.tag), r.centerX(), r.centerY() + t.getTextSize() * 0.36f, t);
        }
    }
}
