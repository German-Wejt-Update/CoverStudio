package com.coverstudio;

import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Upload to SteamGridDB under the user's account: style, tags and checks before sending. */
public class UploadScr extends Scr {
    final List<Proj.Item> items = new ArrayList<>();
    final Map<String, CheckBox> boxes = new HashMap<>();
    final Map<String, String> styles = new HashMap<>();
    boolean humor, nsfw, epilepsy, running;
    LinearLayout checks, results;
    TextView btn, status;
    final Map<String, byte[]> encoded = new HashMap<>();

    public UploadScr(App a) { super(a); }

    @Override
    protected boolean rebuildOnShow() { return !running; }

    @Override
    protected String title() { return "На SteamGridDB"; }

    @Override
    protected String subtitle() { return a.proj.game + (a.proj.gameId != 0 ? " · найдено на сайте ✓" : ""); }

    AccountScr site;

    @Override
    public void onHide() { if (site != null) site.onHide(); }

    /** Upload list next to the user's own profile page on SteamGridDB (sign-in page when not signed in). */
    @Override
    protected View build() {
        View up = buildUpload();
        site = new AccountScr(a, AccountScr.PROFILE);
        site.embedded = true;
        View web = site.view();
        LinearLayout box = new LinearLayout(a);
        if (Ui.wide()) {
            box.setOrientation(Ui.HORIZONTAL);
            box.addView(up, Ui.lp(0, Ui.MATCH, 1f));
            View sep = new View(a);
            sep.setBackgroundColor(Ui.STROKE);
            box.addView(sep, Ui.lp(Math.max(1, Ui.dp(1)), Ui.MATCH));
            box.addView(web, Ui.lp(0, Ui.MATCH, 1.35f));
        } else {
            box.setOrientation(Ui.VERTICAL);
            box.addView(up, Ui.lp(Ui.MATCH, 0, 1f));
            box.addView(web, Ui.lp(Ui.MATCH, 0, 1.2f));
        }
        return box;
    }

    View buildUpload() {
        items.clear();
        boxes.clear();
        styles.clear();
        encoded.clear();
        LinearLayout outer = Ui.col(a);
        ScrollView[] sv = new ScrollView[1];
        LinearLayout l = page(sv);
        outer.addView(sv[0], Ui.lp(Ui.MATCH, 0, 1));
        Proj p = a.proj;
        if (!a.sgdb().hasKey()) {
            section(l, "Сначала войдите в аккаунт");
            note(l, (Ui.wide() ? "Справа" : "Ниже") + " — вход на SteamGridDB через Steam. Ключ подхватится сам, и здесь появится список обложек для загрузки, а рядом — ваш профиль на сайте.");
            return outer;
        }
        if (p.gameId == 0) {
            section(l, "Игра не выбрана на SteamGridDB");
            note(l, "Найдите игру в разделе «Игры» — загрузка идёт на её страницу. " + (Ui.wide() ? "Справа" : "Ниже") + " — ваш профиль на сайте.");
            TextView g = Ui.small(a, "К поиску игр", true);
            g.setOnClickListener(v -> a.go(App.GAMES, 0));
            l.addView(g, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 10, 0, 0));
            return outer;
        }
        for (Fmt f : Fmt.ALL) {
            Proj.Item it = p.item(f);
            if (it == null || it.src == null) continue;
            if (it.rawUsable() && it.sourceNote.startsWith("SteamGridDB")) continue;   // already on the site
            items.add(it);
            LinearLayout c = Ui.card(a);
            CheckBox cb = new CheckBox(a);
            cb.setChecked(!f.isLogo() || !p.logoNote.startsWith("SteamGridDB"));
            cb.setText(L.t(f.name + " " + f.size + (it.animated() ? " · анимация" : "")));
            cb.setTextColor(Ui.TXT);
            boxes.put(f.id, cb);
            c.addView(cb);
            c.addView(Ui.text(a, "Стиль (как на сайте)", 13, Ui.SUB, false));
            final String[] st = f.sgdbStyles();
            styles.put(f.id, st[0]);
            LinearLayout r = Ui.row(a);
            final List<TextView> chips = new ArrayList<>();
            for (int i = 0; i < st.length; i++) {
                final String s = st[i];
                TextView t = Ui.chip(a, pretty(s), i == 0);
                t.setOnClickListener(v -> { styles.put(f.id, s); for (int k = 0; k < chips.size(); k++) Ui.setChip(chips.get(k), st[k].equals(s)); });
                chips.add(t);
                Ui.addGapped(r, t, i == 0 ? 0 : 6);
            }
            c.addView(Ui.strip(a, r));
            l.addView(c, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        }
        if (items.isEmpty()) {
            section(l, "Нечего загружать");
            note(l, "Картинки, взятые с SteamGridDB без изменений, уже есть на сайте.");
            return outer;
        }
        section(l, "Метки");
        LinearLayout tr = Ui.row(a);
        final TextView th = Ui.chip(a, "Юмор", false), te = Ui.chip(a, "Мерцание", false), tn = Ui.chip(a, "18+", false);
        th.setOnClickListener(v -> { humor = !humor; Ui.setChip(th, humor); });
        te.setOnClickListener(v -> { epilepsy = !epilepsy; Ui.setChip(te, epilepsy); });
        tn.setOnClickListener(v -> { nsfw = !nsfw; Ui.setChip(tn, nsfw); });
        tr.addView(th);
        Ui.addGapped(tr, te, 6);
        Ui.addGapped(tr, tn, 6);
        l.addView(tr);
        note(l, "«Мерцание» — если в анимации есть вспышки (правило сайта).").setPadding(0, Ui.dp(4), 0, 0);
        section(l, "Проверка перед загрузкой");
        checks = Ui.col(a);
        l.addView(checks);
        status = Ui.text(a, "", 13, Ui.SUB, false);
        l.addView(status, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        results = Ui.col(a);
        l.addView(results);
        TextView site = Ui.small(a, "Открыть страницу игры на сайте", false);
        site.setOnClickListener(v -> a.push(new AccountScr(a, Sgdb.SITE + "/game/" + a.proj.gameId)));
        l.addView(site, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 12, 0, 0));
        LinearLayout bottom = Ui.col(a);
        bottom.setPadding(Ui.dp(16), Ui.dp(4), Ui.dp(16), Ui.dp(14));
        btn = Ui.button(a, "Проверяю…", Ui.OK);
        Ui.setEnabledLook(btn, false, Ui.OK);
        btn.setOnClickListener(v -> upload());
        bottom.addView(btn, Ui.lp(Ui.MATCH, Ui.WRAP));
        outer.addView(bottom);
        precheck();
        return outer;
    }

    static String webpName(String name, byte[] d) { return Exporter.isWebp(d) ? name.replaceAll("\\.png$", ".webp") : name; }

    static String pretty(String s) {
        switch (s) {
            case "alternate": return "Alternate";
            case "blurred": return "Blurred";
            case "white_logo": return "White logo";
            case "no_logo": return "No logo";
            case "material": return "Material";
            case "official": return "Official";
            case "white": return "White";
            case "black": return "Black";
            default: return "Custom";
        }
    }

    void check(String s, boolean ok) {
        TextView t = Ui.text(a, (ok ? "✓  " : "!  ") + s, 14, ok ? Ui.TXT : Ui.WARN, false);
        t.setPadding(0, Ui.dp(2), 0, Ui.dp(2));
        checks.addView(t);
    }

    void precheck() {
        final Proj p = a.proj;
        Net.WORK.execute(() -> {
            final List<String[]> lines = new ArrayList<>();
            for (Proj.Item it : items) {
                try {
                    byte[] d = Exporter.encodeForSite(a, p, it, it.fmt.w, it.fmt.h, null);
                    encoded.put(it.fmt.id, d);
                    boolean sizeOk = it.fmt.isLogo() || (it.src.getWidth() == it.fmt.w && it.src.getHeight() == it.fmt.h);
                    lines.add(new String[]{it.fmt.name + ": размер " + (it.fmt.isLogo() ? it.src.getWidth() + "×" + it.src.getHeight() : it.fmt.size) + (sizeOk ? " совпадает с форматом" : " не совпадает"), sizeOk ? "1" : "0"});
                    lines.add(new String[]{it.fmt.name + ": файл " + (Exporter.isWebp(d) ? "WebP" : "PNG") + " · " + Ui.mb(d.length), d.length < 8 * 1048576 ? "1" : "0"});
                } catch (Throwable e) {
                    lines.add(new String[]{it.fmt.name + ": не удалось подготовить файл", "0"});
                }
            }
            lines.add(new String[]{"Без растяжения: картинки подогнаны с сохранением пропорций", "1"});
            Net.UI.post(() -> {
                for (String[] s : lines) check(s[0], s[1].equals("1"));
                if (encoded.size() > 0) note(checks, "Большие файлы сайт может не принять — тогда уменьшите длительность анимации или кадры в секунду.");
                btn.setText("Загрузить");
                Ui.setEnabledLook(btn, true, Ui.OK);
            });
        });
    }

    void upload() {
        if (running) return;
        final List<Proj.Item> todo = new ArrayList<>();
        for (Proj.Item it : items) if (boxes.get(it.fmt.id).isChecked() && encoded.containsKey(it.fmt.id)) todo.add(it);
        if (todo.isEmpty()) { status.setText("Ничего не отмечено"); return; }
        running = true;
        Ui.setEnabledLook(btn, false, Ui.OK);
        final Sgdb api = a.sgdb();
        final int gid = a.proj.gameId;
        final boolean h = humor, n = nsfw, e = epilepsy;
        results.removeAllViews();
        Net.IO.execute(() -> {
            int ok = 0;
            for (Proj.Item it : todo) {
                Net.UI.post(() -> status.setText("Загружаю " + it.fmt.name + "…"));
                String r;
                try {
                    r = api.upload(it.fmt.sgdbType, gid, styles.get(it.fmt.id), encoded.get(it.fmt.id),
                            webpName(Exporter.fileName(a.proj, it, it.fmt.w, it.fmt.h), encoded.get(it.fmt.id)), Exporter.isWebp(encoded.get(it.fmt.id)) ? "image/webp" : "image/png", n, h, e);
                } catch (Exception ex) { r = ex.getMessage(); }
                final boolean good = "ok".equals(r);
                if (good) { ok++; UploadsScr.log(a, a.proj.game, gid, it.fmt.name + " " + it.fmt.size, Exporter.fileName(a.proj, it, it.fmt.w, it.fmt.h)); }
                final String line = (good ? "✓ " : "✗ ") + it.fmt.name + (good ? " загружен — появится на сайте после проверки" : ": " + r);
                Net.UI.post(() -> results.addView(Ui.text(a, line, 13, good ? Ui.OK : Ui.ERR, false)));
            }
            final int fo = ok;
            Net.UI.post(() -> {
                running = false;
                Ui.setEnabledLook(btn, true, Ui.OK);
                status.setText(fo == todo.size() ? "Готово" : "Часть не загрузилась — можно загрузить вручную на странице игры (файлы есть в Экспорте)");
            });
        });
    }
}
