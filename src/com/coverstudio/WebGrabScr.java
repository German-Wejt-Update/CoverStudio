package com.coverstudio;

import android.util.Base64;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.URLUtil;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/**
 * A site inside the app for adding own text styles (fonts: Google Fonts, DaFont) or own animations made of CSS
 * keyframes — text animations from Animista, game logo animations from Animate.css. «Скачать в приложение» takes
 * the open font / the animation just played on the page.
 */
public class WebGrabScr extends Scr {
    static final int FONTS = 0, CSS_TEXT = 1, CSS_LOGO = 2;
    final int mode;
    final boolean fonts;
    final String[][] sites;
    WebView web;
    TextView status, save;
    android.widget.EditText urlBox;
    String site;
    /** the address to open first (a saved site, a typed one, or a built-in one) */
    final String start;

    public WebGrabScr(App a, int mode) { this(a, mode, null); }

    public WebGrabScr(App a, int mode, String start) {
        super(a);
        this.mode = mode;
        this.start = start;
        this.fonts = mode == FONTS;
        sites = fonts ? new String[][]{{"Google Fonts", "https://fonts.google.com/"}, {"DaFont", "https://www.dafont.com/"}}
                : mode == CSS_TEXT ? new String[][]{{"Animista · текст", "https://animista.net/play/text"}}
                : new String[][]{{"Animate.css", "https://animate.style/"}};
    }

    @Override
    protected String title() { return fonts ? "Стиль текста с сайта" : "Анимация с сайта"; }

    @Override
    protected boolean rebuildOnShow() { return false; }

    @Override
    public void onHide() { CookieManager.getInstance().flush(); }

    String hint() {
        return fonts ? "Откройте страницу шрифта и нажмите «Скачать в приложение» — регистрация не нужна. Форматы: TTF, OTF, ZIP."
                : "Выберите анимацию — она проиграется на образце — и нажмите «Скачать в приложение». Формат: CSS-анимация.";
    }

    /** «Мои сайты» of this screen: text styles, text animations or game logo animations */
    String kind() { return fonts ? MySites.FONTS : mode == CSS_TEXT ? MySites.ANIM_TEXT : MySites.ANIM_LOGO; }

    @Override
    protected View build() {
        site = start != null ? start : sites[0][1];
        LinearLayout l = Ui.col(a);
        LinearLayout r = Ui.row(a);
        r.setGravity(Ui.G_CENTER_V);
        r.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(4));
        // the address line: any site can be typed in
        urlBox = Ui.input(a, "Адрес сайта", false);
        urlBox.setSingleLine(true);
        urlBox.setText(site);
        urlBox.setInputType(0x11);                                     // TYPE_TEXT_VARIATION_URI
        urlBox.setImeOptions(2);                                       // IME_ACTION_GO
        urlBox.setSelectAllOnFocus(true);
        urlBox.setOnEditorActionListener((v, id, ev) -> {
            String u = MySites.normal(urlBox.getText().toString());
            if (!u.isEmpty()) { web.loadUrl(u); web.requestFocus(); }
            return true;
        });
        r.addView(urlBox, Ui.lp(0, Ui.WRAP, 1));
        TextView back = Ui.small(a, "←", false), done = Ui.small(a, "Готово", true);
        back.setOnClickListener(v -> { if (web.canGoBack()) web.goBack(); });
        done.setOnClickListener(v -> a.pop());
        // the app takes the open font / sticker itself: no searching for the site's buttons, no sign-in
        TextView grab = Ui.small(a, "Скачать в приложение", true);
        grab.setBackground(Ui.round(0xFF22C55E, 18, 0, 0));
        grab.setTextColor(0xFF06200F);
        grab.setOnClickListener(v -> grab());
        Ui.addGapped(r, back, 10);
        Ui.addGapped(r, grab, 8);
        Ui.addGapped(r, done, 12);
        l.addView(r, Ui.lp(Ui.MATCH, Ui.WRAP));
        // «☆ Сохранить в «Мои сайты»» and the hint / result line next to it
        LinearLayout r2 = Ui.row(a);
        r2.setGravity(Ui.G_CENTER_V);
        r2.setPadding(Ui.dp(16), Ui.dp(2), Ui.dp(18), Ui.dp(6));
        save = Ui.small(a, "☆ Сохранить в «Мои сайты»", false);
        save.setOnClickListener(v -> {
            String cur = curUrl();
            String had = MySites.find(kind(), cur);
            if (had != null) MySites.remove(kind(), java.util.Collections.singletonList(had));
            else { MySites.add(kind(), cur); a.toast(L.t("Сайт сохранён в «Мои сайты»")); }
            updateSave();
        });
        r2.addView(save);
        status = Ui.text(a, hint(), 12, Ui.SUB, false);
        status.setPadding(Ui.dp(14), 0, 0, 0);
        r2.addView(status, Ui.lp(0, Ui.WRAP, 1));
        l.addView(r2, Ui.lp(Ui.MATCH, Ui.WRAP));

        web = new WebView(a);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        String ua = s.getUserAgentString();
        if (ua != null) s.setUserAgentString(ua.replace("; wv", "").replaceAll("Version/[0-9.]+ ", ""));
        CookieManager.getInstance().setAcceptCookie(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return !(url != null && (url.startsWith("http://") || url.startsWith("https://")));
            }

            @Override
            public void onPageStarted(WebView v, String url, android.graphics.Bitmap fav) { pageAt(url); }

            @Override
            public void onPageFinished(WebView v, String url) {
                pageAt(url);
                if (!fonts) web.evaluateJavascript(HOOK, null);
            }
        });
        web.addJavascriptInterface(new Bridge(), "CSGrab");
        web.setDownloadListener((url, ua2, cd, mime, len) -> {
            final String name = URLUtil.guessFileName(url, cd, mime);
            if (url.startsWith("blob:") || url.startsWith("data:")) {
                // files the page makes itself (Google Fonts builds its ZIP this way): read by the page and passed over
                say(L.t("Забираю файл…"), Ui.SUB);
                web.evaluateJavascript("(function(u,n){fetch(u).then(function(r){return r.blob();}).then(function(b){var f=new FileReader();"
                        + "f.onload=function(){CSGrab.got(String(f.result).split(',')[1],n);};f.readAsDataURL(b);}).catch(function(e){CSGrab.fail(''+e);});})("
                        + q(url) + "," + q(name) + ")", null);
            } else fetch(url, name);
        });
        l.addView(web, Ui.lp(Ui.MATCH, 0, 1));
        web.loadUrl(site);
        updateSave();
        return l;
    }

    String curUrl() {
        String u = web == null ? null : web.getUrl();
        return u == null || u.isEmpty() ? site : u;
    }

    /** the address line follows the page; the star shows whether the site is in «Мои сайты» */
    void pageAt(String url) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) return;
        if (!urlBox.hasFocus()) urlBox.setText(url);
        updateSave();
    }

    void updateSave() {
        if (save == null) return;
        String cur = curUrl();
        String h = MySites.host(cur);
        // the built-in font sites are already in the row, they are not saved
        boolean built = false;
        for (String[] s : sites) if (fonts && MySites.host(s[1]).equals(h)) built = true;
        save.setVisibility(built || h.isEmpty() ? Ui.GONE : Ui.VISIBLE);
        boolean in = MySites.find(kind(), cur) != null;
        save.setText(L.t(in ? "★ В Моих сайтах" : "☆ Сохранить в «Мои сайты»"));
        save.setTextColor(in ? 0xFFFFC94A : Ui.TXT);
        save.setBackground(Ui.round(Ui.CHIP, 18, in ? 0xFFFFC94A : Ui.STROKE, in ? 1.5f : 1));
    }

    /** remembers the animation the page plays last (the one the user just picked) */
    static final String HOOK = "(function(){if(window.__csHook)return;window.__csHook=1;window.__csLast=null;"
            + "document.addEventListener('animationstart',function(e){try{var el=e.target,cs=getComputedStyle(el),r=el.getBoundingClientRect();"
            + "if(r.width<8||r.height<8)return;var ns=cs.animationName.split(','),ix=0;for(var i=0;i<ns.length;i++)if(ns[i].trim()==e.animationName)ix=i;"
            + "function at(s){var p=String(s).split(',');return (p[ix]||p[0]||'').trim();}"
            + "window.__csLast={name:e.animationName,dur:at(cs.animationDuration),tf:at(cs.animationTimingFunction),h:r.height,w:r.width};}catch(x){}},true);})()";

    /** the last played animation with its keyframes (or the style sheets to look in when the page can't read them) */
    static final String TAKE = "(function(){var L=window.__csLast;if(!L)return JSON.stringify({err:1});var css='',hrefs=[];"
            + "for(var i=0;i<document.styleSheets.length;i++){var s=document.styleSheets[i];try{var rs=s.cssRules;"
            + "for(var j=0;j<rs.length;j++){var r=rs[j];if(r.type==7&&r.name==L.name)css+=r.cssText+'\\n';}}catch(e){if(s.href)hrefs.push(s.href);}}"
            + "return JSON.stringify({name:L.name,dur:L.dur,tf:L.tf,h:L.h,css:css,hrefs:hrefs});})()";

    /** «Скачать в приложение» on an animation site: the animation just played on the page */
    void grabCss() {
        web.evaluateJavascript(TAKE, v -> {
            final String raw = String.valueOf(v);
            say(L.t("Забираю анимацию…"), Ui.SUB);
            Net.IO.execute(() -> {
                try {
                    Object o = new org.json.JSONTokener(raw).nextValue();
                    org.json.JSONObject j = new org.json.JSONObject(String.valueOf(o));
                    if (j.has("err")) throw new IllegalStateException();
                    String name = j.optString("name", ""), css = j.optString("css", "");
                    if (css.trim().isEmpty()) {
                        // style sheets from another address: read by the app
                        org.json.JSONArray hs = j.optJSONArray("hrefs");
                        StringBuilder sb = new StringBuilder();
                        for (int i = 0; hs != null && i < hs.length(); i++) {
                            try {
                                Net.Resp r = Net.request("GET", hs.getString(i), new HashMap<>(), null, null, 15000, 60000, new Net.Call());
                                if (r.code != 200) continue;
                                String t = new String(r.body, "UTF-8");
                                if (CssAnims.keyframesBody(t, name) != null) sb.append(t).append('\n');
                            } catch (Exception ignored) {}
                        }
                        css = sb.toString();
                    }
                    String d = j.optString("dur", "1s").trim();
                    float dur = d.endsWith("ms") ? CssAnims.num(d.replace("ms", ""), 1000) / 1000f : CssAnims.num(d.replace("s", ""), 1);
                    String f = CssAnims.add(mode == CSS_TEXT, name, css, dur, j.optString("tf", "ease"), (float) j.optDouble("h", 100));
                    say(L.t("Готово ✓ Анимация добавлена: ") + CssAnims.display(f) + ". " + L.t("Можно взять ещё или нажать «Готово»."), Ui.OK);
                } catch (IllegalStateException e) {
                    say(L.t("Сначала выберите анимацию на сайте — пусть проиграется на образце, потом «Скачать в приложение»."), Ui.WARN);
                } catch (Exception e) { say(L.t(String.valueOf(e.getMessage())), Ui.WARN); }
            });
        });
    }

    /** «Скачать в приложение»: the font open on the page / the animation just played, taken straight from the site */
    void grab() {
        if (!fonts) { grabCss(); return; }
        String url = web.getUrl() == null ? "" : web.getUrl();
        String path = url.replaceAll("[?#].*$", "");
        try {
            if (fonts && path.contains("fonts.google.com/specimen/")) {
                final String fam = java.net.URLDecoder.decode(path.substring(path.indexOf("/specimen/") + 10).replaceAll("/.*$", ""), "UTF-8");
                say(L.t("Забираю файл…"), Ui.SUB);
                Net.IO.execute(() -> googleFamily(fam));
                return;
            }
            if (fonts && path.contains("dafont.com/") && path.endsWith(".font")) {
                String slug = path.substring(path.lastIndexOf('/') + 1).replace(".font", "");
                fetch("https://dl.dafont.com/dl/?f=" + slug.replace('-', '_'), slug + ".zip");
                return;
            }
        } catch (Exception ignored) {}
        // another site: a link to a font file (TTF, OTF or ZIP) on the open page
        web.evaluateJavascript(LINKS, v -> {
            String raw = String.valueOf(v);
            try {
                Object o = new org.json.JSONTokener(raw).nextValue();
                org.json.JSONArray arr = new org.json.JSONArray(String.valueOf(o));
                if (arr.length() > 0) {
                    String u = arr.getString(0);
                    fetch(u, URLUtil.guessFileName(u, null, null));
                    return;
                }
            } catch (Exception ignored) {}
            say(L.t("Сначала откройте страницу шрифта (нажмите на шрифт), потом «Скачать в приложение»."), Ui.WARN);
        });
    }

    /** links to font files on the page: TTF / OTF first, then ZIP */
    static final String LINKS = "(function(){var f=[],z=[],as=document.querySelectorAll('a[href]');for(var i=0;i<as.length;i++){var h=as[i].href;"
            + "if(/\\.(ttf|otf)([?#]|$)/i.test(h))f.push(h);else if(/\\.zip([?#]|$)/i.test(h))z.push(h);}return JSON.stringify(f.concat(z));})()";

    /** Google Fonts: the family's file list from the site, then its main fonts straight from fonts.gstatic.com */
    void googleFamily(String fam) {
        try {
            Map<String, String> h = new HashMap<>();
            h.put("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36");
            java.util.List<String[]> all = new java.util.ArrayList<>();
            try {
                Net.Resp r = Net.request("GET", "https://fonts.google.com/download/list?family=" + java.net.URLEncoder.encode(fam, "UTF-8").replace("+", "%20"),
                        h, null, null, 15000, 60000, new Net.Call());
                String t = new String(r.body, "UTF-8");
                org.json.JSONArray refs = new org.json.JSONObject(t.substring(t.indexOf('{'))).getJSONObject("manifest").getJSONArray("fileRefs");
                for (int i = 0; i < refs.length(); i++) {
                    org.json.JSONObject o = refs.getJSONObject(i);
                    String fn = o.optString("filename", ""), u = o.optString("url", "");
                    String l = fn.toLowerCase();
                    if ((l.endsWith(".ttf") || l.endsWith(".otf")) && u.startsWith("http")) all.add(new String[]{fn, u});
                }
            } catch (Exception ignored) {}
            if (all.isEmpty()) {
                // the same family in Google's font repository on GitHub
                String dirName = fam.toLowerCase().replaceAll("[^a-z0-9]", "");
                for (String lic : new String[]{"ofl", "apache", "ufl"}) {
                    try {
                        Net.Resp r = Net.request("GET", "https://api.github.com/repos/google/fonts/contents/" + lic + "/" + dirName, h, null, null, 15000, 60000, new Net.Call());
                        if (r.code != 200) continue;
                        org.json.JSONArray arr = new org.json.JSONArray(new String(r.body, "UTF-8"));
                        for (int i = 0; i < arr.length(); i++) {
                            org.json.JSONObject o = arr.getJSONObject(i);
                            String fn = o.optString("name", ""), u = o.optString("download_url", "");
                            String l = fn.toLowerCase();
                            if ((l.endsWith(".ttf") || l.endsWith(".otf")) && u.startsWith("http")) all.add(new String[]{fn, u});
                        }
                        if (!all.isEmpty()) break;
                    } catch (Exception ignored) {}
                }
            }
            if (all.isEmpty()) throw new Exception();
            // the family's own fonts first (variable), otherwise Regular / Bold — at most four
            java.util.List<String[]> pick = new java.util.ArrayList<>();
            for (String[] f : all) if (!f[0].toLowerCase().contains("static/")) pick.add(f);
            for (String want : new String[]{"-regular.", "-bold.", "-black."})
                for (String[] f : all) if (!pick.contains(f) && f[0].toLowerCase().contains(want)) pick.add(f);
            if (pick.isEmpty()) pick.addAll(all);
            int n = 0;
            for (String[] f : pick) {
                if (n >= 4) break;
                Net.Resp fr = Net.request("GET", f[1], h, null, null, 15000, 90000, new Net.Call());
                if (fr.code == 200 && fr.body != null) { try { n += MyStyles.add(f[0].replaceAll(".*/", ""), fr.body); } catch (Exception ignored) {} }
            }
            if (n == 0) throw new Exception();
            EditScr.styleSec = "mine";                                  // back in «Текст», «Мои» is open
            say(L.t("Готово ✓ Добавлено стилей: ") + n + ". " + L.t("Можно взять ещё или нажать «Готово»."), Ui.OK);
        } catch (Exception e) { say(L.t("Не удалось скачать файл"), Ui.WARN); }
    }

    static String q(String s) { return "'" + s.replace("\\", "\\\\").replace("'", "\\'") + "'"; }

    void say(String s, int col) {
        Net.UI.post(() -> { status.setText(s); status.setTextColor(col); });
    }

    final class Bridge {
        @JavascriptInterface
        public void got(String b64, String name) {
            byte[] d;
            try { d = Base64.decode(b64, 0); } catch (Exception e) { say(L.t("Не удалось забрать файл"), Ui.WARN); return; }
            Net.IO.execute(() -> take(name, d));
        }

        @JavascriptInterface
        public void fail(String why) { say(L.t("Не удалось забрать файл"), Ui.WARN); }
    }

    void fetch(final String url, final String name) {
        say(L.t("Забираю файл…"), Ui.SUB);
        Net.IO.execute(() -> {
            byte[] d = null;
            try {
                Map<String, String> h = new HashMap<>();
                String ck = CookieManager.getInstance().getCookie(url);
                if (ck != null) h.put("Cookie", ck);
                h.put("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36");
                Net.Resp r = Net.request("GET", url, h, null, null, 15000, 90000, new Net.Call());
                if (r.code == 200) d = r.body;
            } catch (Exception ignored) {}
            if (d == null) { say(L.t("Не удалось скачать файл"), Ui.WARN); return; }
            take(name, d);
        });
    }

    /** into own styles / animations; the result is shown on the status line */
    void take(String name, byte[] d) {
        try {
            if (fonts) {
                int n = MyStyles.add(name, d);
                EditScr.styleSec = "mine";
                say(L.t("Готово ✓ Добавлено стилей: ") + n + ". " + L.t("Можно взять ещё или нажать «Готово»."), Ui.OK);
            } else {
                int n = CssAnims.addFile(mode == CSS_TEXT, new String(d, "UTF-8"));    // a .css file the site gave
                say(L.t("Готово ✓ Анимация добавлена: ") + n + ". " + L.t("Можно взять ещё или нажать «Готово»."), Ui.OK);
            }
        } catch (Exception e) { say(L.t(String.valueOf(e.getMessage())), Ui.WARN); }
    }
}
