package com.coverstudio;

import android.util.Base64;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/**
 * Чат ИИ → Без ключей: the AI service's own web chat inside the app. No API keys: chat as a guest or sign up /
 * sign in on the service's page. A long press on a picture in the chat takes it into the app (to a cover).
 */
public class WebChatScr extends Scr {
    static final String[][] SVC = {
            {"chatgpt", "ChatGPT", "https://chatgpt.com/", "https://chatgpt.com/auth/login"},
            {"copilot", "Copilot", "https://copilot.microsoft.com/", "https://copilot.microsoft.com/"},
            {"duck", "Duck.ai", "https://duck.ai/", "https://duck.ai/"},
            {"gemini", "Gemini", "https://gemini.google.com/app", "https://accounts.google.com/"},
    };
    WebView web;
    TextView status;
    String svc;

    public WebChatScr(App a) { super(a); }

    @Override
    protected boolean rebuildOnShow() { return false; }

    @Override
    public void onHide() { CookieManager.getInstance().flush(); }

    String[] cur() {
        for (String[] s : SVC) if (s[0].equals(svc)) return s;
        return SVC[0];
    }

    @Override
    protected View build() {
        svc = a.prefs.getString("webchat", "chatgpt");
        LinearLayout l = Ui.col(a);
        LinearLayout r = Ui.row(a);
        r.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(4));
        final TextView[] chips = new TextView[SVC.length];
        for (int i = 0; i < SVC.length; i++) {
            final String[] s = SVC[i];
            chips[i] = Ui.chip(a, s[1], s[0].equals(svc));
            chips[i].setOnClickListener(v -> {
                svc = s[0];
                a.prefs.edit().putString("webchat", svc).apply();
                for (int k = 0; k < SVC.length; k++) Ui.setChip(chips[k], SVC[k][0].equals(svc));
                web.loadUrl(s[2]);
            });
            Ui.addGapped(r, chips[i], i == 0 ? 0 : 6);
        }
        TextView login = Ui.small(a, "Вход / регистрация", true), fresh = Ui.small(a, "⟳ Новый чат", false), back = Ui.small(a, "←", false);
        login.setOnClickListener(v -> web.loadUrl(cur()[3]));
        fresh.setOnClickListener(v -> web.loadUrl(cur()[2]));
        back.setOnClickListener(v -> { if (web.canGoBack()) web.goBack(); });
        Ui.addGapped(r, login, 12);
        Ui.addGapped(r, fresh, 6);
        Ui.addGapped(r, back, 6);
        l.addView(Ui.strip(a, r));
        status = Ui.text(a, "Без ключей: пишите сразу как гость или войдите в свой аккаунт сервиса. Долгое нажатие на картинку в чате — забрать её в обложку.", 12, Ui.SUB, false);
        status.setPadding(Ui.dp(18), 0, Ui.dp(18), Ui.dp(6));
        l.addView(status);

        web = new WebView(a);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        String ua = s.getUserAgentString();
        if (ua != null) s.setUserAgentString(ua.replace("; wv", "").replaceAll("Version/[0-9.]+ ", ""));
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) return false;
                return true;           // app links (intent:, market:) stay out of the chat
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            @SuppressWarnings("rawtypes")
            public boolean onShowFileChooser(WebView v, ValueCallback cb, WebChromeClient.FileChooserParams p) {
                return a.chooseFilesForWeb(cb, p != null && p.getMode() == 1);
            }
        });
        // long press on a picture: take it into the app
        web.setOnLongClickListener(v -> {
            WebView.HitTestResult h = web.getHitTestResult();
            if (h == null) return false;
            int t = h.getType();
            if (t != 5 && t != 8) return false;       // IMAGE_TYPE, SRC_IMAGE_ANCHOR_TYPE
            String url = h.getExtra();
            if (url == null || url.isEmpty()) return false;
            a.choose("Картинка из чата", "Забрать эту картинку в приложение и подогнать под формат обложки?", "Забрать", () -> fetch(url), "Отмена", () -> {});
            return true;
        });
        web.setDownloadListener((url, ua2, cd, mime, len) -> {
            if (mime != null && mime.startsWith("image/")) fetch(url);
            else a.toast("Скачивание файлов в веб-чате не поддерживается");
        });
        l.addView(web, Ui.lp(Ui.MATCH, 0, 1));
        web.loadUrl(cur()[2]);
        return l;
    }

    /** Downloads a picture from the chat (with the chat's cookies) and opens «Добавить» with it. */
    void fetch(final String url) {
        status.setText("Забираю картинку…");
        status.setTextColor(Ui.SUB);
        Net.IO.execute(() -> {
            byte[] d = null;
            try {
                if (url.startsWith("data:")) {
                    int c = url.indexOf(',');
                    d = Base64.decode(url.substring(c + 1), 0);
                } else {
                    Map<String, String> h = new HashMap<>();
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
                    status.setText("Не удалось забрать картинку — сохраните её на сайте кнопкой загрузки и добавьте через «Добавить».");
                    status.setTextColor(Ui.WARN);
                    return;
                }
                status.setText("Готово ✓ Выберите формат — картинка подгонится без растяжения.");
                status.setTextColor(Ui.OK);
                a.push(new AddScr(a, null, "photo", fd));
            });
        });
    }
}
