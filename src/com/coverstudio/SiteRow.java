package com.coverstudio;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The «Откуда:» row: built-in sources, «Мои сайты» (★, open in one tap), «+ Другой сайт» and the round «⋮» button
 * with the mini menu «Удалить сайты» — then the saved sites get circles, and «Удалить (N)» / «Отмена» show under the row.
 * Used for text styles, text animations and game logo animations (each kind has its own «Мои сайты»).
 */
final class SiteRow extends LinearLayout {
    interface Open { void url(String url); }

    final App a;
    final String kind, head;
    final String[] builtIn;
    int builtOn;
    final Open onBuilt, onSite;
    boolean del;
    final Set<String> picked = new LinkedHashSet<>();

    /**
     * builtIn — names of the built-in sources (onBuilt gets the index as a string), builtOn — the one lit up (-1 none);
     * onSite opens a saved site or a typed address.
     */
    SiteRow(App a, String kind, String head, String[] builtIn, int builtOn, Open onBuilt, Open onSite) {
        super(a);
        this.a = a;
        this.kind = kind;
        this.head = head;
        this.builtIn = builtIn;
        this.builtOn = builtOn;
        this.onBuilt = onBuilt;
        this.onSite = onSite;
        setOrientation(Ui.VERTICAL);
        render();
    }

    void render() {
        removeAllViews();
        final List<String> sites = MySites.list(kind);
        picked.retainAll(sites);
        if (del && sites.isEmpty()) del = false;
        LinearLayout r = Ui.row(a);
        r.setGravity(Ui.G_CENTER_V);
        r.addView(Ui.text(a, "Откуда:", 14, Ui.SUB, false));
        for (int i = 0; i < builtIn.length; i++) {
            final int k = i;
            TextView c = Ui.chip(a, builtIn[i], !del && i == builtOn);
            if (del) c.setAlpha(0.38f);                                   // the built-in ones can't be deleted
            else c.setOnClickListener(v -> onBuilt.url(String.valueOf(k)));
            Ui.addGapped(r, c, 8);
        }
        for (final String s : sites) {
            final TextView c = Ui.chip(a, "★ " + MySites.host(s), false);
            if (del) {
                markLook(c, picked.contains(s));
                c.setOnClickListener(v -> {
                    if (!picked.remove(s)) picked.add(s);
                    render();
                });
            } else c.setOnClickListener(v -> onSite.url(s));
            Ui.addGapped(r, c, 6);
        }
        if (!del) {
            TextView add = Ui.chip(a, "+ Другой сайт", false);
            add.setTextColor(0xFF78E6A0);
            add.setBackground(Ui.round(Ui.CHIP, 18, 0xFF22C55E, 1.5f));
            add.setOnClickListener(v -> askUrl());
            Ui.addGapped(r, add, 6);
        }
        final FramePages.MoreBtn more = new FramePages.MoreBtn(a);
        more.close = del;
        more.setOnClickListener(v -> {
            if (del) { del = false; picked.clear(); render(); return; }
            FramePages.menu(a, more, L.t("Мои сайты") + " · " + L.t(head), new String[]{"Удалить сайты"}, new int[]{1}, new int[]{0xFFF0646A},
                    new FramePages.Act[]{() -> {
                        if (MySites.list(kind).isEmpty()) { a.toast(L.t("В «Моих сайтах» пока пусто — сохраните сайт кнопкой «☆ Сохранить в «Мои сайты»»")); return; }
                        del = true;
                        picked.clear();
                        render();
                    }});
        });
        addView(new FramePages.EndRow(a, Ui.strip(a, r), more, Ui.dp(8), 0), Ui.lp(Ui.MATCH, Ui.WRAP));
        if (del) {
            LinearLayout br = Ui.row(a);
            br.setGravity(Ui.G_CENTER_V);
            int n = picked.size();
            TextView go = Ui.small(a, n > 0 ? L.t("Удалить") + " (" + n + ")" : L.t("Удалить"), true);
            go.setBackground(Ui.round(n > 0 ? 0xFFEF4444 : 0xFF4A1D1F, 18, 0, 0));
            go.setTextColor(n > 0 ? 0xFFFFFFFF : 0xFF9C6E70);
            go.setOnClickListener(v -> {
                if (picked.isEmpty()) return;
                MySites.remove(kind, picked);
                picked.clear();
                del = false;
                render();
            });
            TextView cancel = Ui.small(a, "Отмена", false);
            cancel.setOnClickListener(v -> { del = false; picked.clear(); render(); });
            br.addView(go);
            Ui.addGapped(br, cancel, 8);
            TextView hint = Ui.text(a, builtIn.length > 0 ? "Отметьте лишние сайты · встроенные удалить нельзя" : "Отметьте лишние сайты", 13, Ui.SUB, false);
            Ui.addGapped(br, hint, 14);
            addView(Ui.strip(a, br), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        }
    }

    /** a saved site while picking: a circle on the left, red with a tick when it is marked */
    void markLook(TextView c, boolean on) {
        Dot d = new Dot(on);
        d.setBounds(0, 0, Ui.dp(18), Ui.dp(18));
        c.setCompoundDrawables(d, null, null, null);
        c.setCompoundDrawablePadding(Ui.dp(8));
        c.setPadding(Ui.dp(10), c.getPaddingTop(), c.getPaddingRight(), c.getPaddingBottom());
        c.setTextColor(on ? 0xFFFFFFFF : Ui.SUB);
        c.setBackground(Ui.round(Ui.CHIP, 18, on ? 0xFFF0646A : Ui.STROKE, on ? 2 : 1));
    }

    /** the picking circle: white ring, or red with a white tick */
    static final class Dot extends android.graphics.drawable.Drawable {
        final boolean on;

        Dot(boolean on) { this.on = on; }

        @Override
        public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds();
            float w = b.width(), cx = b.exactCenterX(), cy = b.exactCenterY(), r = w / 2f - Ui.dp(1);
            android.graphics.Paint p = new android.graphics.Paint(1);
            if (on) {
                p.setColor(0xFFF0646A);
                c.drawCircle(cx, cy, r, p);
                p.setColor(0xFFFFFFFF);
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.13f);
                p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                android.graphics.Path s = new android.graphics.Path();
                s.moveTo(b.left + w * 0.27f, b.top + w * 0.52f);
                s.lineTo(b.left + w * 0.44f, b.top + w * 0.68f);
                s.lineTo(b.left + w * 0.74f, b.top + w * 0.34f);
                c.drawPath(s, p);
            } else {
                p.setColor(0xFFFFFFFF);
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeWidth(Ui.dp(1.6f));
                c.drawCircle(cx, cy, r, p);
            }
        }

        @Override
        public void setAlpha(int al) {}

        @Override
        public void setColorFilter(android.graphics.ColorFilter cf) {}

        @Override
        public int getOpacity() { return -3; }
    }

    /** «+ Другой сайт»: an address typed by the user opens in the app */
    void askUrl() {
        a.ask("Другой сайт", "Адрес сайта, например cssanimation.io — он откроется в приложении. Там его можно сохранить в «Мои сайты».", "",
                "Открыть", t -> {
                    String u = MySites.normal(t);
                    if (MySites.host(u).indexOf('.') < 0) { a.toast(L.t("Это не похоже на адрес сайта")); return; }
                    onSite.url(u);
                });
    }
}
