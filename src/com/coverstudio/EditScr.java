package com.coverstudio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Constructor: photo + frame + logo + animation for one format, with live preview. */
public class EditScr extends Scr {
    Fmt fmt;
    Proj.Item it;
    EditorView ed;
    LinearLayout panel;
    String tab = "glogo";
    /** submenus: «Лого игры» — pick / place / anim, «Лого» — text / anim / place */
    String gSub = "pick", mSub = "text";
    /** live previews in «Анимация» (stopped when the screen goes away) */
    final List<LogoAnimScr.Tile> fxTiles = new ArrayList<>();

    void setSub(String t, String sub) {
        if ("glogo".equals(t)) gSub = sub;
        else if ("mylogo".equals(t)) mSub = sub;
    }

    boolean logoTab() { return "glogo".equals(tab) || "mylogo".equals(tab); }

    String sub() { return "glogo".equals(tab) ? gSub : mSub; }

    /** the logo layer this tab works with: «Лого» — the text logo, otherwise the game logo */
    Proj.Item L() { return "mylogo".equals(tab) ? it.text() : it; }

    Bitmap LB() { return "mylogo".equals(tab) ? a.proj.textLogo : a.proj.logo; }

    /** first place of a logo: the text logo goes to the top so it doesn't cover the game logo */
    void defPlace(Proj.Item l) {
        Proj.defaultPlace(l);
        if (l == it.tx) l.place.preset = "tc";
    }

    @Override
    public void onHide() { for (LogoAnimScr.Tile t : fxTiles) t.live = false; }
    final List<TextView> tabChips = new ArrayList<>();
    /** submenu chips of «Лого игры» / «Лого» and the page they scroll */
    final List<TextView> subChips = new ArrayList<>();
    final List<String> subIds = new ArrayList<>();
    ScrollView pageScroll;

    /** opens a submenu in place (the cover stays as it is) at the top of the page */
    void openSub(String id) {
        setSub(tab, id);
        for (int k = 0; k < subChips.size(); k++) Ui.setChip(subChips.get(k), subIds.get(k).equals(sub()));
        fillPanel();
        final ScrollView s = pageScroll;
        if (s != null) s.post(() -> s.scrollTo(0, 0));
    }
    String frameCat = "Все", frameQuery = "";
    /** «⋮» in Рамка: 0 — the usual list, 1 — templates are picked to move, 2 — templates are picked to delete */
    int pick;
    final java.util.Set<String> picked = new java.util.LinkedHashSet<>();
    final List<View> squares = new ArrayList<>();
    final List<String> squareCats = new ArrayList<>();
    String dest;
    int framePage;
    String pageKey = "";
    TextView pickBtn;
    final List<Runnable> sliderSync = new ArrayList<>();

    public EditScr(App a, Fmt f) {
        super(a);
        fmt = f;
    }

    @Override
    protected boolean rebuildOnShow() { return true; }

    @Override
    protected String title() { return "Конструктор"; }

    @Override
    protected String subtitle() { return fmt.name + " " + fmt.size + (a.proj.game.isEmpty() ? "" : " · " + a.proj.game); }

    float seconds() { return a.prefs.getInt("anim_sec", 2); }

    @Override
    protected View build() {
        it = a.proj.item(fmt);
        boolean wide = Ui.wide();
        LinearLayout outer = Ui.col(a);
        // formats of the project: switch here, empty ones offer "+"
        LinearLayout fr = Ui.row(a);
        boolean first = true;
        for (Fmt f : Fmt.ALL) {
            if (f.isLogo()) continue;
            Proj.Item x = a.proj.item(f);
            boolean has = x != null && x.src != null;
            TextView t = Ui.chip(a, (has ? "" : "+ ") + f.name, f == fmt);
            if (!has && f != fmt) t.setTextColor(Ui.DIS_T);
            t.setOnClickListener(v -> { if (f != fmt) switchFmt(f); });
            Ui.addGapped(fr, t, first ? 0 : 8);
            first = false;
        }
        if (logoTab()) {
            // «Лого игры» / «Лого»: the formats are not needed here — their submenus stand in this place
            fr = Ui.row(a);
            subChips.clear();
            subIds.clear();
            String[][] ss = "glogo".equals(tab) ? new String[][]{{"pick", "Выбор лого"}, {"place", "Расположение"}, {"anim", "Анимация"}}
                    : new String[][]{{"text", "Текст"}, {"place", "Расположение"}, {"anim", "Анимация"}};
            for (int i = 0; i < ss.length; i++) {
                final String id = ss[i][0];
                TextView t = Ui.chip(a, ss[i][1], id.equals(sub()));
                t.setOnClickListener(v -> openSub(id));
                subChips.add(t);
                subIds.add(id);
                Ui.addGapped(fr, t, i == 0 ? 0 : 8);
            }
        }
        android.widget.HorizontalScrollView fs = Ui.strip(a, fr);
        fs.setPadding(Ui.dp(wide ? 24 : 16), Ui.dp(10), Ui.dp(16), Ui.dp(4));
        outer.addView(fs);

        boolean isDemo = false;
        if (it == null || it.src == null) {
            // no picture yet: an example picture so frames, logos and animations can be tried right away
            Proj.Item d = a.demo.get(fmt.id);
            if (d == null) {
                d = new Proj.Item(fmt);
                d.demo = true;
                d.src = Sample.scene(fmt.w, fmt.h, Math.abs(fmt.id.hashCode()));
                d.sourceNote = "пример";
                if (a.proj.logo != null && !fmt.isIcon()) {
                    d.logoOn = true;
                    Proj.defaultPlace(d);
                    Compose.applyPreset(d.place, d.place.preset, a.proj.logo.getWidth() / (float) a.proj.logo.getHeight(), fmt.w, fmt.h);
                }
                if (a.proj.textLogo != null && !fmt.isIcon()) {
                    Proj.Item t = d.text();
                    t.logoOn = true;
                    Compose.applyPreset(t.place, t.place.preset, a.proj.textLogo.getWidth() / (float) a.proj.textLogo.getHeight(), fmt.w, fmt.h);
                }
                a.demo.put(fmt.id, d);
            }
            it = d;
            isDemo = true;
            LinearLayout ban = Ui.row(a);
            ban.setBackground(Ui.round(0xFF2C2210, 14, Ui.WARN, 1));
            ban.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(10), Ui.dp(8));
            TextView bt = Ui.text(a, "Это пример — пробуйте рамки, лого и анимации. Добавьте свою картинку, и настройки перенесутся на неё.", 13, Ui.TXT, false);
            ban.addView(bt, Ui.lp(0, Ui.WRAP, 1));
            TextView add = Ui.small(a, "Своё фото", true), sg = Ui.small(a, "С SteamGridDB", false), ai = Ui.small(a, "В ИИ", false);
            add.setOnClickListener(v -> a.push(new AddScr(a, fmt, "photo", null)));
            sg.setOnClickListener(v -> { if (a.proj.gameId == 0) { a.toast("Сначала найдите игру"); a.go(App.GAMES, 0); } else a.push(new GalleryScr(a, fmt)); });
            ai.setOnClickListener(v -> { a.prefs.edit().putString("ai_fmt", fmt.id).apply(); a.go(App.CHAT, 0); });
            Ui.addGapped(ban, add, 8);
            Ui.addGapped(ban, sg, 6);
            Ui.addGapped(ban, ai, 6);
            outer.addView(ban, Ui.lpm(Ui.MATCH, Ui.WRAP, wide ? 24 : 16, 6, wide ? 24 : 16, 0));
        }
        ed = new EditorView(a);
        if (isDemo) ed.reserve = 385;                    // the example banner takes room too — the button stays on screen
        ed.set(a.proj, it, seconds());
        ed.preferText = "mylogo".equals(tab);
        ed.preferGame = "glogo".equals(tab);
        ed.photoMove = "frame".equals(tab);
        lastWin = false;
        ed.onBuilt = () -> {
            boolean w = ed.job != null && ed.job.photoWin != null;
            if (w != lastWin) { lastWin = w; if ("frame".equals(tab) && it.frameId != null && it.frameId.startsWith("user:")) refreshFrameRest(); }
        };
        ed.listener = fin -> {
            for (Runnable r : sliderSync) r.run();
            if (fin) a.saveProject();
        };
        TextView hint = Ui.text(a, "Лого: тянуть — двигать · два пальца — размер и поворот · розовые линии — центр", 12, Ui.SUB, false);

        LinearLayout tr = Ui.row(a);
        String[] ids = App.EDIT_TABS, names = {"Фото", "Рамка", "Лого игры", "Лого"};
        tabChips.clear();
        for (int i = 0; i < ids.length; i++) {
            final String id = ids[i];
            TextView t = Ui.chip(a, names[i], id.equals(tab));
            t.setOnClickListener(v -> { tab = id; for (int k = 0; k < tabChips.size(); k++) Ui.setChip(tabChips.get(k), ids[k].equals(tab)); fillPanel(); });
            tabChips.add(t);
            Ui.addGapped(tr, t, i == 0 ? 0 : 8);
        }
        panel = Ui.col(a);
        TextView done = Ui.button(a, "Готово → в Экспорт", Ui.OK);
        done.setOnClickListener(v -> { a.saveProject(); a.go(App.EXPORT, 0); });

        if (wide) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(Ui.HORIZONTAL);
            LinearLayout left = Ui.col(a);
            left.setPadding(Ui.dp(24), Ui.dp(8), Ui.dp(8), Ui.dp(16));
            left.addView(ed, Ui.lp(Ui.MATCH, Ui.WRAP));
            left.addView(hint, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
            View sp = new View(a);
            left.addView(sp, Ui.lp(1, 0, 1));
            left.addView(done, Ui.lp(Ui.MATCH, Ui.WRAP));
            row.addView(left, Ui.lp(0, Ui.MATCH, fmt.aspect() > 1.5f ? 1.35f : 1f));
            ScrollView[] sv = new ScrollView[1];
            LinearLayout l = page(sv);
            l.setPadding(Ui.dp(12), Ui.dp(4), Ui.dp(24), Ui.dp(24));
            if (!embedded) l.addView(Ui.strip(a, tr));
            l.addView(panel, Ui.lp(Ui.MATCH, Ui.WRAP));
            row.addView(sv[0], Ui.lp(0, Ui.MATCH, fmt.aspect() > 1.5f ? 1f : 1.5f));
            pageScroll = sv[0];
            outer.addView(row, Ui.lp(Ui.MATCH, 0, 1));
        } else {
            ScrollView[] sv = new ScrollView[1];
            LinearLayout l = page(sv);
            outer.addView(sv[0], Ui.lp(Ui.MATCH, 0, 1));
            pageScroll = sv[0];
            l.addView(ed, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 4, 0, 4));
            l.addView(hint);
            if (!embedded) l.addView(Ui.strip(a, tr), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 12, 0, 0));
            l.addView(panel, Ui.lp(Ui.MATCH, Ui.WRAP));
            LinearLayout bottom = Ui.col(a);
            bottom.setPadding(Ui.dp(16), Ui.dp(4), Ui.dp(16), Ui.dp(14));
            bottom.addView(done, Ui.lp(Ui.MATCH, Ui.WRAP));
            outer.addView(bottom);
        }
        fillPanel();
        return outer;
    }

    void switchFmt(Fmt f) {
        if (!embedded) { a.pop(); a.push(new EditScr(a, f)); return; }
        fmt = f;
        a.prefs.edit().putString("edit_fmt", f.id).apply();
        a.refresh();
    }

    void changed(boolean heavy) {
        it.raw = null;   // edited: the site's original file no longer matches
        if (heavy) ed.rebuild(); else ed.relayout();
        a.saveProject();
    }

    void fillPanel() {
        if (pick != 0 && !"frame".equals(tab)) exitPick();
        panel.removeAllViews();
        sliderSync.clear();
        for (LogoAnimScr.Tile t : fxTiles) t.live = false;
        fxTiles.clear();
        switch (tab) {
            case "glogo":
                if (gSub.equals("place")) logoPanel(); else if (gSub.equals("anim")) animPanel(); else glogoPanel();
                break;
            case "mylogo":
                if (mSub.equals("place")) logoPanel(); else if (mSub.equals("anim")) animPanel(); else textPanel();
                break;
            case "frame": framePanel(); break;
            default: photoPanel();
        }
    }

    // ------------------------------------------------------------------ logo

    void logoPanel() {
        final Proj.Item it = L();                       // «Лого» — the text logo, «Лого игры» — the game logo
        if (LB() == null) {
            section(panel, "Откуда взять лого");
            logoSources(panel);
            return;
        }
        LinearLayout r = Ui.row(a);
        final TextView on = Ui.chip(a, "Лого на обложке", it.logoOn), off = Ui.chip(a, "Без лого", !it.logoOn);
        on.setOnClickListener(v -> {
            if (!it.logoOn) { it.logoOn = true; defPlace(it); Compose.applyPreset(it.place, it.place.preset, la(), fmt.w, fmt.h); }
            Ui.setChip(on, true); Ui.setChip(off, false); changed(true); fillPanel();
        });
        off.setOnClickListener(v -> { it.logoOn = false; Ui.setChip(on, false); Ui.setChip(off, true); changed(true); });
        r.addView(on);
        Ui.addGapped(r, off, 8);
        panel.addView(r, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 10, 0, 0));
        if (!it.logoOn) { section(panel, "Сменить лого"); logoSources(panel); return; }

        section(panel, fmt == Fmt.HERO ? "Положение — как в Steam" : "Готовые места");
        String[][] pres = fmt == Fmt.HERO
                ? new String[][]{{"bl", "Внизу слева"}, {"tc", "Сверху по центру"}, {"cc", "По центру"}, {"bc", "Внизу по центру"},
                {"l90", "Слева ↑90°"}, {"r90", "Справа ↓90°"}, {"lt90", "Слева сверху ↑"}, {"free", "Свободно"}}
                : new String[][]{{"tc", "Сверху"}, {"cc", "По центру"}, {"bc", "Снизу"}, {"bl", "Внизу слева"},
                {"l90", "Слева ↑90°"}, {"r90", "Справа ↓90°"}, {"lt90", "Слева сверху ↑"}, {"free", "Свободно"}};
        LinearLayout grid = Ui.col(a);
        LinearLayout row = null;
        final List<PresetTile> tiles = new ArrayList<>();
        for (int i = 0; i < pres.length; i++) {
            if (i % 4 == 0) { row = Ui.row(a); grid.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP)); }
            final String id = pres[i][0];
            PresetTile t = new PresetTile(a, fmt, id, pres[i][1]);
            t.on = id.equals(it.place.preset);
            t.setOnClickListener(v -> {
                if (!id.equals("free")) Compose.applyPreset(it.place, id, la(), fmt.w, fmt.h); else it.place.preset = "free";
                for (PresetTile x : tiles) { x.on = x.id.equals(id); x.invalidate(); }
                for (Runnable s : sliderSync) s.run();
                changed(true);
            });
            tiles.add(t);
            LinearLayout.LayoutParams p = Ui.lp(0, Ui.dp(fmt.aspect() < 1 ? 118 : 92), 1);
            p.setMargins(Ui.dp(3), Ui.dp(3), Ui.dp(3), Ui.dp(3));
            row.addView(t, p);
        }
        panel.addView(grid);
        sliderSync.add(() -> { for (PresetTile x : tiles) { boolean o = x.id.equals(it.place.preset); if (o != x.on) { x.on = o; x.invalidate(); } } });

        slider("Размер", 0.05f, 1.2f, () -> it.place.size, v -> { it.place.size = v; keepPreset(); }, v -> Math.round(v * 100) + "%");
        slider("Прозрачность", 0.1f, 1f, () -> it.place.opacity, v -> it.place.opacity = v, v -> Math.round(v * 100) + "%");
        slider("Тень / свечение", 0f, 1f, () -> it.place.glow, v -> it.place.glow = v, v -> Math.round(v * 100) + "%");
        slider("Поворот", -180f, 180f, () -> it.place.rot, v -> { it.place.rot = Math.round(v); it.place.preset = "free"; }, v -> Math.round(v) + "°");
        slider("Отступ от края", 0f, 0.12f, () -> it.place.margin, v -> { it.place.margin = v; keepPreset(); }, v -> String.format(java.util.Locale.US, "%.0f%%", v * 100));

        LinearLayout lr = Ui.row(a);
        final TextView top = Ui.chip(a, "Лого над рамкой", it.place.onTop), under = Ui.chip(a, "Под рамкой", !it.place.onTop);
        top.setOnClickListener(v -> { it.place.onTop = true; Ui.setChip(top, true); Ui.setChip(under, false); changed(false); });
        under.setOnClickListener(v -> { it.place.onTop = false; Ui.setChip(top, false); Ui.setChip(under, true); changed(false); });
        lr.addView(top);
        Ui.addGapped(lr, under, 8);
        TextView reset = Ui.small(a, "Сброс", false);
        reset.setOnClickListener(v -> { it.place = new Proj.Place(); defPlace(it); Compose.applyPreset(it.place, it.place.preset, la(), fmt.w, fmt.h); changed(true); fillPanel(); });
        Ui.addGapped(lr, reset, 8);
        panel.addView(lr, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 12, 0, 0));
        section(panel, "Сменить лого");
        logoSources(panel);
    }

    /** A preset keeps its anchor when size / margin change. */
    void keepPreset() {
        Proj.Item it = L();
        if (!"free".equals(it.place.preset)) Compose.applyPreset(it.place, it.place.preset, la(), fmt.w, fmt.h);
    }

    float la() { Bitmap b = LB(); return b == null ? 3 : b.getWidth() / (float) b.getHeight(); }

    void logoSources(LinearLayout p) {
        LinearLayout r = Ui.row(a);
        TextView sg = Ui.small(a, "Логотипы игр", true), own = Ui.small(a, "Своё PNG", false), tpl = Ui.small(a, "Шаблон", false);
        sg.setOnClickListener(v -> { tab = "glogo"; gSub = "pick"; a.openEditor(fmt, "glogo:pick"); });
        own.setOnClickListener(v -> a.push(new AddScr(a, fmt, "logo", null)));
        tpl.setOnClickListener(v -> { tab = "mylogo"; mSub = "text"; a.openEditor(fmt, "mylogo:text"); });
        r.addView(sg);
        Ui.addGapped(r, own, 8);
        Ui.addGapped(r, tpl, 8);
        p.addView(Ui.strip(a, r));
    }

    interface Getter { float get(); }

    interface Setter { void set(float v); }

    interface Fmtr { String f(float v); }

    void slider(String label, final float min, final float max, final Getter g, final Setter s, final Fmtr fm) {
        LinearLayout r = Ui.row(a);
        r.addView(Ui.text(a, label, 14, Ui.TXT, false), Ui.lp(0, Ui.WRAP, 1));
        final TextView val = Ui.text(a, fm.f(g.get()), 13, Ui.SUB, false);
        r.addView(val);
        panel.addView(r, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
        final SeekBar sb = new SeekBar(a);
        sb.setMax(1000);
        final boolean[] lock = {false};
        Runnable sync = () -> { lock[0] = true; sb.setProgress(Math.round((g.get() - min) / (max - min) * 1000)); val.setText(fm.f(g.get())); lock[0] = false; };
        sync.run();
        sliderSync.add(sync);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (lock[0] || !fromUser) return;
                s.set(min + (max - min) * progress / 1000f);
                val.setText(fm.f(g.get()));
                ed.relayout();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) { for (Runnable x : sliderSync) x.run(); changed(true); }
        });
        panel.addView(sb, Ui.lp(Ui.MATCH, Ui.WRAP));
    }

    // ------------------------------------------------------------------ frame

    void framePanel() {
        final EditText q = Ui.input(a, "Поиск рамок…", false);
        q.setText(frameQuery);
        panel.addView(q, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
        LinearLayout cr = Ui.row(a);
        cr.setGravity(Ui.G_CENTER_V);
        squares.clear();
        squareCats.clear();
        if (frameCat.equals(dest)) dest = null;        // the open section can't be where the templates go
        for (int i = 0; i < Frames.CATS.length; i++) {
            final String c = Frames.CATS[i];
            TextView t = Ui.chip(a, c, c.equals(frameCat));
            t.setOnClickListener(v -> { frameCat = c; fillPanel(); });
            if (pick == 1) {
                // moving: a small square over each section — the section the templates go to
                android.widget.FrameLayout w = new android.widget.FrameLayout(a);
                android.widget.FrameLayout.LayoutParams tp = new android.widget.FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
                tp.topMargin = Ui.dp(9);
                tp.rightMargin = Ui.dp(7);
                w.addView(t, tp);
                if (!c.equals("Все") && !c.equals(frameCat)) {
                    View sq = new View(a);
                    android.widget.FrameLayout.LayoutParams sp = new android.widget.FrameLayout.LayoutParams(Ui.dp(20), Ui.dp(20));
                    sp.gravity = Ui.G_TOP | Ui.G_END;
                    w.addView(sq, sp);
                    sq.setOnClickListener(v -> { dest = c.equals(dest) ? null : c; updatePick(); });
                    squares.add(sq);
                    squareCats.add(c);
                }
                Ui.addGapped(cr, w, 0);
            } else Ui.addGapped(cr, t, i == 0 ? 0 : 6);
        }
        // «⋮» after «Мои»: move or delete own templates
        final FramePages.MoreBtn more = new FramePages.MoreBtn(a);
        more.close = pick != 0;
        more.setOnClickListener(v -> {
            if (pick != 0) { exitPick(); fillPanel(); return; }
            showPickMenu(more);
        });
        panel.addView(new FramePages.EndRow(a, Ui.strip(a, cr), more, Ui.dp(8), pick == 1 ? Ui.dp(9) : 0), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        final LinearLayout grid = Ui.col(a);
        panel.addView(grid);
        Runnable fill = () -> fillFrames(grid);
        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}

            public void onTextChanged(CharSequence s, int st, int b, int c) {}

            public void afterTextChanged(Editable e) { frameQuery = e.toString(); fill.run(); }
        });
        fill.run();
        if (pick != 0) {
            // one button under the templates: green «Переместить» or red «Удалить», bright once everything is marked
            pickBtn = Ui.button(a, pick == 1 ? "Переместить" : "Удалить", Ui.OK);
            pickBtn.setOnClickListener(v -> doPick());
            TextView cancel = Ui.button(a, "Отмена", Ui.CHIP);
            cancel.setBackground(Ui.round(Ui.CHIP, 26, Ui.STROKE, 1));
            cancel.setTextColor(Ui.TXT);
            cancel.setOnClickListener(v -> { exitPick(); fillPanel(); });
            LinearLayout br = Ui.row(a);
            br.addView(cancel, Ui.lp(0, Ui.WRAP, 1));
            LinearLayout.LayoutParams bp = Ui.lp(0, Ui.WRAP, 2);
            bp.leftMargin = Ui.dp(12);
            br.addView(pickBtn, bp);
            panel.addView(br, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 4));
            updatePick();
        }
        // the rest (settings of the chosen frame, add buttons) is a block of its own:
        // choosing a frame refreshes only this block, the list of frames stays as it is (no flicker)
        frameRest = Ui.col(a);
        panel.addView(frameRest, Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout keep = panel;
        panel = frameRest;
        try { frameRestBody(); } finally { panel = keep; }
    }

    LinearLayout frameRest;
    final List<FrameTile> frameTiles = new ArrayList<>();

    void refreshFrameRest() {
        if (frameRest == null || frameRest.getParent() == null) { fillPanel(); return; }
        frameRest.removeAllViews();
        LinearLayout keep = panel;
        panel = frameRest;
        try { frameRestBody(); } finally { panel = keep; }
    }

    void frameRestBody() {
        if (it.frameId != null && it.frameId.startsWith("tpl:")) {
            final UserTpl mine = UserTpl.byId(a.getFilesDir(), it.frameId);
            if (mine != null) {
                TextView ed2 = Ui.small(a, "Изменить шаблон «" + mine.name + "»", true);
                ed2.setOnClickListener(v -> a.push(new TplBuilderScr(a, fmt, mine.id)));
                panel.addView(ed2, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 12, 0, 0));
            }
        }
        if (it.frameId != null && it.frameId.startsWith("user:") && ed.job != null && ed.job.photoWin != null) {
            // an own frame with a window (small, rounded): the photo in it can be moved too
            section(panel, "Фото в окне рамки");
            LinearLayout pr = Ui.row(a);
            pr.addView(photoCentre());
            panel.addView(pr);
            photoHint();
        }
        if (it.frameId != null && !it.frameId.startsWith("user:") && !it.frameId.startsWith("tpl:")) {
            section(panel, "Фото в окне рамки");
            LinearLayout fr = Ui.row(a);
            final TextView inWin = Ui.chip(a, "В окне", it.frameFit == 1), under = Ui.chip(a, "Фото на весь кадр", it.frameFit == 0);
            inWin.setOnClickListener(v -> { it.frameFit = 1; Ui.setChip(inWin, true); Ui.setChip(under, false); changed(true); refreshFrameRest(); });
            under.setOnClickListener(v -> { it.frameFit = 0; Ui.setChip(inWin, false); Ui.setChip(under, true); changed(true); refreshFrameRest(); });
            fr.addView(inWin);
            Ui.addGapped(fr, under, 8);
            if (it.frameFit == 1) Ui.addGapped(fr, photoCentre(), 8);
            panel.addView(fr);
            if (it.frameFit == 1) photoHint();
            Frames.Style cur = Frames.byId(it.frameId);
            if (cur != null && cur.isArt()) note(panel, "Шаблон коробки с оригинальной полосой платформы: на Wide и Hero полоса сама становится корешком.").setPadding(0, Ui.dp(10), 0, 0);
            else {
            section(panel, "Цвет полосы");
            LinearLayout sw = Ui.row(a);
            int[] cols = {0, 0xFFE11E28, 0xFF1446A0, 0xFF121216, 0xFFF4F5F7, 0xFF1E8C1E, 0xFF5A3C96, 0xFFE8641E, 0xFFB4B4B9};
            for (int i = 0; i < cols.length; i++) {
                final int col = cols[i];
                TextView s = new TV(a);
                s.setText(col == 0 ? "А" : "");
                s.setTextColor(Ui.SUB);
                s.setGravity(Ui.G_CENTER);
                s.setBackground(Ui.round(col == 0 ? Ui.CHIP : col, 20, it.frameBand == col ? Ui.ACC : Ui.STROKE, it.frameBand == col ? 3 : 1));
                s.setOnClickListener(v -> {
                    it.frameBand = col;
                    it.frameText = col == 0 ? 0 : (lum(col) > 150 ? 0xFF111111 : 0xFFFFFFFF);
                    changed(true);
                    fillPanel();
                });
                LinearLayout.LayoutParams p = Ui.lp(Ui.dp(36), Ui.dp(36));
                p.rightMargin = Ui.dp(8);
                sw.addView(s, p);
            }
            panel.addView(Ui.strip(a, sw));
            section(panel, "Надпись на рамке");
            final EditText lab = Ui.input(a, Frames.byId(it.frameId) == null ? "" : Frames.byId(it.frameId).label, false);
            lab.setText(it.frameLabel == null ? "" : it.frameLabel);
            lab.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int st, int c, int af) {}

                public void onTextChanged(CharSequence s, int st, int b, int c) {}

                public void afterTextChanged(Editable e) {
                    String s = e.toString().trim();
                    it.frameLabel = s.isEmpty() ? null : s;
                    changed(true);
                }
            });
            panel.addView(lab, Ui.lp(Ui.MATCH, Ui.WRAP));
            }
        }
        if (it.frameId != null && !it.frameId.startsWith("user:") && Frames.byId(it.frameId) != null && !Frames.byId(it.frameId).isArt()) {
            final String fid = it.frameId;
            section(panel, "Значок платформы");
            note(panel, "Вместо надписи можно поставить свою картинку — значок консоли, лого издателя. Она встанет в слот рамки без искажений и будет у этой рамки на всех обложках.");
            LinearLayout br = Ui.row(a);
            TextView up = Ui.small(a, "Загрузить значок", true);
            up.setOnClickListener(v -> a.pickImage(d -> Net.WORK.execute(() -> {
                Bitmap b = Img.decode(d, 900);
                if (b == null) { a.toast("Не удалось открыть картинку"); return; }
                Bitmap t = Img.trim(b);
                try {
                    File f = Frames.badgeFile(a.getFilesDir(), fid);
                    f.getParentFile().mkdirs();
                    java.io.FileOutputStream o = new java.io.FileOutputStream(f);
                    t.compress(Bitmap.CompressFormat.PNG, 100, o);
                    o.close();
                } catch (Exception e) { a.toast("Не удалось сохранить значок"); return; }
                Net.UI.post(() -> { changed(true); fillPanel(); });
            })));
            br.addView(up);
            if (Frames.badgeFile(a.getFilesDir(), fid).exists()) {
                TextView rm = Ui.small(a, "Убрать значок", false);
                rm.setOnClickListener(v -> { Frames.badgeFile(a.getFilesDir(), fid).delete(); changed(true); fillPanel(); });
                Ui.addGapped(br, rm, 8);
            }
            panel.addView(br, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 8, 0, 0));
        }
        LinearLayout addRow = Ui.row(a);
        TextView mk = Ui.small(a, "+ Свой шаблон", true);
        mk.setOnClickListener(v -> a.push(new TplBuilderScr(a, fmt, null)));
        addRow.addView(mk);
        TextView add = Ui.small(a, "+ Своя рамка (PNG)", false);
        add.setOnClickListener(v -> a.push(new AddScr(a, fmt, "frame", null)));
        Ui.addGapped(addRow, add, 8);
        // pictures from SteamGridDB (starting with Steam frames and plates) become own frames for this format
        TextView site = Ui.small(a, "+ Добавить с SteamGridDB", false);
        site.setOnClickListener(v -> a.push(GalleryScr.forFrames(a, fmt)));
        Ui.addGapped(addRow, site, 8);
        TextView many = Ui.small(a, "+ Сразу несколько", false);
        many.setOnClickListener(v -> MyFrames.addMany(a, fmt, this::fillPanel));
        Ui.addGapped(addRow, many, 8);
        panel.addView(Ui.strip(a, addRow), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 14, 0, 0));
        TextView n = note(panel, "PlayStation, Nintendo, Xbox и Steam — шаблоны коробок с оригинальными полосами: полоса, корешок, уголок, рамка со значком и тонкая плашка для больших лого. Для остальных платформ — нарисованные шаблоны со слотом под свой значок.");
        n.setPadding(0, Ui.dp(8), 0, 0);
    }

    /** «↺ Фото по центру»: the photo in the frame's window goes back where it stood by itself */
    TextView photoCentre() {
        TextView c = Ui.chip(a, "↺ Фото по центру", false);
        c.setOnClickListener(v -> { it.pcx = -1; it.pcy = -1; it.pz = 1; changed(true); });
        return c;
    }

    void photoHint() {
        note(panel, "Положение фото: тяни фото прямо на обложке · два пальца — масштаб").setPadding(0, Ui.dp(8), 0, 0);
    }

    /** the frame's window became known (own frames are checked when drawn): its controls show up */
    boolean lastWin;

    static int lum(int c) { return (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255)) / 10; }

    void fillFrames(LinearLayout grid) {
        frameTiles.clear();
        grid.removeAllViews();
        List<String[]> list = new ArrayList<>();          // {id, name}
        if (frameCat.equals("Все") || frameCat.equals("Мои")) list.add(new String[]{"", "Без рамки"});
        String qq = frameQuery.trim().toLowerCase();
        if (!frameCat.equals("Мои"))
            for (Frames.Style s : Frames.ALL)
                if ((frameCat.equals("Все") || frameCat.equals(s.cat)) && (qq.isEmpty() || s.name.toLowerCase().contains(qq) || s.cat.toLowerCase().contains(qq)))
                    list.add(new String[]{s.id, s.name});
        {
            File[] fs = Proj.userFrameDir(a).listFiles();
            if (fs != null) for (File f : fs) if (f.getName().startsWith(fmt.id + "_") && MyFrames.userIn(a, f.getName(), frameCat)) list.add(new String[]{"user:" + f.getName(), "Моя"});
        }
        for (UserTpl t : UserTpl.all(a.getFilesDir()))
            if ((frameCat.equals("Все") || frameCat.equals(t.cat)) && (qq.isEmpty() || t.name.toLowerCase().contains(qq)))
                list.add(new String[]{"tpl:" + t.id, t.name});
        // pages of 4×2 templates, swiped sideways; dots under them show the pages
        int cols = 4, rows = Math.min(2, (list.size() + cols - 1) / cols), per = cols * Math.max(1, rows);
        String key = fmt.id + "|" + frameCat + "|" + qq;
        if (!key.equals(pageKey)) { pageKey = key; framePage = 0; }
        final FramePages.Pager pager = new FramePages.Pager(a);
        final FramePages.Dots dots = new FramePages.Dots(a);
        LinearLayout row = null, page = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % per == 0) { page = Ui.col(a); pager.addPage(page); }
            if (i % cols == 0) { row = Ui.row(a); page.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP)); }
            final String id = list.get(i)[0];
            final FrameTile t = new FrameTile(a, fmt, id, list.get(i)[1]);
            frameTiles.add(t);
            String cur = it.frameId == null ? "" : it.frameId;
            t.on = cur.equals(id);
            if (pick != 0) {
                // picking: only own templates get a circle; built-in ones are pale and can't be picked
                if (MyFrames.mine(id)) { t.check = picked.contains(id) ? 1 : 0; t.red = pick == 2; }
                else t.setAlpha(0.38f);
                t.setOnClickListener(v -> {
                    if (!MyFrames.mine(id)) return;
                    if (!picked.remove(id)) picked.add(id);
                    t.check = picked.contains(id) ? 1 : 0;
                    t.invalidate();
                    updatePick();
                });
            } else
            t.setOnClickListener(v -> {
                it.frameId = id.isEmpty() ? null : id;
                it.frameBand = 0; it.frameText = 0; it.frameLabel = null;
                changed(true);
                // only the marks of the tiles and the settings below change — the list is not rebuilt
                String now = it.frameId == null ? "" : it.frameId;
                for (FrameTile ft : frameTiles) {
                    boolean on = now.equals(ft.id);
                    if (ft.on != on) { ft.on = on; ft.invalidate(); }
                }
                refreshFrameRest();
            });
            LinearLayout.LayoutParams p = Ui.lp(0, Ui.dp(fmt.aspect() < 1 ? 130 : 84), 1);
            p.setMargins(Ui.dp(3), Ui.dp(4), Ui.dp(3), Ui.dp(4));
            row.addView(t, p);
            if (i == list.size() - 1) {
                // the last page keeps the size of a full one
                for (int k = (i + 1) % cols; k > 0 && k < cols; k++) row.addView(new View(a), Ui.lp(0, 1, 1));
                for (int r = page.getChildCount(); r < rows; r++) {
                    LinearLayout.LayoutParams ep = Ui.lp(Ui.MATCH, Ui.dp(fmt.aspect() < 1 ? 130 : 84));
                    ep.setMargins(0, Ui.dp(4), 0, Ui.dp(4));
                    page.addView(new View(a), ep);
                }
            }
        }
        grid.addView(pager, Ui.lp(Ui.MATCH, Ui.WRAP));
        grid.addView(dots, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 2, 0, 2));
        pager.openPage(framePage);
        dots.set(pager.pages(), pager.page);
        pager.listener = p -> { framePage = p; dots.set(pager.pages(), p); };
    }

    /** the mini menu of «⋮»: the open section on top, «Переместить шаблоны», «Удалить шаблоны» */
    void showPickMenu(View anchor) {
        FramePages.Act[] acts = new FramePages.Act[2];
        for (int k = 0; k < 2; k++) {
            final int mode = k + 1;
            acts[k] = () -> {
                pick = mode;
                picked.clear();
                dest = null;
                fillPanel();
            };
        }
        FramePages.menu(a, anchor, "Шаблоны · " + frameCat, new String[]{"Переместить шаблоны", "Удалить шаблоны"},
                new int[]{0, 1}, new int[]{Ui.TXT, 0xFFF0646A}, acts);
    }

    void exitPick() {
        pick = 0;
        picked.clear();
        dest = null;
        pickBtn = null;
    }

    /** circles counted, the chosen section's square ticked, the button bright only when everything is marked */
    void updatePick() {
        for (int k = 0; k < squares.size(); k++) {
            boolean on = squareCats.get(k).equals(dest);
            squares.get(k).setBackground(Ui.round(on ? Ui.OK : 0xFF0D0F15, 5, on ? Ui.OK : 0xFFFFFFFF, 2));
            squares.get(k).setForeground(on ? new TickDrawable() : null);
        }
        if (pickBtn == null) return;
        int n = picked.size();
        boolean ready = pick == 1 ? n > 0 && dest != null : n > 0;
        if (pick == 1) {
            pickBtn.setText(ready ? L.t("Переместить") + " (" + n + ") → " + L.t(dest) : n > 0 ? L.t("Переместить") + " (" + n + ")" : L.t("Переместить"));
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
            for (String id : ids) MyFrames.move(a, id, dest);
            a.toast(L.t("Перенесено шаблонов: ") + ids.size() + " → " + L.t(dest));
            exitPick();
            fillPanel();
            return;
        }
        a.confirm("Удалить шаблоны?", L.t("Отмечено шаблонов: ") + ids.size() + L.t(". Они пропадут из списка рамок. Обложки с ними останутся без этой рамки."), "Удалить", () -> {
            for (String id : ids) MyFrames.delete(a, id);
            a.toast(L.t("Удалено шаблонов: ") + ids.size());
            exitPick();
            changed(true);
            fillPanel();
        });
    }

    /** the tick inside the chosen section's square */
    static class TickDrawable extends android.graphics.drawable.Drawable {
        @Override
        public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            float w = b.width(), h = b.height();
            Paint p = new Paint(1);
            p.setColor(0xFF06200F);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(w * 0.13f);
            p.setStrokeCap(Paint.Cap.ROUND);
            Path s = new Path();
            s.moveTo(b.left + w * 0.25f, b.top + h * 0.52f);
            s.lineTo(b.left + w * 0.43f, b.top + h * 0.70f);
            s.lineTo(b.left + w * 0.76f, b.top + h * 0.32f);
            c.drawPath(s, p);
        }

        @Override
        public void setAlpha(int al) {}

        @Override
        public void setColorFilter(android.graphics.ColorFilter cf) {}

        @Override
        public int getOpacity() { return -3; }
    }

    /** the device's Back button leaves picking first */
    @Override
    public boolean onBack() {
        if (pick != 0) { exitPick(); fillPanel(); return true; }
        return false;
    }

    // ------------------------------------------------------------------ animation

    void animPanel() {
        final Proj.Item ly = L();
        final Bitmap lb = LB();
        if (lb != null && ly.logoOn) {
            // «Сохранить шаблон» at the top, next to the title — no need to scroll down for it
            LinearLayout hr = Ui.row(a);
            hr.setGravity(Ui.G_CENTER_V);
            hr.addView(Ui.text(a, "Анимация лого", 16, Ui.TXT, true), Ui.lp(0, Ui.WRAP, 1));
            hr.addView(saveTplBtn());
            panel.addView(hr, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 6));
        } else section(panel, "Анимация лого");
        if (lb == null || !ly.logoOn) {
            note(panel, lb == null ? "Сначала выберите лого — «Лого игры» → «Выбор лого» или «Лого» → «Текст»." : "Лого сейчас выключено на этой обложке — включите его в «Расположении».");
            TextView pickL = Ui.small(a, lb == null ? ("glogo".equals(tab) ? "Выбор лого" : "Текст") : "Расположение", false);
            pickL.setOnClickListener(v -> openSub(lb == null ? ("glogo".equals(tab) ? "pick" : "text") : "place"));
            panel.addView(pickL, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 8, 0, 0));
        } else {
            // own animations (CSS keyframes): the catalog — text Magic.css, game logos Animate.css — other sites, or a .css file
            final boolean txt = "mylogo".equals(tab);
            LinearLayout ar = Ui.row(a);
            TextView site = Ui.small(a, txt ? "+ Эффекты текста" : "+ Анимации (Animate.css)", true), own = Ui.small(a, "+ Свой файл (.css)", false);
            site.setOnClickListener(v -> { animSec = "mine"; a.push(new AnimCatalogScr(a, txt, LogoAnimScr.shrink(Compose.tinted(lb, ly.logoTint), 260))); });
            own.setOnClickListener(v -> a.pickFile("CSS-анимация (.css)", (d, n) -> Net.IO.execute(() -> {
                try { int k = CssAnims.addFile(txt, new String(d, "UTF-8")); Net.UI.post(() -> { a.toast(L.t("Анимация добавлена: ") + k); animSec = "mine"; fillPanel(); }); }
                catch (Exception e) { a.toast(L.t(String.valueOf(e.getMessage()))); }
            })));
            ar.addView(site);
            Ui.addGapped(ar, own, 8);
            panel.addView(Ui.strip(a, ar), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 2, 0, 0));
            note(panel, "Формат: CSS-анимация (@keyframes): движение, масштаб, поворот, прозрачность, размытие · GIF и видео не подходят · долгое нажатие на свою — удалить").setPadding(0, Ui.dp(6), 0, 0);
            if (!"none".equals(ly.logoFx) && !ly.logoFx.startsWith("css:")) {
                // the colour stays above the tiles (they scroll by themselves)
                LinearLayout sw = Ui.row(a);
                int[] cols = {0, 0xFFFFFFFF, 0xFFFFC94A, 0xFF2EE6FF, 0xFFFF2E6E, 0xFFFF7A1E, 0xFF34D399, 0xFFA78BFA};
                sw.addView(Ui.text(a, "Цвет  ", 14, Ui.SUB, false));
                for (int col : cols) {
                    TextView c = new TV(a);
                    c.setText(col == 0 ? "А" : "");
                    c.setTextColor(Ui.SUB);
                    c.setGravity(Ui.G_CENTER);
                    c.setBackground(Ui.round(col == 0 ? Ui.CHIP : col, 16, ly.logoAcc == col ? Ui.ACC : Ui.STROKE, ly.logoAcc == col ? 3 : 1));
                    c.setOnClickListener(v -> { ly.logoAcc = col; changed(true); fillPanel(); });
                    LinearLayout.LayoutParams p = Ui.lp(Ui.dp(32), Ui.dp(32));
                    p.rightMargin = Ui.dp(8);
                    sw.addView(c, p);
                }
                panel.addView(Ui.strip(a, sw), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
            }
            // sections «Стандартные» / «Мои»; «Без анимации» is always first, own ones come in the order added (new at the bottom)
            LinearLayout sr = Ui.row(a);
            final TextView std = Ui.chip(a, "Стандартные", !"mine".equals(animSec)), mine = Ui.chip(a, "Мои", "mine".equals(animSec));
            std.setOnClickListener(v -> { animSec = "std"; fillPanel(); });
            mine.setOnClickListener(v -> { animSec = "mine"; fillPanel(); });
            sr.addView(std);
            Ui.addGapped(sr, mine, 8);
            panel.addView(sr, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 10, 0, 0));
            final List<String> ids = new ArrayList<>();
            ids.add("none");
            if ("mine".equals(animSec)) {
                // own ones in the order taken (new at the bottom): CSS animations and, for text, «Эффекты текста»
                final List<Object[]> ownL = new ArrayList<>();
                for (String f : CssAnims.list(txt)) ownL.add(new Object[]{new File(CssAnims.dir, f).lastModified(), "css:" + f});
                if (txt) for (String[] m : TextFx.mine()) { long ts = 0; try { ts = Long.parseLong(m[1]); } catch (Exception ignored) {} ownL.add(new Object[]{ts, "tfx:" + m[0]}); }
                java.util.Collections.sort(ownL, (x, y) -> Long.compare((Long) x[0], (Long) y[0]));
                for (Object[] o : ownL) ids.add((String) o[1]);
            }
            else for (String f : LogoFx.IDS) if (!"none".equals(f)) ids.add(f);
            LinearLayout lw = scrollBox("anim:" + tab + ":" + animSec);
            LinearLayout lr = null;
            LogoFx.Prep prep = new LogoFx.Prep(LogoAnimScr.shrink(Compose.tinted(lb, ly.logoTint), 260));
            for (int i = 0; i < ids.size(); i++) {
                if (i % 3 == 0) { lr = Ui.row(a); lw.addView(lr, Ui.lp(Ui.MATCH, Ui.WRAP)); }
                final String id = ids.get(i);
                boolean on = id.equals(ly.logoFx);
                LinearLayout cell = Ui.col(a);
                cell.setBackground(Ui.round(on ? Ui.SEL : Ui.CARD, 14, on ? Ui.ACC : Ui.STROKE, on ? 2 : 1));
                cell.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(8));
                LogoAnimScr.Tile t = new LogoAnimScr.Tile(a, prep, false);
                t.fx = id;
                t.acc = ly.logoAcc;
                cell.addView(t, Ui.lp(Ui.MATCH, Ui.dp(76)));
                TextView tn = Ui.text(a, LogoFx.name(id), 13, on ? Ui.TXT : Ui.SUB, on);
                tn.setGravity(Ui.G_CENTER);
                tn.setSingleLine(true);
                cell.addView(tn, Ui.lp(Ui.MATCH, Ui.WRAP));
                cell.setOnClickListener(v -> { ly.logoFx = id; it.raw = null; changed(true); fillPanel(); });
                if (id.startsWith("tfx:")) cell.setOnLongClickListener(v -> {
                    a.confirm("Убрать из «Моих»?", "«" + L.t(TextFx.name(id.substring(4))) + "» " + L.t("— его можно снова взять в «Эффектах текста»."), "Убрать", () -> {
                        TextFx.removeMine(id.substring(4));
                        if (id.equals(ly.logoFx)) { ly.logoFx = "none"; changed(true); }
                        fillPanel();
                    });
                    return true;
                });
                if (id.startsWith("css:")) cell.setOnLongClickListener(v -> {
                    a.confirm("Удалить анимацию?", "«" + CssAnims.display(id.substring(4)) + "»", "Удалить", () -> {
                        CssAnims.delete(id.substring(4));
                        if (id.equals(ly.logoFx)) { ly.logoFx = "none"; changed(true); }
                        fillPanel();
                    });
                    return true;
                });
                fxTiles.add(t);
                LinearLayout.LayoutParams p = Ui.lp(0, Ui.WRAP, 1);
                p.setMargins(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
                lr.addView(cell, p);
            }
            for (int k = ids.size() % 3; k > 0 && k < 3; k++) lr.addView(new View(a), Ui.lp(0, 1, 1));
        }
        section(panel, "Фон и частицы");
        LinearLayout wrap = Ui.col(a);
        LinearLayout row = null;
        for (int i = 0; i < Compose.FX.length; i++) {
            if (i % 3 == 0) { row = Ui.row(a); wrap.addView(row, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 4, 0, 4)); }
            final String id = Compose.FX[i];
            TextView t = Ui.chip(a, Compose.FX_NAMES[i], id.equals(it.effect));
            t.setOnClickListener(v -> { it.effect = id; changed(true); fillPanel(); });
            LinearLayout.LayoutParams p = Ui.lp(0, Ui.WRAP, 1);
            p.setMargins(Ui.dp(3), 0, Ui.dp(3), 0);
            row.addView(t, p);
        }
        panel.addView(wrap);
        if (Compose.heavy(it.effect))
            note(panel, "Этот эффект меняет всю картинку в каждом кадре — файл получится тяжелее.").setTextColor(Ui.WARN);
        section(panel, "Длительность и плавность");
        LinearLayout r = Ui.row(a);
        int sec = a.prefs.getInt("anim_sec", 2), fps = a.prefs.getInt("anim_fps", 12);
        for (int s : new int[]{2, 3, 4}) {
            TextView t = Ui.chip(a, s + " с", s == sec);
            t.setOnClickListener(v -> { a.prefs.edit().putInt("anim_sec", s).apply(); ed.T = s; fillPanel(); });
            Ui.addGapped(r, t, s == 2 ? 0 : 6);
        }
        for (int f : new int[]{10, 12, 15}) {
            TextView t = Ui.chip(a, f + " к/с", f == fps);
            t.setOnClickListener(v -> { a.prefs.edit().putInt("anim_fps", f).apply(); fillPanel(); });
            Ui.addGapped(r, t, f == 10 ? 14 : 6);
        }
        panel.addView(Ui.strip(a, r));
        note(panel, "Анимация сохраняется как APNG (.png) — Steam показывает её в библиотеке. Блёстки, искры, блик и свечение дают самые лёгкие файлы.").setPadding(0, Ui.dp(10), 0, 0);
    }

    /** «Анимация»: the section shown — "std" (built-in) or "mine" (own CSS animations) */
    String animSec = "std";
    /** «Текст»: «Стандартные» (the built-in styles) or «Мои» (own fonts) — own fonts never mix with the built-in ones */
    static String styleSec = "std";

    /** where each scroll box was scrolled to (a tap that rebuilds the panel keeps the place) */
    final java.util.Map<String, Integer> boxY = new java.util.HashMap<>();

    /**
     * A box of tiles that scrolls by itself, like the game logos: a finger on it scrolls only the tiles, elsewhere the
     * page scrolls. It takes the rest of the visible page. Returns the column to put the tiles in.
     */
    LinearLayout scrollBox(final String key) {
        final LogoLibScr.InnerScroll b = new LogoLibScr.InnerScroll(a);
        b.setBackground(Ui.round(0xFF0D0F15, 14, Ui.STROKE, 1));
        b.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
        b.setClipToPadding(true);
        LinearLayout in = Ui.col(a);
        b.addView(in, new android.widget.FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
        panel.addView(b, Ui.lpm(Ui.MATCH, Ui.dp(420), 0, 8, 0, 0));
        b.setOnScrollChangeListener((v, x, y, ox, oy) -> boxY.put(key, y));
        fitBox(b, key, 0);
        return in;
    }

    void fitBox(final LogoLibScr.InnerScroll b, final String key, final int tries) {
        b.post(() -> {
            ScrollView vp = pageScroll;
            if (vp == null || vp.getHeight() == 0 || !b.isAttachedToWindow()) { if (tries < 5) fitBox(b, key, tries + 1); return; }
            int[] p = new int[2], v = new int[2];
            b.getLocationOnScreen(p);
            vp.getLocationOnScreen(v);
            int top = p[1] - v[1] + vp.getScrollY();
            int h = Math.max(Ui.dp(300), vp.getHeight() - top - Ui.dp(10));
            if (Math.abs(b.getLayoutParams().height - h) > 2) { b.getLayoutParams().height = h; b.requestLayout(); }
            Integer y = boxY.get(key);
            if (y != null && y > 0) b.post(() -> b.scrollTo(0, y));
        });
    }

    /** green «Сохранить шаблон»: the logo, its colour, animation and the animation's colour → «Мои» */
    TextView saveTplBtn() {
        TextView b = Ui.small(a, "Сохранить шаблон", true);
        b.setBackground(Ui.round(0xFF22C55E, 18, 0, 0));
        b.setTextColor(0xFF06200F);
        b.setSingleLine(true);
        b.setOnClickListener(v -> makeLogoTemplate());
        return b;
    }

    void makeLogoTemplate() {
        final Bitmap lg = LB();
        final Proj.Item it = L();
        if (lg == null) { a.toast("Сначала выберите лого"); return; }
        final String name = a.proj.game.isEmpty() ? "" : a.proj.game;
        final String fx = it.logoFx == null ? "none" : it.logoFx;
        final int acc = it.logoAcc, tint = it.logoTint;
        final String con = LogoTpls.MINE;               // from «Мои» the user moves it to its console
        Net.WORK.execute(() -> {
            try {
                LogoTpls.save(a, lg, name, fx, acc, tint, con);
                a.toast(L.t("Шаблон сохранён: ") + L.t(con) + " · " + L.t("Библиотека → Лого игр"));
            } catch (Exception e) { a.toast(L.t("Не удалось сохранить шаблон: ") + e.getMessage()); }
        });
    }

    // ------------------------------------------------------------------ game logo: pick

    static final int[] TINTS = {0, 0xFFFFFFFF, 0xFF151515, 0xFFFFC94A, 0xFF2EE6FF, 0xFFFF2E6E, 0xFFFF7A1E, 0xFF34D399, 0xFFA78BFA};

    /** «Цвет лого»: the game logo in one colour, circles like the other colour choices («А» — its own colours) */
    Runnable tintSync;

    View tintRow() {
        LinearLayout sw = Ui.row(a);
        sw.setGravity(Ui.G_CENTER_V);
        sw.addView(Ui.text(a, "Цвет лого  ", 14, Ui.SUB, false));
        final List<TextView> cs = new ArrayList<>();
        for (final int col : TINTS) {
            TextView c = new TV(a);
            c.setText(col == 0 ? "А" : "");
            c.setTextColor(Ui.SUB);
            c.setGravity(Ui.G_CENTER);
            c.setTag(col);
            c.setOnClickListener(v -> {
                it.logoTint = col;
                tintSync.run();
                changed(true);
            });
            c.setBackground(Ui.round(col == 0 ? Ui.CHIP : col, 16, it.logoTint == col ? Ui.ACC : Ui.STROKE, it.logoTint == col ? 3 : 1));
            cs.add(c);
            LinearLayout.LayoutParams p = Ui.lp(Ui.dp(32), Ui.dp(32));
            p.rightMargin = Ui.dp(8);
            sw.addView(c, p);
        }
        tintSync = () -> { for (TextView x : cs) { int k = (Integer) x.getTag(); x.setBackground(Ui.round(k == 0 ? Ui.CHIP : k, 16, it.logoTint == k ? Ui.ACC : Ui.STROKE, it.logoTint == k ? 3 : 1)); } };
        LinearLayout row = Ui.row(a);
        row.setGravity(Ui.G_CENTER_V);
        row.addView(Ui.strip(a, sw), Ui.lp(0, Ui.WRAP, 1));
        LinearLayout.LayoutParams bp = Ui.lp(Ui.WRAP, Ui.WRAP);
        bp.leftMargin = Ui.dp(10);
        row.addView(saveTplBtn(), bp);
        return row;
    }

    LogoLibScr logoPick;

    /** «Лого игры» → «Выбор лого»: the game's logos from SteamGridDB (search, filters, my templates) right here. */
    void glogoPanel() {
        if (logoPick == null) logoPick = new LogoLibScr(a, fmt);
        final LogoLibScr lp = logoPick;
        lp.onRebuild = this::fillPanel;
        lp.onTaken = () -> {
            // the chosen logo stands on this cover (the example too) and its animation opens — no dialog
            Bitmap b = a.proj.logo;
            if (b != null && !fmt.isLogo()) {
                if (!it.logoOn) Proj.defaultPlace(it);
                it.logoOn = true;
                Compose.applyPreset(it.place, it.place.preset, b.getWidth() / (float) b.getHeight(), fmt.w, fmt.h);
                if (lp.lastTpl != null) { it.logoFx = lp.lastTpl.fx; it.logoAcc = lp.lastTpl.acc; it.logoTint = lp.lastTpl.tint; lp.lastTpl = null; }
            }
            changed(true);
            if (tintSync != null) tintSync.run();   // stays in «Выбор лого»: the colour can be chosen right away
        };
        lp.aboveGrid = tintRow();
        lp.boxed = true;
        lp.viewport = pageScroll;
        lp.fill(panel);
        LinearLayout r = Ui.row(a);
        TextView own = Ui.small(a, "+ Своё PNG", true), sg = Ui.small(a, "+ Добавить с SteamGridDB", false);
        own.setOnClickListener(v -> a.push(new AddScr(a, fmt, "logo", null)));
        sg.setOnClickListener(v -> a.push(GalleryScr.forLogos(a, fmt)));
        r.addView(own);
        Ui.addGapped(r, sg, 8);
        panel.addView(Ui.strip(a, r), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 12, 0, 4));
    }

    // ------------------------------------------------------------------ text logo

    String textTitle;
    int textAcc;

    void textPanel() {
        section(panel, "Текстовое лого из шаблона");
        if (textTitle == null) textTitle = a.proj.game.isEmpty() ? "MY GAME" : a.proj.game;
        final EditText name = Ui.input(a, "Название игры", false);
        name.setText(textTitle);
        panel.addView(name, Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout sw = Ui.row(a);
        int[] cols = {0, 0xFFFFFFFF, 0xFFFFC94A, 0xFF2EE6FF, 0xFFFF2E6E, 0xFFFF7A1E, 0xFF34D399, 0xFFA78BFA};
        for (int col : cols) {
            TextView c = new TV(a);
            c.setText(col == 0 ? "А" : "");
            c.setTextColor(Ui.SUB);
            c.setGravity(Ui.G_CENTER);
            c.setBackground(Ui.round(col == 0 ? Ui.CHIP : col, 16, textAcc == col ? Ui.ACC : Ui.STROKE, textAcc == col ? 3 : 1));
            c.setOnClickListener(v -> {
                textAcc = col;
                textTitle = name.getText().toString();
                fillPanel();
                // the text logo already on the cover takes the new colour too (its place stays)
                String note = a.proj.textNote == null ? "" : a.proj.textNote;
                if (a.proj.textLogo != null && note.startsWith("шаблон «") && note.endsWith("»"))
                    recolorTemplate(textTitle, note.substring(8, note.length() - 1));
            });
            LinearLayout.LayoutParams p = Ui.lp(Ui.dp(32), Ui.dp(32));
            p.rightMargin = Ui.dp(8);
            sw.addView(c, p);
        }
        panel.addView(Ui.strip(a, sw), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 6));
        // own styles: «Откуда:» — Google Fonts, DaFont, «Мои сайты», «+ Другой сайт», «⋮» to delete saved sites; or a file from the device
        final String[] fontSites = {"https://fonts.google.com/", "https://www.dafont.com/"};
        panel.addView(new SiteRow(a, MySites.FONTS, "стили текста", new String[]{"Google Fonts", "DaFont"}, -1,
                i -> a.push(new WebGrabScr(a, WebGrabScr.FONTS, fontSites[Integer.parseInt(i)])),
                u -> a.push(new WebGrabScr(a, WebGrabScr.FONTS, u))), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 0, 0, 8));
        LinearLayout ar = Ui.row(a);
        TextView own = Ui.small(a, "+ Свой файл", false);
        own.setOnClickListener(v -> a.pickFile("Шрифт: TTF, OTF или ZIP", (d, n) -> Net.IO.execute(() -> {
            try { int k = MyStyles.add(n, d); Net.UI.post(() -> { a.toast(L.t("Добавлено стилей: ") + k); styleSec = "mine"; fillPanel(); }); }
            catch (Exception e) { a.toast(L.t(String.valueOf(e.getMessage()))); }
        })));
        ar.addView(own);
        panel.addView(Ui.strip(a, ar));
        note(panel, "Форматы: TTF, OTF или ZIP с ними · WOFF / WOFF2 не подходят · долгое нажатие на свой стиль — удалить").setPadding(0, Ui.dp(6), 0, 0);
        // sections «Стандартные» / «Мои»: the built-in styles alone, or own fonts alone (new at the bottom);
        // the tiles scroll in their own box like the game logos
        final List<String> myFonts = MyStyles.list();
        java.util.Collections.reverse(myFonts);
        final boolean mineSec = "mine".equals(styleSec);
        LinearLayout ssr = Ui.row(a);
        TextView sStd = Ui.chip(a, "Стандартные", !mineSec), sMine = Ui.chip(a, L.t("Мои") + " · " + myFonts.size(), mineSec);
        sStd.setOnClickListener(v -> { styleSec = "std"; textTitle = name.getText().toString(); fillPanel(); });
        sMine.setOnClickListener(v -> { styleSec = "mine"; textTitle = name.getText().toString(); fillPanel(); });
        ssr.addView(sStd);
        Ui.addGapped(ssr, sMine, 8);
        panel.addView(ssr, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 10, 0, 6));
        final List<String> ids = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        if (mineSec) for (String f : myFonts) { ids.add("font:" + f); names.add("★ " + MyStyles.display(f)); }
        else for (int i = 0; i < LogoTpl.IDS.length; i++) { ids.add(LogoTpl.IDS[i]); names.add(LogoTpl.NAMES[i]); }
        if (mineSec && ids.isEmpty()) note(panel, "Здесь будут ваши шрифты — добавьте их кнопками выше (Google Fonts, DaFont, другой сайт или свой файл).");
        final android.widget.ImageView[] pv = new android.widget.ImageView[ids.size()];
        LinearLayout grid = scrollBox("text:" + styleSec);
        LinearLayout row = null;
        for (int i = 0; i < ids.size(); i++) {
            if (i % 2 == 0) { row = Ui.row(a); grid.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP)); }
            final String st = ids.get(i);
            LinearLayout cell = Ui.col(a);
            cell.setGravity(Ui.G_CENTER_H);
            cell.setBackground(Ui.round(Ui.CARD, 12, Ui.STROKE, 1));
            cell.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(8), Ui.dp(6));
            pv[i] = new android.widget.ImageView(a);
            pv[i].setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            cell.addView(pv[i], Ui.lp(Ui.MATCH, Ui.dp(52)));
            TextView cn = Ui.text(a, names.get(i), 12, Ui.SUB, false);
            cn.setSingleLine(true);
            cell.addView(cn);
            cell.setOnClickListener(v -> useTemplate(name.getText().toString(), st));
            if (st.startsWith("font:")) cell.setOnLongClickListener(v -> {
                a.confirm("Удалить стиль?", "«" + MyStyles.display(st.substring(5)) + "»", "Удалить", () -> { MyStyles.delete(st.substring(5)); fillPanel(); });
                return true;
            });
            LinearLayout.LayoutParams p = Ui.lp(0, Ui.WRAP, 1);
            p.setMargins(Ui.dp(3), Ui.dp(3), Ui.dp(3), Ui.dp(3));
            row.addView(cell, p);
        }
        if (ids.size() % 2 == 1) row.addView(new View(a), Ui.lp(0, 1, 1));
        final int[] gen = {0};
        Runnable render = () -> {
            final int my = ++gen[0];
            final String t = name.getText().toString();
            final int acc = textAcc;
            Net.WORK.execute(() -> {
                for (int i = 0; i < ids.size(); i++) {
                    if (my != gen[0]) return;
                    final Bitmap b = LogoTpl.render(t, ids.get(i), 56, acc);
                    final int k = i;
                    Net.UI.post(() -> { if (my == gen[0]) pv[k].setImageBitmap(b); });
                }
            });
        };
        name.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence q, int st, int c, int af) {}

            public void onTextChanged(CharSequence q, int st, int b, int c) {}

            public void afterTextChanged(Editable e) { textTitle = e.toString(); render.run(); }
        });
        render.run();
        note(panel, "Нажмите на стиль — лого встанет на обложку. Потом его можно двигать и анимировать (вкладка «Анимация»).").setPadding(0, Ui.dp(8), 0, 0);
    }

    /** Draws the text logo again in the chosen colour; where it stands on the covers does not change. */
    void recolorTemplate(final String title, final String st) {
        final int acc = textAcc;
        Net.WORK.execute(() -> {
            final Bitmap b = LogoTpl.render(title, st, 260, acc);
            Net.UI.post(() -> {
                Proj p = a.proj;
                p.textLogo = b;
                if (p.logo == null) {                   // the «Лого» format takes the game logo; the text one only without it
                    Proj.Item li = p.getOrCreate(Fmt.LOGO);
                    li.src = b;
                    li.raw = null;
                }
                changed(true);
            });
        });
    }

    void useTemplate(final String title, final String st) {
        final int acc = textAcc;
        a.toast("Рисую лого…");
        Net.WORK.execute(() -> {
            final Bitmap b = LogoTpl.render(title, st, 260, acc);
            Net.UI.post(() -> {
                Proj p = a.proj;
                p.textLogo = b;                          // a layer of its own: the game logo stays
                p.textNote = "шаблон «" + st + "»";
                if (p.logo == null) {                   // the «Лого» format takes the game logo; the text one only without it
                    Proj.Item li = p.getOrCreate(Fmt.LOGO);
                    li.src = b;
                    li.raw = null;
                    li.sourceNote = p.textNote;
                }
                Proj.Item tl = it.text();
                if (!tl.logoOn) defPlace(tl);
                tl.logoOn = true;
                Compose.applyPreset(tl.place, tl.place.preset, b.getWidth() / (float) b.getHeight(), fmt.w, fmt.h);
                changed(true);
            });
        });
    }

    // ------------------------------------------------------------------ photo

    void photoPanel() {
        section(panel, "Картинка");
        note(panel, (it.sourceNote.isEmpty() ? "" : "Источник: " + it.sourceNote + ". ") + "Размер " + it.src.getWidth() + "×" + it.src.getHeight() + ".");
        if (it.raw != null && Img.isAnimated(it.raw))
            note(panel, "Это анимированная обложка с SteamGridDB. Пока вы её не меняете, она экспортируется как есть. "
                    + "Если добавить рамку, лого или эффект — сохранится ваш вариант (на основе первого кадра).").setTextColor(Ui.WARN);
        LinearLayout r = Ui.row(a);
        TextView rep = Ui.small(a, "Заменить фото", true), sg = Ui.small(a, "Добавить с SteamGridDB", false), ai = Ui.small(a, "Сделать в ИИ", false);
        rep.setOnClickListener(v -> a.push(new AddScr(a, fmt, "photo", null)));
        sg.setOnClickListener(v -> a.push(new GalleryScr(a, fmt)));
        ai.setOnClickListener(v -> { a.prefs.edit().putString("ai_fmt", fmt.id).apply(); a.go(App.CHAT, 0); });
        r.addView(rep);
        Ui.addGapped(r, sg, 8);
        Ui.addGapped(r, ai, 8);
        panel.addView(Ui.strip(a, r), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        if (it.demo) return;
        TextView del = Ui.small(a, "Убрать " + fmt.name + " из проекта", false);
        del.setTextColor(Ui.ERR);
        del.setOnClickListener(v -> a.confirm("Убрать картинку?", fmt.name + " будет удалён из проекта.", "Убрать", () -> {
            a.proj.items.remove(fmt.id);
            new File(a.proj.dir, fmt.id + ".png").delete();
            a.saveProject();
            if (embedded) a.refresh(); else a.pop();
        }));
        panel.addView(del, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 18, 0, 0));
    }

    // ------------------------------------------------------------------ tiles

    /** Mini cover with a white bar showing where the logo goes. */
    static class PresetTile extends View {
        final Fmt f;
        final String id, name;
        boolean on;
        final Paint p = new Paint(1), t = new Paint(1);

        PresetTile(Context c, Fmt f, String id, String name) {
            super(c);
            this.f = f; this.id = id; this.name = L.t(name);
            t.setTextAlign(Paint.Align.CENTER);
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), d = Ui.density;
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? Ui.SEL : Ui.CARD);
            c.drawRoundRect(new RectF(0, 0, w, h), 12 * d, 12 * d, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth((on ? 2.5f : 1) * d);
            p.setColor(on ? Ui.ACC : Ui.STROKE);
            c.drawRoundRect(new RectF(d, d, w - d, h - d), 12 * d, 12 * d, p);
            // mini cover
            float labelH = 30 * d, avW = w - 16 * d, avH = h - labelH - 10 * d;
            float a = f.aspect(), mw = avW, mh = mw / a;
            if (mh > avH) { mh = avH; mw = mh * a; }
            RectF m = new RectF((w - mw) / 2, 8 * d, (w + mw) / 2, 8 * d + mh);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF283040);
            c.drawRoundRect(m, 3 * d, 3 * d, p);
            p.setColor(on ? 0xFFFFFFFF : 0xFFAAB4C8);
            if (id.equals("free")) {
                t.setColor(Ui.SUB);
                t.setTextSize(16 * d);
                c.drawText("✥", m.centerX(), m.centerY() + 6 * d, t);
            } else {
                Proj.Place pl = new Proj.Place();
                pl.size = f.aspect() > 2 ? 0.35f : 0.7f;
                pl.margin = 0.06f;
                Compose.applyPreset(pl, id, 3.2f, Math.round(mw), Math.round(mh));
                RectF b = Compose.logoRect(pl, 3.2f, Math.round(mw), Math.round(mh));
                c.drawRoundRect(new RectF(m.left + b.left, m.top + b.top, m.left + b.right, m.top + b.bottom), 1.5f * d, 1.5f * d, p);
            }
            t.setColor(on ? Ui.TXT : Ui.SUB);
            t.setTextSize(11.5f * d);
            String[] parts = name.length() > 12 && name.contains(" ") ? new String[]{name.substring(0, name.indexOf(' ')), name.substring(name.indexOf(' ') + 1)} : new String[]{name};
            float y = h - labelH + (parts.length == 1 ? 18 * d : 11 * d);
            for (String s : parts) { c.drawText(s, w / 2, y, t); y += 13 * d; }
        }
    }

    /** Frame preview drawn live over a neutral gradient. */
    static class FrameTile extends View {
        final Fmt f;
        final String id, name;
        boolean on;
        /** picking templates: -1 — no circle, 0 — empty circle, 1 — marked */
        int check = -1;
        boolean red;
        Bitmap cache;

        FrameTile(Context c, Fmt f, String id, String name) {
            super(c);
            this.f = f; this.id = id; this.name = name;
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), d = Ui.density;
            float labelH = 18 * d;
            float a = f.aspect(), mw = w - 6 * d, mh = mw / a;
            if (mh > h - labelH - 6 * d) { mh = h - labelH - 6 * d; mw = mh * a; }
            int iw = Math.max(8, Math.round(mw)), ih = Math.max(8, Math.round(mh));
            if (cache == null || cache.getWidth() != iw) {
                cache = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888);
                Canvas cc = new Canvas(cache);
                Paint g = new Paint();
                g.setShader(new android.graphics.LinearGradient(0, 0, iw * 0.4f, ih, 0xFF323C5A, 0xFFA0968C, android.graphics.Shader.TileMode.CLAMP));
                cc.drawRect(0, 0, iw, ih, g);
                if (id.startsWith("user:")) {
                    Bitmap u = android.graphics.BitmapFactory.decodeFile(new File(Proj.userFrameDir(getContext()), id.substring(5)).getAbsolutePath());
                    if (u != null) cc.drawBitmap(u, new android.graphics.Rect(0, 0, u.getWidth(), u.getHeight()), new RectF(0, 0, iw, ih), new Paint(2));
                } else if (id.startsWith("tpl:")) {
                    UserTpl t = UserTpl.byId(getContext().getFilesDir(), id);
                    if (t != null) {
                        float k = f.w / (float) iw;
                        cc.save();
                        cc.scale(1 / k, 1 / k);
                        t.draw(cc, f.w, f.h, t.badgeBmp(getContext().getFilesDir()));
                        cc.restore();
                    }
                } else if (!id.isEmpty()) {
                    Frames.Style s = Frames.byId(id);
                    if (s != null) {
                        // draw at the real format size ratio so proportions match the export
                        float k = f.w / (float) iw;
                        cc.save();
                        cc.scale(1 / k, 1 / k);
                        Frames.draw(cc, s, f.w, f.h, 0, 0, null, Frames.loadBadge(getContext().getFilesDir(), s.id));
                        cc.restore();
                    }
                }
            }
            float x = (w - iw) / 2, y = 3 * d;
            c.drawBitmap(cache, x, y, null);
            Paint p = new Paint(1);
            p.setStyle(Paint.Style.STROKE);
            if (id.isEmpty()) {
                p.setColor(Ui.SUB);
                p.setStrokeWidth(1.5f * d);
                p.setPathEffect(new android.graphics.DashPathEffect(new float[]{5 * d, 4 * d}, 0));
                c.drawRect(x, y, x + iw, y + ih, p);
                p.setPathEffect(null);
            }
            if (on) {
                p.setColor(Ui.ACC);
                p.setStrokeWidth(3 * d);
                c.drawRoundRect(new RectF(x - 2 * d, y - 2 * d, x + iw + 2 * d, y + ih + 2 * d), 4 * d, 4 * d, p);
            }
            if (check >= 0) {
                // circle in the top right corner, like picking photos in a gallery
                float r = 10 * d, cx = x + iw - r - 3 * d, cy = y + r + 3 * d;
                Paint k = new Paint(1);
                k.setColor(check == 1 ? (red ? 0xFFE5484D : Ui.ACC) : 0x88000000);
                c.drawCircle(cx, cy, r, k);
                k.setStyle(Paint.Style.STROKE);
                k.setStrokeWidth(2 * d);
                k.setColor(check == 1 ? (red ? 0xFFE5484D : Ui.ACC) : 0xFFFFFFFF);
                c.drawCircle(cx, cy, r, k);
                if (check == 1) {
                    k.setColor(0xFFFFFFFF);
                    k.setStrokeCap(Paint.Cap.ROUND);
                    Path tk = new Path();
                    tk.moveTo(cx - r * 0.45f, cy + r * 0.02f);
                    tk.lineTo(cx - r * 0.1f, cy + r * 0.38f);
                    tk.lineTo(cx + r * 0.5f, cy - r * 0.35f);
                    c.drawPath(tk, k);
                }
            }
            Paint t = new Paint(1);
            t.setTextAlign(Paint.Align.CENTER);
            t.setTextSize(11 * d);
            t.setColor(on ? Ui.TXT : Ui.SUB);
            c.drawText(L.t(name), w / 2, h - 4 * d, t);
        }
    }
}
