package com.coverstudio;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Чат ИИ → Подключение: which AI answers in the chat and which one draws pictures, with their keys. */
public class AiKeysScr extends Scr {
    public AiKeysScr(App a) { super(a); }

    @Override
    protected View build() {
        ScrollView[] sv = new ScrollView[1];
        LinearLayout l = page(sv);
        LinearLayout[] sp = Ui.split(a, l, 1f, 1f, 0);

        // chat
        String prov = a.ai.provider();
        LinearLayout c = Ui.card(a, "Кто отвечает в чате", null);
        LinearLayout pr = Ui.row(a);
        TextView pz = Ui.chip(a, "Pollinations · бесплатно", prov.equals("pollinations")), g = Ui.chip(a, "Google Gemini · бесплатно", prov.equals("gemini")), o = Ui.chip(a, "OpenAI · платный ключ", prov.equals("openai"));
        pz.setOnClickListener(v -> { a.prefs.edit().putString("ai_provider", "pollinations").apply(); a.refresh(); });
        g.setOnClickListener(v -> { a.prefs.edit().putString("ai_provider", "gemini").apply(); a.refresh(); });
        o.setOnClickListener(v -> { a.prefs.edit().putString("ai_provider", "openai").apply(); a.refresh(); });
        pr.addView(pz);
        Ui.addGapped(pr, g, 8);
        Ui.addGapped(pr, o, 8);
        c.addView(Ui.strip(a, pr), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 4, 0, 8));
        TextView login = Ui.small(a, prov.equals("pollinations") ? "Подключить бесплатно (GitHub / почта)" : prov.equals("openai") ? "Войти / зарегистрироваться в OpenAI" : "Войти в Google AI Studio", true);
        login.setOnClickListener(v -> a.push(new AiLoginScr(a, prov)));
        c.addView(login, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 0, 0, 4));
        c.addView(Ui.text(a, "Вход прямо в приложении — ключ API подхватится сам. Или вставьте его вручную:", 12, Ui.SUB, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 0, 0, 6));
        if (prov.equals("pollinations")) {
            c.addView(Ui.text(a, "Pollinations — бесплатный сервис: один ключ и для чата, и для картинок (Flux). Есть дневной бесплатный лимит — при упоре чат подождёт и продолжит сам.", 13, Ui.SUB, false));
            c.addView(field("poll_key", "Ключ Pollinations (sk_…)", true), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
            c.addView(Ui.text(a, "Модель чата (пусто = openai):", 12, Ui.SUB, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 10, 0, 2));
            c.addView(field("poll_text_model", "openai", false));
        } else if (prov.equals("openai")) {
            c.addView(Ui.text(a, "Ключ из platform.openai.com → API keys. Запросы оплачиваются с вашего счёта OpenAI.", 13, Ui.SUB, false));
            c.addView(field("openai_key", "Ключ OpenAI (sk-…)", true), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
            c.addView(link("Получить ключ OpenAI", "https://platform.openai.com/api-keys"), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 6, 0, 0));
            c.addView(Ui.text(a, "Модель (пусто = gpt-4o-mini):", 12, Ui.SUB, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 10, 0, 2));
            c.addView(field("openai_model", "gpt-4o-mini", false));
        } else {
            c.addView(Ui.text(a, "Бесплатный ключ Google AI Studio (нужен аккаунт Google). Лимиты бесплатные, при упоре чат сам подождёт и продолжит.", 13, Ui.SUB, false));
            c.addView(field("gemini_key", "Ключ Gemini", true), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
            c.addView(link("Получить ключ Gemini", "https://aistudio.google.com/apikey"), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 6, 0, 0));
            c.addView(Ui.text(a, "Модель (пусто = автоматически):", 12, Ui.SUB, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 10, 0, 2));
            c.addView(field("gemini_model", "gemini-flash-latest", false));
        }
        boolean ok = !a.ai.chatKey().isEmpty();
        TextView st = Ui.text(a, ok ? "✓ Ключ указан — чат готов" : "Без ключа чат умеет только рисовать картинки по описанию", 13, ok ? Ui.OK : Ui.WARN, false);
        c.addView(st, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 10, 0, 0));
        sp[0].addView(c);

        // pictures
        String eng = a.prefs.getString("img_engine", "flux");
        LinearLayout im = Ui.card(a, "Кто рисует картинки", null);
        LinearLayout er = Ui.row(a);
        String[] ids = {"flux", "google", "openai"}, names = {"Flux · бесплатно", "Google · платный", "OpenAI · платный"};
        for (int i = 0; i < 3; i++) {
            final String id = ids[i];
            TextView t = Ui.chip(a, names[i], id.equals(eng));
            t.setOnClickListener(v -> { a.prefs.edit().putString("img_engine", id).apply(); a.refresh(); });
            Ui.addGapped(er, t, i == 0 ? 0 : 8);
        }
        im.addView(Ui.strip(a, er), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 4, 0, 8));
        if (eng.equals("flux")) {
            im.addView(Ui.text(a, "Pollinations (модель Flux): бесплатный ключ на enter.pollinations.ai.", 13, Ui.SUB, false));
            im.addView(field("poll_key", "Ключ Pollinations", true), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
            im.addView(link("Получить ключ Pollinations", "https://enter.pollinations.ai"), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 6, 0, 0));
            im.addView(Ui.text(a, "Модель (по умолчанию flux):", 12, Ui.SUB, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 10, 0, 2));
            im.addView(field("poll_model", "flux", false));
        } else if (eng.equals("google")) {
            im.addView(Ui.text(a, "Картинки Google («Nano Banana») через API работают только с платным ключом. Можно указать отдельный ключ, иначе берётся ключ Gemini.", 13, Ui.WARN, false));
            im.addView(field("gimg_key", "Платный ключ Google (необязательно)", true), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
            im.addView(field("gimg_model", "gemini-2.5-flash-image", false), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
        } else {
            im.addView(Ui.text(a, "Используется ключ OpenAI из блока чата. Модель по умолчанию — gpt-image-1.", 13, Ui.WARN, false));
            if (!prov.equals("openai")) im.addView(field("openai_key", "Ключ OpenAI (sk-…)", true), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
            im.addView(field("openai_img_model", "gpt-image-1", false), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
        }
        sp[1].addView(im);

        LinearLayout tip = Ui.card(a, "Если сервис завис", null);
        tip.addView(Ui.text(a, "Чат следит за каждым запросом: при зависании или кулдауне он ждёт и сам повторяет последний запрос — переписка не теряется. Бесплатно от Google без ключей: сделайте картинку в приложении Gemini и нажмите «Поделиться» → Cover Studio.", 13, Ui.SUB, false));
        sp[1].addView(tip, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
        return sv[0];
    }

    TextView link(String s, final String url) {
        TextView t = Ui.small(a, s, false);
        t.setOnClickListener(v -> a.openUrl(url));
        return t;
    }

    EditText field(final String pref, String hint, boolean secret) {
        final EditText e = Ui.input(a, hint, secret);
        e.setText(a.prefs.getString(pref, ""));
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}

            public void onTextChanged(CharSequence s, int st, int b, int c) {}

            public void afterTextChanged(Editable s) { a.prefs.edit().putString(pref, s.toString().trim()).apply(); }
        });
        return e;
    }
}
