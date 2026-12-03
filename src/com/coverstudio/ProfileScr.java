package com.coverstudio;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.webkit.CookieManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Профиль → Аккаунт: SteamGridDB sign-in (through Steam), API key, nickname. */
public class ProfileScr extends Scr {
    public ProfileScr(App a) { super(a); }

    AccountScr site;

    @Override
    public boolean onBack() { return site != null && site.onBack(); }

    @Override
    protected boolean rebuildOnShow() { return false; }

    @Override
    public void onHide() { if (site != null) site.onHide(); }

    /** Signed in: the user's own SteamGridDB profile page right here. Not signed in: the sign-in page (through Steam). */
    @Override
    protected View build() {
        LinearLayout l = Ui.col(a);
        final String key = a.prefs.getString("sgdb_key", "");
        boolean in = !key.isEmpty();
        LinearLayout bar = Ui.row(a);
        bar.setPadding(Ui.dp(Ui.wide() ? 24 : 16), Ui.dp(10), Ui.dp(16), Ui.dp(8));
        TextView av = Ui.text(a, in ? letter() : "?", 18, 0xFFFFFFFF, true);
        av.setGravity(Ui.G_CENTER);
        av.setBackground(Ui.round(in ? Ui.ACC : Ui.CHIP, 22, 0, 0));
        bar.addView(av, Ui.lp(Ui.dp(44), Ui.dp(44)));
        LinearLayout wt = Ui.col(a);
        String nick = a.prefs.getString("sgdb_nick", "");
        int up = 0;
        try { up = new org.json.JSONArray(a.prefs.getString("uploads", "[]")).length(); } catch (Exception ignored) {}
        wt.addView(Ui.text(a, in ? (nick.isEmpty() ? "SteamGridDB · вход выполнен" : nick) : "Вход в SteamGridDB", 16, Ui.TXT, true));
        wt.addView(Ui.text(a, in ? "Ключ API ✓ · загружено из приложения: " + up : "Регистрация и вход — через Steam, ключ API подхватится сам", 12, in ? Ui.OK : Ui.SUB, false));
        LinearLayout.LayoutParams wp = Ui.lp(0, Ui.WRAP, 1);
        wp.leftMargin = Ui.dp(12);
        bar.addView(wt, wp);
        if (in) {
            TextView renew = Ui.small(a, "⟳ Обновить ключ", false), mine = Ui.small(a, "Мои загрузки", false), out = Ui.small(a, "Выйти", false);
            // takes the key from the site again (when search or uploads start failing); the login and projects stay
            renew.setOnClickListener(v -> { if (site != null) site.refreshKey(); });
            mine.setOnClickListener(v -> a.go(App.PROFILE, 1));
            out.setOnClickListener(v -> a.confirm("Выйти из аккаунта?", "Ключ будет удалён с устройства.", "Выйти", () -> {
                a.prefs.edit().remove("sgdb_key").remove("sgdb_profile").apply();
                CookieManager.getInstance().removeAllCookies(null);
                a.updateHeader();
                cached = null;
                a.refresh();
            }));
            bar.addView(renew);
            Ui.addGapped(bar, mine, 8);
            Ui.addGapped(bar, out, 8);
        }
        l.addView(bar);
        site = new AccountScr(a, AccountScr.PROFILE);
        site.embedded = true;
        l.addView(site.view(), Ui.lp(Ui.MATCH, 0, 1));
        return l;
    }

    String letter() {
        String n = a.prefs.getString("sgdb_nick", "");
        return n.isEmpty() ? "S" : n.substring(0, 1).toUpperCase();
    }

    EditText field(final String pref, String hint, boolean secret) {
        final EditText e = Ui.input(a, hint, secret);
        e.setText(a.prefs.getString(pref, ""));
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}

            public void onTextChanged(CharSequence s, int st, int b, int c) {}

            public void afterTextChanged(Editable s) { a.prefs.edit().putString(pref, s.toString().trim()).apply(); a.updateHeader(); }
        });
        return e;
    }
}
