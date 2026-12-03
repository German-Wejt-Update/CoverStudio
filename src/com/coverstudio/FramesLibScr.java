package com.coverstudio;

import android.graphics.Bitmap;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Библиотека → Рамки: platform box templates for every format, own badges, own frames. */
public class FramesLibScr extends Scr {
    String cat = "Все";
    Fmt fmt;
    /** «⋮» after «Мои», like in the Constructor: 0 — off, 1 — moving own templates, 2 — deleting them */
    int pick;
    final java.util.Set<String> picked = new java.util.LinkedHashSet<>();
    String dest;
    TextView pickBtn;
    final List<View> squares = new ArrayList<>();
    final List<String> squareCats = new ArrayList<>();
    final List<EditScr.FrameTile> tiles = new ArrayList<>();

    public FramesLibScr(App a) { super(a); }

    @Override
    protected View build() {
        if (fmt == null) fmt = a.editFmt();
        ScrollView[] sv = new ScrollView[1];
        LinearLayout l = page(sv);
        note(l, "Раскладка как на коробках разных платформ: полоса, уголок, корешок, кейс, картридж, постер. На широких форматах полоса сама становится вертикальным корешком.");
        LinearLayout fr = Ui.row(a);
        int i = 0;
        for (Fmt f : new Fmt[]{Fmt.GRID, Fmt.WIDE, Fmt.HERO, Fmt.SQUARE}) {
            TextView t = Ui.chip(a, f.name + " " + f.size, f == fmt);
            t.setOnClickListener(v -> { fmt = f; a.refresh(); });
            Ui.addGapped(fr, t, i++ == 0 ? 0 : 8);
        }
        l.addView(Ui.strip(a, fr), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
        LinearLayout cr = Ui.row(a);
        cr.setGravity(Ui.G_CENTER_V);
        squares.clear();
        squareCats.clear();
        if (cat.equals(dest)) dest = null;              // the open section can't be where the templates go
        for (int k = 0; k < Frames.CATS.length; k++) {
            final String c = Frames.CATS[k];
            TextView t = Ui.chip(a, c, c.equals(cat));
            t.setOnClickListener(v -> { cat = c; a.refresh(); });
            if (pick == 1) {
                // moving: a small square over each section — the section the templates go to
                android.widget.FrameLayout w = new android.widget.FrameLayout(a);
                android.widget.FrameLayout.LayoutParams tp = new android.widget.FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
                tp.topMargin = Ui.dp(9);
                tp.rightMargin = Ui.dp(7);
                w.addView(t, tp);
                if (!c.equals("Все") && !c.equals(cat)) {
                    View sq = new View(a);
                    android.widget.FrameLayout.LayoutParams sp = new android.widget.FrameLayout.LayoutParams(Ui.dp(20), Ui.dp(20));
                    sp.gravity = Ui.G_TOP | Ui.G_END;
                    w.addView(sq, sp);
                    sq.setOnClickListener(v -> { dest = c.equals(dest) ? null : c; updatePick(); });
                    squares.add(sq);
                    squareCats.add(c);
                }
                Ui.addGapped(cr, w, 0);
            } else Ui.addGapped(cr, t, k == 0 ? 0 : 6);
        }
        // «⋮» after «Мои»: move or delete own templates (as in the Constructor)
        final FramePages.MoreBtn more = new FramePages.MoreBtn(a);
        more.close = pick != 0;
        more.setOnClickListener(v -> {
            if (pick != 0) { exitPick(); a.refresh(); return; }
            FramePages.Act[] acts = new FramePages.Act[2];
            for (int m = 0; m < 2; m++) {
                final int mode = m + 1;
                acts[m] = () -> { pick = mode; picked.clear(); dest = null; a.refresh(); };
            }
            FramePages.menu(a, more, L.t("Шаблоны") + " · " + L.t(cat), new String[]{"Переместить шаблоны", "Удалить шаблоны"},
                    new int[]{0, 1}, new int[]{Ui.TXT, 0xFFF0646A}, acts);
        });
        l.addView(new FramePages.EndRow(a, Ui.strip(a, cr), more, Ui.dp(8), pick == 1 ? Ui.dp(9) : 0), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));

        List<String[]> list = new ArrayList<>();
        if (!cat.equals("Мои")) for (Frames.Style s : Frames.ALL) if (cat.equals("Все") || cat.equals(s.cat)) list.add(new String[]{s.id, s.name});
        {
            File[] fs = Proj.userFrameDir(a).listFiles();
            if (fs != null) for (File f : fs) if (f.getName().startsWith(fmt.id + "_") && MyFrames.userIn(a, f.getName(), cat)) list.add(new String[]{"user:" + f.getName(), "Моя"});
        }
        for (UserTpl t : UserTpl.all(a.getFilesDir()))
            if (cat.equals("Все") || cat.equals(t.cat)) list.add(new String[]{"tpl:" + t.id, t.name});
        int cols = fmt.aspect() < 1.2f ? (Ui.wide() ? 7 : Ui.screenDp >= 600 ? 5 : 3) : (Ui.wide() ? 4 : 2);
        LinearLayout grid = Ui.col(a);
        LinearLayout row = null;
        Proj.Item cur = a.proj.item(fmt);
        tiles.clear();
        for (int k = 0; k < list.size(); k++) {
            if (k % cols == 0) { row = Ui.row(a); grid.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP)); }
            final String id = list.get(k)[0], name = list.get(k)[1];
            final EditScr.FrameTile t = new EditScr.FrameTile(a, fmt, id, name);
            t.on = cur != null && id.equals(cur.frameId);
            tiles.add(t);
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
            } else {
                t.setOnClickListener(v -> choose(id, name));
                if (MyFrames.mine(id)) t.setOnLongClickListener(v -> { MyFrames.manage(a, id, name, a::refresh); return true; });
            }
            float ar = fmt.aspect();
            int h = ar < 1.2f ? (Ui.wide() ? 190 : 170) : (Ui.wide() ? 120 : 100);
            LinearLayout.LayoutParams p = Ui.lp(0, Ui.dp(h), 1);
            p.setMargins(Ui.dp(4), Ui.dp(6), Ui.dp(4), Ui.dp(6));
            row.addView(t, p);
        }
        if (row != null) for (int k = list.size() % cols; k > 0 && k < cols; k++) row.addView(new View(a), Ui.lp(0, 1, 1));
        l.addView(grid, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        if (list.isEmpty()) note(l, "Здесь будут ваши рамки для " + fmt.name + ".");
        if (pick != 0) {
            // under the frames: «Отмена» and green «Переместить» / red «Удалить», bright once everything is marked
            pickBtn = Ui.button(a, pick == 1 ? "Переместить" : "Удалить", Ui.OK);
            pickBtn.setOnClickListener(v -> doPick());
            TextView cancel = Ui.button(a, "Отмена", Ui.CHIP);
            cancel.setBackground(Ui.round(Ui.CHIP, 26, Ui.STROKE, 1));
            cancel.setTextColor(Ui.TXT);
            cancel.setOnClickListener(v -> { exitPick(); a.refresh(); });
            LinearLayout br = Ui.row(a);
            br.addView(cancel, Ui.lp(0, Ui.WRAP, 1));
            LinearLayout.LayoutParams bp = Ui.lp(0, Ui.WRAP, 2);
            bp.leftMargin = Ui.dp(12);
            br.addView(pickBtn, bp);
            l.addView(br, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 4));
            updatePick();
        }
        LinearLayout addRow = Ui.row(a);
        TextView mk = Ui.small(a, "+ Свой шаблон", true);
        mk.setOnClickListener(v -> a.push(new TplBuilderScr(a, fmt, null)));
        addRow.addView(mk);
        TextView add = Ui.small(a, "+ Своя рамка (PNG с прозрачным окном)", false);
        add.setOnClickListener(v -> a.go(App.ADD, 1));
        Ui.addGapped(addRow, add, 8);
        TextView many = Ui.small(a, "+ Сразу несколько", false);
        many.setOnClickListener(v -> MyFrames.addMany(a, fmt, a::refresh));
        Ui.addGapped(addRow, many, 8);
        l.addView(Ui.strip(a, addRow), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 14, 0, 0));
        note(l, "Свои шаблоны: удержите плитку — удалить или перенести в другой раздел.");
        return sv[0];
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
            squares.get(k).setForeground(on ? new EditScr.TickDrawable() : null);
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
            a.refresh();
            return;
        }
        a.confirm("Удалить шаблоны?", L.t("Отмечено шаблонов: ") + ids.size() + L.t(". Они пропадут из списка рамок. Обложки с ними останутся без этой рамки."), "Удалить", () -> {
            for (String id : ids) MyFrames.delete(a, id);
            a.toast(L.t("Удалено шаблонов: ") + ids.size());
            exitPick();
            a.refresh();
        });
    }

    void choose(final String id, String name) {
        final Proj.Item it = a.proj.item(fmt);
        if (id.startsWith("tpl:")) {
            final UserTpl mine = UserTpl.byId(a.getFilesDir(), id);
            a.choose(name, "Свой шаблон: поставить на " + fmt.name + " или открыть для правки.",
                    "На обложку", () -> {
                        if (it == null || it.src == null) { a.toast("Сначала добавьте картинку для " + fmt.name); a.openEditor(fmt, "photo"); return; }
                        apply(it, id);
                    },
                    "Изменить", () -> { if (mine != null) a.push(new TplBuilderScr(a, fmt, mine.id)); });
            return;
        }
        if (id.startsWith("user:")) {
            if (it == null || it.src == null) { a.toast("Сначала добавьте картинку для " + fmt.name); return; }
            apply(it, id);
            return;
        }
        boolean hasBadge = Frames.badgeFile(a.getFilesDir(), id).exists();
        a.choose(name, "Поставить рамку на " + fmt.name + " или задать свой значок для её слота (картинка встанет вместо надписи на всех обложках с этой рамкой)." + (hasBadge ? "\n\nСвой значок уже задан." : ""),
                "На обложку", () -> {
                    if (it == null || it.src == null) { a.toast("Сначала добавьте картинку для " + fmt.name); a.openEditor(fmt, "photo"); return; }
                    apply(it, id);
                },
                hasBadge ? "Убрать значок" : "Свой значок", () -> {
                    if (hasBadge) { Frames.badgeFile(a.getFilesDir(), id).delete(); a.refresh(); return; }
                    a.pickImage(d -> Net.WORK.execute(() -> {
                        Bitmap b = Img.decode(d, 900);
                        if (b == null) { a.toast("Не удалось открыть картинку"); return; }
                        try {
                            File f = Frames.badgeFile(a.getFilesDir(), id);
                            f.getParentFile().mkdirs();
                            java.io.FileOutputStream o = new java.io.FileOutputStream(f);
                            Img.trim(b).compress(Bitmap.CompressFormat.PNG, 100, o);
                            o.close();
                        } catch (Exception e) { a.toast("Не удалось сохранить значок"); return; }
                        Net.UI.post(() -> { a.toast("Значок сохранён"); a.refresh(); });
                    }));
                });
    }

    void apply(Proj.Item it, String id) {
        it.frameId = id;
        it.frameBand = 0;
        it.frameText = 0;
        it.frameLabel = null;
        it.raw = null;
        a.saveProject();
        a.openEditor(fmt, "frame");
    }
}
