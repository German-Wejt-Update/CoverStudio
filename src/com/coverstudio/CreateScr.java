package com.coverstudio;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** "Создать": AI chat that makes pictures for the chosen format; survives limits, hangs and restarts. */
public class CreateScr extends Scr {
    LinearLayout list, statusBox, attachRow;
    ScrollView scroll;
    EditText input;
    TextView fmtChip, styleChip, engineInfo;
    Bitmap attach;
    int shown = -1, seenVersion = -1;

    static final String[] STYLES = {"", "PS1 low-poly", "PS2 era 3D render", "pixel art 16-bit", "anime", "photorealistic",
            "comic book", "neon cyberpunk", "dark horror", "minimalist flat"};
    static final String[] STYLE_NAMES = {"Без стиля", "PS1 low-poly", "Эпоха PS2", "Пиксель-арт", "Аниме", "Реализм", "Комикс",
            "Неон / киберпанк", "Хоррор", "Минимализм"};

    public CreateScr(App a) { super(a); }

    Fmt fmt() {
        Fmt f = Fmt.byId(a.prefs.getString("ai_fmt", "grid"));
        return f == null ? Fmt.GRID : f;
    }

    String style() { return a.prefs.getString("ai_style", ""); }

    @Override
    protected View build() {
        LinearLayout outer = Ui.col(a);
        LinearLayout top = Ui.row(a);
        top.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(16), Ui.dp(4));
        fmtChip = Ui.chip(a, "Формат: " + fmt().name, true);
        fmtChip.setOnClickListener(v -> chooseFmt());
        styleChip = Ui.chip(a, "Стиль: " + styleName(), false);
        styleChip.setOnClickListener(v -> chooseStyle());
        TextView nw = Ui.chip(a, "Новый чат", false);
        nw.setOnClickListener(v -> a.confirm("Новый чат?", "История и картинки этого чата будут удалены.", "Очистить", () -> { a.ai.newChat(); shown = -1; render(); }));
        TextView ses = Ui.chip(a, "⟳ Новая сессия", false);
        ses.setOnClickListener(v -> { a.ai.newSession(false); shown = -1; render(); a.toast("Новая сессия — как новая вкладка; последний запрос отправлен заново"); });
        final String pv = a.ai.provider();
        TextView prov = Ui.chip(a, "ИИ: " + Ai.providerName(pv), false);
        prov.setOnClickListener(v -> new AlertDialog.Builder(a).setTitle(L.t("Кто отвечает в чате")).setItems(L.t(new String[]{
                "Pollinations — бесплатно (один ключ на чат и картинки)", "Google Gemini — бесплатный ключ", "OpenAI — платный ключ"}), (d, w) -> {
            a.prefs.edit().putString("ai_provider", w == 0 ? "pollinations" : w == 1 ? "gemini" : "openai").apply();
            a.refresh();
        }).show());
        top.addView(prov);
        Ui.addGapped(top, fmtChip, 6);
        Ui.addGapped(top, styleChip, 6);
        Ui.addGapped(top, ses, 6);
        Ui.addGapped(top, nw, 6);
        if (a.ai.chatKey().isEmpty()) {
            TextView login = Ui.chip(a, pv.equals("pollinations") ? "Подключить бесплатно" : "Войти в " + Ai.providerName(pv), true);
            login.setOnClickListener(v -> a.push(new AiLoginScr(a, pv)));
            Ui.addGapped(top, login, 6);
        }
        outer.addView(Ui.strip(a, top));
        engineInfo = Ui.text(a, "", 12, Ui.SUB, false);
        engineInfo.setPadding(Ui.dp(18), Ui.dp(2), Ui.dp(18), Ui.dp(2));
        outer.addView(engineInfo);

        scroll = new ScrollView(a);
        list = Ui.col(a);
        list.setPadding(Ui.dp(14), Ui.dp(6), Ui.dp(14), Ui.dp(10));
        scroll.addView(list);
        outer.addView(scroll, Ui.lp(Ui.MATCH, 0, 1));
        statusBox = Ui.col(a);
        statusBox.setPadding(Ui.dp(14), 0, Ui.dp(14), 0);
        outer.addView(statusBox);

        attachRow = Ui.row(a);
        attachRow.setPadding(Ui.dp(16), Ui.dp(4), Ui.dp(16), 0);
        outer.addView(attachRow);
        LinearLayout in = Ui.row(a);
        in.setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(12));
        TextView plus = Ui.text(a, "+", 28, Ui.TXT, true);
        plus.setPadding(Ui.dp(10), 0, Ui.dp(10), Ui.dp(2));
        plus.setOnClickListener(v -> a.pickImage(d -> { attach = Img.decode(d, 2048); showAttach(); }));
        in.addView(plus);
        input = Ui.input(a, "Опишите изображение", false);
        input.setSingleLine(false);
        input.setMaxLines(4);
        in.addView(input, Ui.lp(0, Ui.WRAP, 1));
        TextView send = Ui.text(a, "↑", 22, 0xFFFFFFFF, true);
        send.setGravity(Ui.G_CENTER);
        send.setBackground(Ui.round(Ui.ACC, 24, 0, 0));
        send.setOnClickListener(v -> send());
        LinearLayout.LayoutParams sp = Ui.lp(Ui.dp(46), Ui.dp(46));
        sp.leftMargin = Ui.dp(8);
        in.addView(send, sp);
        outer.addView(in);
        shown = -1;
        render();
        return outer;
    }

    @Override
    public void onShow() {
        a.ai.listener = this::render;
        a.ai.kick();
    }

    @Override
    public void onHide() { a.ai.listener = null; }

    String styleName() {
        String s = style();
        for (int i = 0; i < STYLES.length; i++) if (STYLES[i].equals(s)) return STYLE_NAMES[i];
        return s;
    }

    void chooseFmt() {
        final Fmt[] fs = Fmt.ALL;
        String[] n = new String[fs.length];
        for (int i = 0; i < fs.length; i++) n[i] = fs[i].name + " · " + fs[i].size;
        new AlertDialog.Builder(a).setTitle(L.t("Формат картинки")).setItems(L.t(n), (d, w) -> {
            a.prefs.edit().putString("ai_fmt", fs[w].id).apply();
            fmtChip.setText("Формат: " + fs[w].name);
        }).show();
    }

    void chooseStyle() {
        new AlertDialog.Builder(a).setTitle(L.t("Стиль")).setItems(L.t(STYLE_NAMES), (d, w) -> {
            a.prefs.edit().putString("ai_style", STYLES[w]).apply();
            styleChip.setText("Стиль: " + STYLE_NAMES[w]);
        }).show();
    }

    void showAttach() {
        attachRow.removeAllViews();
        if (attach == null) return;
        ImageView iv = new ImageView(a);
        iv.setImageBitmap(attach);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        attachRow.addView(iv, Ui.lp(Ui.dp(48), Ui.dp(48)));
        TextView x = Ui.text(a, "  фото прикреплено · убрать", 13, Ui.SUB, false);
        x.setOnClickListener(v -> { attach = null; showAttach(); });
        attachRow.addView(x);
    }

    void send() {
        String t = input.getText().toString().trim();
        if (t.isEmpty() && attach == null) return;
        if (a.ai.chatKey().isEmpty() && a.prefs.getString("img_engine", "flux").equals("flux")
                && a.prefs.getString("poll_key", "").trim().isEmpty()) {
            a.choose("Чат с ИИ", "Можно сразу общаться без ключей — в чате ChatGPT, Copilot или Duck.ai прямо в приложении (как гость или со входом). Или подключить бесплатный ключ Pollinations для этого чата.",
                    "Без ключей", () -> a.go(App.CHAT, 2), "Ключ Pollinations", () -> a.push(new AiLoginScr(a, "pollinations")));
            return;
        }
        a.ai.send(t.isEmpty() ? "Вот моё фото — что можно сделать для обложки?" : t, attach, fmt(), style());
        input.setText("");
        attach = null;
        showAttach();
    }

    // ------------------------------------------------------------------ rendering

    void render() {
        if (list == null) return;
        boolean gk = !a.ai.chatKey().isEmpty();
        String ie = a.prefs.getString("img_engine", "flux");
        String eng = ie.equals("google") ? "Google (платный ключ)" : ie.equals("openai") ? "OpenAI (платный ключ)" : "Flux / Pollinations";
        engineInfo.setText("Чат: " + (gk ? Ai.providerName(a.ai.provider()) : "нет ключа — запрос сразу идёт в генератор") + " · Картинки: " + eng);
        List<Ai.Msg> h;
        synchronized (a.ai) { h = new ArrayList<>(a.ai.history); }
        if (seenVersion != a.ai.version) { seenVersion = a.ai.version; shown = -1; }
        if (shown > h.size()) { list.removeAllViews(); shown = 0; }
        if (shown < 0) {
            list.removeAllViews();
            shown = 0;
            if (h.isEmpty()) intro();
        }
        if (shown == 0 && !h.isEmpty()) list.removeAllViews();
        for (int i = shown; i < h.size(); i++) bubble(h.get(i));
        boolean grew = h.size() > shown;
        shown = h.size();
        status();
        if (grew) scroll.post(() -> scroll.fullScroll(130));
    }

    void intro() {
        LinearLayout c = Ui.card(a);
        c.addView(Ui.text(a, "Опишите картинку — сделаю её под выбранный формат", 15, Ui.TXT, true));
        c.addView(Ui.text(a, "Например: «рыцарь в маске под дождём, тёмные тона». Потом картинку можно оживить эффектом и отправить в конструктор.", 13, Ui.SUB, false));
        if (a.ai.chatKey().isEmpty()) {
            c.addView(Ui.text(a, "Подключите ИИ за минуту — вход прямо здесь, ключ подхватится сам. Pollinations бесплатен: один ключ и на чат, и на картинки.", 13, Ui.TXT, false), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 10, 0, 0));
            LinearLayout lr = Ui.row(a);
            TextView pl = Ui.small(a, "Подключить бесплатный ИИ", true), gm = Ui.small(a, "Google Gemini", false), oa = Ui.small(a, "OpenAI", false);
            pl.setOnClickListener(v -> a.push(new AiLoginScr(a, "pollinations")));
            oa.setOnClickListener(v -> a.push(new AiLoginScr(a, "openai")));
            gm.setOnClickListener(v -> a.push(new AiLoginScr(a, "gemini")));
            TextView nk = Ui.small(a, "Чат без ключей", true);
            nk.setOnClickListener(v -> a.go(App.CHAT, 2));
            lr.addView(nk);
            Ui.addGapped(lr, pl, 8);
            Ui.addGapped(lr, gm, 8);
            Ui.addGapped(lr, oa, 8);
            c.addView(Ui.strip(a, lr), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
        }
        TextView g = Ui.small(a, "Бесплатно в Gemini → «Поделиться» → Cover Studio", false);
        g.setOnClickListener(v -> openGemini());
        c.addView(g, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 10, 0, 0));
        list.addView(c);
    }

    void openGemini() {
        try {
            android.content.Intent i = a.getPackageManager().getLaunchIntentForPackage("com.google.android.apps.bard");
            if (i != null) { a.startActivity(i); return; }
        } catch (Exception ignored) {}
        a.openUrl("https://gemini.google.com/app");
    }

    void bubble(final Ai.Msg m) {
        if ("note".equals(m.role)) {
            LinearLayout r = Ui.row(a);
            r.setGravity(Ui.G_CENTER);
            View l1 = new View(a), l2 = new View(a);
            l1.setBackgroundColor(Ui.STROKE);
            l2.setBackgroundColor(Ui.STROKE);
            r.addView(l1, Ui.lp(0, Math.max(1, Ui.dp(1)), 1));
            TextView t = Ui.text(a, "  ⟳ " + m.text + "  ", 12, Ui.SUB, false);
            r.addView(t);
            r.addView(l2, Ui.lp(0, Math.max(1, Ui.dp(1)), 1));
            list.addView(r, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 10, 0, 10));
            return;
        }
        boolean user = "user".equals(m.role);
        LinearLayout wrap = Ui.col(a);
        wrap.setGravity(user ? Ui.G_END : Ui.G_START);
        if (m.attach != null) {
            ImageView iv = new ImageView(a);
            iv.setImageBitmap(m.attach);
            iv.setAdjustViewBounds(true);
            iv.setMaxHeight(Ui.dp(160));
            wrap.addView(iv, Ui.lp(Ui.WRAP, Ui.WRAP));
        }
        if (m.text != null && !m.text.isEmpty()) {
            TextView t = Ui.plain(a, m.text, 15, user ? 0xFFFFFFFF : Ui.TXT, false);   // chat messages are shown as written
            t.setPadding(Ui.dp(14), Ui.dp(9), Ui.dp(14), Ui.dp(9));
            t.setBackground(Ui.round(user ? Ui.ACC : Ui.CARD, 18, Ui.STROKE, user ? 0 : 1));
            t.setTextIsSelectable(true);
            wrap.addView(t, Ui.lp(Ui.WRAP, Ui.WRAP));
        }
        if (m.image != null) {
            ImageView iv = new ImageView(a);
            iv.setImageBitmap(m.image);
            iv.setAdjustViewBounds(true);
            iv.setMaxHeight(Ui.dp(320));
            iv.setBackground(Ui.round(0xFF0B0D12, 6, Ui.STROKE, 1));
            wrap.addView(iv, Ui.lp(Ui.WRAP, Ui.WRAP));
            final Fmt f = Fmt.byId(m.fmt == null ? "grid" : m.fmt) == null ? Fmt.GRID : Fmt.byId(m.fmt == null ? "grid" : m.fmt);
            LinearLayout b = Ui.row(a);
            TextView to = Ui.small(a, "В " + f.name, true), more = Ui.small(a, "Ещё 4 варианта", false),
                    live = Ui.small(a, m.fx != null ? "Оживить: " + Compose.fxName(m.fx) : "Оживить", false),
                    other = Ui.small(a, "Другой формат", false);
            to.setOnClickListener(v -> useImage(m, f, null));
            more.setOnClickListener(v -> { a.ai.variants(m, 4); status(); });
            live.setOnClickListener(v -> useImage(m, f, m.fx != null ? m.fx : "sparkle"));
            other.setOnClickListener(v -> {
                final Fmt[] fs = Fmt.ALL;
                String[] n = new String[fs.length];
                for (int i = 0; i < fs.length; i++) n[i] = fs[i].name;
                new AlertDialog.Builder(a).setTitle(L.t("Подогнать под")).setItems(L.t(n), (d, w) -> useImage(m, fs[w], null)).show();
            });
            b.addView(to);
            Ui.addGapped(b, live, 6);
            Ui.addGapped(b, more, 6);
            Ui.addGapped(b, other, 6);
            wrap.addView(Ui.strip(a, b), Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 6, 0, 0));
        }
        list.addView(wrap, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 6, 0, 6));
    }

    /** Sends the picture to the smart conversion; optionally sets an animation effect afterwards. */
    void useImage(Ai.Msg m, Fmt f, final String fx) {
        final byte[] png = Img.png(m.image);
        if (fx != null) a.prefs.edit().putString("pending_fx_" + f.id, fx).apply();
        a.push(new ConvertScr(a, f, f.isLogo() ? "logo" : "photo", png));
    }

    void status() {
        statusBox.removeAllViews();
        Ai ai = a.ai;
        if (!ai.busy() && ai.state == Ai.IDLE) return;
        LinearLayout c = Ui.col(a);
        c.setPadding(Ui.dp(14), Ui.dp(10), Ui.dp(14), Ui.dp(10));
        int col = ai.state == Ai.FAILED ? Ui.ERR : (ai.state == Ai.COOLDOWN || ai.state == Ai.RESTARTING) ? Ui.WARN : Ui.ACC;
        c.setBackground(Ui.round(ai.state == Ai.WORKING ? 0xFF141C2C : 0xFF2C2210, 16, col, 1));
        TextView t = Ui.text(a, ai.stateText.isEmpty() ? "Работаю…" : ai.stateText, 14, ai.state == Ai.WORKING ? Ui.TXT : col, true);
        c.addView(t);
        if (ai.state == Ai.COOLDOWN || ai.state == Ai.RESTARTING) {
            c.addView(Ui.text(a, "Последний запрос сохранён — продолжу сам с тем же разговором.", 13, Ui.TXT, false));
            long left = Math.max(0, ai.cooldownUntil - System.currentTimeMillis());
            ProgressBar pb = new ProgressBar(a, null, 0x01010078);
            pb.setMax(1000);
            long total = Math.max(1000, ai.cooldownTotal);
            pb.setProgress((int) (1000 - Math.min(1000, left * 1000 / total)));
            c.addView(pb, Ui.lp(Ui.MATCH, Ui.WRAP));
            LinearLayout r = Ui.row(a);
            r.addView(Ui.text(a, "Повтор через " + (left / 60000) + ":" + String.format(java.util.Locale.US, "%02d", (left / 1000) % 60), 13, Ui.SUB, false), Ui.lp(0, Ui.WRAP, 1));
            TextView now = Ui.text(a, "Повторить сейчас", 14, Ui.ACC, true);
            now.setOnClickListener(v -> ai.retryNow());
            r.addView(now);
            TextView fresh = Ui.text(a, "   ⟳ Новая сессия", 14, Ui.ACC, true);
            fresh.setOnClickListener(v -> { ai.newSession(false); shown = -1; render(); });
            r.addView(fresh);
            c.addView(r);
        } else if (ai.state == Ai.FAILED) {
            LinearLayout r = Ui.row(a);
            TextView again = Ui.small(a, "Повторить", true), cancel = Ui.small(a, "Отменить", false), set = Ui.small(a, "Подключение", false);
            again.setOnClickListener(v -> ai.retryNow());
            TextView fresh = Ui.small(a, "⟳ Новая сессия", false);
            fresh.setOnClickListener(v -> { ai.newSession(false); shown = -1; render(); });
            cancel.setOnClickListener(v -> ai.cancelQueue());
            set.setOnClickListener(v -> a.go(App.CHAT, 1));
            r.addView(again);
            Ui.addGapped(r, fresh, 8);
            Ui.addGapped(r, cancel, 8);
            Ui.addGapped(r, set, 8);
            c.addView(Ui.strip(a, r), Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        } else {
            LinearLayout r = Ui.row(a);
            ProgressBar pb = new ProgressBar(a);
            r.addView(pb, Ui.lp(Ui.dp(22), Ui.dp(22)));
            TextView cancel = Ui.text(a, "   Отменить", 14, Ui.SUB, false);
            cancel.setOnClickListener(v -> ai.cancelQueue());
            r.addView(cancel);
            c.addView(r, Ui.lpm(Ui.WRAP, Ui.WRAP, 0, 6, 0, 0));
        }
        TextView hint = Ui.text(a, "Если сервис завис дольше минуты — чат перезапускается сам", 12, Ui.SUB, false);
        hint.setPadding(Ui.dp(4), Ui.dp(4), 0, Ui.dp(4));
        statusBox.addView(c);
        statusBox.addView(hint);
    }
}
