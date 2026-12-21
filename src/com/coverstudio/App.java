package com.coverstudio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Single activity. Eight sections in a rail on the left (a bottom bar on phones), each with its own submenu.
 * Screens are plain views swapped in a content area; detail screens are pushed on a back stack.
 */
public class App extends Activity {
    public SharedPreferences prefs;
    public Proj proj;
    public Ai ai;

    public static final int GAMES = 0, ADD = 1, EDIT = 2, LIB = 3, CHAT = 4, EXPORT = 5, PROFILE = 6, SETTINGS = 7;
    static final String[] SEC = {"Игры", "Добавить", "Конструктор", "Библиотека", "Чат ИИ", "Экспорт", "Профиль", "Настройки"};
    static final String[][] SUBS = {
            {"Поиск", "Недавние"},
            {"Фото", "Рамка", "Логотип"},
            {"Фото", "Рамка", "Лого игры", "Лого"},
            {"Рамки", "Лого игр"},
            {"Чат", "Подключение", "Без ключей"},
            {"Проекты → SteamGridDB", "Сохранить на планшет"},
            {"Аккаунт", "Мои загрузки"},
            {"Анимация", "Хранилище", "О приложении", "Язык"},
    };
    static final String[] HINT = {
            "Найдите игру — обложки, лого и иконки подтянутся с SteamGridDB",
            "Своё фото, рамка или лого: выберите размер, приложение подгонит без растяжения",
            "Фото + рамка + лого + анимация, живой предпросмотр",
            "Рамки всех платформ и логотипы игр",
            "Gemini или OpenAI: картинки и советы прямо в чате",
            "Проекты наборами — прямо на SteamGridDB или на планшет",
            "Вход на SteamGridDB через Steam",
            "Анимация по умолчанию, хранилище, версия, язык",
    };
    static final String[] EDIT_TABS = {"photo", "frame", "glogo", "mylogo"};

    LinearLayout root, main, subBar;
    FrameLayout content;
    TextView headTitle, headHint, projChip, avatar;
    final List<Scr> stack = new ArrayList<>();
    final Map<String, Scr> cache = new HashMap<>();
    int sec = GAMES, sub = 0;
    final int[] lastSub = new int[8];
    final Icons.IconView[] railIcons = new Icons.IconView[8];
    final TextView[] railLabels = new TextView[8];
    final LinearLayout[] railItems = new LinearLayout[8];
    EditScr editor;
    /** example pictures per format, for trying the constructor before adding a photo */
    final Map<String, Proj.Item> demo = new HashMap<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.density = getResources().getDisplayMetrics().density;
        Ui.screenDp = getResources().getDisplayMetrics().widthPixels / Ui.density;
        prefs = getSharedPreferences("cs", 0);
        try { Sgdb.webUa = android.webkit.WebSettings.getDefaultUserAgent(this); } catch (Throwable ignored) {}
        L.init(this, prefs);
        proj = new Proj(this);
        proj.load();
        if (!prefs.getBoolean("prof_fix1", false))                      // a profile address once taken from another user's link on the site's front page
            prefs.edit().remove("sgdb_profile").remove("sgdb_nick").putBoolean("prof_fix1", true).apply();
        MyStyles.dir = new java.io.File(getFilesDir(), "fonts");      // own text styles
        OwnAnims.dir = new java.io.File(getFilesDir(), "anims");      // own logo animations
        CssAnims.dir = new java.io.File(getFilesDir(), "cssanims");   // own CSS animations (text / game logo)
        AnimCatalogScr.cache = new java.io.File(getFilesDir(), "csslib");   // the animation catalogs (Magic.css / Animate.css)
        MySites.prefs = prefs;                                        // «Мои сайты»
        TextFx.prefs = prefs;                                         // «Эффекты текста» taken to «Мои»
        ai = new Ai(this, prefs);
        Frames.loader = n -> {
            try (java.io.InputStream in = getAssets().open("plat/" + n + ".png")) { return android.graphics.BitmapFactory.decodeStream(in); }
            catch (Exception e) { return null; }
        };
        getWindow().setStatusBarColor(0xFF0B0E14);
        getWindow().setNavigationBarColor(0xFF0B0E14);
        getWindow().setSoftInputMode(16); // adjustResize

        content = new FrameLayout(this);
        buildShell();
        setContentView(root);
        // «Чат ИИ» reopens on the tab it was left on («Без ключей» stays «Без ключей» after a restart and a language change)
        lastSub[CHAT] = prefs.getInt("chat_sub", 0);
        if (prefs.getBoolean("lang_changed", false)) { prefs.edit().remove("lang_changed").apply(); go(SETTINGS, 3); }
        else {
            int ls = proj.game.isEmpty() && proj.items.isEmpty() ? GAMES : prefs.getInt("last_sec", GAMES);
            go(ls, ls == CHAT ? lastSub[CHAT] : 0);
        }
        handleIntent(getIntent());
        ai.kick();   // continue an interrupted AI request after a restart
    }

    static boolean rail() { return Ui.screenDp >= 600; }

    // ------------------------------------------------------------------ shell

    void buildShell() {
        boolean rail = rail();
        if (content.getParent() != null) ((android.view.ViewGroup) content.getParent()).removeView(content);
        root = rail ? Ui.row(this) : Ui.col(this);
        root.setGravity(0);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF131A28, Ui.BG, 0xFF0B0D12}));

        main = Ui.col(this);
        // header: section title + hint, project chip, avatar
        LinearLayout head = Ui.row(this);
        head.setPadding(Ui.dp(rail ? 24 : 14), Ui.dp(rail ? 16 : 10), Ui.dp(rail ? 20 : 12), Ui.dp(4));
        LinearLayout tl = Ui.col(this);
        headTitle = Ui.text(this, "", rail ? 24 : 21, Ui.TXT, true);
        headHint = Ui.text(this, "", 13, Ui.SUB, false);
        headHint.setSingleLine(true);
        headHint.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tl.addView(headTitle);
        tl.addView(headHint);
        head.addView(tl, Ui.lp(0, Ui.WRAP, 1));
        projChip = Ui.text(this, "", 13, Ui.TXT, true);
        projChip.setSingleLine(true);
        projChip.setEllipsize(android.text.TextUtils.TruncateAt.END);
        projChip.setMaxWidth(Ui.dp(rail ? 260 : 130));
        projChip.setPadding(Ui.dp(12), Ui.dp(7), Ui.dp(14), Ui.dp(7));
        projChip.setBackground(Ui.round(Ui.CHIP, 18, Ui.STROKE, 1));
        projChip.setOnClickListener(v -> go(GAMES, 1));
        head.addView(projChip, Ui.lpm(Ui.WRAP, Ui.WRAP, 8, 0, 0, 0));
        avatar = Ui.text(this, "S", 15, 0xFFFFFFFF, true);
        avatar.setGravity(Ui.G_CENTER);
        avatar.setOnClickListener(v -> go(PROFILE, 0));
        head.addView(avatar, Ui.lpm(Ui.dp(38), Ui.dp(38), 10, 0, 0, 0));
        main.addView(head);

        subBar = Ui.row(this);
        subBar.setGravity(Ui.G_START | Ui.G_BOTTOM);
        HorizontalScrollView sh = new HorizontalScrollView(this);
        sh.setHorizontalScrollBarEnabled(false);
        sh.addView(subBar);
        sh.setPadding(Ui.dp(rail ? 16 : 6), Ui.dp(4), Ui.dp(8), 0);
        main.addView(sh);
        View line = new View(this);
        line.setBackgroundColor(Ui.STROKE);
        main.addView(line, Ui.lp(Ui.MATCH, Math.max(1, Ui.dp(1))));
        main.addView(content, Ui.lp(Ui.MATCH, 0, 1));

        LinearLayout nav = rail ? Ui.col(this) : Ui.row(this);
        nav.setBackgroundColor(0xFF0B0E14);
        if (rail) {
            nav.setGravity(Ui.G_CENTER_H);
            nav.setPadding(0, Ui.dp(14), 0, Ui.dp(10));
            ImageView logo = new ImageView(this);
            try { logo.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager())); } catch (Exception ignored) {}
            nav.addView(logo, Ui.lpm(Ui.dp(46), Ui.dp(46), 0, 0, 0, 14));
        }
        for (int i = 0; i < 8; i++) {
            final int k = i;
            LinearLayout it = Ui.col(this);
            it.setGravity(Ui.G_CENTER);
            it.setPadding(Ui.dp(4), Ui.dp(rail ? 8 : 6), Ui.dp(4), Ui.dp(rail ? 8 : 5));
            Icons.IconView iv = new Icons.IconView(this, i, Ui.SUB);
            it.addView(iv, Ui.lp(Ui.dp(rail ? 26 : 22), Ui.dp(rail ? 26 : 22)));
            TextView t = Ui.text(this, SEC[i], rail ? 11.5f : 10.5f, Ui.SUB, false);
            t.setGravity(Ui.G_CENTER);
            t.setSingleLine(true);
            it.addView(t, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 4, 0, 0));
            it.setOnClickListener(v -> go(k, k == sec && stack.isEmpty() ? sub : lastSub[k]));
            railIcons[i] = iv;
            railLabels[i] = t;
            railItems[i] = it;
            if (rail) nav.addView(it, Ui.lpm(Ui.dp(84), Ui.WRAP, 0, 2, 0, 2));
            else nav.addView(it, Ui.lp(Ui.dp(76), Ui.WRAP));
        }
        if (rail) {
            root.addView(nav, Ui.lp(Ui.dp(96), Ui.MATCH));
            View sep = new View(this);
            sep.setBackgroundColor(Ui.STROKE);
            root.addView(sep, Ui.lp(Math.max(1, Ui.dp(1)), Ui.MATCH));
            root.addView(main, Ui.lp(0, Ui.MATCH, 1));
        } else {
            root.addView(main, Ui.lp(Ui.MATCH, 0, 1));
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setBackgroundColor(0xFF0B0E14);
            hs.addView(nav);
            root.addView(hs, Ui.lp(Ui.MATCH, Ui.WRAP));
        }
        updateHeader();
    }

    void markRail() {
        for (int i = 0; i < 8; i++) {
            boolean on = i == sec;
            railIcons[i].setColor(on ? 0xFFFFFFFF : Ui.SUB);
            railLabels[i].setTextColor(on ? Ui.TXT : Ui.SUB);
            railItems[i].setBackground(on ? Ui.round(Ui.SEL, 16, 0, 0) : null);
        }
    }

    void buildSubBar() {
        subBar.removeAllViews();
        String[] subs = SUBS[sec];
        for (int i = 0; i < subs.length; i++) {
            final int k = i;
            LinearLayout c = Ui.col(this);
            c.setGravity(Ui.G_CENTER_H);
            boolean on = i == sub && stack.isEmpty();
            TextView t = Ui.text(this, subs[i], 15, on ? Ui.TXT : Ui.SUB, on);
            t.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
            c.addView(t);
            View u = new View(this);
            u.setBackground(Ui.round(on ? Ui.ACC : 0x00000000, 2, 0, 0));
            c.addView(u, Ui.lp(Ui.MATCH, Ui.dp(3)));
            c.setOnClickListener(v -> go(sec, k));
            subBar.addView(c);
        }
    }

    public void updateHeader() {
        if (headTitle == null) return;
        Scr top = stack.isEmpty() ? null : stack.get(stack.size() - 1);
        headTitle.setText(SEC[sec]);
        String h = HINT[sec];
        if (sec == EDIT && editor != null && stack.isEmpty()) h = editor.fmt.name + " " + editor.fmt.size + " · " + editor.fmt.use;
        if (top != null && top.title() != null) h = top.title() + (top.subtitle() != null ? " · " + top.subtitle() : "");
        headHint.setText(h);
        projChip.setText(proj.shownName().isEmpty() ? "◆  Проект не выбран" : "◆  " + proj.shownName());
        String nick = prefs.getString("sgdb_nick", "");
        boolean in = !prefs.getString("sgdb_key", "").isEmpty();
        avatar.setText(in ? (nick.isEmpty() ? "S" : nick.substring(0, 1).toUpperCase()) : "?");
        avatar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, in ? new int[]{0xFF3D8BFF, 0xFF8B5CF6} : new int[]{0xFF2A303C, 0xFF20252F}));
        ((GradientDrawable) avatar.getBackground()).setCornerRadius(Ui.dp(19));
    }

    // ------------------------------------------------------------------ navigation

    /** Opens a section and one of its submenu items (the back stack is dropped). */
    public void go(int s, int k) {
        if (s < 0 || s >= 8) s = GAMES;
        if (k < 0 || k >= SUBS[s].length) k = 0;
        for (Scr x : stack) x.onHide();
        stack.clear();
        Scr cur = current();
        if (cur != null) cur.onHide();
        sec = s;
        sub = k;
        lastSub[s] = k;
        prefs.edit().putInt("last_sec", s).apply();
        if (s == CHAT) prefs.edit().putInt("chat_sub", k).apply();
        markRail();
        buildSubBar();
        Scr n = screenFor(s, k);
        updateHeader();
        show(n);
    }

    Scr shown;

    Scr current() { return shown; }

    Scr screenFor(int s, int k) {
        if (s == EDIT) {
            if (editor == null) {
                Fmt f = Fmt.byId(prefs.getString("edit_fmt", "grid"));
                editor = new EditScr(this, f == null ? Fmt.GRID : f);
                editor.embedded = true;
            }
            editor.tab = EDIT_TABS[k];
            if (editSub != null) { editor.setSub(editor.tab, editSub); editSub = null; }
            return editor;
        }
        String key = s + ":" + k;
        Scr x = cache.get(key);
        if (x != null) return x;
        switch (s) {
            case GAMES: x = k == 0 ? new LibraryScr(this) : new RecentScr(this); break;
            case ADD: x = new AddScr(this, null, k == 0 ? "photo" : k == 1 ? "frame" : "logo", null); break;
            case LIB:
                if (k == 0) x = new FramesLibScr(this);
                else { LogoLibScr ll = new LogoLibScr(this, editFmt()); ll.library = true; x = ll; }
                break;
            case CHAT: x = k == 0 ? new CreateScr(this) : k == 1 ? new AiKeysScr(this) : new WebChatScr(this); break;
            case EXPORT: x = k == 0 ? new SiteExportScr(this) : new ExportScr(this); break;
            case PROFILE: x = k == 0 ? new ProfileScr(this) : new UploadsScr(this); break;
            default: x = new SettingsScr(this, k);
        }
        x.embedded = true;
        if (s != ADD && s != LIB) cache.put(key, x);   // add/library screens start fresh each time
        return x;
    }

    /** Format the constructor works on. */
    public Fmt editFmt() { return editor != null ? editor.fmt : (Fmt.byId(prefs.getString("edit_fmt", "grid")) == null ? Fmt.GRID : Fmt.byId(prefs.getString("edit_fmt", "grid"))); }

    /** Old tab numbers (1.x): 0 games, 1 chat, 2 export, 3 settings. */
    public void showTab(int k) { go(k == 1 ? CHAT : k == 2 ? EXPORT : k == 3 ? CHAT : GAMES, k == 3 ? 1 : 0); }

    public void home(int k) { showTab(k); }

    public void push(Scr s) {
        Scr cur = current();
        if (cur != null) cur.onHide();
        stack.add(s);
        buildSubBar();
        updateHeader();
        show(s);
    }

    /** Swaps the top pushed screen for another one (same place in the back stack). */
    public void replace(Scr s) {
        if (!stack.isEmpty()) stack.remove(stack.size() - 1).onHide();
        stack.add(s);
        buildSubBar();
        updateHeader();
        show(s);
    }

    public void pop() {
        if (stack.isEmpty()) return;
        stack.remove(stack.size() - 1).onHide();
        buildSubBar();
        updateHeader();
        show(stack.isEmpty() ? screenFor(sec, sub) : stack.get(stack.size() - 1));
    }

    /** A picker screen finished: back if it was pushed, otherwise open the constructor on the given tab. */
    public void done(Scr s, Fmt f, String tab) {
        if (stack.contains(s)) { pop(); return; }
        openEditor(f, tab);
    }

    public void openEditor(Fmt f) { openEditor(f, null); }

    /** A logo was chosen or made: back to the pushing screen, or straight to its animation in the constructor (no dialog).
     *  where: "glogo" — a game logo, "mylogo" — own picture or text. */
    public void logoReady(Scr s, Fmt target, String where) {
        if (s != null && stack.contains(s)) { if (sec == EDIT) editSub = "anim"; pop(); return; }
        openEditor(target == null || target.isLogo() ? firstCover() : target, where + ":anim");
    }

    /** a submenu of «Лого игры» / «Лого» to open with the next constructor tab */
    String editSub;

    /** Opens the constructor for a format (and tab). */
    public void openEditor(Fmt f, String tab) {
        if (f == null || f.isLogo()) f = firstCover();
        prefs.edit().putString("edit_fmt", f.id).apply();
        if (editor != null) editor.fmt = f;
        int k = lastSub[EDIT];
        if (tab != null && tab.indexOf(':') > 0) { editSub = tab.substring(tab.indexOf(':') + 1); tab = tab.substring(0, tab.indexOf(':')); }
        if (tab != null) for (int i = 0; i < EDIT_TABS.length; i++) if (EDIT_TABS[i].equals(tab)) k = i;
        Proj.Item it = proj.item(f);
        if (tab == null && (it == null || it.src == null)) k = 0;
        go(EDIT, k);
    }

    /** First format that has a picture (grid if none). */
    public Fmt firstCover() {
        for (Fmt f : Fmt.ALL) { Proj.Item it = proj.item(f); if (it != null && it.src != null && !f.isLogo()) return f; }
        return Fmt.GRID;
    }

    /** Rebuilds the visible screen (after its data changed). */
    public void refresh() {
        Scr s = current();
        if (s != null) { s.cached = null; show(s); }
        updateHeader();
    }

    void show(Scr s) {
        shown = s;
        content.removeAllViews();
        View v = s.view();
        if (v.getParent() != null) ((android.view.ViewGroup) v.getParent()).removeView(v);
        content.addView(v, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        s.onShow();
    }

    @Override
    public void onBackPressed() {
        Scr cur = current();
        if (cur != null && cur.onBack()) return;
        if (!stack.isEmpty()) pop();
        else if (sec != GAMES) go(GAMES, 0);
        else super.onBackPressed();
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        boolean wasRail = rail(), wasWide = Ui.wide();
        Ui.screenDp = getResources().getDisplayMetrics().widthPixels / Ui.density;
        if (wasRail != rail() || wasWide != Ui.wide()) {
            for (Scr s : cache.values()) s.cached = null;
            for (Scr s : stack) s.cached = null;
            if (editor != null) editor.cached = null;
            buildShell();
            setContentView(root);
            markRail();
            buildSubBar();
            updateHeader();
            show(stack.isEmpty() ? screenFor(sec, sub) : stack.get(stack.size() - 1));
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        handleIntent(i);
    }

    /** "Поделиться → Cover Studio": a picture from Gemini, the gallery, etc. */
    void handleIntent(Intent i) {
        if (i == null || !"android.intent.action.SEND".equals(i.getAction())) return;
        Object o = i.getParcelableExtra("android.intent.extra.STREAM");
        if (!(o instanceof Uri)) return;
        final Uri u = (Uri) o;
        Net.IO.execute(() -> {
            try {
                byte[] d = Img.readAll(getContentResolver().openInputStream(u));
                Net.UI.post(() -> push(new AddScr(this, null, "photo", d)));
            } catch (Exception e) { toast("Не удалось открыть картинку"); }
        });
        setIntent(new Intent());
    }

    // ------------------------------------------------------------------ picking files

    public interface Picked { void got(byte[] data); }

    Picked picked;

    public void pickImage(Picked cb) {
        picked = cb;
        Intent i = new Intent("android.intent.action.GET_CONTENT");
        i.setType("image/*");
        i.addCategory("android.intent.category.OPENABLE");
        try { startActivityForResult(Intent.createChooser(i, "Выберите картинку"), 101); } catch (Exception e) { toast("Нет приложения для выбора картинок"); }
    }

    android.webkit.ValueCallback webFiles;

    public interface PickedNamed { void got(byte[] data, String name); }

    PickedNamed pickedNamed;

    /** Any file from the device, with its name (own fonts, own animations). */
    public void pickFile(String title, PickedNamed cb) {
        pickedNamed = cb;
        Intent i = new Intent("android.intent.action.GET_CONTENT");
        i.setType("*/*");
        i.addCategory("android.intent.category.OPENABLE");
        try { startActivityForResult(Intent.createChooser(i, L.t(title)), 104); } catch (Exception e) { toast("Нет приложения для выбора файлов"); }
    }

    public interface PickedMany { void got(java.util.List<byte[]> data); }

    PickedMany pickedMany;

    /** Several pictures at once (for example, a pack of frames). */
    public void pickImages(PickedMany cb) {
        pickedMany = cb;
        Intent i = new Intent("android.intent.action.GET_CONTENT");
        i.setType("image/*");
        i.addCategory("android.intent.category.OPENABLE");
        i.putExtra("android.intent.extra.ALLOW_MULTIPLE", true);
        try { startActivityForResult(Intent.createChooser(i, "Выберите картинки"), 103); } catch (Exception e) { toast("Нет приложения для выбора картинок"); }
    }

    /** the next file for a site upload form (set by Экспорт when the API did not take a picture) */
    java.io.File siteFile;
    long siteFileAt;

    public void offerToSite(java.io.File f) { siteFile = f; siteFileAt = System.currentTimeMillis(); }

    /** File picker for upload buttons on web pages (SteamGridDB "Add Images"). */
    @SuppressWarnings("rawtypes")
    public boolean chooseFilesForWeb(android.webkit.ValueCallback cb, boolean multi) {
        // a file prepared by Экспорт → «Через сайт» goes straight into the site's form (nothing saved to the tablet)
        if (siteFile != null && siteFile.exists() && System.currentTimeMillis() - siteFileAt < 20 * 60 * 1000L) {
            Uri[] u = new Uri[]{Uri.fromFile(siteFile)};
            siteFile = null;
            cb.onReceiveValue(u);
            toast("Файл подставлен из приложения");
            return true;
        }
        siteFile = null;
        if (webFiles != null) webFiles.onReceiveValue(null);
        webFiles = cb;
        Intent i = new Intent("android.intent.action.GET_CONTENT");
        i.setType("image/*");
        i.addCategory("android.intent.category.OPENABLE");
        if (multi) i.putExtra("android.intent.extra.ALLOW_MULTIPLE", true);
        try {
            startActivityForResult(Intent.createChooser(i, "Файл для SteamGridDB"), 102);
            toast("Готовые обложки — в папке Загрузки/SteamGrid");
            return true;
        } catch (Exception e) {
            webFiles = null;
            toast("Нет приложения для выбора файлов");
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    @Override
    protected void onActivityResult(int code, int res, Intent data) {
        super.onActivityResult(code, res, data);
        if (code == 102) {
            Uri[] out = null;
            if (res == -1 && data != null) {
                android.content.ClipData cd = data.getClipData();
                if (cd != null && cd.getItemCount() > 0) {
                    out = new Uri[cd.getItemCount()];
                    for (int k = 0; k < out.length; k++) out[k] = cd.getItemAt(k).getUri();
                } else if (data.getData() != null) out = new Uri[]{data.getData()};
            }
            if (webFiles != null) webFiles.onReceiveValue(out);   // null on cancel lets the page open the picker again
            webFiles = null;
            return;
        }
        if (code == 104) {
            final PickedNamed cbn = pickedNamed;
            pickedNamed = null;
            if (res != -1 || data == null || data.getData() == null || cbn == null) return;
            final Uri u = data.getData();
            Net.IO.execute(() -> {
                String name = "";
                try (android.database.Cursor c = getContentResolver().query(u, null, null, null, null)) {
                    if (c != null && c.moveToFirst()) { int k = c.getColumnIndex("_display_name"); if (k >= 0) name = c.getString(k); }
                } catch (Exception ignored) {}
                if (name == null || name.isEmpty()) name = u.getLastPathSegment() == null ? "file" : u.getLastPathSegment();
                try {
                    final byte[] d = Img.readAll(getContentResolver().openInputStream(u));
                    final String n = name;
                    Net.UI.post(() -> cbn.got(d, n));
                } catch (Exception e) { toast("Не удалось прочитать файл"); }
            });
            return;
        }
        if (code == 103) {
            final PickedMany cbm = pickedMany;
            pickedMany = null;
            if (res != -1 || data == null || cbm == null) return;
            final java.util.List<Uri> us = new java.util.ArrayList<>();
            android.content.ClipData cd = data.getClipData();
            if (cd != null) for (int k = 0; k < cd.getItemCount(); k++) us.add(cd.getItemAt(k).getUri());
            else if (data.getData() != null) us.add(data.getData());
            Net.IO.execute(() -> {
                final java.util.List<byte[]> got = new java.util.ArrayList<>();
                for (Uri u : us) { try { got.add(Img.readAll(getContentResolver().openInputStream(u))); } catch (Exception ignored) {} }
                Net.UI.post(() -> cbm.got(got));
            });
            return;
        }
        if (code != 101 || res != -1 || data == null || data.getData() == null || picked == null) return;
        final Uri u = data.getData();
        final Picked cb = picked;
        picked = null;
        Net.IO.execute(() -> {
            try {
                byte[] d = Img.readAll(getContentResolver().openInputStream(u));
                Net.UI.post(() -> cb.got(d));
            } catch (Exception e) { toast("Не удалось прочитать файл"); }
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        Net.UI.removeCallbacks(saver);
        Net.SAVE.execute(() -> proj.save());
    }

    // ------------------------------------------------------------------ small helpers

    public void toast(final String s) { Net.UI.post(() -> Toast.makeText(this, L.t(s), 1).show()); }

    public void alert(String title, String msg) {
        new AlertDialog.Builder(this).setTitle(L.t(title)).setMessage(L.t(msg)).setPositiveButton("OK", null).show();
    }

    public void confirm(String title, String msg, String yes, Runnable r) {
        new AlertDialog.Builder(this).setTitle(L.t(title)).setMessage(L.t(msg)).setPositiveButton(L.t(yes), (d, w) -> r.run()).setNegativeButton(L.t("Отмена"), null).show();
    }

    public interface Pick { void at(int i); }

    public interface Text { void got(String s); }

    /** A dialog with a text field (Save / Cancel, and an optional third action). */
    public void ask(String title, String msg, String value, Text ok, String third, Runnable thirdRun) {
        final android.widget.EditText e = new android.widget.EditText(this);
        e.setText(value);
        e.setSingleLine(true);
        e.setSelectAllOnFocus(true);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(Ui.dp(22), Ui.dp(4), Ui.dp(22), 0);
        box.addView(e);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(L.t(title)).setMessage(L.t(msg)).setView(box)
                .setPositiveButton(L.t("Сохранить"), (d, w) -> ok.got(e.getText().toString().trim()))
                .setNegativeButton(L.t("Отмена"), null);
        if (third != null) b.setNeutralButton(L.t(third), (d, w) -> thirdRun.run());
        b.show();
    }

    /** A dialog with a text field and an own button name (for example «Открыть»). */
    public void ask(String title, String msg, String value, String okName, Text ok) {
        final android.widget.EditText e = new android.widget.EditText(this);
        e.setText(value);
        e.setSingleLine(true);
        e.setHint("https://…");
        e.setInputType(0x11);                                           // TYPE_TEXT_VARIATION_URI
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(Ui.dp(22), Ui.dp(4), Ui.dp(22), 0);
        box.addView(e);
        new AlertDialog.Builder(this).setTitle(L.t(title)).setMessage(L.t(msg)).setView(box)
                .setPositiveButton(L.t(okName), (d, w) -> ok.got(e.getText().toString().trim()))
                .setNegativeButton(L.t("Отмена"), null).show();
    }

    /** A list to pick one item from. */
    public void menu(String title, String[] items, Pick cb) {
        new AlertDialog.Builder(this).setTitle(L.t(title)).setItems(L.t(items), (d, w) -> cb.at(w)).setNegativeButton(L.t("Отмена"), null).show();
    }

    /** Dialog with two actions. */
    public void choose(String title, String msg, String a1, Runnable r1, String a2, Runnable r2) {
        new AlertDialog.Builder(this).setTitle(L.t(title)).setMessage(L.t(msg)).setPositiveButton(L.t(a1), (d, w) -> r1.run())
                .setNeutralButton(L.t(a2), (d, w) -> r2.run()).setNegativeButton(L.t("Позже"), null).show();
    }

    final Runnable saver = () -> Net.SAVE.execute(() -> proj.save());

    /** Saves shortly after the last change (changes in a row are written once). */
    public void saveProject() {
        Net.UI.removeCallbacks(saver);
        Net.UI.postDelayed(saver, 700);
        updateHeader();
    }

    public void openUrl(String url) {
        try { startActivity(new Intent("android.intent.action.VIEW", Uri.parse(url))); } catch (Exception e) { toast("Не удалось открыть ссылку"); }
    }

    public Sgdb sgdb() { return new Sgdb(prefs.getString("sgdb_key", "")); }
}
