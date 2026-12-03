package com.coverstudio;

import android.graphics.Bitmap;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Export: every size SteamGridDB accepts, saved to Downloads/SteamGrid/<game>; upload to the site. */
public class ExportScr extends Scr {
    static final class Job {
        Proj.Item it;
        int w, h;
        CheckBox cb;
    }

    final List<Job> jobs = new ArrayList<>();
    TextView status, saveBtn;
    LinearLayout results;
    boolean running;

    public ExportScr(App a) { super(a); }

    @Override
    protected View build() {
        jobs.clear();
        LinearLayout outer = Ui.col(a);
        ScrollView[] sv = new ScrollView[1];
        LinearLayout l = page(sv);
        outer.addView(sv[0], Ui.lp(Ui.MATCH, 0, 1));
        Proj p = a.proj;
        if (p.items.isEmpty()) {
            LinearLayout c = Ui.card(a, "Пока нечего сохранять", null);
            c.addView(Ui.text(a, "Здесь появятся ваши обложки: Grid, Wide, Hero, лого и иконка — PNG или анимированный APNG, сразу в «Загрузки/SteamGrid». Создайте первую любым способом:", 14, Ui.SUB, false));
            LinearLayout r = Ui.row(a);
            TextView g = Ui.small(a, "Найти игру", true), ph = Ui.small(a, "Своё фото", false), ai = Ui.small(a, "Сделать в ИИ", false), ed = Ui.small(a, "Конструктор (пример)", false);
            g.setOnClickListener(v -> a.go(App.GAMES, 0));
            ph.setOnClickListener(v -> a.go(App.ADD, 0));
            ai.setOnClickListener(v -> a.go(App.CHAT, 0));
            ed.setOnClickListener(v -> a.openEditor(Fmt.GRID, "frame"));
            r.addView(g);
            Ui.addGapped(r, ph, 8);
            Ui.addGapped(r, ai, 8);
            Ui.addGapped(r, ed, 8);
            c.addView(Ui.strip(a, r), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
            l.addView(c);
            return outer;
        }
        note(l, (p.game.isEmpty() ? "Без игры" : p.game) + " · отметьте нужные размеры");
        for (Fmt f : Fmt.ALL) {
            Proj.Item it = p.item(f);
            if (it == null || it.src == null) continue;
            LinearLayout c = Ui.card(a);
            LinearLayout h = Ui.row(a);
            ImageView iv = new ImageView(a);
            iv.setImageBitmap(it.src);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (f.isLogo()) iv.setBackground(new Checker());
            h.addView(iv, Ui.lp(Ui.dp(f.aspect() < 1 ? 46 : 92), Ui.dp(f.aspect() < 1 ? 69 : 46)));
            LinearLayout tx = Ui.col(a);
            tx.setPadding(Ui.dp(12), 0, 0, 0);
            tx.addView(Ui.text(a, f.name.toUpperCase(), 15, Ui.TXT, true));
            String kind = f.isLogo() ? (it.logoAnimated() ? "анимированное лого · APNG · " + LogoFx.name(it.logoFx) : "PNG с прозрачным фоном")
                    : it.animated() ? "анимация · APNG (.png) · " + (it.rawUsable() ? "с сайта" : ("none".equals(it.effect) ? "" : Compose.fxName(it.effect)) + (it.logoAnimated() ? ("none".equals(it.effect) ? "" : " + ") + "лого: " + LogoFx.name(it.logoFx) : "")) : "статичная · PNG";
            tx.addView(Ui.text(a, kind, 12, it.animated() ? Ui.ACC : Ui.SUB, false));
            if (it.animated() && Compose.heavy(it.effect) && !it.rawUsable())
                tx.addView(Ui.text(a, "эффект на весь кадр — файл будет тяжёлым", 12, Ui.WARN, false));
            h.addView(tx, Ui.lp(0, Ui.WRAP, 1));
            c.addView(h);
            addJob(c, it, f.w, f.h, f.isLogo() ? "по размеру лого" : "основной", true);
            for (int i = 0; i < f.extra.length; i++) {
                if (it.raw != null && it.rawUsable()) break;      // site originals are exported in their own size only
                boolean heavy4k = f.extra[i][0] >= 3840 && it.animated();
                addJob(c, it, f.extra[i][0], f.extra[i][1], f.extraNote[i] + (heavy4k ? " · тяжёлый в анимации" : ""), false);
            }
            l.addView(c, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        }
        int fps = a.prefs.getInt("anim_fps", 12), sec = a.prefs.getInt("anim_sec", 2);
        note(l, "Анимация: " + sec + " с · " + fps + " кадров/с · формат APNG (.png). Steam показывает такие файлы анимированными.").setPadding(0, Ui.dp(10), 0, 0);
        status = Ui.text(a, "", 14, Ui.SUB, false);
        l.addView(status, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        results = Ui.col(a);
        l.addView(results);

        LinearLayout bottom = Ui.col(a);
        bottom.setPadding(Ui.dp(16), Ui.dp(4), Ui.dp(16), Ui.dp(14));
        LinearLayout br = Ui.row(a);
        saveBtn = Ui.button(a, "Сохранить в Загрузки", Ui.OK);
        saveBtn.setOnClickListener(v -> run());
        br.addView(saveBtn, Ui.lp(0, Ui.WRAP, 1));
        TextView up = Ui.button(a, "На SGDB", Ui.ACC);
        up.setOnClickListener(v -> a.go(App.EXPORT, 0));
        LinearLayout.LayoutParams upp = Ui.lp(Ui.WRAP, Ui.WRAP);
        upp.leftMargin = Ui.dp(8);
        br.addView(up, upp);
        bottom.addView(br);
        TextView where = Ui.text(a, "Папка: Загрузки/SteamGrid/" + Exporter.safe(p.game), 12, Ui.SUB, false);
        where.setGravity(Ui.G_CENTER);
        bottom.addView(where, Ui.lp(Ui.MATCH, Ui.WRAP));
        outer.addView(bottom);
        return outer;
    }

    void addJob(LinearLayout c, Proj.Item it, int w, int h, String note, boolean on) {
        Job j = new Job();
        j.it = it;
        j.w = w;
        j.h = h;
        j.cb = new CheckBox(a);
        j.cb.setChecked(on);
        j.cb.setText(L.t(it.fmt.isLogo() ? "PNG  ·  " + note : w + "×" + h + "  ·  " + note));
        j.cb.setTextColor(on ? Ui.TXT : Ui.SUB);
        j.cb.setOnCheckedChangeListener((b, ch) -> b.setTextColor(ch ? Ui.TXT : Ui.SUB));
        c.addView(j.cb);
        jobs.add(j);
    }

    void run() {
        if (running) return;
        if (android.os.Build.VERSION.SDK_INT < 29 && a.checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") != 0) {
            a.requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, 7);
            return;
        }
        final List<Job> todo = new ArrayList<>();
        for (Job j : jobs) if (j.cb.isChecked()) todo.add(j);
        if (todo.isEmpty()) { status.setText("Ничего не отмечено"); return; }
        running = true;
        Ui.setEnabledLook(saveBtn, false, Ui.OK);
        results.removeAllViews();
        final Proj p = a.proj;
        Net.WORK.execute(() -> {
            String where = null;
            for (int i = 0; i < todo.size(); i++) {
                final Job j = todo.get(i);
                final int k = i;
                try {
                    byte[] d = Exporter.encode(a, p, j.it, j.w, j.h, (w, f) -> Net.UI.post(() -> status.setText("Готовлю " + w + " · " + Math.round(f * 100) + "%  (" + (k + 1) + " из " + todo.size() + ")")));
                    String name = Exporter.fileName(p, j.it, j.w, j.h);
                    where = Exporter.save(a, p.game, name, d);
                    final String line = "✓ " + name + " · " + Ui.mb(d.length);
                    Net.UI.post(() -> results.addView(Ui.text(a, line, 13, Ui.TXT, false)));
                } catch (Throwable e) {
                    final String line = "✗ " + j.it.fmt.name + " " + j.w + "×" + j.h + ": " + (e instanceof OutOfMemoryError ? "не хватило памяти — уберите 4K или анимацию" : e.getMessage());
                    Net.UI.post(() -> results.addView(Ui.text(a, line, 13, Ui.ERR, false)));
                }
            }
            final String fw = where;
            Net.UI.post(() -> {
                running = false;
                Ui.setEnabledLook(saveBtn, true, Ui.OK);
                status.setText(fw == null ? "Не удалось сохранить" : "Сохранено в " + fw);
                status.setTextColor(fw == null ? Ui.ERR : Ui.OK);
            });
        });
    }
}
