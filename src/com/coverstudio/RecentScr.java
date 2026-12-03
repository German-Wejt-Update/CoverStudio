package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.List;

/** Игры → Недавние: every game has its own saved project; open or delete one. */
public class RecentScr extends Scr {
    public RecentScr(App a) { super(a); }

    @Override
    protected View build() {
        ScrollView[] sv = new ScrollView[1];
        LinearLayout l = page(sv);
        final List<Object[]> list = a.proj.recent();
        if (list.isEmpty()) {
            LinearLayout c = Ui.card(a, "Пока нет проектов", null);
            c.addView(Ui.text(a, "Найдите игру во вкладке «Поиск» — для каждой игры заводится свой проект, и он сохраняется здесь.", 14, Ui.SUB, false));
            TextView b = Ui.small(a, "К поиску", true);
            b.setOnClickListener(v -> a.go(App.GAMES, 0));
            c.addView(b, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 12, 0, 0));
            l.addView(c);
            return sv[0];
        }
        note(l, "Нажмите, чтобы продолжить. Кружок с тремя точками или удержание — переименовать или удалить проект (файлы в Загрузках останутся).");
        int cols = Ui.wide() ? 5 : Ui.screenDp >= 600 ? 4 : 2;
        LinearLayout row = null;
        java.text.DateFormat df = java.text.DateFormat.getDateTimeInstance(2, 3);
        for (int i = 0; i < list.size(); i++) {
            if (i % cols == 0) { row = Ui.row(a); row.setGravity(Ui.G_TOP); l.addView(row, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0)); }
            final Object[] p = list.get(i);
            final File d = (File) p[0];
            boolean cur = d.equals(a.proj.dir);
            LinearLayout c = Ui.col(a);
            c.setBackground(Ui.round(cur ? Ui.SEL : Ui.CARD, 16, cur ? Ui.ACC : Ui.STROKE, cur ? 2 : 1));
            c.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(10), Ui.dp(10));
            final ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.round(0xFF0B0D12, 10, 0, 0));
            iv.setClipToOutline(true);
            // «⋮» in the top right corner of the card: mini menu «Переименовать» / «Удалить»
            android.widget.FrameLayout top = new android.widget.FrameLayout(a);
            top.addView(iv, new android.widget.FrameLayout.LayoutParams(Ui.MATCH, Ui.dp(150)));
            final FramePages.MoreBtn more = new FramePages.MoreBtn(a);
            android.widget.FrameLayout.LayoutParams mp = new android.widget.FrameLayout.LayoutParams(Ui.dp(34), Ui.dp(34));
            mp.gravity = Ui.G_TOP | Ui.G_END;
            mp.topMargin = Ui.dp(6);
            mp.rightMargin = Ui.dp(6);
            top.addView(more, mp);
            c.addView(top, Ui.lp(Ui.MATCH, Ui.dp(150)));
            final File th = Proj.thumb(d);
            if (th != null) Net.WORK.execute(() -> {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = 4;
                final Bitmap b = BitmapFactory.decodeFile(th.getAbsolutePath(), o);
                Net.UI.post(() -> iv.setImageBitmap(b));
            });
            // the open project's name is taken from memory: its file is written a moment later, after a rename
            final String own = cur ? (a.proj.title == null ? "" : a.proj.title) : p.length > 4 ? (String) p[4] : "";
            final String shown = own.isEmpty() ? (String) p[1] : own;
            TextView n = own.isEmpty() ? Ui.text(a, shown, 15, Ui.TXT, true) : Ui.plain(a, shown, 15, Ui.TXT, true);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            c.addView(n, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
            c.addView(Ui.text(a, (cur ? "открыт · " : "") + df.format(new java.util.Date((Long) p[2])), 12, cur ? Ui.ACC : Ui.SUB, false));
            c.setOnClickListener(v -> {
                a.proj.open(d);
                if (a.editor != null) a.editor.cached = null;
                a.updateHeader();
                a.toast("Открыт проект «" + shown + "»");
                a.go(App.GAMES, 0);
            });
            c.setOnLongClickListener(v -> {
                a.choose(shown, "Что сделать с проектом?", "Переименовать", () -> rename(d, (String) p[1], own), "Удалить", () -> delete(d, shown));
                return true;
            });
            more.setOnClickListener(v -> FramePages.menu(a, more, shown, new String[]{"Переименовать", "Удалить"}, new int[]{2, 1},
                    new int[]{Ui.TXT, 0xFFF0646A}, new FramePages.Act[]{() -> rename(d, (String) p[1], own), () -> delete(d, shown)}));
            LinearLayout.LayoutParams lp = Ui.lp(0, Ui.WRAP, 1);
            lp.setMargins(Ui.dp(4), 0, Ui.dp(4), 0);
            row.addView(c, lp);
        }
        if (row != null) for (int k = list.size() % cols; k > 0 && k < cols; k++) row.addView(new View(a), Ui.lp(0, 1, 1));
        return sv[0];
    }

    void delete(final File d, String shown) {
        final boolean open = d.equals(a.proj.dir);
        a.confirm("Удалить проект?", "«" + shown + "» исчезнет из приложения." + (open ? " Конструктор станет пустым — можно начать новый проект." : "")
                + " Сохранённые файлы в Загрузках останутся.", "Удалить", () -> {
            if (open) {
                // the open project is deleted too: an empty one takes its place
                Net.UI.removeCallbacks(a.saver);
                a.proj.deleteOpen();
                a.demo.clear();
                for (Scr s : a.cache.values()) if (s != this) s.cached = null;
                if (a.editor != null) a.editor.cached = null;
                a.updateHeader();
            } else a.proj.delete(d);
            a.refresh();
        });
    }

    /** Own name for a project: shown in «Недавние», the header and Экспорт; the game on SteamGridDB stays the same. */
    void rename(final File d, final String game, String own) {
        String g = "Без названия".equals(game) ? "" : game;
        a.ask(own.isEmpty() ? game : own,
                g.isEmpty() ? "Своё название видно только вам." : "Своё название видно только вам. Загрузка на SteamGridDB по-прежнему уйдёт в игру «" + g + "».",
                own.isEmpty() ? (g.isEmpty() ? "" : g) : own,
                t -> setTitle(d, t.equals(g) ? "" : t),
                own.isEmpty() ? null : "Сбросить название", () -> setTitle(d, ""));
    }

    void setTitle(File d, String t) {
        if (d.equals(a.proj.dir)) { a.proj.title = t; a.saveProject(); }
        else Proj.setTitle(d, t);
        a.updateHeader();
        a.refresh();
    }
}
