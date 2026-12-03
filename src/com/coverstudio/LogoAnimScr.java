package com.coverstudio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Библиотека → Анимации лого: load a photo of a logo (the background is removed on the next step), pick an
 * animation template, see it live, save it as an animated PNG or put it on the covers.
 */
public class LogoAnimScr extends Scr {
    String sel;
    int acc;
    Bitmap logo;
    LogoFx.Prep big;
    final java.util.List<Tile> tiles = new java.util.ArrayList<>();
    TextView status;

    public LogoAnimScr(App a) { super(a); }

    @Override
    public void onHide() { for (Tile t : tiles) t.live = false; }

    @Override
    protected View build() {
        tiles.clear();
        Proj.Item li = a.proj.item(Fmt.LOGO);
        if (sel == null) {
            sel = li != null && !"none".equals(li.logoFx) ? li.logoFx : "shine";
            acc = li != null ? li.logoAcc : 0;
        }
        final boolean sample = a.proj.logo == null;
        logo = sample ? LogoTpl.render(a.proj.game.isEmpty() ? "COVER STUDIO" : a.proj.game, "metal", 120, 0) : a.proj.logo;
        ScrollView[] sv = new ScrollView[1];
        LinearLayout l = page(sv);
        LinearLayout[] sp = Ui.split(a, l, 1f, 1.25f, 0);

        // source
        LinearLayout src = Ui.card(a, "Ваше лого", null);
        if (sample) src.addView(Ui.text(a, "Сейчас показан пример. Загрузите фото логотипа — фон уберётся на следующем шаге — или возьмите лого игры из библиотеки.", 14, Ui.WARN, false));
        LinearLayout r = Ui.row(a);
        TextView up = Ui.small(a, "Загрузить фото лого", true), lib = Ui.small(a, "Логотипы игр", false), tx = Ui.small(a, "Текстом", false);
        up.setOnClickListener(v -> a.push(new AddScr(a, Fmt.LOGO, "logo", null)));
        lib.setOnClickListener(v -> a.go(App.LIB, 1));
        tx.setOnClickListener(v -> a.go(App.LIB, 2));
        r.addView(up);
        Ui.addGapped(r, lib, 8);
        Ui.addGapped(r, tx, 8);
        src.addView(Ui.strip(a, r), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
        sp[0].addView(src);

        Bitmap b = shrink(logo, 560);
        big = new LogoFx.Prep(b);
        Tile pv = new Tile(a, big, true);
        pv.setBackground(Ui.round(0xFF0B0D12, 16, Ui.STROKE, 1));
        sp[0].addView(pv, Ui.lpm(Ui.MATCH, Ui.dp(Ui.wide() ? 300 : 200), 0, 12, 0, 0));
        tiles.add(pv);
        TextView name = Ui.text(a, LogoFx.name(sel), 18, Ui.TXT, true);
        sp[0].addView(name, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 8, 0, 0));

        LinearLayout sw = Ui.row(a);
        int[] cols = {0, 0xFFFFFFFF, 0xFFFFC94A, 0xFF2EE6FF, 0xFFFF2E6E, 0xFFFF7A1E, 0xFF34D399, 0xFFA78BFA};
        sw.addView(Ui.text(a, "Цвет  ", 14, Ui.SUB, false));
        for (int col : cols) {
            TextView c = new TV(a);
            c.setText(col == 0 ? "А" : "");
            c.setTextColor(Ui.SUB);
            c.setGravity(Ui.G_CENTER);
            c.setBackground(Ui.round(col == 0 ? Ui.CHIP : col, 16, acc == col ? Ui.ACC : Ui.STROKE, acc == col ? 3 : 1));
            c.setOnClickListener(v -> { acc = col; a.refresh(); });
            LinearLayout.LayoutParams p = Ui.lp(Ui.dp(32), Ui.dp(32));
            p.rightMargin = Ui.dp(8);
            sw.addView(c, p);
        }
        sp[0].addView(Ui.strip(a, sw), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));

        if (sample) {
            TextView useTxt = Ui.button(a, "Сделать это текстовое лого моим", Ui.ACC);
            useTxt.setOnClickListener(v -> {
                a.proj.logo = logo;
                a.proj.logoNote = "шаблон «metal»";
                Proj.Item lg = a.proj.getOrCreate(Fmt.LOGO);
                lg.src = logo;
                lg.sourceNote = a.proj.logoNote;
                a.saveProject();
                a.refresh();
            });
            sp[0].addView(useTxt, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
        }
        TextView apply = Ui.button(a, "Применить к лого и обложкам", Ui.ACC);
        apply.setOnClickListener(v -> applyAll());
        if (sample) { apply.setVisibility(Ui.GONE); }
        sp[0].addView(apply, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
        TextView save = Ui.button(a, "Сохранить анимированное лого", Ui.OK);
        save.setOnClickListener(v -> saveApng());
        if (sample) { save.setVisibility(Ui.GONE); }
        sp[0].addView(save, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        status = Ui.text(a, "APNG с прозрачным фоном · " + a.prefs.getInt("anim_sec", 2) + " с цикл", 12, Ui.SUB, false);
        sp[0].addView(status, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 6, 0, 0));

        // templates
        LinearLayout grid = Ui.col(a);
        int cols3 = Ui.wide() ? 3 : 2;
        Bitmap small = shrink(logo, 260);
        LogoFx.Prep sp2 = new LogoFx.Prep(small);
        LinearLayout row = null;
        int n = 0;
        for (int i = 1; i < LogoFx.IDS.length; i++) {
            if (n % cols3 == 0) { row = Ui.row(a); grid.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP)); }
            final String id = LogoFx.IDS[i];
            LinearLayout cell = Ui.col(a);
            boolean on = id.equals(sel);
            cell.setBackground(Ui.round(on ? Ui.SEL : Ui.CARD, 14, on ? Ui.ACC : Ui.STROKE, on ? 2 : 1));
            cell.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(8));
            Tile t = new Tile(a, sp2, false);
            t.fx = id;
            t.acc = acc;
            cell.addView(t, Ui.lp(Ui.MATCH, Ui.dp(92)));
            TextView tn = Ui.text(a, LogoFx.NAMES[i], 13, on ? Ui.TXT : Ui.SUB, on);
            tn.setGravity(Ui.G_CENTER);
            cell.addView(tn, Ui.lp(Ui.MATCH, Ui.WRAP));
            cell.setOnClickListener(v -> { sel = id; a.refresh(); });
            tiles.add(t);
            LinearLayout.LayoutParams p = Ui.lp(0, Ui.WRAP, 1);
            p.setMargins(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
            row.addView(cell, p);
            n++;
        }
        if (row != null) for (int k = n % cols3; k > 0 && k < cols3; k++) row.addView(new View(a), Ui.lp(0, 1, 1));
        sp[1].addView(grid);
        pv.fx = sel;
        pv.acc = acc;
        return sv[0];
    }

    static Bitmap shrink(Bitmap b, int max) {
        float k = Math.min(1f, max / (float) Math.max(b.getWidth(), b.getHeight()));
        if (k >= 1f) return b;
        return Img.resize(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)));
    }

    void applyAll() {
        Proj p = a.proj;
        Proj.Item li = p.getOrCreate(Fmt.LOGO);
        if (li.src == null) li.src = p.logo;
        li.logoFx = sel;
        li.logoAcc = acc;
        li.raw = null;
        int n = 0;
        for (Proj.Item it : p.items.values()) if (it.logoOn && !it.fmt.isLogo()) { it.logoFx = sel; it.logoAcc = acc; it.raw = null; n++; }
        for (Proj.Item it : a.demo.values()) if (it.logoOn) { it.logoFx = sel; it.logoAcc = acc; }
        a.saveProject();
        if (a.editor != null) a.editor.cached = null;
        if (L.ru()) a.toast("«" + LogoFx.name(sel) + "» — на лого" + (n > 0 ? " и " + n + " обложк" + (n == 1 ? "е" : "ах") : ""));
        else a.toast("«" + L.t(LogoFx.name(sel)) + "» — on the logo" + (n > 0 ? " and " + n + (n == 1 ? " cover" : " covers") : ""));
    }

    void saveApng() {
        final Proj p = a.proj;
        final Proj.Item li = new Proj.Item(Fmt.LOGO);
        li.src = p.logo;
        li.logoFx = sel;
        li.logoAcc = acc;
        status.setText("Готовлю анимацию…");
        status.setTextColor(Ui.SUB);
        Net.WORK.execute(() -> {
            try {
                // canvas with room around the logo for glow and particles
                Bitmap lg = p.logo;
                float k = Math.min(1f, 1000f / lg.getWidth());
                int W = Math.round(lg.getWidth() * k / 0.8f), H = Math.round(lg.getHeight() * k / 0.72f);
                byte[] d = Exporter.encode(a, p, li, W, H, (w, f) -> Net.UI.post(() -> status.setText("Кадры: " + Math.round(f * 100) + "%")));
                String name = Exporter.safe(p.game).replace(' ', '_') + "_logo_" + sel + ".png";
                String where = Exporter.save(a, p.game, name, d);
                Net.UI.post(() -> { status.setText("✓ Сохранено: " + where + "/" + name + " · " + Ui.mb(d.length)); status.setTextColor(Ui.OK); });
            } catch (Throwable e) {
                Net.UI.post(() -> { status.setText("Не вышло: " + e.getMessage()); status.setTextColor(Ui.ERR); });
            }
        });
    }

    /** Live animation preview. */
    static final class Tile extends View {
        final LogoFx.Prep p;
        final boolean big;
        String fx = "none";
        int acc;
        boolean live = true;
        final long t0 = System.nanoTime();
        final RectF r = new RectF();

        Tile(Context c, LogoFx.Prep p, boolean big) {
            super(c);
            this.p = p;
            this.big = big;
        }

        @Override
        protected void onDraw(Canvas c) {
            float T = 2.4f;
            float ph = ((System.nanoTime() - t0) / 1e9f % T) / T;
            float w = getWidth(), h = getHeight();
            float k = Math.min(w * 0.78f / p.w, h * 0.62f / p.h);
            float lw = p.w * k, lh = p.h * k;
            r.set((w - lw) / 2, (h - lh) / 2, (w + lw) / 2, (h + lh) / 2);
            LogoFx.draw(c, p, fx, acc, r, ph, 1f);
            if (live && isAttachedToWindow()) postInvalidateDelayed(big ? 16 : 40);
        }
    }
}
