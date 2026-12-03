package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;

/** Smart conversion after "Добавить": keeps the picture intact (no stretching), shows the result and warnings. */
public class ConvertScr extends Scr {
    final Fmt fmt;
    final String kind;
    final byte[] data;
    Bitmap src, result;
    float[] focus = {0.5f, 0.5f};
    int mode = Img.MODE_WHOLE;
    int bg;
    int gen = 0;
    boolean removeBg = false;

    LinearLayout body;
    CropView crop;
    ImageView out;
    TextView status, saveBtn;
    LinearLayout checks;
    final TextView[] modeChips = new TextView[3];

    public ConvertScr(App a, Fmt fmt, String kind, byte[] data) {
        super(a);
        this.fmt = fmt;
        this.kind = kind;
        this.data = data;
        if (kind.equals("frame")) mode = Img.MODE_CROP;
    }

    @Override
    protected boolean rebuildOnShow() { return false; }

    @Override
    protected String title() { return kind.equals("logo") ? "Лого" : kind.equals("frame") ? "Своя рамка" : "Подгонка фото"; }

    @Override
    protected String subtitle() { return fmt.name + " " + fmt.size; }

    @Override
    protected View build() {
        LinearLayout outer = Ui.col(a);
        ScrollView[] sv = new ScrollView[1];
        body = page(sv);
        outer.addView(sv[0], Ui.lp(Ui.MATCH, 0, 1));
        status = Ui.text(a, "Открываю картинку…", 15, Ui.SUB, false);
        body.addView(status);
        LinearLayout bottom = Ui.col(a);
        bottom.setPadding(Ui.dp(16), Ui.dp(4), Ui.dp(16), Ui.dp(14));
        saveBtn = Ui.button(a, kind.equals("logo") ? "Сохранить лого" : kind.equals("frame") ? "Сохранить рамку" : "Сохранить в " + fmt.name, Ui.OK);
        Ui.setEnabledLook(saveBtn, false, Ui.OK);
        saveBtn.setOnClickListener(v -> save());
        bottom.addView(saveBtn, Ui.lp(Ui.MATCH, Ui.WRAP));
        outer.addView(bottom);
        Net.WORK.execute(() -> {
            final Bitmap b = Img.decode(data, Img.MAX_SIDE);
            final float[] f = b == null ? null : Img.focus(b);
            Net.UI.post(() -> {
                if (b == null) { status.setText("Это не картинка или формат не поддерживается"); status.setTextColor(Ui.ERR); return; }
                src = b;
                focus = f;
                bg = Img.edgeColor(b);
                if (kind.equals("logo")) buildLogo(); else buildPhoto();
            });
        });
        return outer;
    }

    // ------------------------------------------------------------------ photo / frame

    void buildPhoto() {
        status.setText("Ваше фото · " + src.getWidth() + "×" + src.getHeight() + " (" + ratio(src.getWidth(), src.getHeight()) + ")");
        TextView keep = Ui.text(a, "Пропорции не меняются — ничего не растягивается и не сплющивается", 14, Ui.TXT, false);
        keep.setPadding(0, Ui.dp(4), 0, 0);
        body.addView(keep);
        if (!kind.equals("frame")) {
            section(body, "Если форма не совпадает:");
            LinearLayout mr = Ui.row(a);
            String[] names = {"Целиком", "Обрезать по фокусу", "Цвет фона"};
            int[] ids = {Img.MODE_WHOLE, Img.MODE_CROP, Img.MODE_COLOR};
            for (int i = 0; i < 3; i++) {
                final int id = ids[i];
                TextView t = Ui.chip(a, names[i], id == mode);
                t.setOnClickListener(v -> { mode = id; for (int k = 0; k < 3; k++) Ui.setChip(modeChips[k], ids[k] == mode); crop.setVisibility(mode == Img.MODE_CROP ? Ui.VISIBLE : Ui.GONE); recompute(); });
                modeChips[i] = t;
                Ui.addGapped(mr, t, i == 0 ? 0 : 8);
            }
            body.addView(Ui.strip(a, mr));
        } else {
            note(body, "Рамка подгоняется под " + fmt.name + " обрезкой без растяжения. Прозрачные места рамки останутся прозрачными.");
        }
        crop = new CropView(a);
        crop.set(src, fmt.aspect(), focus);
        crop.listener = this::recompute;
        LinearLayout.LayoutParams cp = Ui.lp(Ui.MATCH, Ui.WRAP);
        cp.topMargin = Ui.dp(10);
        body.addView(crop, cp);
        crop.setVisibility(mode == Img.MODE_CROP ? Ui.VISIBLE : Ui.GONE);
        TextView cropNote = Ui.text(a, "", 12, Ui.SUB, false);
        section(body, "Результат · " + fmt.size);
        out = new ImageView(a);
        out.setAdjustViewBounds(true);
        out.setBackground(Ui.round(0xFF0B0D12, 6, Ui.STROKE, 1));
        out.setPadding(Ui.dp(2), Ui.dp(2), Ui.dp(2), Ui.dp(2));
        body.addView(out, Ui.lp(Ui.MATCH, Ui.WRAP));
        checks = Ui.col(a);
        checks.setPadding(0, Ui.dp(8), 0, 0);
        body.addView(checks);
        recompute();
    }

    static String ratio(int w, int h) {
        int g = gcd(w, h);
        int a = w / g, b = h / g;
        if (a > 40 || b > 40) return String.format(java.util.Locale.US, "%.2f:1", w / (float) h);
        return a + ":" + b;
    }

    static int gcd(int a, int b) { return b == 0 ? a : gcd(b, a % b); }

    void recompute() {
        final int my = ++gen;
        final int m = mode;
        final Img.Crop c = new Img.Crop();
        c.cx = crop.crop.cx; c.cy = crop.crop.cy; c.zoom = crop.crop.zoom;
        Ui.setEnabledLook(saveBtn, false, Ui.OK);
        Net.WORK.execute(() -> {
            if (my != gen) return;
            float[] warn = new float[1];
            final Bitmap r = Img.convert(src, fmt.w, fmt.h, m, c, bg, warn);
            Net.UI.post(() -> {
                if (my != gen) { r.recycle(); return; }
                if (result != null && result != r) result.recycle();
                result = r;
                out.setImageDrawable(new BitmapDrawable(a.getResources(), r));
                checks.removeAllViews();
                check("Пропорции сохранены", true);
                check("Качественное масштабирование (Lanczos)", true);
                if (m == Img.MODE_WHOLE) check("Фото целиком, по краям — размытое продолжение", true);
                if (m == Img.MODE_CROP) check("Кадр по фокусу — двигайте рамку пальцем, щипок — масштаб", true);
                if (kind.equals("frame") || Img.hasAlpha(src)) check("Прозрачность сохраняется", true);
                if (warn[0] > 1.25f)
                    check(String.format(java.util.Locale.US, "Мало пикселей: картинка увеличена в %.1f раза и будет мягче", warn[0]), false);
                Ui.setEnabledLook(saveBtn, true, Ui.OK);
            });
        });
    }

    void check(String s, boolean ok) {
        TextView t = Ui.text(a, (ok ? "✓  " : "!  ") + s, 14, ok ? Ui.TXT : Ui.WARN, false);
        t.setPadding(0, Ui.dp(3), 0, Ui.dp(3));
        checks.addView(t);
    }

    // ------------------------------------------------------------------ logo

    void buildLogo() {
        boolean alpha = Img.hasAlpha(src);
        status.setText("Лого · " + src.getWidth() + "×" + src.getHeight());
        if (!alpha) {
            TextView w = Ui.text(a, "У картинки нет прозрачного фона. Можно убрать однотонный фон автоматически.", 14, Ui.WARN, false);
            w.setPadding(0, Ui.dp(6), 0, 0);
            body.addView(w);
            removeBg = true;
        }
        LinearLayout r = Ui.row(a);
        final TextView on = Ui.chip(a, "Убрать фон", removeBg), off = Ui.chip(a, "Оставить как есть", !removeBg);
        on.setOnClickListener(v -> { removeBg = true; Ui.setChip(on, true); Ui.setChip(off, false); recomputeLogo(); });
        off.setOnClickListener(v -> { removeBg = false; Ui.setChip(on, false); Ui.setChip(off, true); recomputeLogo(); });
        r.addView(on);
        Ui.addGapped(r, off, 8);
        LinearLayout.LayoutParams rp = Ui.lp(Ui.WRAP, Ui.WRAP);
        rp.topMargin = Ui.dp(8);
        body.addView(r, rp);
        section(body, "Результат (клетки = прозрачность)");
        out = new ImageView(a);
        out.setAdjustViewBounds(true);
        out.setBackground(new Checker());
        out.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(8), Ui.dp(8));
        body.addView(out, Ui.lp(Ui.MATCH, Ui.WRAP));
        checks = Ui.col(a);
        body.addView(checks);
        recomputeLogo();
    }

    void recomputeLogo() {
        final int my = ++gen;
        final boolean rb = removeBg;
        Ui.setEnabledLook(saveBtn, false, Ui.OK);
        Net.WORK.execute(() -> {
            Bitmap b = src.copy(Bitmap.Config.ARGB_8888, true);
            if (rb) b = removeBackground(b);
            b = Img.trim(b);
            // logos are kept at most 1600 px wide, never enlarged
            if (b.getWidth() > 1600) b = Img.resize(b, 1600, Math.round(1600f * b.getHeight() / b.getWidth()));
            final Bitmap fb = b;
            Net.UI.post(() -> {
                if (my != gen) return;
                result = fb;
                out.setImageDrawable(new BitmapDrawable(a.getResources(), fb));
                checks.removeAllViews();
                check("Лишние прозрачные поля обрезаны", true);
                check("Пропорции сохранены", true);
                if (fb.getWidth() < 400) check("Маленькое лого (" + fb.getWidth() + " px) — на Hero может быть мягким", false);
                Ui.setEnabledLook(saveBtn, true, Ui.OK);
            });
        });
    }

    /** Flood-fills the background from the borders (colour close to the border average) with soft edges. */
    static Bitmap removeBackground(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] p = new int[w * h];
        b.getPixels(p, 0, w, 0, 0, w, h);
        int bgc = Img.edgeColor(b);
        int br = (bgc >> 16) & 255, bgg = (bgc >> 8) & 255, bb = bgc & 255;
        float tol = 48, soft = 40;
        byte[] seen = new byte[w * h];
        int[] stack = new int[w * h];
        int sp = 0;
        for (int x = 0; x < w; x++)
            for (int i : new int[]{x, (h - 1) * w + x}) if (seen[i] == 0) { seen[i] = 1; stack[sp++] = i; }
        for (int y = 0; y < h; y++)
            for (int i : new int[]{y * w, y * w + w - 1}) if (seen[i] == 0) { seen[i] = 1; stack[sp++] = i; }
        while (sp > 0) {
            int i = stack[--sp];
            int c = p[i];
            float d = (float) Math.sqrt(sq(((c >> 16) & 255) - br) + sq(((c >> 8) & 255) - bgg) + sq((c & 255) - bb));
            if (d > tol + soft) continue;
            int al = d <= tol ? 0 : (int) (255 * (d - tol) / soft);
            p[i] = (Math.min(al, c >>> 24) << 24) | (c & 0xFFFFFF);
            if (d > tol) continue;          // soft edge pixel: stop spreading
            int x = i % w, y = i / w;
            if (x > 0 && seen[i - 1] == 0) { seen[i - 1] = 1; stack[sp++] = i - 1; }
            if (x < w - 1 && seen[i + 1] == 0) { seen[i + 1] = 1; stack[sp++] = i + 1; }
            if (y > 0 && seen[i - w] == 0) { seen[i - w] = 1; stack[sp++] = i - w; }
            if (y < h - 1 && seen[i + w] == 0) { seen[i + w] = 1; stack[sp++] = i + w; }
        }
        b.setPixels(p, 0, w, 0, 0, w, h);
        return b;
    }

    static float sq(float v) { return v * v; }

    // ------------------------------------------------------------------ save

    void save() {
        if (result == null) return;
        Proj pr = a.proj;
        if (kind.equals("logo")) {
            pr.logo = result;
            pr.logoNote = "своё лого";
            Proj.Item li = pr.getOrCreate(Fmt.LOGO);
            li.src = result;
            li.raw = null;
            li.sourceNote = "своё лого";
            if (!fmt.isLogo()) {
                Proj.Item it = pr.item(fmt);
                if (it == null) it = a.demo.get(fmt.id);          // the example cover takes the logo too
                a.editSub = "anim";                               // back in the constructor: straight to the logo's animation
                if (it != null) {
                    if (!it.logoOn) Proj.defaultPlace(it);
                    it.logoOn = true;
                    Compose.applyPreset(it.place, it.place.preset, result.getWidth() / (float) result.getHeight(), fmt.w, fmt.h);
                }
            }
            a.saveProject();
            a.toast("Лого сохранено");
            if (fmt.isLogo()) { finish(null); a.logoReady(null, Fmt.LOGO, "glogo"); }
            else finish(pr.item(fmt) != null ? fmt : null);
            return;
        }
        if (kind.equals("frame")) {
            String name = fmt.id + "_" + System.currentTimeMillis() + ".png";
            try {
                FileOutputStream o = new FileOutputStream(new File(Proj.userFrameDir(a), name));
                result.compress(Bitmap.CompressFormat.PNG, 100, o);
                o.close();
            } catch (Exception e) { a.toast("Не удалось сохранить рамку"); return; }
            Proj.Item it = pr.item(fmt);
            if (it != null) it.frameId = "user:" + name;
            a.saveProject();
            a.toast("Рамка добавлена в «Мои»");
            finish(it != null ? fmt : null);
            return;
        }
        Proj.Item it = pr.getOrCreate(fmt);
        it.copyLook(a.demo.remove(fmt.id));
        it.src = result;
        it.raw = null;
        it.sourceNote = "своё фото";
        String fx = a.prefs.getString("pending_fx_" + fmt.id, null);
        if (fx != null) { it.effect = fx; a.prefs.edit().remove("pending_fx_" + fmt.id).apply(); }
        if (pr.logo != null && !it.logoOn && !fmt.isIcon()) {
            it.logoOn = true;
            Proj.defaultPlace(it);
            Compose.applyPreset(it.place, it.place.preset, pr.logo.getWidth() / (float) pr.logo.getHeight(), fmt.w, fmt.h);
        }
        a.saveProject();
        finish(fmt);
    }

    /** Leaves add + convert and opens the constructor for the format (if any). */
    void finish(Fmt open) {
        a.pop();
        if (!a.stack.isEmpty() && a.stack.get(a.stack.size() - 1) instanceof AddScr) a.pop();
        if (open != null) a.openEditor(open);
    }
}
