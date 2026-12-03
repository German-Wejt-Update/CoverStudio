package com.coverstudio;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** "Добавить своё": choose what (photo / frame / logo), then the format shape; "Добавить" is active only after that. */
public class AddScr extends Scr {
    Fmt fmt;
    String kind;
    final byte[] incoming;
    TextView addBtn, siteBtn, hint;
    LinearLayout info;
    ShapePicker picker;
    final TextView[] kinds = new TextView[3];

    public AddScr(App a, Fmt preset, String kind, byte[] incoming) {
        super(a);
        this.fmt = preset;
        this.kind = kind;
        this.incoming = incoming;
    }

    @Override
    protected boolean rebuildOnShow() { return false; }

    @Override
    protected String title() { return "Добавить своё"; }

    @Override
    protected String subtitle() { return a.proj.game.isEmpty() ? "без игры — выберите игру в Библиотеке, чтобы загружать на сайт" : a.proj.game; }

    @Override
    protected View build() {
        LinearLayout outer = Ui.col(a);
        ScrollView[] sv = new ScrollView[1];
        LinearLayout l = page(sv);
        outer.addView(sv[0], Ui.lp(Ui.MATCH, 0, 1));

        LinearLayout kr = Ui.row(a);
        String[] ids = {"photo", "frame", "logo"}, names = {"Фото", "Рамка", "Лого"};
        for (int i = 0; i < 3; i++) {
            final String id = ids[i];
            TextView t = Ui.chip(a, names[i], id.equals(kind));
            t.setOnClickListener(v -> { kind = id; for (int k = 0; k < 3; k++) Ui.setChip(kinds[k], ids[k].equals(kind)); updateInfo(); });
            kinds[i] = t;
            Ui.addGapped(kr, t, i == 0 ? 0 : 8);
        }
        if (!embedded) l.addView(kr);
        if (incoming != null) {
            TextView n = note(l, "Картинка получена — выберите, под какой формат её подогнать.");
            n.setTextColor(Ui.OK);
            n.setPadding(0, Ui.dp(10), 0, 0);
        }
        section(l, "Под какой формат?");
        picker = ShapePicker.standard(a);
        picker.selected = fmt;
        picker.listener = f -> { fmt = f; updateInfo(); };
        l.addView(picker, Ui.lp(Ui.MATCH, Ui.WRAP));

        info = Ui.card(a);
        LinearLayout.LayoutParams ip = Ui.lp(Ui.MATCH, Ui.WRAP);
        ip.topMargin = Ui.dp(10);
        l.addView(info, ip);

        LinearLayout bottom = Ui.col(a);
        bottom.setPadding(Ui.dp(16), Ui.dp(4), Ui.dp(16), Ui.dp(14));
        hint = Ui.text(a, "неактивна, пока не выбран формат", 13, Ui.WARN, false);
        hint.setGravity(Ui.G_CENTER);
        bottom.addView(hint, Ui.lp(Ui.MATCH, Ui.WRAP));
        addBtn = Ui.button(a, "Добавить", Ui.ACC);
        addBtn.setOnClickListener(v -> add());
        // second button: the picture is taken straight from the SteamGridDB site
        siteBtn = Ui.button(a, "Добавить с SteamGridDB", Ui.ACC);
        siteBtn.setOnClickListener(v -> fromSite());
        LinearLayout btns = Ui.row(a);
        btns.addView(addBtn, Ui.lp(0, Ui.WRAP, 1));
        LinearLayout.LayoutParams sp = Ui.lp(0, Ui.WRAP, 1);
        sp.leftMargin = Ui.dp(12);
        btns.addView(siteBtn, sp);
        LinearLayout.LayoutParams bp = Ui.lp(Ui.MATCH, Ui.WRAP);
        bp.topMargin = Ui.dp(6);
        bottom.addView(btns, bp);
        outer.addView(bottom);
        updateInfo();
        return outer;
    }

    void updateInfo() {
        info.removeAllViews();
        boolean ok = fmt != null;
        Ui.setEnabledLook(addBtn, ok, Ui.ACC);
        siteBtn.setEnabled(ok);
        siteBtn.setBackground(ok ? Ui.round(0xFF121A2A, 26, Ui.ACC, 2) : Ui.round(Ui.DIS, 26, 0, 0));
        siteBtn.setTextColor(ok ? 0xFF9CC3FF : Ui.DIS_T);
        hint.setVisibility(ok ? Ui.GONE : Ui.VISIBLE);
        if (!ok) {
            info.setBackground(Ui.round(0xFF14171F, 18, Ui.STROKE, 1));
            TextView t = Ui.text(a, "Сначала выберите фигуру сверху", 16, Ui.SUB, false);
            t.setGravity(Ui.G_CENTER);
            info.addView(t, Ui.lp(Ui.MATCH, Ui.WRAP));
            TextView t2 = Ui.text(a, "от неё зависит размер и форма кадра", 13, Ui.SUB, false);
            t2.setGravity(Ui.G_CENTER);
            info.addView(t2, Ui.lp(Ui.MATCH, Ui.WRAP));
            addBtn.setText("Добавить");
            return;
        }
        info.setBackground(Ui.round(0xFF141C2C, 18, Ui.ACC, 1));
        info.addView(Ui.text(a, fmt.name + " · " + fmt.size, 17, Ui.TXT, true));
        String[] tips;
        if (kind.equals("logo")) {
            tips = fmt.isLogo() ? new String[]{"лого игры отдельным файлом", "лучше PNG с прозрачным фоном", "лишние прозрачные поля обрежутся сами"}
                    : new String[]{"лого встанет поверх " + fmt.name, "лучше PNG с прозрачным фоном", "положение и размер — в конструкторе"};
            addBtn.setText("Добавить лого");
        } else if (kind.equals("frame")) {
            tips = new String[]{"своя рамка для " + fmt.name + " (" + fmt.size + ")", "нужен PNG с прозрачным окном", "подгонится без растяжения", "можно выбрать сразу несколько файлов"};
            addBtn.setText("Добавить рамки");
        } else {
            int[] s = Ai.genSize(fmt);
            tips = new String[]{fmt.use, fmt.isLogo() ? "лучше PNG с прозрачным фоном" : "лучше фото от " + fmt.w + " px в ширину",
                    fmt.isLogo() ? "лишние поля обрежутся сами" : "пропорции сохранятся, ничего не растянется"};
            addBtn.setText("Добавить фото");
        }
        for (String s : tips) info.addView(Ui.text(a, "•  " + s, 14, Ui.SUB, false));
    }

    void add() {
        if (fmt == null) return;
        if (incoming != null) { go(incoming); return; }
        // frames and plates: several files from the device at once (one file goes the usual way, with a preview)
        if (kind.equals("frame")) {
            a.pickImages(list -> {
                if (list.isEmpty()) return;
                if (list.size() == 1) go(list.get(0));
                else MyFrames.saveMany(a, fmt, list, () -> a.openEditor(fmt, "frame"));
            });
            return;
        }
        a.pickImage(this::go);
    }

    /** «Добавить с SteamGridDB»: pictures from SteamGridDB inside the app, already for the chosen kind and format */
    void fromSite() {
        if (fmt == null) return;
        if (kind.equals("logo") || (fmt.isLogo() && kind.equals("photo"))) a.push(GalleryScr.forLogos(a, fmt));
        else if (kind.equals("frame")) a.push(GalleryScr.forFrames(a, fmt));
        else a.push(new GalleryScr(a, fmt));
    }

    void go(byte[] data) {
        if (kind.equals("logo") || (fmt.isLogo() && kind.equals("photo"))) a.push(new ConvertScr(a, fmt, "logo", data));
        else a.push(new ConvertScr(a, fmt, kind, data));
    }
}
