package com.coverstudio;

import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/**
 * Sign-in / registration with the AI provider inside the app (OpenAI platform or Google AI Studio).
 * When an API key appears on the page (a new key is shown once after "Create secret key"), it is picked up,
 * checked and saved; the chat switches to that provider.
 */
public class AiLoginScr extends Scr {
    final String prov;
    WebView web;
    TextView status;
    boolean done, hidden;

    public AiLoginScr(App a, String provider) {
        super(a);
        prov = provider;
    }

    boolean openai() { return prov.equals("openai"); }

    boolean isPoll() { return prov.equals("pollinations"); }

    String keysUrl() { return isPoll() ? "https://enter.pollinations.ai" : openai() ? "https://platform.openai.com/api-keys" : "https://aistudio.google.com/apikey"; }

    String signupUrl() { return isPoll() ? "https://enter.pollinations.ai" : openai() ? "https://platform.openai.com/signup" : "https://accounts.google.com/signup"; }

    String keyRegex() { return isPoll() ? "(sk|pk)_[A-Za-z0-9]{12,}" : openai() ? "sk-[A-Za-z0-9_\\-]{20,}" : "AIza[0-9A-Za-z_\\-]{35}"; }

    String prefKey() { return isPoll() ? "poll_key" : openai() ? "openai_key" : "gemini_key"; }

    String pname() { return Ai.providerName(prov); }

    @Override
    protected boolean rebuildOnShow() { return false; }

    @Override
    protected String title() { return isPoll() ? "Бесплатный ИИ · Pollinations" : openai() ? "Вход в OpenAI" : "Вход в Google AI Studio"; }

    @Override
    protected String subtitle() { return "ключ API подхватится сам"; }

    @Override
    protected View build() {
        LinearLayout l = Ui.col(a);
        status = Ui.text(a, "", 13, Ui.SUB, false);
        status.setPadding(Ui.dp(16), 0, Ui.dp(16), Ui.dp(6));
        idle();
        l.addView(status);
        LinearLayout r = Ui.row(a);
        r.setPadding(Ui.dp(16), 0, Ui.dp(16), Ui.dp(8));
        TextView keys = Ui.small(a, "Ключи API", true), reg = Ui.small(a, "Регистрация", false), paste = Ui.small(a, "Вставить ключ из буфера", false);
        keys.setOnClickListener(v -> web.loadUrl(keysUrl()));
        reg.setOnClickListener(v -> web.loadUrl(signupUrl()));
        paste.setOnClickListener(v -> pasteKey());
        r.addView(keys);
        Ui.addGapped(r, reg, 8);
        if (openai()) {
            TextView bill = Ui.small(a, "Баланс", false);
            bill.setOnClickListener(v -> web.loadUrl("https://platform.openai.com/settings/organization/billing/overview"));
            Ui.addGapped(r, bill, 8);
        }
        Ui.addGapped(r, paste, 8);
        l.addView(Ui.strip(a, r));
        web = new WebView(a);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        // a normal mobile browser user agent: some sign-in pages refuse embedded views
        String ua = s.getUserAgentString();
        if (ua != null) s.setUserAgentString(ua.replace("; wv", "").replaceAll("Version/[0-9.]+ ", ""));
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) { scan(); }
        });
        l.addView(web, Ui.lp(Ui.MATCH, 0, 1));
        web.loadUrl(keysUrl());
        pollLoop();
        return l;
    }

    void idle() {
        String have = a.prefs.getString(prefKey(), "");
        if (!have.isEmpty()) { status.setText("Ключ уже сохранён ✓ Можно создать новый — он заменит старый."); status.setTextColor(Ui.OK); return; }
        status.setText(isPoll()
                ? "Бесплатно: войдите через GitHub (или почту) и нажмите создание ключа (Secret key). Ключ подхватится сам — он один на чат и на картинки."
                : openai()
                ? "Войдите или зарегистрируйтесь (почта, Microsoft или Apple). Затем «Create new secret key» — ключ подхватится сам. Ответы OpenAI оплачиваются с баланса аккаунта."
                : "Войдите в Google и нажмите «Create API key» — ключ подхватится сам. Если Google не пускает во встроенное окно, создайте ключ в браузере и нажмите «Вставить ключ из буфера».");
        status.setTextColor(Ui.SUB);
    }

    /** Looks for a key while the page is open (the key is shown once in a dialog). */
    void pollLoop() {
        if (done || hidden || web == null) return;
        scan();
        web.postDelayed(this::pollLoop, 2000);
    }

    void scan() {
        if (done || web == null) return;
        String js = "(function(){var t=document.body?document.body.innerText:'';var i=document.querySelectorAll('input,textarea,code,pre');"
                + "for(var k=0;k<i.length;k++){t+=' '+(i[k].value||i[k].textContent||'');}"
                + "var m=t.match(/" + keyRegex().replace("\\\\", "\\") + "/);return m?m[0]:'';})()";
        web.evaluateJavascript(js, v -> {
            String key = v == null ? "" : String.valueOf(v).replace("\"", "").trim();
            if (key.length() < (isPoll() ? 16 : 30) || done) return;
            if (key.contains("...") || key.contains("…")) return;     // masked key in a list
            check(key);
        });
    }

    void pasteKey() {
        String t = "";
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService("clipboard");
            if (cm != null && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0)
                t = String.valueOf(cm.getPrimaryClip().getItemAt(0).coerceToText(a)).trim();
        } catch (Throwable ignored) {}
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(keyRegex()).matcher(t);
        if (m.find()) { check(m.group()); return; }
        // any other key format: one word of 16+ characters
        java.util.regex.Matcher w = java.util.regex.Pattern.compile("[A-Za-z0-9_\\-\\.]{16,}").matcher(t);
        if (w.find()) { check(w.group()); return; }
        status.setText("В буфере нет ключа — скопируйте его на странице ключей.");
        status.setTextColor(Ui.WARN);
    }

    boolean checking;

    void check(final String key) {
        if (checking) return;
        checking = true;
        status.setText("Нашёл ключ — проверяю…");
        status.setTextColor(Ui.SUB);
        Net.IO.execute(() -> {
            int code;
            try {
                Map<String, String> h = new HashMap<>();
                String url;
                if (isPoll()) { h.put("Authorization", "Bearer " + key); url = "https://gen.pollinations.ai/v1/models"; }
                else if (openai()) { h.put("Authorization", "Bearer " + key); url = "https://api.openai.com/v1/models"; }
                else { h.put("x-goog-api-key", key); url = "https://generativelanguage.googleapis.com/v1beta/models"; }
                code = Net.request("GET", url, h, null, null, 15000, 20000, new Net.Call()).code;
            } catch (Exception e) { code = -1; }
            final int c = code;
            Net.UI.post(() -> {
                checking = false;
                if (c == 401 || c == 403 || (!isPoll() && c != 200 && c != -1)) { status.setText("Ключ найден, но сервис его не принял (код " + c + "). Создайте новый."); status.setTextColor(Ui.WARN); return; }
                done = true;
                a.prefs.edit().putString(prefKey(), key).putString("ai_provider", prov).apply();
                if (isPoll()) a.prefs.edit().putString("img_engine", "flux").apply();
                if (openai() && "flux".equals(a.prefs.getString("img_engine", "flux")) && a.prefs.getString("poll_key", "").isEmpty())
                    a.prefs.edit().putString("img_engine", "openai").apply();
                status.setText(c == -1 ? "Ключ сохранён (проверить не удалось — нет связи). Чат переключён на " + pname() + "."
                        : "Готово ✓ Ключ сохранён, чат переключён на " + pname() + (isPoll() ? " — и чат, и картинки бесплатно." : "."));
                status.setTextColor(Ui.OK);
                a.toast(pname() + ": ключ сохранён");
                a.ai.kick();
            });
        });
    }

    @Override
    public void onHide() {
        hidden = true;
        CookieManager.getInstance().flush();
    }

    @Override
    public void onShow() {
        if (hidden) { hidden = false; pollLoop(); }
    }
}
