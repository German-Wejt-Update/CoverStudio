package com.coverstudio;

import android.view.View;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * SteamGridDB account inside the app: the site's own login (through Steam) in a web view.
 * When the API page is open, the user's API key is picked up from the page automatically.
 */
public class AccountScr extends Scr {
    static final String API_PAGE = Sgdb.SITE + "/profile/preferences/api";
    /** open the signed-in user's own profile page (sign in first if needed) */
    public static final String PROFILE = "profile";
    final String start;
    WebView web;
    TextView status;
    boolean done;

    public AccountScr(App a) { this(a, API_PAGE); }

    public AccountScr(App a, String url) {
        super(a);
        start = url;
    }

    boolean profileMode() { return PROFILE.equals(start); }

    /** «Добавить с SteamGridDB»: what a taken picture becomes is already chosen in «Добавить» — it goes straight there */
    App.Picked onTake;
    String takeFor, searchHint, siteType;
    int gen;

    /** hint — «Поиск фото» / «Поиск рамок» / «Поиск лого»; type — the site's section of a game: grids, heroes, logos, icons */
    public static AccountScr forAdd(App a, String what, String hint, String type, App.Picked cb) {
        AccountScr s = new AccountScr(a, Sgdb.SITE);
        s.takeFor = what;
        s.searchHint = hint;
        s.siteType = type;
        s.onTake = cb;
        return s;
    }

    String profileUrl() { return a.prefs.getString("sgdb_profile", ""); }

    /** Goes to the user's profile page: known address, or found from the site's menu. */
    void openProfile() {
        String u = profileUrl();
        if (!u.isEmpty()) { web.loadUrl(u); return; }
        status.setText("Открываю ваш профиль…");
        web.loadUrl(Sgdb.SITE);
    }

    void findProfileLink() {
        // only the signed-in user's own menu (next to «Logout») or the site's header — not the uploaders shown on the page
        String js = "(function(){function ok(h){return h&&h.indexOf('preferences')<0&&/\\/profile\\/[^\\/?#]+/.test(h);}"
                + "var lo=document.querySelectorAll('a[href*=\"logout\"],form[action*=\"logout\"]');"
                + "for(var i=0;i<lo.length;i++){var c=lo[i];for(var k=0;k<5;k++){c=c.parentElement;if(!c||c.tagName=='BODY'||c.tagName=='MAIN')break;"
                + "var a=c.querySelectorAll('a[href*=\"/profile/\"]');for(var j=0;j<a.length;j++)if(ok(a[j].href))return a[j].href;}}"
                + "var hs=document.querySelectorAll('header a[href*=\"/profile/\"],nav a[href*=\"/profile/\"]');"
                + "for(var i=0;i<hs.length;i++)if(ok(hs[i].href))return hs[i].href;return '';})()";
        web.evaluateJavascript(js, v -> {
            String u = v == null ? "" : String.valueOf(v).replace("\"", "").trim();
            if (u.startsWith("http") && u.contains("/profile/")) {
                a.prefs.edit().putString("sgdb_profile", u).apply();
                if (!touched) web.loadUrl(u);                 // the user is already browsing (search…): stay where they are
            } else if (!touched && profileTries++ < 6) web.postDelayed(this::findProfileLink, 1500);
            else status.setText("Не нашёл ссылку на профиль — откройте его в меню сайта (аватар справа вверху).");
        });
    }

    int profileTries;
    /** the user has touched the page: from now on the app does not navigate by itself */
    boolean touched;

    /** an address of a picture file (not a page) */
    static boolean isPicture(String url) {
        return url.startsWith("data:image") || url.matches("(?i)https?://[^?#]+\\.(png|jpe?g|webp|gif|ico)([?#].*)?$");
    }

    static final String[] TAKE = {"Обложка Grid · 600×900", "Обложка Wide · 920×430", "Hero · 1920×620", "Квадрат · 1024×1024",
            "Лого — для текущего проекта", "Иконка", "Рамка или плашка — «Удалить фон» → «Сделать шаблон»"};

    /** «Взять в приложение»: the picture is downloaded (with the site's cookies) and becomes what the user picks. */
    void takeFromSite(final String url) {
        status.setText("Беру картинку с сайта…");
        status.setTextColor(Ui.SUB);
        Net.IO.execute(() -> {
            byte[] d = null;
            try {
                if (url.startsWith("data:")) d = android.util.Base64.decode(url.substring(url.indexOf(',') + 1), 0);
                else {
                    java.util.Map<String, String> h = new java.util.HashMap<>();
                    String ck = CookieManager.getInstance().getCookie(url);
                    if (ck != null) h.put("Cookie", ck);
                    h.put("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36");
                    Net.Resp r = Net.request("GET", url, h, null, null, 15000, 60000, new Net.Call());
                    if (r.code == 200) d = r.body;
                }
            } catch (Exception ignored) {}
            final byte[] fd = d;
            Net.UI.post(() -> {
                if (fd == null || Img.decode(fd, 64) == null) {
                    status.setText("Не удалось взять картинку — откройте её на сайте и попробуйте ещё раз.");
                    status.setTextColor(Ui.WARN);
                    return;
                }
                if (onTake != null) {
                    if (url.contains("/thumb/")) a.toast("Это уменьшенная копия: для полного размера откройте картинку на сайте и возьмите её там.");
                    final App.Picked cb = onTake;
                    a.pop();
                    cb.got(fd);
                    return;
                }
                status.setText(url.contains("/thumb/") ? "Это уменьшенная копия: для полного размера откройте картинку на сайте и возьмите её там." : "Картинка получена — выберите, чем она станет.");
                status.setTextColor(url.contains("/thumb/") ? Ui.WARN : Ui.OK);
                a.menu("Взять в приложение", TAKE, i -> {
                    if (i == 6) {
                        android.graphics.Bitmap b = Img.decode(fd, 2400);
                        if (b == null) { a.toast("Не удалось открыть картинку"); return; }
                        Fmt f = a.editor != null && a.editor.fmt != null && !a.editor.fmt.isLogo() ? a.editor.fmt : Fmt.GRID;
                        a.push(new BgEraseScr(a, f, b));
                        return;
                    }
                    Fmt f = i == 0 ? Fmt.GRID : i == 1 ? Fmt.WIDE : i == 2 ? Fmt.HERO : i == 3 ? Fmt.SQUARE : i == 4 ? Fmt.LOGO : Fmt.ICON;
                    a.push(new ConvertScr(a, f, f.isLogo() ? "logo" : "photo", fd));
                });
            });
        });
    }

    /** back in the site's pages; with nothing to go back to, the start page opens again */
    void goBack() {
        if (web == null) return;
        if (web.canGoBack()) web.goBack();
        else if (profileMode() && !a.prefs.getString("sgdb_key", "").isEmpty()) { profileTries = 0; openProfile(); }
        else web.loadUrl(profileMode() ? API_PAGE : start);
    }

    /** the device's Back button goes back in the site first */
    @Override
    public boolean onBack() {
        if (web != null && web.canGoBack()) { web.goBack(); return true; }
        return false;
    }

    @Override
    protected boolean rebuildOnShow() { return false; }

    @Override
    protected String title() { return "SteamGridDB"; }

    @Override
    protected String subtitle() { return start.equals(API_PAGE) ? "вход через Steam · ключ подхватится сам" : "сайт"; }

    @Override
    protected View build() {
        LinearLayout l = Ui.col(a);
        boolean haveKey = !a.prefs.getString("sgdb_key", "").isEmpty();
        status = Ui.text(a, "", 13, Ui.SUB, false);
        idleText(haveKey);
        status.setPadding(Ui.dp(16), 0, Ui.dp(16), Ui.dp(6));
        l.addView(status);
        LinearLayout r = Ui.row(a);
        r.setPadding(Ui.dp(16), 0, Ui.dp(16), Ui.dp(8));
        TextView api = Ui.small(a, "Страница ключа", false), home = Ui.small(a, "Главная сайта", false), paste = Ui.small(a, "Вставить ключ из буфера", false);
        api.setOnClickListener(v -> web.loadUrl(API_PAGE));
        home.setOnClickListener(v -> web.loadUrl(Sgdb.SITE));
        paste.setOnClickListener(v -> pasteKey());
        // refresh the page: round arrows right after «Главная сайта» (new uploads show up)
        FramePages.RefreshBtn reload = new FramePages.RefreshBtn(a);
        reload.setOnClickListener(v -> web.reload());
        r.setGravity(Ui.G_CENTER_V);
        if (haveKey && profileMode()) {
            TextView me = Ui.small(a, "Мой профиль", true), back = Ui.small(a, "←", false);
            me.setOnClickListener(v -> { profileTries = 0; openProfile(); });
            back.setOnClickListener(v -> goBack());
            r.addView(back);
            Ui.addGapped(r, me, 8);
            Ui.addGapped(r, home, 8);
            Ui.addGapped(r, reload, 8);
        } else {
            // back / refresh here too: a page error never leaves you stuck
            TextView back = Ui.small(a, "←", false);
            back.setOnClickListener(v -> goBack());
            r.addView(back);
            Ui.addGapped(r, api, 8);
            Ui.addGapped(r, home, 8);
            Ui.addGapped(r, reload, 8);
            Ui.addGapped(r, paste, 8);
        }
        l.addView(Ui.strip(a, r));
        final LinearLayout games = Ui.col(a);
        if (takeFor != null) {
            // search line: find a game — its pictures of this kind open on the site
            final FramePages.SearchPill search = new FramePages.SearchPill(a, searchHint);
            l.addView(search, Ui.lpm(Ui.MATCH, Ui.WRAP, 16, 0, 16, 6));
            l.addView(games, Ui.lpm(Ui.MATCH, Ui.WRAP, 16, 0, 16, 6));
            search.input.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence x, int st, int n, int af) {}

                public void onTextChanged(CharSequence x, int st, int b, int n) {}

                public void afterTextChanged(android.text.Editable e) {
                    final String t = e.toString().trim();
                    final int my = ++gen;
                    if (t.isEmpty()) { games.removeAllViews(); idleText(!a.prefs.getString("sgdb_key", "").isEmpty()); return; }
                    Net.UI.postDelayed(() -> {
                        if (my == gen) FramePages.findGames(a, t, games, status, g -> {
                            touched = true;
                            web.loadUrl(Sgdb.SITE + "/game/" + g.id + "/" + siteType);
                        });
                    }, 450);
                }
            });
        }
        web = new WebView(a);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(new WebViewClient() {
            /** a link straight to a picture file (the site's green download button): take it into the app instead of just showing it */
            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                if (url != null && isPicture(url)) { takeFromSite(url); return true; }
                return false;
            }

            @Override
            @SuppressWarnings("deprecation")
            public void onReceivedError(WebView v, int code, String desc, String url) {
                status.setText("Страница не открылась — нажмите «←», чтобы вернуться, или круглые стрелки, чтобы повторить.");
                status.setTextColor(Ui.WARN);
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                boolean key = !a.prefs.getString("sgdb_key", "").isEmpty();
                if (isApi(url)) { grabKey(); return; }      // key page: always pick up the key shown (a new one replaces the old)
                if (profileMode() && key) {
                    if (profileUrl().isEmpty() && url != null && !url.contains("/profile/")) findProfileLink();
                    boolean prof = url != null && url.contains("/profile/") && !url.contains("preferences");
                    status.setText(prof ? "Ваш профиль SteamGridDB · загрузки, избранное, коллекции" : "SteamGridDB");
                    if (prof && url.equals(profileUrl()))
                        web.evaluateJavascript("(function(){var h=document.querySelector('h1,h2');return h?h.innerText:'';})()", n -> {
                            String nick = n == null ? "" : String.valueOf(n).replace("\"", "").trim();
                            if (nick.length() > 0 && nick.length() < 40 && !nick.equalsIgnoreCase("null")) { a.prefs.edit().putString("sgdb_nick", nick).apply(); a.updateHeader(); }
                        });
                    status.setTextColor(Ui.SUB);
                    return;
                }
                if (isApi(url)) grabKey();
                else if (!done) idleText(key);
            }
        });
        // the site's own "Add Images" buttons need a file picker
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.setOnTouchListener((v, e) -> { touched = true; if (!v.hasFocus()) v.requestFocus(); return false; });
        // the site's green download button: its picture goes into the app (also when the site makes it as a blob)
        web.addJavascriptInterface(new Object() {
            @android.webkit.JavascriptInterface
            public void take(String dataUrl) { if (dataUrl != null && dataUrl.startsWith("data:image")) Net.UI.post(() -> takeFromSite(dataUrl)); }
        }, "CoverStudioTake");
        // pictures from the site go straight into the app (no saving to the device's Downloads)
        web.setOnLongClickListener(v -> {
            WebView.HitTestResult h = web.getHitTestResult();
            if (h == null) return false;
            int t = h.getType();
            if (t != 5 && t != 8) return false;       // IMAGE_TYPE, SRC_IMAGE_ANCHOR_TYPE
            String url = h.getExtra();
            if (url == null || url.isEmpty()) return false;
            takeFromSite(url);
            return true;
        });
        web.setDownloadListener((url, ua2, cd, mime, len) -> {
            if (url != null && url.startsWith("blob:")) {
                web.evaluateJavascript("fetch('" + url.replace("'", "") + "').then(function(r){return r.blob();}).then(function(b){var f=new FileReader();"
                        + "f.onload=function(){CoverStudioTake.take(f.result);};f.readAsDataURL(b);});", null);
                return;
            }
            if (url != null && (mime == null || mime.startsWith("image/") || isPicture(url))) takeFromSite(url);
            else a.toast("Этот файл не картинка — его нельзя взять в приложение");
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback cb, WebChromeClient.FileChooserParams p) {
                return a.chooseFilesForWeb(cb, p != null && p.getMode() == 1);
            }
        });
        l.addView(web, Ui.lp(Ui.MATCH, 0, 1));
        if (profileMode()) { if (haveKey) openProfile(); else web.loadUrl(API_PAGE); }
        else web.loadUrl(start);
        return l;
    }

    static boolean isApi(String url) { return url != null && url.contains("/profile/preferences/api"); }

    void idleText(boolean haveKey) {
        if (takeFor != null) {
            status.setText("Удержите картинку или нажмите на сайте кнопку скачивания — она сразу станет: " + takeFor);
            status.setTextColor(Ui.OK);
            return;
        }
        if (start.equals(API_PAGE) || profileMode())
            status.setText(haveKey ? "Ключ SteamGridDB уже сохранён ✓ Загружать можно здесь кнопкой сайта «Add Images» — ваши файлы лежат в «Загрузки/SteamGrid»."
                    : "Войдите через Steam на сайте. Когда откроется страница «API», ключ подхватится сам (если ключа нет — нажмите на сайте кнопку создания ключа).");
        else status.setText("Кнопка сайта «Add Images» открывает выбор файлов — готовые обложки лежат в «Загрузки/SteamGrid».");
        status.setTextColor(haveKey ? Ui.OK : Ui.SUB);
    }

    /** Takes a key the user copied on the site. */
    void pasteKey() {
        String t = "";
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService("clipboard");
            if (cm != null && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0)
                t = String.valueOf(cm.getPrimaryClip().getItemAt(0).coerceToText(a)).trim();
        } catch (Throwable ignored) {}
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[A-Za-z0-9]{24,64}").matcher(t);
        if (!m.find()) { status.setText("В буфере нет ключа — скопируйте его на странице «API» сайта."); status.setTextColor(Ui.WARN); return; }
        check(m.group());
    }

    /** «Обновить ключ»: open the key page and take the key shown there again, even if it is the saved one. */
    boolean forceKey;

    public void refreshKey() {
        if (web == null) return;
        forceKey = true;
        lastTried = "";
        done = false;
        status.setText("Обновляю ключ…");
        status.setTextColor(Ui.SUB);
        a.toast("Обновляю ключ…");
        web.loadUrl(API_PAGE);
    }

    /** Looks for a 32-character hex API key in the page text and input fields. */
    void grabKey() {
        String js = "(function(){var t=document.body?document.body.innerText:'';var i=document.querySelectorAll('input,code,pre');"
                + "for(var k=0;k<i.length;k++){t+=' '+(i[k].value||i[k].textContent||'');}"
                + "var m=t.match(/\\b[a-f0-9]{32}\\b/i);return m?m[0]:'';})()";
        web.evaluateJavascript(js, v -> {
            String key = v == null ? "" : String.valueOf(v).replace("\"", "").trim();
            if (forceKey && key.length() == 32) { forceKey = false; check(key); return; }
            if (key.length() == 32 && (key.equals(a.prefs.getString("sgdb_key", "")) || key.equals(lastTried))) {
                // already saved (or already refused): keep watching while the key page is open — the site may show a newer key
                if (isApi(web.getUrl())) web.postDelayed(this::grabKey, 2500);
                return;
            }
            if (key.length() != 32) {
                if (done) { if (isApi(web.getUrl())) web.postDelayed(this::grabKey, 2500); return; }
                if (!isApi(web.getUrl())) return;            // the user went elsewhere: stop looking
                status.setText("Страница ключа открыта, но ключ не виден — создайте его кнопкой на сайте или скопируйте и нажмите «Вставить ключ из буфера».");
                status.setTextColor(Ui.SUB);
                web.postDelayed(this::grabKey, 2500);
                return;
            }
            check(key);
        });
    }

    String lastTried = "";

    void check(final String key) {
        lastTried = key;
        final boolean hadKey = !a.prefs.getString("sgdb_key", "").isEmpty();
        {
            status.setText("Проверяю ключ…");
            Net.IO.execute(() -> {
                boolean ok = Sgdb.validKey(key);
                Net.UI.post(() -> {
                    if (!ok) {
                        status.setText("Ключ найден, но сайт его не принял — попробуйте создать новый.");
                        if (isApi(web.getUrl())) web.postDelayed(this::grabKey, 2500);
                        return;
                    }
                    done = true;
                    a.prefs.edit().putString("sgdb_key", key).apply();
                    status.setText("Вход выполнен ✓ Ключ API получен и сохранён на телефоне.");
                    status.setTextColor(Ui.OK);
                    a.toast("SteamGridDB: вход выполнен");
                    a.updateHeader();
                    if (embedded && !hadKey) { Net.UI.postDelayed(a::refresh, 1200); return; }   // the screen around it (Экспорт) shows the projects now
                    if (profileMode()) { profileTries = 0; openProfile(); }
                    else if (isApi(web.getUrl())) web.postDelayed(this::grabKey, 2500);
                });
            });
        }
    }

    @Override
    public void onHide() {
        CookieManager.getInstance().flush();
    }
}
