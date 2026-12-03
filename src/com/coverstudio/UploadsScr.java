package com.coverstudio;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** Профиль → Мои загрузки: what was sent to SteamGridDB from this phone. */
public class UploadsScr extends Scr {
    public UploadsScr(App a) { super(a); }

    /** Remembers a successful upload (newest first, up to 200). */
    public static void log(App a, String game, int gameId, String what, String file) {
        try {
            JSONArray old = new JSONArray(a.prefs.getString("uploads", "[]"));
            JSONArray n = new JSONArray();
            n.put(new JSONObject().put("game", game).put("id", gameId).put("what", what).put("file", file).put("t", System.currentTimeMillis()));
            for (int i = 0; i < old.length() && i < 199; i++) n.put(old.get(i));
            a.prefs.edit().putString("uploads", n.toString()).apply();
        } catch (Exception ignored) {}
    }

    @Override
    protected View build() {
        ScrollView[] sv = new ScrollView[1];
        LinearLayout l = page(sv);
        JSONArray arr;
        try { arr = new JSONArray(a.prefs.getString("uploads", "[]")); } catch (Exception e) { arr = new JSONArray(); }
        if (arr.length() == 0) {
            LinearLayout c = Ui.card(a, "Загрузок пока нет", null);
            c.addView(Ui.text(a, "Когда отправите обложки на SteamGridDB из раздела «Экспорт → Проекты → SteamGridDB», они появятся здесь со ссылкой на страницу игры.", 14, Ui.SUB, false));
            TextView b = Ui.small(a, "К загрузке", true);
            b.setOnClickListener(v -> a.go(App.EXPORT, 0));
            c.addView(b, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 12, 0, 0));
            l.addView(c);
            return sv[0];
        }
        note(l, "Загружено отсюда: " + arr.length() + ". Новые работы появляются на сайте после проверки модераторами.");
        java.text.DateFormat df = java.text.DateFormat.getDateTimeInstance(2, 3);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            LinearLayout r = Ui.row(a);
            r.setBackground(Ui.round(Ui.CARD, 14, Ui.STROKE, 1));
            r.setPadding(Ui.dp(14), Ui.dp(10), Ui.dp(10), Ui.dp(10));
            LinearLayout tx = Ui.col(a);
            tx.addView(Ui.text(a, o.optString("game") + " · " + o.optString("what"), 15, Ui.TXT, true));
            tx.addView(Ui.text(a, o.optString("file") + " · " + df.format(new java.util.Date(o.optLong("t"))), 12, Ui.SUB, false));
            r.addView(tx, Ui.lp(0, Ui.WRAP, 1));
            final int id = o.optInt("id");
            if (id > 0) {
                TextView open = Ui.link(a, "На сайте ›");
                open.setOnClickListener(v -> a.push(new AccountScr(a, Sgdb.SITE + "/game/" + id)));
                r.addView(open);
            }
            l.addView(r, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        }
        TextView clr = Ui.small(a, "Очистить список", false);
        clr.setOnClickListener(v -> a.confirm("Очистить список?", "Работы на сайте не удалятся — только этот список.", "Очистить", () -> { a.prefs.edit().remove("uploads").apply(); a.refresh(); }));
        l.addView(clr, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 14, 0, 0));
        return sv[0];
    }
}
