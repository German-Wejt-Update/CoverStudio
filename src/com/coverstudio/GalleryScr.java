package com.coverstudio;

import android.graphics.Bitmap;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Ready-made artwork from SteamGridDB for one format; tap to take it into the project. */
public class GalleryScr extends Scr {
    final Fmt fmt;
    int anim = 0, page = 0;
    LinearLayout grid;
    TextView status, more;
    final List<Sgdb.Asset> items = new ArrayList<>();
    final TextView[] chips = new TextView[3];
    boolean loading;
    /** the game whose artwork is shown: the project's game, or another one found with «Поиск фото» */
    int gid = -1, loadingGid;
    String gname = "";
    LinearLayout games;
    int gen;

    /** frames: pictures become own frames (Конструктор → Рамка); the list starts with the «Steam» game — Steam frames and plates */
    boolean frames;
    int startGid;
    String startName = "";
    /** a double tap takes a picture: the last tapped one and when */
    Sgdb.Asset lastTap;
    long lastTapAt;

    public GalleryScr(App a, Fmt f) {
        super(a);
        fmt = f;
    }

    public static GalleryScr forFrames(App a, Fmt f) {
        GalleryScr g = new GalleryScr(a, f);
        g.frames = true;
        return g;
    }

    /** logos: logos of the project's game; the taken one becomes the project's logo (for the format f) */
    boolean logos;

    public static GalleryScr forLogos(App a, Fmt f) {
        GalleryScr g = new GalleryScr(a, f);
        g.logos = true;
        return g;
    }

    /** the kind of pictures shown (logos are always logos, whatever the format they go on) */
    Fmt look() { return logos ? Fmt.LOGO : fmt; }

    @Override
    protected boolean rebuildOnShow() { return false; }

    @Override
    protected String title() { return frames ? "Рамки для " + fmt.name + " с SteamGridDB" : logos ? "Лого с SteamGridDB" : fmt.name + " с SteamGridDB"; }

    @Override
    protected String subtitle() { return frames ? "двойное нажатие или синий значок — поставить" : a.proj.game; }

    @Override
    protected View build() {
        ScrollView[] sv = new ScrollView[1];
        LinearLayout l = page(sv);
        boolean first = gid < 0;
        if (first) {
            if (frames) { gid = 0; gname = "Steam"; }
            else {
                gid = a.proj.gameId;
                gname = a.proj.game;
            }
            startGid = gid;
            startName = gname;
        }
        // «Поиск фото» / «Поиск рамок»: find another game and take its artwork
        final FramePages.SearchPill search = new FramePages.SearchPill(a, frames ? "Поиск рамок" : logos ? "Поиск лого" : "Поиск фото");
        if (frames) search.input.setText(gname);
        l.addView(search, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 0, 0, 8));
        games = Ui.col(a);
        l.addView(games, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 0, 0, 8));
        search.input.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence x, int st, int n, int af) {}

            public void onTextChanged(CharSequence x, int st, int b, int n) {}

            public void afterTextChanged(android.text.Editable e) {
                final String t = e.toString().trim();
                final int my = ++gen;
                if (t.isEmpty()) {
                    games.removeAllViews();
                    if (gid != startGid) { gid = startGid; gname = startName; reload(); }   // cleared: back to where the list started
                    return;
                }
                Net.UI.postDelayed(() -> { if (my == gen) FramePages.findGames(a, t, games, status, g -> { gid = g.id; gname = g.name; reload(); }); }, 450);
            }
        });

        LinearLayout r = Ui.row(a);
        String[] names = {"Все", "Статичные", "Анимированные"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            TextView t = Ui.chip(a, names[i], i == anim);
            t.setOnClickListener(v -> { anim = k; for (int j = 0; j < 3; j++) Ui.setChip(chips[j], j == anim); reload(); });
            chips[i] = t;
            Ui.addGapped(r, t, i == 0 ? 0 : 6);
        }
        l.addView(Ui.strip(a, r));
        status = Ui.text(a, "Загружаю…", 13, Ui.SUB, false);
        l.addView(status, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 4));
        grid = Ui.col(a);
        l.addView(grid);
        more = Ui.small(a, "Показать ещё", false);
        more.setVisibility(Ui.GONE);
        more.setOnClickListener(v -> { page++; load(); });
        l.addView(more, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 12, 0, 0));
        if (frames && startGid == 0) findStart();
        else reload();
        return sv[0];
    }

    /** another game was picked while the previous list was still loading */
    boolean again;

    /** well-known games: when the project has no game, their artwork of this format is shown (like browsing the site) */
    static final String[] POPULAR = {"The Witcher 3: Wild Hunt", "Cyberpunk 2077", "Elden Ring", "Hollow Knight", "Hades", "Portal 2", "Half-Life 2",
            "Stardew Valley", "Celeste", "Red Dead Redemption 2", "God of War", "DOOM Eternal", "Minecraft", "Grand Theft Auto V", "Dark Souls III",
            "Sekiro: Shadows Die Twice", "Super Mario Odyssey", "The Legend of Zelda: Breath of the Wild", "The Elder Scrolls V: Skyrim", "Fallout 4",
            "Terraria", "Dead Cells", "Ori and the Will of the Wisps", "Cuphead", "Disco Elysium", "Persona 5 Royal", "Resident Evil 4",
            "Baldur's Gate 3", "Stray", "Death Stranding", "Ghost of Tsushima", "Metroid Dread", "Sonic Mania", "Street Fighter 6",
            "Need for Speed: Most Wanted", "S.T.A.L.K.E.R.: Shadow of Chernobyl", "Mass Effect Legendary Edition", "BioShock Infinite",
            "Hogwarts Legacy", "Spider-Man", "Horizon Zero Dawn", "Halo: The Master Chief Collection", "Overwatch 2", "Rocket League"};

    /** A mix from several random well-known games — pictures of exactly this format (each «Показать ещё» adds more games). */
    void loadMix() {
        loading = true;
        loadingGid = 0;
        status.setText("Подбираю картинки с SteamGridDB…");
        status.setTextColor(Ui.SUB);
        final int an = anim;
        final Sgdb api = a.sgdb();
        if (!api.hasKey()) { loading = false; status.setText("Картинки берутся через ваш аккаунт SteamGridDB — войдите в разделе «Профиль»"); status.setTextColor(Ui.WARN); return; }
        final List<String> names = new ArrayList<>(java.util.Arrays.asList(POPULAR));
        java.util.Collections.shuffle(names);
        Net.IO.execute(() -> {
            Fmt lk = look();
            List<List<Sgdb.Asset>> per = new ArrayList<>();
            int games = 0;
            for (String n : names) {
                if (games >= 6) break;
                try {
                    List<Sgdb.Game> g = api.search(n);
                    if (g.isEmpty()) continue;
                    List<Sgdb.Asset> got = api.assets(lk.sgdbType, g.get(0).id, lk.isIcon() || lk.isLogo() ? null : lk.sgdbDims(), an, 0);
                    if (got.isEmpty()) continue;
                    per.add(got.subList(0, Math.min(8, got.size())));
                    games++;
                } catch (Exception ignored) {}
            }
            // games mixed together, like a browse page
            final List<Sgdb.Asset> out = new ArrayList<>();
            for (int k = 0; k < 8; k++) for (List<Sgdb.Asset> l : per) if (k < l.size()) out.add(l.get(k));
            Net.UI.post(() -> {
                loading = false;
                if (again) { again = false; reload(); return; }
                if (gid > 0) { reload(); return; }        // a game was found in the meantime
                items.addAll(out);
                status.setText(out.isEmpty() ? "Не удалось загрузить картинки — проверьте интернет"
                        : "Подборка с SteamGridDB · найдите свою игру в поиске выше · дважды нажмите на картинку или на синий значок, чтобы взять её");
                status.setTextColor(out.isEmpty() ? Ui.WARN : Ui.SUB);
                more.setVisibility(out.isEmpty() ? Ui.GONE : Ui.VISIBLE);
                render(out);
            });
        });
    }

    /** frames: the list opens on the «Steam» game of SteamGridDB */
    void findStart() {
        status.setText("Открываю «Steam»…");
        final Sgdb api = a.sgdb();
        if (!api.hasKey()) { status.setText("Поиск работает через ваш аккаунт SteamGridDB — войдите в разделе «Профиль»"); status.setTextColor(Ui.WARN); return; }
        Net.IO.execute(() -> {
            int id = 0;
            String nm = "Steam", err = null;
            try {
                List<Sgdb.Game> res = api.search("Steam");
                for (Sgdb.Game g : res) if (g.name.equalsIgnoreCase("Steam")) { id = g.id; nm = g.name; break; }
                if (id == 0 && !res.isEmpty()) { id = res.get(0).id; nm = res.get(0).name; }
            } catch (Sgdb.ApiErr e) { err = e.getMessage(); }
            catch (Exception ignored) {}
            final int fid = id;
            final String fn = nm, ferr = err;
            Net.UI.post(() -> {
                if (fid == 0) { status.setText(ferr != null ? ferr : "Не удалось открыть «Steam» — найдите игру в строке поиска"); status.setTextColor(Ui.WARN); return; }
                if (startGid == 0) { startGid = fid; startName = fn; }
                if (gid == 0) { gid = fid; gname = fn; reload(); }
            });
        });
    }

    void reload() {
        if (loading && gid != loadingGid) { again = true; return; }
        page = 0;
        items.clear();
        grid.removeAllViews();
        load();
    }

    void load() {
        if (loading) return;
        if (gid <= 0) {
            if (frames) return;                     // frames: the «Steam» game is still being found
            loadMix();
            return;
        }
        loading = true;
        status.setText("Загружаю…");
        final int an = anim, pg = page, gid = this.gid;
        loadingGid = gid;
        final Sgdb api = a.sgdb();
        Net.IO.execute(() -> {
            List<Sgdb.Asset> res = null;
            String err = null;
            Fmt lk = look();
            try { res = api.assets(lk.sgdbType, gid, lk.isIcon() || lk.isLogo() ? null : lk.sgdbDims(), an, pg); } catch (Exception e) { err = e.getMessage(); }
            final List<Sgdb.Asset> fr = res;
            final String fe = err;
            Net.UI.post(() -> {
                loading = false;
                if (again) { again = false; reload(); return; }
                if (fe != null) { status.setText(fe); status.setTextColor(Ui.ERR); return; }
                items.addAll(fr);
                status.setText((gid != a.proj.gameId && !gname.isEmpty() ? gname + " · " : "") + (items.isEmpty() ? "Здесь пока пусто — можно сделать свою обложку"
                        : "Дважды нажмите на картинку или на синий значок загрузки, чтобы взять её" + (frames ? " рамкой" : " в проект")));
                status.setTextColor(Ui.SUB);
                more.setVisibility(fr.size() >= 50 ? Ui.VISIBLE : Ui.GONE);
                render(fr);
            });
        });
    }

    void render(List<Sgdb.Asset> list) {
        Fmt lk = look();
        int cols = lk.aspect() < 1 ? 3 : lk.aspect() > 2.5f ? 1 : 2;
        LinearLayout row = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % cols == 0) { row = Ui.row(a); grid.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP)); }
            final Sgdb.Asset s = list.get(i);
            FrameLayout cell = new FrameLayout(a);
            ImageView iv = new ImageView(a);
            boolean clear = lk.isIcon() || lk.isLogo();          // transparent pictures: shown whole on a checker
            iv.setScaleType(clear ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(clear ? new Checker() : Ui.round(0xFF1A1E27, 6, 0, 0));
            cell.addView(iv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
            if (s.animated) {
                TextView badge = Ui.text(a, "анимир.", 10, 0xFFFFFFFF, true);
                badge.setBackground(Ui.round(0xCC3D8BFF, 6, 0, 0));
                badge.setPadding(Ui.dp(5), Ui.dp(1), Ui.dp(5), Ui.dp(1));
                FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
                bp.gravity = Ui.G_TOP | Ui.G_START;
                bp.setMargins(Ui.dp(4), Ui.dp(4), 0, 0);
                cell.addView(badge, bp);
            }
            Net.into(iv, s.thumb, 512);
            // two ways to take a picture: a double tap on it, or the blue download button on it
            FramePages.DownloadBtn dl = new FramePages.DownloadBtn(a);
            dl.setOnClickListener(v -> take(s));
            FrameLayout.LayoutParams dp = new FrameLayout.LayoutParams(Ui.dp(32), Ui.dp(32));
            dp.gravity = Ui.G_BOTTOM | Ui.G_END;
            dp.setMargins(0, 0, Ui.dp(6), Ui.dp(6));
            cell.addView(dl, dp);
            cell.setOnClickListener(v -> {
                long now = android.os.SystemClock.uptimeMillis();
                if (lastTap == s && now - lastTapAt < 400) { lastTap = null; take(s); return; }
                lastTap = s;
                lastTapAt = now;
            });
            int h = (int) ((a.getResources().getDisplayMetrics().widthPixels - Ui.dp(32)) / (float) cols / lk.aspect());
            LinearLayout.LayoutParams p = Ui.lp(0, h, 1);
            p.setMargins(Ui.dp(3), Ui.dp(3), Ui.dp(3), Ui.dp(3));
            row.addView(cell, p);
        }
        if (row != null) for (int k = list.size() % cols; k > 0 && k < cols; k++) row.addView(new View(a), Ui.lp(0, 1, 1));
    }

    void take(final Sgdb.Asset s) {
        status.setText("Скачиваю…");
        status.setTextColor(Ui.SUB);
        if (frames || logos) {
            Net.IO.execute(() -> {
                try {
                    final byte[] d = Sgdb.download(s.url);
                    if (Img.decode(d, 64) == null) throw new Exception("не удалось открыть картинку");
                    Net.UI.post(() -> {
                        status.setText("");
                        a.pop();
                        a.push(new ConvertScr(a, fmt, logos ? "logo" : "frame", d));
                    });
                } catch (Exception e) {
                    Net.UI.post(() -> { status.setText("Ошибка: " + e.getMessage()); status.setTextColor(Ui.ERR); });
                }
            });
            return;
        }
        Net.IO.execute(() -> {
            try {
                byte[] d = Sgdb.download(s.url);
                Bitmap b = Img.decode(d, Img.MAX_SIDE);
                if (b == null) throw new Exception("не удалось открыть картинку");
                boolean exact = b.getWidth() == fmt.w && b.getHeight() == fmt.h;
                Bitmap src = exact ? b : Compose.fitBase(b, fmt.w, fmt.h);
                boolean animated = Img.isAnimated(d);
                Net.UI.post(() -> {
                    Proj.Item it = a.proj.getOrCreate(fmt);
                    it.copyLook(a.demo.remove(fmt.id));
                    it.src = src;
                    // the original file is kept to export animated artwork untouched
                    it.raw = (exact || animated) ? d : null;
                    it.sourceNote = "SteamGridDB" + (s.author.isEmpty() ? "" : ", автор " + s.author) + (animated ? ", анимированная" : "");
                    it.frameId = null;
                    it.effect = "none";
                    it.logoOn = false;
                    a.saveProject();
                    a.pop();
                    a.openEditor(fmt);
                });
            } catch (Exception e) {
                Net.UI.post(() -> { status.setText("Ошибка: " + e.getMessage()); status.setTextColor(Ui.ERR); });
            }
        });
    }
}
