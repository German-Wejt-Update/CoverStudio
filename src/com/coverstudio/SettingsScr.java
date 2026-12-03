package com.coverstudio;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

/** Настройки: animation defaults, storage, about. */
public class SettingsScr extends Scr {
    final int part;

    public SettingsScr(App a) { this(a, 0); }

    public SettingsScr(App a, int part) {
        super(a);
        this.part = part;
    }

    @Override
    protected View build() {
        ScrollView[] sv = new ScrollView[1];
        LinearLayout l = page(sv);
        if (part == 0) anim(l);
        else if (part == 1) storage(l);
        else if (part == 2) about(l);
        else language(l);
        return sv[0];
    }

    void anim(LinearLayout l) {
        LinearLayout c = Ui.card(a, "Анимация по умолчанию", null);
        int sec = a.prefs.getInt("anim_sec", 2), fps = a.prefs.getInt("anim_fps", 12);
        c.addView(Ui.text(a, "Длина цикла", 14, Ui.TXT, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 6, 0, 4));
        LinearLayout r = Ui.row(a);
        for (int s : new int[]{2, 3, 4, 5}) {
            TextView t = Ui.chip(a, s + " с", s == sec);
            t.setOnClickListener(v -> { a.prefs.edit().putInt("anim_sec", s).apply(); a.refresh(); });
            Ui.addGapped(r, t, s == 2 ? 0 : 6);
        }
        c.addView(r);
        c.addView(Ui.text(a, "Кадров в секунду", 14, Ui.TXT, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 12, 0, 4));
        LinearLayout r2 = Ui.row(a);
        for (int f : new int[]{10, 12, 15, 20}) {
            TextView t = Ui.chip(a, f + " к/с", f == fps);
            t.setOnClickListener(v -> { a.prefs.edit().putInt("anim_fps", f).apply(); a.refresh(); });
            Ui.addGapped(r2, t, f == 10 ? 0 : 6);
        }
        c.addView(r2);
        c.addView(Ui.text(a, "Формат — APNG (.png): Steam и Steam Deck показывают его анимированным. Больше кадров — плавнее, но файл тяжелее.", 13, Ui.SUB, false), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
        l.addView(c);
    }

    void storage(LinearLayout l) {
        LinearLayout c = Ui.card(a, "Хранилище", null);
        File files = a.getFilesDir();
        long proj = size(new File(files, "projects")) + size(new File(files, "project"));
        long chat = size(new File(files, "chat"));
        long frames = size(new File(files, "frames")) + size(new File(files, "badges"));
        long cache = size(a.getCacheDir());
        c.addView(Ui.text(a, "Проекты: " + Ui.mb(proj) + "  ·  " + a.proj.recent().size() + " шт.", 15, Ui.TXT, false));
        c.addView(Ui.text(a, "Свои рамки и значки: " + Ui.mb(frames), 15, Ui.TXT, false));
        c.addView(Ui.text(a, "Картинки чата: " + Ui.mb(chat), 15, Ui.TXT, false));
        c.addView(Ui.text(a, "Кэш превью: " + Ui.mb(cache), 15, Ui.TXT, false));
        LinearLayout r = Ui.row(a);
        TextView cc = Ui.small(a, "Очистить кэш", false), ch = Ui.small(a, "Очистить чат", false);
        cc.setOnClickListener(v -> { del(a.getCacheDir(), false); a.toast("Кэш очищен"); a.refresh(); });
        ch.setOnClickListener(v -> a.confirm("Очистить чат?", "Вся переписка и картинки чата будут удалены.", "Очистить", () -> { a.ai.newChat(); a.refresh(); }));
        r.addView(cc);
        Ui.addGapped(r, ch, 8);
        c.addView(Ui.strip(a, r), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
        c.addView(Ui.text(a, "Готовые обложки сохраняются в Загрузки/SteamGrid/<игра> и не зависят от этих данных.", 13, Ui.SUB, false), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
        l.addView(c);
    }

    void about(LinearLayout l) {
        LinearLayout c = Ui.card(a, "Cover Studio 2.4", null);
        c.addView(Ui.text(a, "Обложки, герои, лого и иконки для Steam Deck и SteamGridDB: поиск игр, свои фото с умной подгонкой, рамки платформ, анимации лого, ИИ-чат и загрузка на сайт.", 14, Ui.SUB, false));
        c.addView(Ui.text(a, "Рамки повторяют раскладку коробок и нарисованы с нуля; официальные логотипы консолей не встроены — для них есть слот «свой значок». Логотипы игр берутся с SteamGridDB.", 13, Ui.SUB, false), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
        TextView site = Ui.small(a, "SteamGridDB", false);
        site.setOnClickListener(v -> a.openUrl(Sgdb.SITE));
        c.addView(site, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 12, 0, 0));
        l.addView(c);
    }

    void language(LinearLayout l) {
        LinearLayout c = Ui.card(a, "Язык интерфейса", null);
        String cur = L.setting(a.prefs);
        LinearLayout r = Ui.row(a);
        int shown = 0;
        for (int i = 0; i < L.CODES.length; i++) {
            if (!L.has(a, L.CODES[i])) continue;           // only languages the app has
            // many languages: rows of four
            if (shown > 0 && shown % 4 == 0) {
                c.addView(r, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
                r = Ui.row(a);
            }
            final int pos = shown++;
            final String code = L.CODES[i];
            TextView t = Ui.chip(a, L.NAMES[i], code.equals(cur));
            t.setOnClickListener(v -> {
                if (code.equals(L.setting(a.prefs))) return;
                a.prefs.edit().putString("lang", code).apply();
                Net.UI.removeCallbacks(a.saver);
                a.proj.save();
                a.prefs.edit().putBoolean("lang_changed", true).apply();
                a.recreate();
            });
            Ui.addGapped(r, t, pos % 4 == 0 ? 0 : 8);
        }
        c.addView(r, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
        c.addView(Ui.text(a, "Меняется только язык меню и подсказок. Проекты, ключи, чат и файлы остаются как есть. ИИ в чате отвечает на выбранном языке.", 13, Ui.SUB, false), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
        l.addView(c);
    }

    static long size(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long s = 0;
        File[] fs = f.listFiles();
        if (fs != null) for (File x : fs) s += size(x);
        return s;
    }

    static void del(File f, boolean self) {
        File[] fs = f.listFiles();
        if (fs != null) for (File x : fs) { if (x.isDirectory()) del(x, true); else x.delete(); }
        if (self) f.delete();
    }
}
