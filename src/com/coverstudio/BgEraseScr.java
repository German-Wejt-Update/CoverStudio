package com.coverstudio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Свой шаблон → Удалить фон. The user's own picture becomes a frame / plate: ready shapes shown as pictures (pink =
 * becomes transparent, the photo shows there) or a manual fill like a paint bucket (remove, recolour, bring back,
 * eyedropper, colour tolerance, edge smoothing, undo / redo, zoom). «Сделать шаблон» saves it for the chosen
 * formats; the same shape and fills are replayed on the picture fitted to each format.
 */
public class BgEraseScr extends Scr {
    static final Fmt[] FMTS = {Fmt.GRID, Fmt.WIDE, Fmt.SQUARE, Fmt.HERO, Fmt.ICON};

    final Bitmap src;
    Fmt cur;
    int tab;                                   // 0 ready shapes, 1 manual fill
    String shape;
    final List<BgOps.Op> ops = new ArrayList<>(), redo = new ArrayList<>();
    int tool = BgOps.REMOVE, tol = 28, smooth = 1, show = BgOps.SHOW_PINK, fillColor = 0xFF10968C;
    boolean pipette, global;
    final Set<String> saveFor = new HashSet<>();
    final Map<String, int[]> orig = new HashMap<>(), small = new HashMap<>();
    final Map<String, int[]> smallSize = new HashMap<>();

    EraseView canvas;
    TextView tab0, tab1;
    LinearLayout side, adapt;
    TextView status;

    public BgEraseScr(App a, Fmt fmt, Bitmap src) {
        super(a);
        this.src = src;
        cur = fmt == null || fmt.isLogo() ? Fmt.GRID : fmt;
        saveFor.add(cur.id);
        shape = Img.hasAlpha(src) ? "keep" : "color_both";
    }

    @Override
    protected boolean rebuildOnShow() { return false; }

    @Override
    protected String title() { return "Удалить фон"; }

    @Override
    protected String subtitle() { return "розовым — что станет прозрачным (там будет видно фото)"; }

    @Override
    protected View build() {
        LinearLayout root = Ui.col(a);
        // tabs + format
        LinearLayout top = Ui.row(a);
        top.setPadding(Ui.dp(16), Ui.dp(2), Ui.dp(16), Ui.dp(6));
        top.setGravity(Ui.G_CENTER_V);
        final TextView t0 = Ui.chip(a, "Готовые формы", tab == 0), t1 = Ui.chip(a, "Вручную — заливка", tab == 1);
        tab0 = t0;
        tab1 = t1;
        t0.setOnClickListener(v -> { tab = 0; Ui.setChip(t0, true); Ui.setChip(t1, false); sidePanel(); });
        t1.setOnClickListener(v -> { tab = 1; Ui.setChip(t0, false); Ui.setChip(t1, true); sidePanel(); });
        top.addView(t0);
        Ui.addGapped(top, t1, 8);
        Ui.addGapped(top, Ui.text(a, "Формат:", 14, Ui.SUB, false), 22);
        final List<TextView> fc = new ArrayList<>();
        for (final Fmt f : FMTS) {
            TextView c = Ui.chip(a, f.name, f == cur);
            c.setOnClickListener(v -> {
                cur = f;
                saveFor.add(f.id);
                for (int i = 0; i < FMTS.length; i++) Ui.setChip(fc.get(i), FMTS[i] == cur);
                canvas.fit = true;
                recompute();
                sidePanel();
            });
            fc.add(c);
            Ui.addGapped(top, c, 6);
        }
        root.addView(Ui.strip(a, top));
        // canvas + side panel
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(Ui.wide() ? Ui.HORIZONTAL : Ui.VERTICAL);
        LinearLayout left = Ui.col(a);
        left.setPadding(Ui.dp(16), 0, Ui.dp(8), 0);
        LinearLayout zr = Ui.row(a);
        zr.setGravity(Ui.G_CENTER_V);
        TextView zi = Ui.small(a, "＋", false), zo = Ui.small(a, "−", false), zf = Ui.small(a, "⤢ целиком", false);
        zi.setOnClickListener(v -> canvas.zoomBy(1.4f));
        zo.setOnClickListener(v -> canvas.zoomBy(1 / 1.4f));
        zf.setOnClickListener(v -> { canvas.fit = true; canvas.invalidate(); });
        zr.addView(zi);
        Ui.addGapped(zr, zo, 6);
        Ui.addGapped(zr, zf, 6);
        status = Ui.text(a, "", 12, Ui.SUB, false);
        LinearLayout.LayoutParams stp = Ui.lp(0, Ui.WRAP, 1);
        stp.leftMargin = Ui.dp(12);
        zr.addView(status, stp);
        left.addView(zr);
        canvas = new EraseView(a);
        canvas.tap = this::tapAt;
        left.addView(canvas, Ui.lpm(Ui.MATCH, 0, 0, 6, 0, 0));
        ((LinearLayout.LayoutParams) canvas.getLayoutParams()).weight = 1;
        ScrollView ss = new ScrollView(a);
        side = Ui.col(a);
        side.setPadding(Ui.dp(8), 0, Ui.dp(16), Ui.dp(12));
        ss.addView(side);
        if (Ui.wide()) {
            body.addView(left, Ui.lp(0, Ui.MATCH, 0.42f));
            body.addView(ss, Ui.lp(0, Ui.MATCH, 0.58f));
        } else {
            body.addView(left, Ui.lp(Ui.MATCH, 0, 0.5f));
            body.addView(ss, Ui.lp(Ui.MATCH, 0, 0.5f));
        }
        root.addView(body, Ui.lp(Ui.MATCH, 0, 1));
        // other formats + the button
        LinearLayout bottom = Ui.row(a);
        bottom.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(16), Ui.dp(12));
        bottom.setGravity(Ui.G_CENTER_V);
        adapt = Ui.row(a);
        bottom.addView(Ui.strip(a, adapt), Ui.lp(0, Ui.WRAP, 1));
        TextView make = Ui.button(a, "Сделать шаблон", Ui.OK);
        make.setOnClickListener(v -> make());
        bottom.addView(make, Ui.lpm(Ui.dp(Ui.wide() ? 300 : 200), Ui.WRAP, 12, 0, 0, 0));
        root.addView(bottom);
        sidePanel();
        recompute();
        return root;
    }

    // ------------------------------------------------------------------ pixels

    /** the picture fitted to a format without stretching (cut to fit), as pixels */
    synchronized int[] origFor(Fmt f) {
        int[] p = orig.get(f.id);
        if (p != null) return p;
        Bitmap b = Img.convert(src, f.w, f.h, Img.MODE_CROP, new Img.Crop(), 0, null);
        p = new int[f.w * f.h];
        b.getPixels(p, 0, f.w, 0, 0, f.w, f.h);
        orig.put(f.id, p);
        return p;
    }

    /** a small copy for the tiles */
    synchronized int[] smallFor(Fmt f) {
        int[] p = small.get(f.id);
        if (p != null) return p;
        int sw = f.aspect() < 1.2f ? 120 : 200, sh = Math.max(8, Math.round(sw / f.aspect()));
        Bitmap b = Img.convert(src, sw, sh, Img.MODE_CROP, new Img.Crop(), 0, null);
        p = new int[sw * sh];
        b.getPixels(p, 0, sw, 0, 0, sw, sh);
        small.put(f.id, p);
        smallSize.put(f.id, new int[]{sw, sh});
        return p;
    }

    static Bitmap bmp(int[] px, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.setPixels(px, 0, w, 0, 0, w, h);
        return b;
    }

    int[] photoFor(Fmt f) {
        Proj.Item it = a.proj.item(f);
        Bitmap ph = it != null && it.src != null ? it.src : Sample.scene(f.w, f.h, f.aspect() < 1 ? 0 : 1);
        if (ph.getWidth() != f.w || ph.getHeight() != f.h) ph = Img.resize(ph, f.w, f.h);
        int[] p = new int[f.w * f.h];
        ph.getPixels(p, 0, f.w, 0, 0, f.w, f.h);
        return p;
    }

    int gen;

    /** redraws the big picture and the other-format previews */
    void recompute() {
        final int my = ++gen;
        final Fmt f = cur;
        final String sh = shape;
        final List<BgOps.Op> o = new ArrayList<>(ops);
        final int sm = smooth, mode = show;
        status.setText(L.t("Считаю…"));
        Net.WORK.execute(() -> {
            if (my != gen) return;
            int[] out = BgOps.apply(origFor(f), f.w, f.h, sh, o, sm);
            final Bitmap d = bmp(BgOps.display(out, f.w, f.h, mode, mode == BgOps.SHOW_PHOTO ? photoFor(f) : null), f.w, f.h);
            final List<Object[]> others = new ArrayList<>();
            for (Fmt g : FMTS) {
                if (g == f) continue;
                int[] sp = smallFor(g);
                int[] sz = smallSize.get(g.id);
                int[] so = BgOps.apply(sp, sz[0], sz[1], sh, o, 0);
                others.add(new Object[]{g, bmp(BgOps.display(so, sz[0], sz[1], BgOps.SHOW_PINK, null), sz[0], sz[1])});
            }
            Net.UI.post(() -> {
                if (my != gen) return;
                canvas.setPicture(d);
                status.setText(L.t(f.name + " " + f.w + "×" + f.h + " · фото подогнано без растяжения"));
                drawAdapt(others);
            });
        });
    }

    void drawAdapt(List<Object[]> others) {
        adapt.removeAllViews();
        adapt.addView(Ui.text(a, "Сохранить и для:", 13, Ui.SUB, false));
        for (Object[] o : others) {
            final Fmt g = (Fmt) o[0];
            LinearLayout c = Ui.col(a);
            c.setGravity(Ui.G_CENTER_H);
            ImageView iv = new ImageView(a);
            iv.setImageBitmap((Bitmap) o[1]);
            iv.setAdjustViewBounds(true);
            c.addView(iv, Ui.lp(Ui.WRAP, Ui.dp(56)));
            CheckBox cb = new CheckBox(a);
            cb.setText(L.t(g.name));
            cb.setTextColor(Ui.TXT);
            cb.setChecked(saveFor.contains(g.id));
            cb.setOnCheckedChangeListener((b, v) -> { if (v) saveFor.add(g.id); else saveFor.remove(g.id); });
            c.addView(cb);
            Ui.addGapped(adapt, c, 12);
        }
    }

    // ------------------------------------------------------------------ side panel

    void sidePanel() {
        side.removeAllViews();
        if (tab == 0) shapesPanel(); else manualPanel();
    }

    void shapesPanel() {
        String[] groups = {"По цвету картинки", "Окно для фото — по форме", "Оставить только часть картинки"};
        for (int g = 0; g < 3; g++) {
            side.addView(Ui.text(a, groups[g], 16, Ui.TXT, true), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, g == 0 ? 4 : 14, 0, 6));
            List<View> tiles = new ArrayList<>();
            for (int k = 0; k < BgOps.SHAPES.length; k++) if (BgOps.GROUP[k] == g) tiles.add(shapeTile(k));
            side.addView(Ui.flow(a, tiles.toArray(new View[0]), Ui.wide() ? 5 : 3));
        }
        side.addView(Ui.text(a, "Форма — только основа: дальше любой кусок можно убрать или вернуть на вкладке «Вручную — заливка».", 12, Ui.SUB, false), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
    }

    View shapeTile(final int k) {
        final String id = BgOps.SHAPES[k];
        LinearLayout c = Ui.col(a);
        c.setGravity(Ui.G_CENTER_H);
        c.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(6));
        boolean on = id.equals(shape);
        c.setBackground(Ui.round(on ? 0xFF162035 : 0xFF171E2B, 12, on ? Ui.ACC : Ui.STROKE, on ? 2 : 1));
        final ImageView iv = new ImageView(a);
        iv.setAdjustViewBounds(true);
        c.addView(iv, Ui.lp(Ui.dp(cur.aspect() < 1.2f ? 92 : 150), Ui.WRAP));
        TextView n = Ui.text(a, BgOps.SHAPE_NAMES[k], 12, on ? Ui.TXT : Ui.SUB, false);
        n.setGravity(Ui.G_CENTER);
        c.addView(n, Ui.lp(Ui.dp(cur.aspect() < 1.2f ? 100 : 150), Ui.WRAP));
        c.setOnClickListener(v -> { shape = id; sidePanel(); recompute(); });
        final Fmt f = cur;
        Net.WORK.execute(() -> {
            int[] sp = smallFor(f);
            int[] sz = smallSize.get(f.id);
            final Bitmap b = bmp(BgOps.display(BgOps.apply(sp, sz[0], sz[1], id, null, 0), sz[0], sz[1], BgOps.SHOW_PINK, null), sz[0], sz[1]);
            Net.UI.post(() -> iv.setImageBitmap(b));
        });
        return c;
    }

    TextView chipIn(LinearLayout r, String s, boolean on, Runnable click) {
        TextView c = Ui.chip(a, s, on);
        c.setOnClickListener(v -> click.run());
        Ui.addGapped(r, c, r.getChildCount() == 0 ? 0 : 6);
        return c;
    }

    void manualPanel() {
        side.addView(Ui.text(a, "Инструмент", 16, Ui.TXT, true), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 4, 0, 6));
        String[][] tools = {{"🪣", "Убрать заливкой", "станет прозрачным"}, {"🎨", "Залить цветом", "перекрасить область"},
                {"↩", "Вернуть заливкой", "вернуть как было"}, {"💧", "Пипетка", "взять цвет"}};
        List<View> tv = new ArrayList<>();
        for (int i = 0; i < tools.length; i++) {
            final int k = i;
            boolean on = k == 3 ? pipette : !pipette && tool == k;
            LinearLayout c = Ui.col(a);
            c.setGravity(Ui.G_CENTER_H);
            c.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(8), Ui.dp(8));
            c.setBackground(Ui.round(on ? 0xFF162035 : 0xFF171E2B, 12, on ? Ui.ACC : Ui.STROKE, on ? 2 : 1));
            c.addView(Ui.plain(a, tools[i][0], 24, Ui.TXT, false));
            c.addView(Ui.text(a, tools[i][1], 13, Ui.TXT, true));
            c.addView(Ui.text(a, tools[i][2], 11, Ui.SUB, false));
            c.setOnClickListener(v -> { if (k == 3) pipette = true; else { pipette = false; tool = k; } sidePanel(); });
            tv.add(c);
        }
        side.addView(Ui.flow(a, tv.toArray(new View[0]), 4));
        // colour for «Залить цветом»
        LinearLayout cr = Ui.row(a);
        cr.setGravity(Ui.G_CENTER_V);
        cr.addView(Ui.text(a, "Цвет заливки:", 13, Ui.SUB, false));
        for (final int col : TplBuilderScr.PALETTE) {
            View s = new View(a);
            s.setBackground(Ui.round(col, 15, col == fillColor ? Ui.ACC : Ui.STROKE, col == fillColor ? 3 : 1));
            s.setOnClickListener(v -> { fillColor = col; pipette = false; tool = BgOps.RECOLOR; sidePanel(); });
            LinearLayout.LayoutParams p = Ui.lp(Ui.dp(28), Ui.dp(28));
            p.leftMargin = Ui.dp(6);
            cr.addView(s, p);
        }
        side.addView(Ui.strip(a, cr), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        // tolerance
        side.addView(Ui.text(a, "Допуск цвета — сколько похожих оттенков захватить", 16, Ui.TXT, true), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 14, 0, 4));
        seek("Мало … много", 100, tol, v -> tol = v, v -> String.valueOf(v));
        seek("Сгладить край", 4, smooth, v -> { smooth = v; recompute(); }, v -> v + " px");
        LinearLayout gr = Ui.row(a);
        chipIn(gr, "Только связанная область", !global, () -> { global = false; sidePanel(); });
        chipIn(gr, "Этот цвет по всей картинке", global, () -> { global = true; sidePanel(); });
        side.addView(Ui.strip(a, gr), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        // how it works + history + display
        side.addView(Ui.text(a, "Как это работает", 16, Ui.TXT, true), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 14, 0, 4));
        side.addView(Ui.text(a, "1. Нажмите на картинку — область под пальцем и всё похожее по цвету рядом зальётся.\n2. Захватило лишнее — «Отменить» и уменьшите допуск. Не хватило — увеличьте.\n3. Мелкие места — приблизьте двумя пальцами или кнопкой ＋, двигайте одним пальцем.", 13, Ui.SUB, false));
        LinearLayout hr = Ui.row(a);
        chipIn(hr, "↶ Отменить", false, () -> { if (!ops.isEmpty()) { redo.add(ops.remove(ops.size() - 1)); recompute(); } });
        chipIn(hr, "↷ Повторить", false, () -> { if (!redo.isEmpty()) { ops.add(redo.remove(redo.size() - 1)); recompute(); } });
        chipIn(hr, "⟲ Сбросить всё", false, () -> { ops.clear(); redo.clear(); recompute(); });
        side.addView(Ui.strip(a, hr), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        LinearLayout sr = Ui.row(a);
        sr.setGravity(Ui.G_CENTER_V);
        sr.addView(Ui.text(a, "Показать прозрачное:", 13, Ui.SUB, false));
        chipIn(sr, "розовым", show == BgOps.SHOW_PINK, () -> { show = BgOps.SHOW_PINK; sidePanel(); recompute(); });
        chipIn(sr, "клетками", show == BgOps.SHOW_CHECKER, () -> { show = BgOps.SHOW_CHECKER; sidePanel(); recompute(); });
        chipIn(sr, "на фото", show == BgOps.SHOW_PHOTO, () -> { show = BgOps.SHOW_PHOTO; sidePanel(); recompute(); });
        side.addView(Ui.strip(a, sr), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
    }

    interface IntSet { void set(int v); }

    interface IntFmt { String f(int v); }

    void seek(String name, int max, int val, final IntSet s, final IntFmt fm) {
        LinearLayout r = Ui.row(a);
        r.addView(Ui.text(a, name, 13, Ui.SUB, false), Ui.lp(0, Ui.WRAP, 1));
        final TextView v = Ui.text(a, fm.f(val), 13, Ui.TXT, true);
        r.addView(v);
        side.addView(r, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
        SeekBar sb = new SeekBar(a);
        sb.setMax(max);
        sb.setProgress(val);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int p, boolean u) { if (u) v.setText(fm.f(p)); }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) { s.set(b.getProgress()); }
        });
        side.addView(sb, Ui.lp(Ui.MATCH, Ui.WRAP));
    }

    /** a tap on the picture (fractions of its size) */
    void tapAt(float x, float y) {
        if (tab == 0) {          // a tap on the picture always fills: switch to the manual tab
            tab = 1;
            Ui.setChip(tab0, false);
            Ui.setChip(tab1, true);
            sidePanel();
        }
        if (pipette) {
            int[] p = origFor(cur);
            int px = Math.max(0, Math.min(cur.w - 1, Math.round(x * (cur.w - 1)))), py = Math.max(0, Math.min(cur.h - 1, Math.round(y * (cur.h - 1))));
            fillColor = 0xFF000000 | (p[py * cur.w + px] & 0xFFFFFF);
            pipette = false;
            tool = BgOps.RECOLOR;
            a.toast("Цвет взят — нажмите, что залить им");
            sidePanel();
            return;
        }
        ops.add(new BgOps.Op(tool, x, y, tol, global, fillColor));
        redo.clear();
        recompute();
    }

    // ------------------------------------------------------------------ result

    void make() {
        final String sh = shape;
        final List<BgOps.Op> o = new ArrayList<>(ops);
        final int sm = smooth;
        final List<Fmt> fs = new ArrayList<>();
        for (Fmt f : FMTS) if (saveFor.contains(f.id) || f == cur) fs.add(f);
        status.setText(L.t("Сохраняю шаблон…"));
        Net.WORK.execute(() -> {
            String mine = null;
            int n = 0;
            long ts = System.currentTimeMillis();
            for (Fmt f : fs) {
                try {
                    int[] out = BgOps.apply(origFor(f), f.w, f.h, sh, o, sm);
                    Bitmap b = bmp(out, f.w, f.h);
                    String name = f.id + "_" + ts + ".png";
                    FileOutputStream fo = new FileOutputStream(new File(Proj.userFrameDir(a), name));
                    b.compress(Bitmap.CompressFormat.PNG, 100, fo);
                    fo.close();
                    if (f == cur) mine = name;
                    n++;
                } catch (Exception ignored) {}
            }
            final String fm = mine;
            final int fn = n;
            Net.UI.post(() -> {
                if (fn == 0) { a.toast("Не удалось сохранить шаблон"); return; }
                Proj.Item it = a.proj.item(cur);
                if (fm != null && it != null && it.src != null) {
                    it.frameId = "user:" + fm;
                    it.frameBand = 0; it.frameText = 0; it.frameLabel = null; it.raw = null;
                    a.saveProject();
                }
                if (a.editor != null) a.editor.cached = null;
                a.toast("Шаблон готов для " + fn + " " + (fn == 1 ? "формата" : "форматов") + " — он в «Мои»");
                a.pop();
                if (a.current() instanceof TplBuilderScr) a.pop();
            });
        });
    }

    // ------------------------------------------------------------------ the big picture

    interface Tap { void at(float x, float y); }

    /** shows the picture, zoom with two fingers or buttons, move with one finger when zoomed, tap = fill */
    static class EraseView extends View {
        Bitmap pic;
        Tap tap;
        float zoom = 1, ox, oy, lastX, lastY, downX, downY;
        boolean fit = true, moved;
        final ScaleGestureDetector sg;

        EraseView(Context c) {
            super(c);
            sg = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector d) {
                    zoomAt(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                    moved = true;
                    return true;
                }
            });
        }

        void setPicture(Bitmap b) {
            boolean sizeChanged = pic == null || pic.getWidth() != b.getWidth() || pic.getHeight() != b.getHeight();
            pic = b;
            if (sizeChanged) fit = true;
            invalidate();
        }

        float base() { return pic == null ? 1 : Math.min(getWidth() / (float) pic.getWidth(), getHeight() / (float) pic.getHeight()); }

        void doFit() {
            if (pic == null || getWidth() == 0) return;
            zoom = 1;
            float k = base();
            ox = (getWidth() - pic.getWidth() * k) / 2;
            oy = (getHeight() - pic.getHeight() * k) / 2;
            fit = false;
        }

        void zoomBy(float f) { zoomAt(f, getWidth() / 2f, getHeight() / 2f); }

        void zoomAt(float f, float fx, float fy) {
            if (fit) doFit();
            float nz = Math.max(1f, Math.min(8f, zoom * f));
            float r = nz / zoom;
            ox = fx - (fx - ox) * r;
            oy = fy - (fy - oy) * r;
            zoom = nz;
            if (zoom == 1f) fit = true;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            c.drawColor(0xFF0A0C10);
            if (pic == null) return;
            if (fit) doFit();
            float k = base() * zoom;
            c.drawBitmap(pic, null, new RectF(ox, oy, ox + pic.getWidth() * k, oy + pic.getHeight() * k), new Paint(2));
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            sg.onTouchEvent(e);
            switch (e.getActionMasked()) {
                case 0:      // ACTION_DOWN
                    downX = lastX = e.getX(); downY = lastY = e.getY(); moved = false;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case 2:      // ACTION_MOVE
                    if (e.getPointerCount() == 1 && !sg.isInProgress()) {
                        float dx = e.getX() - lastX, dy = e.getY() - lastY;
                        if (Math.abs(e.getX() - downX) + Math.abs(e.getY() - downY) > 12 * Ui.density) moved = true;
                        if (moved && zoom > 1f) { if (fit) doFit(); ox += dx; oy += dy; invalidate(); }
                    }
                    lastX = e.getX(); lastY = e.getY();
                    return true;
                case 1:      // ACTION_UP
                    if (!moved && pic != null && tap != null) {
                        if (fit) doFit();
                        float k = base() * zoom;
                        float x = (e.getX() - ox) / (pic.getWidth() * k), y = (e.getY() - oy) / (pic.getHeight() * k);
                        if (x >= 0 && x <= 1 && y >= 0 && y <= 1) tap.at(x, y);
                    }
                    return true;
            }
            return true;
        }
    }
}
