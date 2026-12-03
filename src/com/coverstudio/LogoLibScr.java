package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Logos of thousands of games: transparent PNGs from SteamGridDB (searched by game), filters by style,
 * favourites kept on the phone for offline use. Tap = put on the cover.
 */
public class LogoLibScr extends Scr {
    final Fmt target;
    EditText q;
    LinearLayout games, grid;
    TextView status;
    String style = "all";
    int gameId;
    String gameName;
    int gen;
    final List<TextView> chips = new ArrayList<>();
    /** in the constructor: what happens after a logo is chosen (instead of the library's way) */
    Runnable onTaken;
    /** in the constructor: rebuild its panel (the library screen rebuilds itself) */
    Runnable onRebuild;
    /** Библиотека → Лого игр: console sections with my logo templates */
    boolean library;
    /** library: null = logos from the site, "*" = all my templates, otherwise one console */
    String console;
    int pick;                                        // 1 — moving templates, 2 — deleting them
    final java.util.Set<String> picked = new java.util.LinkedHashSet<>();
    String dest;
    final List<View> squares = new ArrayList<>();
    final List<String> squareCons = new ArrayList<>();
    TextView pickBtn;
    /** constructor: a row above the logos («Цвет лого») and the logos in their own scrolling box */
    View aboveGrid;
    ScrollView viewport;
    boolean boxed;
    InnerScroll box;
    /** logos found last (coming back to «Выбор лого» shows them at once, without loading again) */
    List<Sgdb.Asset> found;
    /** the logo put on the cover last: its tile is outlined */
    String chosen;
    final List<View> cellViews = new ArrayList<>();
    final List<String> cellKeys = new ArrayList<>();

    void keep(View cell, String key) {
        cellViews.add(cell);
        cellKeys.add(key);
        mark(cell, key);
    }

    void mark(View cell, String key) {
        boolean on = key.equals(chosen);
        cell.setBackground(Ui.round(Ui.CARD, 12, on ? Ui.ACC : Ui.STROKE, on ? 3 : 1));
    }

    void choose(String key) {
        chosen = key;
        for (int k = 0; k < cellViews.size(); k++) mark(cellViews.get(k), cellKeys.get(k));
    }
    int foundGid;
    String foundStyle;

    public LogoLibScr(App a, Fmt target) {
        super(a);
        this.target = target;
        gameId = a.proj.gameId;
        gameName = a.proj.game;
    }

    @Override
    protected boolean rebuildOnShow() { return false; }

    @Override
    protected String title() { return "Логотипы игр"; }

    @Override
    protected String subtitle() { return "прозрачные PNG · SteamGridDB"; }

    File favDir() {
        File d = new File(a.getFilesDir(), "logo_fav");
        d.mkdirs();
        return d;
    }

    @Override
    protected View build() {
        ScrollView[] sv = new ScrollView[1];
        LinearLayout l = page(sv);
        fill(l);
        return sv[0];
    }

    void rebuild() {
        if (onRebuild != null) onRebuild.run();
        else { cached = null; a.refresh(); }
    }

    /** The whole screen into a container (the library page, or the constructor's «Выбор лого»). */
    void fill(LinearLayout l) {
        chips.clear();
        q = Ui.input(a, "Поиск логотипа по игре…", false);
        q.setText(gameName);
        l.addView(q, Ui.lp(Ui.MATCH, Ui.WRAP));
        if (library) consoleRow(l);
        LinearLayout r = Ui.row(a);
        String[] ids = library ? new String[]{"all", "official", "white", "black", "custom", "fav"} : new String[]{"all", "official", "white", "black", "custom", "fav", "mine"};
        String[] names = library ? new String[]{"Все", "Официальный", "Белый", "Чёрный", "Фанатский", "♥ Избранное"} : new String[]{"Все", "Официальный", "Белый", "Чёрный", "Фанатский", "♥ Избранное", "Мои шаблоны"};
        for (int i = 0; i < ids.length; i++) {
            final String id = ids[i];
            TextView t = Ui.chip(a, names[i], id.equals(style));
            t.setOnClickListener(v -> { style = id; for (int k = 0; k < chips.size(); k++) Ui.setChip(chips.get(k), ids[k].equals(style)); load(); });
            chips.add(t);
            Ui.addGapped(r, t, i == 0 ? 0 : 6);
        }
        if (console == null) l.addView(Ui.strip(a, r), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        if (!a.sgdb().hasKey() && console == null) {
            LinearLayout c = Ui.card(a, "Логотипы игр — с SteamGridDB", null);
            c.addView(Ui.text(a, "Тысячи официальных и фанатских логотипов с прозрачным фоном. Чтобы искать их, войдите в SteamGridDB — через Steam, ключ подхватится сам.", 14, Ui.SUB, false));
            TextView in = Ui.small(a, "Войти в SteamGridDB", true);
            in.setOnClickListener(v -> a.go(App.PROFILE, 0));
            c.addView(in, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 10, 0, 0));
            l.addView(c, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
        }
        games = Ui.col(a);
        l.addView(games);
        if (aboveGrid != null) {
            if (aboveGrid.getParent() != null) ((android.view.ViewGroup) aboveGrid.getParent()).removeView(aboveGrid);
            l.addView(aboveGrid, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
        }
        status = Ui.text(a, "", 13, Ui.SUB, false);
        l.addView(status, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 4));
        grid = Ui.col(a);
        if (boxed) {
            // the logos scroll by themselves; search, filters and the colour stay in place
            box = new InnerScroll(a);
            box.setBackground(Ui.round(0xFF0D0F15, 14, Ui.STROKE, 1));
            box.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
            box.setClipToPadding(true);
            box.addView(grid, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
            l.addView(box, Ui.lp(Ui.MATCH, Ui.dp(420)));
            fitBox(0);
        } else {
            box = null;
            l.addView(grid);
        }
        if (pick != 0) pickButtons(l);
        if (console == null) note(l, "Долгое нажатие — в избранное (хранится на телефоне, работает без интернета).").setPadding(0, Ui.dp(10), 0, 0);
        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}

            public void onTextChanged(CharSequence s, int st, int b, int c) {}

            public void afterTextChanged(Editable e) {
                final String t = e.toString().trim();
                final int my = ++gen;
                Net.UI.postDelayed(() -> {
                    if (my != gen || t.equals(gameName)) return;
                    if (library && console != null && t.length() >= 2) { console = null; exitPick(); gameName = t; rebuild(); return; }   // typing = looking on the site
                    searchGames(t);
                }, 450);
            }
        });
        load();
    }

    /** the logo box takes the rest of the visible page (at least a few rows) */
    void fitBox(final int tries) {
        final InnerScroll b = box;
        if (b == null) return;
        b.post(() -> {
            if (b != box) return;
            if (viewport == null || viewport.getHeight() == 0 || !b.isAttachedToWindow()) { if (tries < 5) fitBox(tries + 1); return; }
            int[] p = new int[2], v = new int[2];
            b.getLocationOnScreen(p);
            viewport.getLocationOnScreen(v);
            int top = p[1] - v[1] + viewport.getScrollY();
            int h = Math.max(Ui.dp(300), viewport.getHeight() - top - Ui.dp(10));
            if (Math.abs(b.getLayoutParams().height - h) > 2) { b.getLayoutParams().height = h; b.requestLayout(); }
        });
    }

    /** A scroll box inside the page: a finger on it scrolls only the logos, elsewhere the page scrolls. */
    static final class InnerScroll extends ScrollView {
        InnerScroll(android.content.Context c) { super(c); }

        boolean canMove() { return canScrollVertically(1) || canScrollVertically(-1); }

        @Override
        public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
            if (e.getActionMasked() == 0 && canMove()) getParent().requestDisallowInterceptTouchEvent(true);
            return super.onInterceptTouchEvent(e);
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent e) {
            int m = e.getActionMasked();
            if (m == 0 && canMove()) getParent().requestDisallowInterceptTouchEvent(true);
            else if (m == 1 || m == 3) getParent().requestDisallowInterceptTouchEvent(false);
            return super.onTouchEvent(e);
        }
    }

    void searchGames(String t) {
        games.removeAllViews();
        if (t.length() < 2) return;
        final Sgdb api = a.sgdb();
        if (!api.hasKey()) { status.setText("Войдите в SteamGridDB (раздел «Профиль»), чтобы искать логотипы"); return; }
        Net.IO.execute(() -> {
            List<Sgdb.Game> res;
            try {
                res = api.search(t);
                String tl = LibraryScr.translit(t);
                if (!tl.equals(t)) for (Sgdb.Game g : api.search(tl)) if (!LibraryScr.contains(res, g.id)) res.add(g);
            } catch (Exception e) { Net.UI.post(() -> status.setText(e.getMessage())); return; }
            final List<Sgdb.Game> fr = res;
            Net.UI.post(() -> {
                games.removeAllViews();
                int n = 0;
                for (final Sgdb.Game g : fr) {
                    if (n++ >= 6) break;
                    TextView row = Ui.text(a, g.name + (g.year.isEmpty() ? "" : "  · " + g.year), 15, Ui.TXT, false);
                    row.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
                    row.setBackground(Ui.round(Ui.CARD, 12, Ui.STROKE, 1));
                    row.setOnClickListener(v -> { gameId = g.id; gameName = g.name; games.removeAllViews(); load(); });
                    games.addView(row, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 5, 0, 0));
                }
            });
        });
    }

    void load() {
        grid.removeAllViews();
        cellViews.clear();
        cellKeys.clear();
        if (console != null || style.equals("mine")) { showTpls(); return; }
        if (style.equals("fav")) { showFavs(); return; }
        if (gameId == 0) { status.setText("Найдите игру, чтобы увидеть её логотипы"); return; }
        if (found != null && foundGid == gameId && style.equals(foundStyle)) { showFound(found); return; }
        status.setText("Логотипы «" + gameName + "»…");
        final Sgdb api = a.sgdb();
        final int gid = gameId;
        final String st = style;
        Net.IO.execute(() -> {
            List<Sgdb.Asset> res;
            try { res = api.assets("logos", gid, null, 1, 0); } catch (Exception e) { Net.UI.post(() -> status.setText(e.getMessage())); return; }
            final List<Sgdb.Asset> out = new ArrayList<>();
            for (Sgdb.Asset x : res) if (st.equals("all") || st.equals(x.style)) out.add(x);
            Net.UI.post(() -> {
                if (gid != gameId || !st.equals(style)) return;
                found = out;
                foundGid = gid;
                foundStyle = st;
                showFound(out);
            });
        });
    }

    void showFound(final List<Sgdb.Asset> out) {
        grid.removeAllViews();
        cellViews.clear();
        cellKeys.clear();
        status.setText(out.isEmpty() ? "Логотипов этого вида нет — попробуйте «Все» или сделайте своё лого из шаблона" : gameName + ": " + out.size());
        LinearLayout row = null;
        for (int i = 0; i < out.size(); i++) {
            if (i % 2 == 0) { row = Ui.row(a); grid.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP)); }
            final Sgdb.Asset s = out.get(i);
            LinearLayout cell = tile(s.style + (s.author.isEmpty() ? "" : " · " + s.author));
            ImageView iv = (ImageView) ((FrameLayout) cell.getChildAt(0)).getChildAt(0);
            Net.into(iv, s.thumb, 600);
            cell.setOnClickListener(v -> take(s.url, s.id, false));
            cell.setOnLongClickListener(v -> { fav(s.url, s.id); return true; });
            keep(cell, s.url);
            LinearLayout.LayoutParams p = Ui.lp(0, Ui.WRAP, 1);
            p.setMargins(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
            row.addView(cell, p);
        }
        if (out.size() % 2 == 1) row.addView(new View(a), Ui.lp(0, 1, 1));
    }

    LinearLayout tile(String caption) {
        LinearLayout cell = Ui.col(a);
        cell.setBackground(Ui.round(Ui.CARD, 12, Ui.STROKE, 1));
        cell.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(6));
        FrameLayout f = new FrameLayout(a);
        f.setBackground(new Checker());
        ImageView iv = new ImageView(a);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(6));
        f.addView(iv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        cell.addView(f, Ui.lp(Ui.MATCH, Ui.dp(84)));
        TextView t = Ui.text(a, caption, 12, Ui.SUB, false);
        t.setSingleLine(true);
        t.setPadding(Ui.dp(4), Ui.dp(5), Ui.dp(4), 0);
        cell.addView(t);
        return cell;
    }

    void showFavs() {
        File[] fs = favDir().listFiles();
        if (fs == null || fs.length == 0) { status.setText("Избранного пока нет — долгое нажатие на лого добавит его сюда"); return; }
        status.setText("Избранное: " + fs.length);
        LinearLayout row = null;
        for (int i = 0; i < fs.length; i++) {
            if (i % 2 == 0) { row = Ui.row(a); grid.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP)); }
            final File f = fs[i];
            LinearLayout cell = tile(f.getName().replace(".png", "").replace('_', ' '));
            ImageView iv = (ImageView) ((FrameLayout) cell.getChildAt(0)).getChildAt(0);
            iv.setImageBitmap(BitmapFactory.decodeFile(f.getAbsolutePath()));
            cell.setOnClickListener(v -> take("file:" + f.getAbsolutePath(), 0, true));
            keep(cell, "file:" + f.getAbsolutePath());
            cell.setOnLongClickListener(v -> { a.confirm("Убрать из избранного?", f.getName(), "Убрать", () -> { f.delete(); load(); }); return true; });
            LinearLayout.LayoutParams p = Ui.lp(0, Ui.WRAP, 1);
            p.setMargins(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
            row.addView(cell, p);
        }
        if (fs.length % 2 == 1) row.addView(new View(a), Ui.lp(0, 1, 1));
    }

    void fav(String url, int id) {
        final String name = (gameName.isEmpty() ? "logo" : gameName.replaceAll("[^A-Za-z0-9А-Яа-я]+", "_")) + "_" + id + ".png";
        Net.IO.execute(() -> {
            try {
                byte[] d = Sgdb.download(url);
                FileOutputStream o = new FileOutputStream(new File(favDir(), name));
                o.write(d);
                o.close();
                a.toast("Добавлено в избранное");
            } catch (Exception e) { a.toast("Не удалось сохранить: " + e.getMessage()); }
        });
    }

    void take(final String url, int id, boolean local) {
        status.setText("Скачиваю лого…");
        Net.IO.execute(() -> {
            try {
                byte[] d = local ? Img.readAll(new java.io.FileInputStream(url.substring(5))) : Sgdb.download(url);
                Bitmap b = Img.decode(d, 2048);
                if (b == null) throw new Exception("не картинка");
                final Bitmap t = Img.trim(b);
                final boolean exactRaw = !local;
                Net.UI.post(() -> {
                    Proj p = a.proj;
                    p.logo = t;
                    p.logoNote = "SteamGridDB · " + gameName;
                    Proj.Item li = p.getOrCreate(Fmt.LOGO);
                    li.src = t;
                    li.raw = exactRaw ? d : null;
                    li.sourceNote = p.logoNote;
                    Proj.Item it = p.item(target);
                    if (it == null) it = a.demo.get(target.id);
                    if (it != null && !target.isLogo()) {
                        if (!it.logoOn) Proj.defaultPlace(it);
                        it.logoOn = true;
                        Compose.applyPreset(it.place, it.place.preset, t.getWidth() / (float) t.getHeight(), target.w, target.h);
                        it.raw = null;
                    }
                    a.saveProject();
                    a.toast("Лого поставлено");
                    choose(url);
                    if (onTaken != null) onTaken.run();
                    else a.logoReady(this, target, "glogo");
                });
            } catch (Exception e) { Net.UI.post(() -> status.setText("Ошибка: " + e.getMessage())); }
        });
    }

    // ------------------------------------------------------------------ my logo templates («Сделать шаблон»)

    /** Library: «С сайта» · «Все шаблоны» · consoles, and «⋮» to move or delete templates. */
    void consoleRow(LinearLayout l) {
        LinearLayout cr = Ui.row(a);
        cr.setGravity(Ui.G_CENTER_V);
        squares.clear();
        squareCons.clear();
        if (console != null && console.equals(dest)) dest = null;
        List<String> all = new ArrayList<>();
        all.add(null);
        all.add(LogoTpls.MINE);
        all.add("*");
        for (String c : LogoTpls.CONSOLES) all.add(c);
        for (int i = 0; i < all.size(); i++) {
            final String c = all.get(i);
            String label = c == null ? "С сайта" : c.equals("*") ? "Все шаблоны" : c;
            boolean on = c == null ? console == null : c.equals(console);
            TextView t = Ui.chip(a, label, on);
            t.setOnClickListener(v -> { if (pick != 0 && c == null) return; console = c; rebuild(); });
            if (pick == 1 && c != null && !c.equals("*")) {
                android.widget.FrameLayout w = new android.widget.FrameLayout(a);
                android.widget.FrameLayout.LayoutParams tp = new android.widget.FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
                tp.topMargin = Ui.dp(9);
                tp.rightMargin = Ui.dp(7);
                w.addView(t, tp);
                if (!c.equals(console)) {
                    View sq = new View(a);
                    android.widget.FrameLayout.LayoutParams sp = new android.widget.FrameLayout.LayoutParams(Ui.dp(20), Ui.dp(20));
                    sp.gravity = Ui.G_TOP | Ui.G_END;
                    w.addView(sq, sp);
                    sq.setOnClickListener(v -> { dest = c.equals(dest) ? null : c; updatePick(); });
                    squares.add(sq);
                    squareCons.add(c);
                }
                Ui.addGapped(cr, w, 0);
            } else Ui.addGapped(cr, t, i == 0 ? 0 : 6);
        }
        final FramePages.MoreBtn more = new FramePages.MoreBtn(a);
        more.close = pick != 0;
        more.setOnClickListener(v -> {
            if (pick != 0) { exitPick(); rebuild(); return; }
            if (console == null) { a.toast("Выберите консоль или «Все шаблоны»"); return; }
            FramePages.Act[] acts = new FramePages.Act[2];
            for (int k = 0; k < 2; k++) {
                final int mode = k + 1;
                acts[k] = () -> { pick = mode; picked.clear(); dest = null; rebuild(); };
            }
            FramePages.menu(a, more, "Шаблоны лого · " + (console.equals("*") ? L.t("Все шаблоны") : console), new String[]{"Переместить шаблоны", "Удалить шаблоны"},
                    new int[]{0, 1}, new int[]{Ui.TXT, 0xFFF0646A}, acts);
        });
        l.addView(new FramePages.EndRow(a, Ui.strip(a, cr), more, Ui.dp(8), pick == 1 ? Ui.dp(9) : 0), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
    }

    void showTpls() {
        String c = library ? (console == null || console.equals("*") ? null : console) : null;
        List<LogoTpls.T> list = LogoTpls.of(a, c);
        if (list.isEmpty()) {
            status.setText(library && c != null ? L.t("Шаблонов в «") + L.t(c) + L.t("» пока нет") : "Шаблонов пока нет — в конструкторе: «Лого игры» → «Анимация» → «Сделать шаблон»");
            return;
        }
        status.setText((c == null ? L.t("Мои шаблоны") : L.t(c)) + ": " + list.size());
        int cols = Ui.wide() ? 3 : 2;
        LinearLayout row = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % cols == 0) { row = Ui.row(a); grid.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP)); }
            final LogoTpls.T t = list.get(i);
            LinearLayout cell = tile((t.name.isEmpty() ? "" : t.name + " · ") + L.t(LogoFx.name(t.fx)) + (c == null && library ? " · " + L.t(t.console) : ""));
            FrameLayout fl = (FrameLayout) cell.getChildAt(0);
            ImageView iv = (ImageView) fl.getChildAt(0);
            // the template plays as it will on the cover: its colour, animation and the animation's colour
            Bitmap lk = LogoTpls.look(t);
            if (lk != null) {
                LogoAnimScr.Tile tl = new LogoAnimScr.Tile(a, new LogoFx.Prep(LogoAnimScr.shrink(lk, 260)), false);
                tl.fx = t.fx;
                tl.acc = t.acc;
                fl.removeView(iv);
                fl.addView(tl, 0, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
            }
            if (pick != 0) {
                final View ck = new View(a);
                FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(Ui.dp(22), Ui.dp(22));
                cp.gravity = Ui.G_TOP | Ui.G_END;
                cp.topMargin = Ui.dp(5);
                cp.rightMargin = Ui.dp(5);
                fl.addView(ck, cp);
                Runnable mark = () -> {
                    boolean on = picked.contains(t.id);
                    ck.setBackground(Ui.round(on ? Ui.ACC : 0x88000000, 11, on ? Ui.ACC : 0xFFFFFFFF, 2));
                    ck.setForeground(on ? new EditScr.TickDrawable() : null);
                };
                mark.run();
                cell.setOnClickListener(v -> { if (!picked.remove(t.id)) picked.add(t.id); mark.run(); updatePick(); });
            } else { cell.setOnClickListener(v -> useTpl(t)); keep(cell, "tpl:" + t.id); }
            LinearLayout.LayoutParams p = Ui.lp(0, Ui.WRAP, 1);
            p.setMargins(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
            row.addView(cell, p);
        }
        if (row != null) for (int k = list.size() % cols; k > 0 && k < cols; k++) row.addView(new View(a), Ui.lp(0, 1, 1));
    }

    /** A template: its logo with its animation and colour goes onto the cover at once. */
    void useTpl(LogoTpls.T t) {
        Bitmap b = LogoTpls.bitmap(t);
        if (b == null) { a.toast("Не удалось открыть картинку"); return; }
        Proj p = a.proj;
        p.logo = b;
        p.logoNote = "шаблон лого · " + t.name;
        Proj.Item li = p.getOrCreate(Fmt.LOGO);
        li.src = b;
        li.raw = null;
        li.sourceNote = p.logoNote;
        li.logoFx = t.fx;
        li.logoAcc = t.acc;
        Proj.Item it = p.item(target);
        if (it == null) it = a.demo.get(target.id);
        if (it != null && !target.isLogo()) {
            if (!it.logoOn) Proj.defaultPlace(it);
            it.logoOn = true;
            Compose.applyPreset(it.place, it.place.preset, b.getWidth() / (float) b.getHeight(), target.w, target.h);
            it.logoFx = t.fx;
            it.logoAcc = t.acc;
            it.logoTint = t.tint;
            it.raw = null;
        }
        lastTpl = t;
        choose("tpl:" + t.id);
        a.saveProject();
        a.toast("Лого поставлено");
        if (onTaken != null) onTaken.run();
        else a.logoReady(this, target, "glogo");
    }

    /** the template chosen last (the constructor gives its animation to the open cover too) */
    LogoTpls.T lastTpl;

    void pickButtons(LinearLayout l) {
        pickBtn = Ui.button(a, pick == 1 ? "Переместить" : "Удалить", Ui.OK);
        pickBtn.setOnClickListener(v -> doPick());
        TextView cancel = Ui.button(a, "Отмена", Ui.CHIP);
        cancel.setBackground(Ui.round(Ui.CHIP, 26, Ui.STROKE, 1));
        cancel.setTextColor(Ui.TXT);
        cancel.setOnClickListener(v -> { exitPick(); rebuild(); });
        LinearLayout br = Ui.row(a);
        br.addView(cancel, Ui.lp(0, Ui.WRAP, 1));
        LinearLayout.LayoutParams bp = Ui.lp(0, Ui.WRAP, 2);
        bp.leftMargin = Ui.dp(12);
        br.addView(pickBtn, bp);
        l.addView(br, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 4));
        updatePick();
    }

    void exitPick() {
        pick = 0;
        picked.clear();
        dest = null;
        pickBtn = null;
    }

    /** same as with frames: the button turns bright once templates (and, for moving, a console) are marked */
    void updatePick() {
        for (int k = 0; k < squares.size(); k++) {
            boolean on = squareCons.get(k).equals(dest);
            squares.get(k).setBackground(Ui.round(on ? Ui.OK : 0xFF0D0F15, 5, on ? Ui.OK : 0xFFFFFFFF, 2));
            squares.get(k).setForeground(on ? new EditScr.TickDrawable() : null);
        }
        if (pickBtn == null) return;
        int n = picked.size();
        boolean ready = pick == 1 ? n > 0 && dest != null : n > 0;
        if (pick == 1) {
            pickBtn.setText(ready ? L.t("Переместить") + " (" + n + ") → " + dest : n > 0 ? L.t("Переместить") + " (" + n + ")" : L.t("Переместить"));
            pickBtn.setBackground(Ui.round(ready ? 0xFF22C55E : 0xFF1D4A31, 26, 0, 0));
            pickBtn.setTextColor(ready ? 0xFF06200F : 0xFF6E9C80);
        } else {
            pickBtn.setText(n > 0 ? L.t("Удалить") + " (" + n + ")" : L.t("Удалить"));
            pickBtn.setBackground(Ui.round(ready ? 0xFFE5484D : 0xFF4A2224, 26, 0, 0));
            pickBtn.setTextColor(ready ? 0xFFFFFFFF : 0xFFA77173);
        }
        pickBtn.setEnabled(ready);
    }

    void doPick() {
        final List<String> ids = new ArrayList<>(picked);
        if (ids.isEmpty()) return;
        if (pick == 1) {
            if (dest == null) return;
            for (String id : ids) LogoTpls.move(a, id, dest);
            a.toast(L.t("Перенесено шаблонов: ") + ids.size() + " → " + L.t(dest));
            exitPick();
            rebuild();
            return;
        }
        a.confirm("Удалить шаблоны?", L.t("Отмечено шаблонов: ") + ids.size() + L.t(". Они пропадут из «Лого игр»."), "Удалить", () -> {
            for (String id : ids) LogoTpls.delete(a, id);
            a.toast(L.t("Удалено шаблонов: ") + ids.size());
            exitPick();
            rebuild();
        });
    }

    @Override
    public boolean onBack() {
        if (pick != 0) { exitPick(); rebuild(); return true; }
        return false;
    }
}
