package com.coverstudio;

import android.graphics.Bitmap;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Own logo from a template: type the title, pick a style and colour. */
public class TplScr extends Scr {
    final Fmt target;
    EditText name;
    String style = "neon";
    int accent = 0;
    LinearLayout grid;
    TextView use;
    int gen;
    final ImageView[] previews = new ImageView[LogoTpl.IDS.length];
    final LinearLayout[] cells = new LinearLayout[LogoTpl.IDS.length];

    public TplScr(App a, Fmt target) {
        super(a);
        this.target = target;
    }

    @Override
    protected boolean rebuildOnShow() { return false; }

    @Override
    protected String title() { return "Своё лого"; }

    @Override
    protected String subtitle() { return "шаблоны · пишешь название — готово"; }

    @Override
    protected View build() {
        LinearLayout outer = Ui.col(a);
        ScrollView[] sv = new ScrollView[1];
        LinearLayout l = page(sv);
        outer.addView(sv[0], Ui.lp(Ui.MATCH, 0, 1));
        name = Ui.input(a, "Название игры", false);
        name.setText(a.proj.game.isEmpty() ? "MY GAME" : a.proj.game);
        l.addView(name, Ui.lp(Ui.MATCH, Ui.WRAP));
        grid = Ui.col(a);
        l.addView(grid, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        LinearLayout row = null;
        for (int i = 0; i < LogoTpl.IDS.length; i++) {
            if (i % 2 == 0) { row = Ui.row(a); grid.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP)); }
            final String id = LogoTpl.IDS[i];
            LinearLayout cell = Ui.col(a);
            cell.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(6));
            FrameLayout f = new FrameLayout(a);
            f.setBackground(new Checker());
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(6));
            f.addView(iv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
            cell.addView(f, Ui.lp(Ui.MATCH, Ui.dp(76)));
            TextView t = Ui.text(a, LogoTpl.NAMES[i], 13, Ui.TXT, false);
            t.setGravity(Ui.G_CENTER);
            cell.addView(t, Ui.lp(Ui.MATCH, Ui.WRAP));
            cell.setOnClickListener(v -> { style = id; mark(); });
            previews[i] = iv;
            cells[i] = cell;
            LinearLayout.LayoutParams p = Ui.lp(0, Ui.WRAP, 1);
            p.setMargins(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
            row.addView(cell, p);
        }
        section(l, "Цвет");
        LinearLayout sw = Ui.row(a);
        int[] cols = {0, 0xFF00E6FF, 0xFFFF5AC8, 0xFFFFDC28, 0xFF78FF8C, 0xFFE62828, 0xFFFFFFFF, 0xFFFF8C3C, 0xFF8A7CFF};
        for (int c : cols) {
            TextView s = new TV(a);
            s.setText(c == 0 ? "А" : "");
            s.setGravity(Ui.G_CENTER);
            s.setTextColor(Ui.SUB);
            s.setBackground(Ui.round(c == 0 ? Ui.CHIP : c, 18, Ui.STROKE, 1));
            s.setOnClickListener(v -> { accent = c; refresh(); });
            LinearLayout.LayoutParams p = Ui.lp(Ui.dp(34), Ui.dp(34));
            p.rightMargin = Ui.dp(8);
            sw.addView(s, p);
        }
        l.addView(Ui.strip(a, sw));
        note(l, "«А» — цвета стиля. Шрифты, обводка и свечение подобраны под каждый стиль.").setPadding(0, Ui.dp(8), 0, 0);
        LinearLayout bottom = Ui.col(a);
        bottom.setPadding(Ui.dp(16), Ui.dp(4), Ui.dp(16), Ui.dp(14));
        use = Ui.button(a, "Использовать", Ui.ACC);
        use.setOnClickListener(v -> apply());
        bottom.addView(use, Ui.lp(Ui.MATCH, Ui.WRAP));
        outer.addView(bottom);
        name.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}

            public void onTextChanged(CharSequence s, int st, int b, int c) {}

            public void afterTextChanged(Editable e) { refresh(); }
        });
        mark();
        refresh();
        return outer;
    }

    void mark() {
        for (int i = 0; i < cells.length; i++) {
            boolean on = LogoTpl.IDS[i].equals(style);
            cells[i].setBackground(Ui.round(on ? Ui.SEL : Ui.CARD, 12, on ? Ui.ACC : Ui.STROKE, on ? 2 : 1));
            if (on) use.setText("Использовать «" + LogoTpl.NAMES[i] + "»");
        }
    }

    void refresh() {
        final int my = ++gen;
        final String t = name.getText().toString();
        final int acc = accent;
        Net.WORK.execute(() -> {
            for (int i = 0; i < LogoTpl.IDS.length; i++) {
                if (my != gen) return;
                final Bitmap b = LogoTpl.render(t, LogoTpl.IDS[i], 72, acc);
                final int k = i;
                Net.UI.post(() -> { if (my == gen) previews[k].setImageBitmap(b); });
            }
        });
    }

    void apply() {
        final String t = name.getText().toString();
        final String st = style;
        final int acc = accent;
        use.setText("Рисую…");
        Net.WORK.execute(() -> {
            final Bitmap b = LogoTpl.render(t, st, 260, acc);
            Net.UI.post(() -> {
                Proj p = a.proj;
                p.logo = b;
                p.logoNote = "шаблон «" + st + "»";
                Proj.Item li = p.getOrCreate(Fmt.LOGO);
                li.src = b;
                li.raw = null;
                li.sourceNote = p.logoNote;
                Proj.Item it = p.item(target);
                if (it != null && !target.isLogo()) {
                    if (!it.logoOn) Proj.defaultPlace(it);
                    it.logoOn = true;
                    it.raw = null;
                    Compose.applyPreset(it.place, it.place.preset, b.getWidth() / (float) b.getHeight(), target.w, target.h);
                }
                a.saveProject();
                a.toast("Лого готово");
                a.logoReady(this, target, "mylogo");
            });
        });
    }
}
