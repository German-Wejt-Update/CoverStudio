package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Конструктор → Рамка → Свой шаблон. A frame / plate template put together like the built-in ones (type, colours,
 * edge, thickness, text, badge) with a live preview on Grid, Wide and Hero. Based on nothing, on a built-in template,
 * or on the user's own picture (→ «Удалить фон»). Saved templates appear in the frame lists next to the built-in ones.
 */
public class TplBuilderScr extends Scr {
    final Fmt fmt;
    final String editId;
    UserTpl t;
    ImageView pvGrid, pvWide, pvHero;
    LinearLayout ctl;
    boolean showBuiltIn;
    int colorTarget = -1;            // 0 band, 1 text, 2 edge: the custom colour sliders are open for it
    Bitmap sampleG, sampleW, sampleH;

    public TplBuilderScr(App a, Fmt fmt, String editId) {
        super(a);
        this.fmt = fmt == null || fmt.isLogo() ? Fmt.GRID : fmt;
        this.editId = editId;
        UserTpl e = editId == null ? null : UserTpl.byId(a.getFilesDir(), editId);
        t = e != null ? e.copy() : new UserTpl();
    }

    @Override
    protected boolean rebuildOnShow() { return false; }

    @Override
    protected String title() { return editId != null ? "Свой шаблон · правка" : "Свой шаблон"; }

    @Override
    protected String subtitle() { return "собирается как встроенные и сам подстраивается под Grid, Wide и Hero"; }

    static final int[] PALETTE = {0xFF10968C, 0xFFE60012, 0xFFC0392B, 0xFF1F63C4, 0xFF0F3E96, 0xFF5FB52A, 0xFF5A3C96, 0xFFE8641E,
            0xFFFFD250, 0xFFCDA037, 0xFF111111, 0xFF2A2A2E, 0xFF8A8F98, 0xFFF4F5F7, 0xFFFFFFFF};

    @Override
    protected View build() {
        LinearLayout root = Ui.col(a);
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(Ui.wide() ? Ui.HORIZONTAL : Ui.VERTICAL);
        // preview
        LinearLayout pv = Ui.col(a);
        pv.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(10), Ui.dp(10));
        pv.addView(Ui.text(a, "Живой предпросмотр сразу на всех форматах", 13, Ui.SUB, false));
        LinearLayout pr = Ui.row(a);
        pvGrid = new ImageView(a);
        pvGrid.setAdjustViewBounds(true);
        pr.addView(pvGrid, Ui.lp(0, Ui.WRAP, 0.4f));
        LinearLayout pc = Ui.col(a);
        pvWide = new ImageView(a);
        pvWide.setAdjustViewBounds(true);
        pvHero = new ImageView(a);
        pvHero.setAdjustViewBounds(true);
        pc.addView(pvWide, Ui.lp(Ui.MATCH, Ui.WRAP));
        pc.addView(Ui.text(a, "Wide — полоса сама становится корешком", 12, Ui.SUB, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 4, 0, 10));
        pc.addView(pvHero, Ui.lp(Ui.MATCH, Ui.WRAP));
        pc.addView(Ui.text(a, "Hero", 12, Ui.SUB, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 4, 0, 0));
        LinearLayout.LayoutParams pcp = Ui.lp(0, Ui.WRAP, 0.6f);
        pcp.leftMargin = Ui.dp(12);
        pr.addView(pc, pcp);
        pv.addView(pr, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        pv.addView(Ui.text(a, "Мои шаблоны — появятся в списке рамок рядом со встроенными", 13, Ui.SUB, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 14, 0, 6));
        pv.addView(mineStrip());
        ScrollView pvs = new ScrollView(a);
        pvs.addView(pv);
        // controls
        ScrollView cs = new ScrollView(a);
        ctl = Ui.col(a);
        ctl.setPadding(Ui.dp(10), Ui.dp(4), Ui.dp(16), Ui.dp(20));
        cs.addView(ctl);
        if (Ui.wide()) {
            body.addView(pvs, Ui.lp(0, Ui.MATCH, 0.46f));
            body.addView(cs, Ui.lp(0, Ui.MATCH, 0.54f));
        } else {
            body.addView(pvs, Ui.lp(Ui.MATCH, 0, 0.42f));
            body.addView(cs, Ui.lp(Ui.MATCH, 0, 0.58f));
        }
        root.addView(body, Ui.lp(Ui.MATCH, 0, 1));
        // buttons
        LinearLayout br = Ui.row(a);
        br.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(16), Ui.dp(14));
        br.setGravity(Ui.G_CENTER_V);
        if (editId != null) {
            TextView dup = Ui.small(a, "Дублировать", false), del = Ui.small(a, "Удалить", false);
            dup.setOnClickListener(v -> duplicate());
            del.setOnClickListener(v -> a.choose("Удалить шаблон?", "«" + t.name + "» пропадёт из списка рамок. Обложки с ним останутся без этой рамки.", "Удалить", this::remove, "Отмена", () -> {}));
            br.addView(dup);
            Ui.addGapped(br, del, 8);
        }
        TextView save = Ui.button(a, "Сохранить шаблон", Ui.OK);
        save.setOnClickListener(v -> save());
        LinearLayout.LayoutParams sp = Ui.lp(0, Ui.WRAP, 1);
        sp.leftMargin = Ui.dp(editId != null ? 12 : 0);
        br.addView(save, sp);
        root.addView(br);
        Net.WORK.execute(() -> {
            Proj.Item gi = a.proj.item(Fmt.GRID), wi = a.proj.item(Fmt.WIDE), hi = a.proj.item(Fmt.HERO);
            Bitmap g = gi != null && gi.src != null ? Img.resize(gi.src, 300, 450) : Sample.scene(300, 450, 0);
            Bitmap w = wi != null && wi.src != null ? Img.resize(wi.src, 460, 215) : Sample.scene(460, 215, 1);
            Bitmap h = hi != null && hi.src != null ? Img.resize(hi.src, 480, 155) : Sample.scene(480, 155, 2);
            Net.UI.post(() -> { sampleG = g; sampleW = w; sampleH = h; preview(); });
        });
        controls();
        return root;
    }

    View mineStrip() {
        LinearLayout r = Ui.row(a);
        for (final UserTpl m : UserTpl.all(a.getFilesDir())) {
            EditScr.FrameTile ft = new EditScr.FrameTile(a, Fmt.GRID, "tpl:" + m.id, m.name);
            ft.on = m.id.equals(t.id);
            ft.setOnClickListener(v -> a.replace(new TplBuilderScr(a, fmt, m.id)));
            r.addView(ft, Ui.lpm(Ui.dp(84), Ui.dp(140), 0, 0, 8, 0));
        }
        TextView plus = Ui.text(a, "＋", 30, Ui.ACC, true);
        plus.setGravity(Ui.G_CENTER);
        plus.setBackground(Ui.round(Ui.CARD, 10, Ui.STROKE, 1));
        plus.setOnClickListener(v -> a.replace(new TplBuilderScr(a, fmt, null)));
        r.addView(plus, Ui.lp(Ui.dp(84), Ui.dp(120)));
        return Ui.strip(a, r);
    }

    // ------------------------------------------------------------------ controls

    void label(String s) { ctl.addView(Ui.text(a, s, 14, Ui.SUB, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 14, 0, 6)); }

    TextView chip(LinearLayout r, String s, boolean on, Runnable click) {
        TextView c = Ui.chip(a, s, on);
        c.setOnClickListener(v -> click.run());
        Ui.addGapped(r, c, r.getChildCount() == 0 ? 0 : 6);
        return c;
    }

    void controls() {
        ctl.removeAllViews();
        // 1. base
        label("Основа");
        LinearLayout b1 = Ui.row(a);
        chip(b1, "С нуля", false, () -> { String keepId = t.id; t = new UserTpl(); t.id = keepId; changed(); });
        chip(b1, "На основе встроенного", showBuiltIn, () -> { showBuiltIn = !showBuiltIn; controls(); });
        chip(b1, "Из своей картинки", false, this::fromPicture);
        ctl.addView(Ui.strip(a, b1));
        if (showBuiltIn) {
            LinearLayout r = Ui.row(a);
            for (final Frames.Style s : Frames.ALL) {
                EditScr.FrameTile ft = new EditScr.FrameTile(a, Fmt.GRID, s.id, s.name);
                ft.setOnClickListener(v -> { fromBuiltIn(s); showBuiltIn = false; changed(); });
                r.addView(ft, Ui.lpm(Ui.dp(78), Ui.dp(132), 0, 0, 6, 0));
            }
            ctl.addView(Ui.strip(a, r), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
            ctl.addView(Ui.text(a, "Нажмите на шаблон — его цвета, надпись и значок станут основой, дальше меняйте что угодно.", 12, Ui.SUB, false));
        }
        // 2. type
        label("Тип");
        List<View> types = new ArrayList<>();
        for (int i = 0; i < UserTpl.TYPES.length; i++) {
            final String ty = UserTpl.TYPES[i];
            TextView c = Ui.chip(a, UserTpl.TYPE_NAMES[i], ty.equals(t.type));
            c.setOnClickListener(v -> { t.type = ty; changed(); });
            types.add(c);
        }
        ctl.addView(Ui.flow(a, types.toArray(new View[0]), Ui.wide() ? 4 : 3));
        // 3. colours
        label("Цвета");
        colorRow("Плашка", 0, t.band);
        colorRow("Надпись", 1, t.text);
        colorRow("Кант", 2, t.edge);
        if (colorTarget >= 0) customColor();
        LinearLayout fx = Ui.row(a);
        chip(fx, "Градиент", t.grad, () -> { t.grad = !t.grad; changed(); });
        chip(fx, "Кант", t.kant, () -> { t.kant = !t.kant; changed(); });
        ctl.addView(fx, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 8, 0, 0));
        // 4. thickness
        LinearLayout th = Ui.row(a);
        th.addView(Ui.text(a, "Толщина", 14, Ui.SUB, false), Ui.lp(0, Ui.WRAP, 1));
        final TextView tv = Ui.text(a, Math.round(t.thick * 100) + "%", 13, Ui.SUB, false);
        th.addView(tv);
        ctl.addView(th, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 14, 0, 0));
        SeekBar sb = new SeekBar(a);
        sb.setMax(100);
        sb.setProgress(Math.round(t.thick * 100));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) { if (!u) return; t.thick = p / 100f; tv.setText(p + "%"); preview(); }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        ctl.addView(sb, Ui.lp(Ui.MATCH, Ui.WRAP));
        // 5. text
        label("Надпись");
        final EditText lab = Ui.input(a, "Текст на плашке (можно пусто)", false);
        lab.setText(t.label);
        lab.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(Editable e) { t.label = e.toString(); preview(); }
        });
        ctl.addView(lab, Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout ft = Ui.row(a);
        chip(ft, "Жирный", t.bold, () -> { t.bold = !t.bold; changed(); });
        chip(ft, "Курсив", t.italic, () -> { t.italic = !t.italic; changed(); });
        chip(ft, "Узкий", t.narrow, () -> { t.narrow = !t.narrow; changed(); });
        chip(ft, "Слева", !t.center, () -> { t.center = false; changed(); });
        chip(ft, "По центру", t.center, () -> { t.center = true; changed(); });
        ctl.addView(Ui.strip(a, ft), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        // 6. badge
        label("Значок или логотип");
        LinearLayout bg = Ui.row(a);
        chip(bg, t.badge.isEmpty() ? "Свой файл (фон уберётся сам)" : "Заменить значок", false, this::pickBadge);
        if (!t.badge.isEmpty()) chip(bg, "Без значка", false, () -> { t.badge = ""; changed(); });
        chip(bg, "В начале", !t.badgeEnd, () -> { t.badgeEnd = false; changed(); });
        chip(bg, "В конце", t.badgeEnd, () -> { t.badgeEnd = true; changed(); });
        ctl.addView(Ui.strip(a, bg));
        // 7. name and section
        label("Название и раздел");
        final EditText nm = Ui.input(a, "Название шаблона", false);
        nm.setText(t.name);
        nm.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(Editable e) { t.name = e.toString().trim().isEmpty() ? "Мой шаблон" : e.toString().trim(); }
        });
        ctl.addView(nm, Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout cr = Ui.row(a);
        for (String c : Frames.CATS) {
            if (c.equals("Все")) continue;
            final String cc = c;
            chip(cr, c, c.equals(t.cat), () -> { t.cat = cc; controls(); });
        }
        ctl.addView(Ui.strip(a, cr), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
    }

    void colorRow(String name, final int target, int cur) {
        LinearLayout r = Ui.row(a);
        r.setGravity(Ui.G_CENTER_V);
        TextView n = Ui.text(a, name, 13, Ui.SUB, false);
        r.addView(n, Ui.lp(Ui.dp(72), Ui.WRAP));
        for (final int col : PALETTE) {
            View s = new View(a);
            s.setBackground(Ui.round(col, 16, col == cur ? Ui.ACC : Ui.STROKE, col == cur ? 3 : 1));
            s.setOnClickListener(v -> { setColor(target, col); changed(); });
            LinearLayout.LayoutParams p = Ui.lp(Ui.dp(30), Ui.dp(30));
            p.rightMargin = Ui.dp(6);
            r.addView(s, p);
        }
        TextView own = Ui.chip(a, "Свой", colorTarget == target);
        own.setOnClickListener(v -> { colorTarget = colorTarget == target ? -1 : target; controls(); });
        r.addView(own);
        ctl.addView(Ui.strip(a, r), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 4, 0, 0));
    }

    void setColor(int target, int col) { if (target == 0) t.band = col; else if (target == 1) t.text = col; else t.edge = col; }

    int getColor(int target) { return target == 0 ? t.band : target == 1 ? t.text : t.edge; }

    /** hue / saturation / brightness sliders for any colour */
    void customColor() {
        final float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(getColor(colorTarget), hsv);
        final View sw = new View(a);
        sw.setBackground(Ui.round(getColor(colorTarget), 10, Ui.STROKE, 1));
        ctl.addView(sw, Ui.lpm(Ui.MATCH, Ui.dp(26), 0, 8, 0, 4));
        String[] names = {"Оттенок", "Насыщенность", "Яркость"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            ctl.addView(Ui.text(a, names[i], 12, Ui.SUB, false));
            SeekBar s = new SeekBar(a);
            s.setMax(1000);
            s.setProgress(Math.round(k == 0 ? hsv[0] / 360f * 1000 : hsv[k] * 1000));
            s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar b, int p, boolean u) {
                    if (!u) return;
                    if (k == 0) hsv[0] = p / 1000f * 360f; else hsv[k] = p / 1000f;
                    int c = android.graphics.Color.HSVToColor(hsv);
                    setColor(colorTarget, c);
                    sw.setBackground(Ui.round(c, 10, Ui.STROKE, 1));
                    preview();
                }
                public void onStartTrackingTouch(SeekBar b) {}
                public void onStopTrackingTouch(SeekBar b) {}
            });
            ctl.addView(s, Ui.lp(Ui.MATCH, Ui.WRAP));
        }
    }

    void changed() { controls(); preview(); }

    // ------------------------------------------------------------------ preview

    int gen;

    void preview() {
        if (sampleG == null) return;
        final int my = ++gen;
        final UserTpl snap = t.copy();
        final Bitmap bd = badgeTmp;
        Net.WORK.execute(() -> {
            if (my != gen) return;
            Bitmap g = over(sampleG, snap, Fmt.GRID, bd), w = over(sampleW, snap, Fmt.WIDE, bd), h = over(sampleH, snap, Fmt.HERO, bd);
            Net.UI.post(() -> {
                if (my != gen) return;
                pvGrid.setImageBitmap(g);
                pvWide.setImageBitmap(w);
                pvHero.setImageBitmap(h);
            });
        });
    }

    /** the template drawn at the real format size, shown over a smaller sample picture */
    Bitmap over(Bitmap sample, UserTpl tp, Fmt f, Bitmap bd) {
        Bitmap b = sample.copy(Bitmap.Config.ARGB_8888, true);
        Canvas c = new Canvas(b);
        float k = b.getWidth() / (float) f.w;
        c.save();
        c.scale(k, k);
        tp.draw(c, f.w, f.h, bd != null ? bd : tp.badgeBmp(a.getFilesDir()));
        c.restore();
        return b;
    }

    // ------------------------------------------------------------------ actions

    /** a badge picked but not saved yet (saved with the template) */
    Bitmap badgeTmp;

    void pickBadge() {
        a.pickImage(d -> Net.WORK.execute(() -> {
            Bitmap b = Img.decode(d, 900);
            if (b == null) { a.toast("Не удалось открыть картинку"); return; }
            Bitmap m = b.copy(Bitmap.Config.ARGB_8888, true);
            if (!Img.hasAlpha(m)) m = ConvertScr.removeBackground(m);
            final Bitmap fm = Img.trim(m);
            Net.UI.post(() -> { badgeTmp = fm; t.badge = "new"; changed(); });
        }));
    }

    void fromBuiltIn(Frames.Style s) {
        String keepId = t.id;
        UserTpl n = new UserTpl();
        n.id = keepId;
        n.name = s.name + " · мой";
        n.cat = s.cat;
        n.band = s.band != 0 ? s.band : 0xFF2A2A2E;
        n.text = s.text != 0 ? s.text : 0xFFFFFFFF;
        n.label = s.label == null ? "" : s.label;
        n.italic = s.italic;
        n.kant = s.accent != 0;
        if (s.accent != 0) n.edge = s.accent;
        switch (s.layout) {
            case Frames.BOTTOM: n.type = "bottom"; break;
            case Frames.SPINE: case Frames.IMG_SIDE: n.type = "spine"; break;
            case Frames.BORDER: case Frames.IMG_FRAME: n.type = "frame"; break;
            case Frames.CORNER: case Frames.IMG_CORNER: n.type = "corner"; break;
            case Frames.CASE: n.type = "frametop"; break;
            case Frames.IMG_SLIM: n.type = "plate"; break;
            default: n.type = "top";
        }
        t = n;
        badgeTmp = null;
        // box-art templates bring their platform icon as the badge
        if (s.isArt()) {
            Bitmap ic = Frames.art(s.img + "_i");
            if (ic != null) { badgeTmp = ic; t.badge = "new"; if (t.label.isEmpty()) t.label = ""; }
        } else {
            Bitmap own = Frames.loadBadge(a.getFilesDir(), s.id);
            if (own != null) { badgeTmp = own; t.badge = "new"; }
        }
    }

    void fromPicture() {
        a.pickImage(d -> Net.WORK.execute(() -> {
            Bitmap b = Img.decode(d, 2400);
            if (b == null) { a.toast("Не удалось открыть картинку"); return; }
            Net.UI.post(() -> a.push(new BgEraseScr(a, fmt, b)));
        }));
    }

    void save() {
        try {
            if (t.id.isEmpty()) t.id = Long.toString(System.currentTimeMillis(), 36);
            if ("new".equals(t.badge)) {
                if (badgeTmp != null) {
                    String fn = t.id + "_" + Long.toString(System.currentTimeMillis(), 36) + ".png";
                    FileOutputStream o = new FileOutputStream(new File(UserTpl.dir(a.getFilesDir()), fn));
                    badgeTmp.compress(Bitmap.CompressFormat.PNG, 100, o);
                    o.close();
                    t.badge = fn;
                } else t.badge = "";
            }
            UserTpl.save(a.getFilesDir(), t);
        } catch (Exception e) { a.toast("Не удалось сохранить шаблон"); return; }
        a.toast("Шаблон «" + t.name + "» сохранён — он в списке рамок");
        // put it on the cover being edited
        Proj.Item it = a.proj.item(fmt);
        if (it != null && it.src != null) {
            it.frameId = "tpl:" + t.id;
            it.frameBand = 0; it.frameText = 0; it.frameLabel = null; it.raw = null;
            a.saveProject();
        }
        if (a.editor != null) a.editor.cached = null;
        a.pop();
    }

    void duplicate() {
        UserTpl c = t.copy();
        c.id = "";
        c.name = t.name + " · копия";
        if (!c.badge.isEmpty() && !"new".equals(c.badge)) {
            try {
                File src = new File(UserTpl.dir(a.getFilesDir()), c.badge);
                String fn = Long.toString(System.currentTimeMillis(), 36) + "_copy.png";
                FileOutputStream o = new FileOutputStream(new File(UserTpl.dir(a.getFilesDir()), fn));
                o.write(Img.readAll(new java.io.FileInputStream(src)));
                o.close();
                c.badge = fn;
            } catch (Exception ignored) { c.badge = ""; }
        }
        try { UserTpl.save(a.getFilesDir(), c); } catch (Exception e) { a.toast("Не удалось скопировать"); return; }
        a.toast("Копия сохранена");
        a.replace(new TplBuilderScr(a, fmt, c.id));
    }

    void remove() {
        try { UserTpl.delete(a.getFilesDir(), t.id); } catch (Exception e) { a.toast("Не удалось удалить"); return; }
        a.toast("Шаблон удалён");
        if (a.editor != null) a.editor.cached = null;
        a.pop();
    }
}
