package com.coverstudio;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AI chat for the "Создать" tab.
 * Text: Google Gemini (free AI Studio key). Pictures: Pollinations (free key) or Google image model (paid key).
 * Every request is a job in a queue; a job that hangs, hits a limit or a cooldown is retried automatically with the
 * same conversation, so nothing is lost. The queue and history survive an app restart.
 */
public final class Ai {
    public static final class Msg {
        public String role;          // "user" or "model"
        public String text = "";
        public String prompt;        // English prompt the image was made from
        public String fx;            // suggested animation effect
        public String fmt;           // format the picture was made for
        public Bitmap image;
        public String imageFile;
        public Bitmap attach;        // user's own photo sent with the message
        public String attachFile;
    }

    public static final int IDLE = 0, WORKING = 1, COOLDOWN = 2, RESTARTING = 3, FAILED = 4;

    public interface Listener { void changed(); }

    // job: {type: "chat"|"image", prompt, fmt, seed}
    final List<JSONObject> queue = new ArrayList<>();
    public final List<Msg> history = new ArrayList<>();
    public int state = IDLE;
    public String stateText = "";
    public long cooldownUntil = 0, cooldownTotal = 1;
    public int attempt = 0;
    public Listener listener;

    final Context ctx;
    final SharedPreferences prefs;
    final File dir;
    Thread worker;
    final Object lock = new Object();
    volatile boolean wake;
    volatile Net.Call current;

    public Ai(Context c, SharedPreferences p) {
        ctx = c;
        prefs = p;
        dir = new File(c.getFilesDir(), "chat");
        dir.mkdirs();
        load();
    }

    String geminiKey() { return prefs.getString("gemini_key", "").trim(); }

    String pollKey() { return prefs.getString("poll_key", "").trim(); }

    String engine() { return prefs.getString("img_engine", "flux"); }

    /** "gemini" or "openai" */
    public String provider() {
        String p = prefs.getString("ai_provider", "");
        if (!p.isEmpty()) return p;
        if (!geminiKey().isEmpty()) return "gemini";
        if (!openaiKey().isEmpty()) return "openai";
        return "pollinations";
    }

    public static String providerName(String p) { return p.equals("openai") ? "OpenAI" : p.equals("pollinations") ? "Pollinations" : "Gemini"; }

    String openaiKey() { return prefs.getString("openai_key", "").trim(); }

    /** key of the selected chat provider */
    public String chatKey() {
        String p = provider();
        return p.equals("openai") ? openaiKey() : p.equals("pollinations") ? pollKey() : geminiKey();
    }

    public boolean busy() { return !queue.isEmpty(); }

    // ------------------------------------------------------------------ public actions

    public void send(String text, Bitmap attach, Fmt fmt, String style) {
        Msg m = new Msg();
        m.role = "user";
        m.text = text;
        m.fmt = fmt.id;
        if (attach != null) {
            m.attach = attach;
            m.attachFile = "a" + System.currentTimeMillis() + ".jpg";
            saveBmp(attach, m.attachFile, true);
        }
        synchronized (this) { history.add(m); }
        try {
            JSONObject j = new JSONObject();
            if (chatKey().isEmpty()) {
                j.put("type", "image");
                j.put("prompt", text + (style.isEmpty() ? "" : ", style: " + style) + ", high quality game cover art, no text");
            } else {
                j.put("type", "chat");
                j.put("style", style);
            }
            j.put("fmt", fmt.id);
            j.put("seed", (int) (Math.random() * 1e6));
            synchronized (this) { queue.add(j); }
        } catch (Exception ignored) {}
        saveAll();
        kick();
    }

    public void variants(Msg from, int n) {
        if (from.prompt == null) return;
        for (int i = 0; i < n; i++) {
            try {
                JSONObject j = new JSONObject();
                j.put("type", "image");
                j.put("prompt", from.prompt);
                j.put("fmt", from.fmt == null ? "grid" : from.fmt);
                j.put("seed", (int) (Math.random() * 1e6));
                synchronized (this) { queue.add(j); }
            } catch (Exception ignored) {}
        }
        saveAll();
        kick();
    }

    /** "Повторить сейчас": skip the cooldown wait. */
    public void retryNow() {
        cooldownUntil = 0;
        if (state == FAILED) { state = WORKING; attempt = 0; }
        kick();
        synchronized (lock) { wake = true; lock.notifyAll(); }
    }

    public void cancelQueue() {
        synchronized (this) { queue.clear(); }
        Net.Call c = current;
        if (c != null) c.cancel();
        state = IDLE;
        stateText = "";
        saveAll();
        notifyUi();
    }

    /** auto session from the worker thread (the request it is retrying is already queued) */
    void newSessionFromWorker() {
        synchronized (this) {
            int lastUser = -1;
            for (int i = history.size() - 1; i >= 0; i--) if ("user".equals(history.get(i).role)) { lastUser = i; break; }
            Msg n = new Msg();
            n.role = "note";
            n.text = "Сервис завис — открыта новая сессия, продолжаю с последним запросом";
            if (lastUser >= 0) { history.add(lastUser, n); sessionStart = lastUser + 1; } else { history.add(n); sessionStart = history.size(); }
            for (JSONObject j : queue) j.remove("keep");
            version++;
        }
        modelIdx = 0;
        freshConn = true;
        state = RESTARTING;
        stateText = "Открываю новую сессию…";
        saveAll();
        notifyUi();
    }

    public void newChat() {
        cancelQueue();
        synchronized (this) { history.clear(); sessionStart = 0; version++; }
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) f.delete();
        saveAll();
        notifyUi();
    }

    /** Starts the worker if there is pending work (also used after an app restart). */
    public void kick() {
        if (queue.isEmpty()) return;
        if (worker != null && worker.isAlive()) { synchronized (lock) { wake = true; lock.notifyAll(); } return; }
        worker = new Thread(this::loop, "ai-worker");
        worker.start();
    }

    // ------------------------------------------------------------------ worker

    static final class RateLimit extends Exception {
        final long waitMs;
        RateLimit(String m, long w) { super(m); waitMs = w; }
    }

    static final class Fatal extends Exception {
        Fatal(String m) { super(m); }
    }

    static final class Retryable extends Exception {
        boolean hang;
        Retryable(String m) { super(m); }
        Retryable(String m, boolean hang) { super(m); this.hang = hang; }
    }

    /** the conversation sent to the AI starts here (a new session = a fresh context, like a new browser tab) */
    public int sessionStart = 0;
    /** bumped when messages are inserted in the middle, so the chat screen redraws everything */
    public int version = 0;
    /** next request opens a new connection instead of reusing a possibly stuck one */
    volatile boolean freshConn;

    /**
     * "Новая сессия": like closing the tab and opening a new one. The stuck request is dropped, the AI gets a fresh
     * context that starts with the last request, limits and model fallbacks are reset, and the request is sent again.
     */
    public void newSession(boolean auto) {
        Net.Call c = current;
        if (c != null) c.cancel();
        synchronized (this) {
            int lastUser = -1;
            for (int i = history.size() - 1; i >= 0; i--) {
                String r = history.get(i).role;
                if ("user".equals(r)) { lastUser = i; break; }
                if ("model".equals(r)) break;          // already answered
            }
            Msg n = new Msg();
            n.role = "note";
            n.text = auto ? "Сервис завис — открыта новая сессия, продолжаю с последним запросом" : "Новая сессия";
            if (lastUser >= 0) {
                history.add(lastUser, n);
                sessionStart = lastUser + 1;
                boolean queued = false;
                for (JSONObject j : queue) if ("chat".equals(j.optString("type"))) queued = true;
                if (!queued && !chatKey().isEmpty()) {
                    try {
                        JSONObject j = new JSONObject();
                        j.put("type", "chat");
                        j.put("style", prefs.getString("ai_style", ""));
                        Msg u = history.get(lastUser + 1);
                        j.put("fmt", u.fmt == null ? "grid" : u.fmt);
                        queue.add(0, j);
                    } catch (Exception ignored) {}
                }
            } else {
                history.add(n);
                sessionStart = history.size();
            }
            for (JSONObject j : queue) j.remove("keep");
            version++;
        }
        modelIdx = 0;
        attempt = 0;
        cooldownUntil = 0;
        freshConn = true;
        if (state == FAILED) state = WORKING;
        if (queue.isEmpty()) { state = IDLE; stateText = ""; }
        saveAll();
        notifyUi();
        kick();
        synchronized (lock) { wake = true; lock.notifyAll(); }
    }

    void loop() {
        while (true) {
            JSONObject job;
            synchronized (this) {
                if (queue.isEmpty()) { state = IDLE; stateText = ""; notifyUi(); return; }
                job = queue.get(0);
            }
            if (state == FAILED) {               // wait for the user to press "Повторить"
                waitMs(Long.MAX_VALUE);
                continue;
            }
            state = WORKING;
            stateText = job.optString("type").equals("chat") ? "Думаю…" : "Рисую картинку…";
            notifyUi();
            try {
                if (job.optString("type").equals("chat")) doChat(job);
                else doImage(job);
                synchronized (this) { if (!queue.isEmpty() && queue.get(0) == job) queue.remove(0); }
                attempt = 0;
                saveAll();
            } catch (RateLimit e) {
                attempt++;
                cooldownUntil = System.currentTimeMillis() + e.waitMs;
                cooldownTotal = e.waitMs;
                state = COOLDOWN;
                stateText = e.getMessage();
                notifyUi();
                countdown();
            } catch (Retryable e) {
                attempt++;
                if (e.hang && attempt == 2 && !job.optBoolean("fresh")) {
                    // hung twice in a row: open a new session, as if the page were reopened in a new tab
                    try { job.put("fresh", true); } catch (Exception ignored) {}
                    newSessionFromWorker();
                    continue;
                }
                if (attempt > 8) { state = FAILED; stateText = e.getMessage() + " — не вышло после нескольких попыток"; notifyUi(); continue; }
                state = RESTARTING;
                stateText = e.getMessage() + " — перезапускаю с последним запросом";
                long w = Math.min(30000, 2000L * attempt);
                cooldownUntil = System.currentTimeMillis() + w;
                cooldownTotal = w;
                notifyUi();
                countdown();
            } catch (Fatal e) {
                state = FAILED;
                stateText = e.getMessage();
                notifyUi();
            } catch (Throwable e) {
                attempt++;
                state = RESTARTING;
                stateText = "Сбой: " + e.getClass().getSimpleName() + " — перезапускаю";
                cooldownUntil = System.currentTimeMillis() + 3000;
                cooldownTotal = 3000;
                notifyUi();
                countdown();
            }
            if (queue.isEmpty()) continue;
        }
    }

    void countdown() {
        while (System.currentTimeMillis() < cooldownUntil) {
            notifyUi();
            if (waitMs(1000)) break;
        }
        cooldownUntil = 0;
    }

    /** Sleeps; returns true if woken by the user. */
    boolean waitMs(long ms) {
        synchronized (lock) {
            if (wake) { wake = false; return true; }
            try { lock.wait(ms == Long.MAX_VALUE ? 0 : ms); } catch (InterruptedException ignored) {}
            if (wake) { wake = false; return true; }
        }
        return false;
    }

    /** Runs a request with a watchdog: if it hangs longer than limitMs it is aborted and counted as a hang. */
    Net.Resp guarded(String method, String url, Map<String, String> h, byte[] body, String type, int limitMs) throws Exception {
        final Net.Call call = new Net.Call();
        current = call;
        Thread dog = new Thread(() -> {
            try { Thread.sleep(limitMs); call.cancel(); } catch (InterruptedException ignored) {}
        });
        dog.setDaemon(true);
        dog.start();
        try {
            if (freshConn) { h = new HashMap<>(h); h.put("Connection", "close"); h.put("Cache-Control", "no-cache"); }
            Net.Resp r = Net.request(method, url, h, body, type, 20000, limitMs, call);
            freshConn = false;
            return r;
        } catch (Net.NetErr e) {
            if (queue.isEmpty()) throw new Fatal("Отменено");
            throw new Retryable(call.cancelled ? "Сервис завис (нет ответа)" : "Связь оборвалась", call.cancelled);
        } finally {
            dog.interrupt();
            current = null;
        }
    }

    // ------------------------------------------------------------------ Gemini text

    static final String[] MODELS = {"gemini-flash-latest", "gemini-2.5-flash", "gemini-2.0-flash"};

    String sys(Fmt f, String style) {
        return "Ты — помощник в Android-приложении Cover Studio, которое делает обложки игр для Steam Deck и SteamGridDB. "
                + L.aiLang() + ", коротко и дружелюбно. Текущий формат: " + f.name + " " + f.w + "x" + f.h + " (" + f.use + ")"
                + (style.isEmpty() ? "" : ", стиль: " + style) + ". "
                + "Когда пользователь просит картинку или изменить картинку, в самом конце ответа добавь отдельной строкой: "
                + "PROMPT: <подробное описание картинки на английском для генератора изображений, композиция под этот формат, "
                + "без надписей и логотипов, если пользователь сам их не просил>. "
                + "Если пользователь просит оживить картинку или анимацию — объясни, что анимацию накладывает само приложение, "
                + "и добавь строку FX: <одно из: sparkle, embers, rain, snow, shine, glow, flicker, zoom>. "
                + "Если просит просто совет — PROMPT не добавляй.";
    }

    int modelIdx = 0;

    void doChat(JSONObject job) throws Exception {
        Fmt f = Fmt.byId(job.optString("fmt", "grid"));
        if (f == null) f = Fmt.GRID;
        String pv = provider();
        String txt = pv.equals("openai") ? openaiChat(job, f, false) : pv.equals("pollinations") ? openaiChat(job, f, true) : geminiChat(job, f);
        reply(txt, f);
    }

    String geminiChat(JSONObject job, Fmt f) throws Exception {
        String key = geminiKey();
        if (key.isEmpty()) throw new Fatal("Нет ключа Gemini — добавьте бесплатный ключ в разделе «Чат ИИ → Подключение»");
        int keep = job.optInt("keep", 16);
        JSONObject body = new JSONObject();
        body.put("system_instruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", sys(f, job.optString("style"))))));
        JSONArray contents = new JSONArray();
        int from = Math.max(Math.min(sessionStart, history.size()), history.size() - keep);
        // the conversation must start with a user turn
        while (from < history.size() && !"user".equals(history.get(from).role)) from++;
        for (int i = from; i < history.size(); i++) {
            Msg m = history.get(i);
            if ("note".equals(m.role)) continue;
            JSONArray parts = new JSONArray();
            String t = m.text == null ? "" : m.text;
            if ("model".equals(m.role) && m.prompt != null) t += "\nPROMPT: " + m.prompt;
            if (t.isEmpty()) t = m.image != null ? "[картинка]" : "…";
            parts.put(new JSONObject().put("text", t));
            if (m.attach != null && i == history.size() - 1) {
                Bitmap s = Img.resize(m.attach, Math.min(1024, m.attach.getWidth()), Math.round(Math.min(1024, m.attach.getWidth()) * m.attach.getHeight() / (float) m.attach.getWidth()));
                parts.put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "image/jpeg")
                        .put("data", Base64.encodeToString(Img.jpeg(s, 88), 2))));
            }
            contents.put(new JSONObject().put("role", m.role).put("parts", parts));
        }
        body.put("contents", contents);
        Map<String, String> h = new HashMap<>();
        h.put("x-goog-api-key", key);
        String model = prefs.getString("gemini_model", "").trim();
        if (model.isEmpty()) model = MODELS[Math.min(modelIdx, MODELS.length - 1)];
        Net.Resp r = guarded("POST", "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent", h,
                body.toString().getBytes("UTF-8"), "application/json", 60000);
        googleErrors(r, job, true);
        JSONObject o = new JSONObject(r.text());
        JSONArray cand = o.optJSONArray("candidates");
        StringBuilder sb = new StringBuilder();
        if (cand != null && cand.length() > 0) {
            JSONObject content = cand.getJSONObject(0).optJSONObject("content");
            JSONArray parts = content == null ? null : content.optJSONArray("parts");
            if (parts != null) for (int i = 0; i < parts.length(); i++) sb.append(parts.getJSONObject(i).optString("text"));
        }
        String txt = sb.toString().trim();
        if (txt.isEmpty()) throw new Retryable("Пустой ответ");
        return txt;
    }

    /** Splits PROMPT: / FX: lines off a reply and queues the picture right after it. */
    void reply(String txt, Fmt f) throws Exception {
        Msg m = new Msg();
        m.role = "model";
        m.fmt = f.id;
        StringBuilder clean = new StringBuilder();
        for (String line : txt.split("\n")) {
            String l = line.trim();
            if (l.toUpperCase().startsWith("PROMPT:")) m.prompt = l.substring(7).trim();
            else if (l.toUpperCase().startsWith("FX:")) m.fx = l.substring(3).trim().toLowerCase();
            else clean.append(line).append('\n');
        }
        m.text = clean.toString().trim();
        synchronized (this) {
            history.add(m);
            if (m.prompt != null && !m.prompt.isEmpty()) {
                JSONObject j = new JSONObject();
                j.put("type", "image");
                j.put("prompt", m.prompt);
                j.put("fmt", f.id);
                j.put("seed", (int) (Math.random() * 1e6));
                queue.add(1, j);
            }
        }
    }

    // ------------------------------------------------------------------ OpenAI (paid key)

    /** OpenAI chat API; poll = the same API at Pollinations (free key, chat and pictures with one key). */
    String openaiChat(JSONObject job, Fmt f, boolean poll) throws Exception {
        String key = poll ? pollKey() : openaiKey();
        if (key.isEmpty()) throw new Fatal(poll ? "Нет ключа Pollinations — нажмите «Подключить бесплатный ИИ»" : "Нет ключа OpenAI — добавьте его в разделе «Чат ИИ → Подключение»");
        int keep = job.optInt("keep", 16);
        JSONArray msgs = new JSONArray();
        msgs.put(new JSONObject().put("role", "system").put("content", sys(f, job.optString("style"))));
        int from = Math.max(Math.min(sessionStart, history.size()), history.size() - keep);
        while (from < history.size() && !"user".equals(history.get(from).role)) from++;
        for (int i = from; i < history.size(); i++) {
            Msg m = history.get(i);
            if ("note".equals(m.role)) continue;
            String t = m.text == null ? "" : m.text;
            if ("model".equals(m.role) && m.prompt != null) t += "\nPROMPT: " + m.prompt;
            if (t.isEmpty()) t = m.image != null ? "[картинка]" : "…";
            JSONObject o = new JSONObject().put("role", "model".equals(m.role) ? "assistant" : "user");
            if (m.attach != null && i == history.size() - 1) {
                Bitmap s = Img.resize(m.attach, Math.min(1024, m.attach.getWidth()), Math.round(Math.min(1024, m.attach.getWidth()) * m.attach.getHeight() / (float) m.attach.getWidth()));
                JSONArray parts = new JSONArray();
                parts.put(new JSONObject().put("type", "text").put("text", t));
                parts.put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject().put("url", "data:image/jpeg;base64," + Base64.encodeToString(Img.jpeg(s, 88), 2))));
                o.put("content", parts);
            } else o.put("content", t);
            msgs.put(o);
        }
        String model = prefs.getString(poll ? "poll_text_model" : "openai_model", "").trim();
        if (model.isEmpty()) model = poll ? "openai" : "gpt-4o-mini";
        JSONObject body = new JSONObject().put("model", model).put("messages", msgs);
        Map<String, String> h = new HashMap<>();
        h.put("Authorization", "Bearer " + key);
        String url = poll ? "https://gen.pollinations.ai/v1/chat/completions" : "https://api.openai.com/v1/chat/completions";
        Net.Resp r = guarded("POST", url, h, body.toString().getBytes("UTF-8"), "application/json", 60000);
        if (poll) {
            if (r.code == 401 || r.code == 403) throw new Fatal("Ключ Pollinations не подходит — подключите заново («Чат ИИ → Подключение»)");
            if (r.code == 402) throw new RateLimit("Бесплатный лимит Pollinations на сегодня закончился — жду пополнения", 5 * 60000);
            if (r.code == 404 && !prefs.getString("poll_text_model", "").isEmpty()) throw new Fatal("Модель «" + model + "» не найдена у Pollinations — очистите поле модели");
        }
        openaiErrors(r, job);
        JSONArray ch = new JSONObject(r.text()).optJSONArray("choices");
        String txt = ch == null || ch.length() == 0 ? "" : ch.getJSONObject(0).optJSONObject("message").optString("content", "").trim();
        if (txt.isEmpty()) throw new Retryable("Пустой ответ");
        return txt;
    }

    Bitmap openaiImage(String prompt, Fmt f) throws Exception {
        String key = openaiKey();
        if (key.isEmpty()) throw new Fatal("Нет ключа OpenAI для картинок");
        float a = f.aspect();
        String size = a > 1.2f ? "1536x1024" : a < 0.83f ? "1024x1536" : "1024x1024";
        String model = prefs.getString("openai_img_model", "").trim();
        if (model.isEmpty()) model = "gpt-image-1";
        JSONObject body = new JSONObject().put("model", model).put("prompt", prompt).put("size", size).put("n", 1);
        Map<String, String> h = new HashMap<>();
        h.put("Authorization", "Bearer " + key);
        Net.Resp r = guarded("POST", "https://api.openai.com/v1/images/generations", h, body.toString().getBytes("UTF-8"), "application/json", 180000);
        openaiErrors(r, new JSONObject());
        JSONArray d = new JSONObject(r.text()).optJSONArray("data");
        if (d == null || d.length() == 0) throw new Retryable("Пустой ответ");
        JSONObject o = d.getJSONObject(0);
        byte[] bytes;
        if (o.has("b64_json")) bytes = Base64.decode(o.optString("b64_json"), 0);
        else {
            Net.Resp g = guarded("GET", o.optString("url"), new HashMap<String, String>(), null, null, 60000);
            bytes = g.body;
        }
        Bitmap b = Img.decode(bytes, 4096);
        if (b == null) throw new Retryable("Пришла не картинка");
        return b;
    }

    void openaiErrors(Net.Resp r, JSONObject job) throws Exception {
        if (r.code == 200) return;
        String t = r.text(), msg = "", code = "";
        try { JSONObject e = new JSONObject(t).getJSONObject("error"); msg = e.optString("message"); code = e.optString("code"); } catch (Exception ignored) {}
        if (r.code == 429 && (code.contains("insufficient_quota") || msg.contains("quota"))) throw new Fatal("OpenAI: на счёте нет средств (insufficient_quota)");
        if (r.code == 429) {
            long w = 20000;
            String ra = r.header("Retry-After");
            try { if (ra != null) w = (long) (Double.parseDouble(ra.trim()) * 1000) + 1000; } catch (Exception ignored) {}
            throw new RateLimit("Лимит сервиса ИИ — пауза, потом продолжу сам", w);
        }
        if (r.code >= 500) throw new RateLimit("Сервис ИИ перегружен — подожду", 15000);
        if (r.code == 400 && (code.contains("context_length") || msg.contains("maximum context"))) {
            job.put("keep", Math.max(2, job.optInt("keep", 16) / 2));
            throw new Retryable("Разговор слишком длинный — сокращаю");
        }
        if (r.code == 401) throw new Fatal("Ключ OpenAI не подходит — проверьте его в «Подключении»");
        throw new Fatal("ИИ: " + (msg.isEmpty() ? "ошибка " + r.code : msg));
    }

    /** Maps Google API errors to retry / cooldown / fatal. */
    void googleErrors(Net.Resp r, JSONObject job, boolean text) throws Exception {
        if (r.code == 200) return;
        String t = r.text();
        String msg = "";
        try { msg = new JSONObject(t).getJSONObject("error").optString("message"); } catch (Exception ignored) {}
        if (r.code == 429) {
            long w = 30000;
            java.util.regex.Matcher mm = java.util.regex.Pattern.compile("\"retryDelay\"\\s*:\\s*\"([0-9.]+)s\"").matcher(t);
            if (mm.find()) w = (long) (Double.parseDouble(mm.group(1)) * 1000) + 1500;
            if (t.contains("PerDay") || t.contains("per day")) w = Math.max(w, 60000);
            throw new RateLimit("Лимит Google — пауза, потом продолжу сам", w);
        }
        if (r.code == 503 || r.code == 500 || r.code == 504) throw new RateLimit("Сервис Google перегружен — подожду", 15000);
        if (r.code == 400 && (msg.contains("token") || msg.contains("too long") || msg.contains("exceeds"))) {
            job.put("keep", Math.max(2, job.optInt("keep", 16) / 2));   // trim the conversation and try again
            throw new Retryable("Разговор слишком длинный — сокращаю");
        }
        if (r.code == 404 && text && modelIdx < MODELS.length - 1 && prefs.getString("gemini_model", "").trim().isEmpty()) {
            modelIdx++;
            throw new Retryable("Модель недоступна — пробую другую");
        }
        if (r.code == 400 && msg.contains("API key")) throw new Fatal("Ключ Gemini не подходит — проверьте его в «Подключении»");
        if (r.code == 401 || r.code == 403) throw new Fatal("Google отказал в доступе: " + (msg.isEmpty() ? r.code : msg));
        throw new Fatal("Google: " + (msg.isEmpty() ? "ошибка " + r.code : msg));
    }

    // ------------------------------------------------------------------ images

    static int[] genSize(Fmt f) {
        float a = f.aspect();
        int w, h;
        if (a >= 1) { w = 1600; h = Math.round(1600 / a); if (h < 512) { h = 512; w = Math.round(512 * a); } }
        else { h = 1600; w = Math.round(1600 * a); }
        if (f.isIcon() || f.id.equals("square")) { w = h = 1024; }
        if (f.isLogo()) { w = 1280; h = 640; }
        w = w / 16 * 16; h = h / 16 * 16;
        return new int[]{w, h};
    }

    void doImage(JSONObject job) throws Exception {
        Fmt f = Fmt.byId(job.optString("fmt", "grid"));
        if (f == null) f = Fmt.GRID;
        String prompt = job.optString("prompt");
        if (f.isLogo()) prompt += ", isolated game title logo on plain dark background";
        Bitmap img = engine().equals("google") ? googleImage(prompt, f, job) : engine().equals("openai") ? openaiImage(prompt, f) : pollinations(prompt, f, job.optInt("seed"));
        Msg m = new Msg();
        m.role = "model";
        m.image = img;
        m.prompt = job.optString("prompt");
        m.fmt = f.id;
        m.imageFile = "g" + System.currentTimeMillis() + ".png";
        saveBmp(img, m.imageFile, false);
        // keep the suggested effect from the reply this picture belongs to
        for (int i = history.size() - 1; i >= 0; i--) if (history.get(i).fx != null) { m.fx = history.get(i).fx; break; } else if ("user".equals(history.get(i).role)) break;
        synchronized (this) { history.add(m); }
    }

    Bitmap pollinations(String prompt, Fmt f, int seed) throws Exception {
        int[] s = genSize(f);
        String model = prefs.getString("poll_model", "flux").trim();
        if (model.isEmpty()) model = "flux";
        String url = "https://gen.pollinations.ai/image/" + Net.enc(prompt) + "?model=" + Net.enc(model) + "&width=" + s[0] + "&height=" + s[1]
                + "&seed=" + seed + "&nologo=true";
        Map<String, String> h = new HashMap<>();
        if (!pollKey().isEmpty()) h.put("Authorization", "Bearer " + pollKey());
        Net.Resp r = guarded("GET", url, h, null, null, 150000);
        if (r.code == 401) throw new Fatal("Для картинок нужен бесплатный ключ Pollinations — добавьте его в «Чат ИИ → Подключение»");
        if (r.code == 402) throw new RateLimit("Бесплатный лимит картинок закончился — жду пополнения", 5 * 60000);
        if (r.code == 429) {
            long w = 20000;
            String ra = r.header("Retry-After");
            try { if (ra != null) w = Long.parseLong(ra.trim()) * 1000 + 1000; } catch (Exception ignored) {}
            throw new RateLimit("Генератор просит подождать (кулдаун)", w);
        }
        if (r.code >= 500) throw new RateLimit("Генератор перегружен — подожду", 15000);
        if (r.code != 200) throw new Fatal("Генератор: ошибка " + r.code);
        Bitmap b = Img.decode(r.body, 4096);
        if (b == null) throw new Retryable("Пришла не картинка");
        return b;
    }

    Bitmap googleImage(String prompt, Fmt f, JSONObject job) throws Exception {
        String key = prefs.getString("gimg_key", "").trim();
        if (key.isEmpty()) key = geminiKey();
        if (key.isEmpty()) throw new Fatal("Нет ключа Google для картинок");
        float a = f.aspect();
        String ar = a > 1.9f ? "21:9" : a > 1.5f ? "16:9" : a > 1.2f ? "4:3" : a > 0.9f ? "1:1" : a > 0.72f ? "3:4" : "2:3";
        JSONObject body = new JSONObject();
        body.put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", prompt)))));
        JSONObject gc = new JSONObject().put("responseModalities", new JSONArray().put("IMAGE"));
        if (!job.optBoolean("noAspect")) gc.put("imageConfig", new JSONObject().put("aspectRatio", ar));
        body.put("generationConfig", gc);
        Map<String, String> h = new HashMap<>();
        h.put("x-goog-api-key", key);
        String model = prefs.getString("gimg_model", "gemini-2.5-flash-image").trim();
        Net.Resp r = guarded("POST", "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent", h,
                body.toString().getBytes("UTF-8"), "application/json", 150000);
        if (r.code == 400 && r.text().contains("imageConfig")) { job.put("noAspect", true); throw new Retryable("Повтор без пропорций"); }
        googleErrors(r, job, false);
        JSONArray cand = new JSONObject(r.text()).optJSONArray("candidates");
        if (cand != null && cand.length() > 0) {
            JSONObject content = cand.getJSONObject(0).optJSONObject("content");
            JSONArray parts = content == null ? null : content.optJSONArray("parts");
            if (parts != null) for (int i = 0; i < parts.length(); i++) {
                JSONObject p = parts.getJSONObject(i);
                JSONObject in = p.optJSONObject("inlineData");
                if (in == null) in = p.optJSONObject("inline_data");
                if (in != null) {
                    byte[] d = Base64.decode(in.optString("data"), 0);
                    Bitmap b = Img.decode(d, 4096);
                    if (b != null) return b;
                }
            }
        }
        throw new Retryable("Google не вернул картинку");
    }

    // ------------------------------------------------------------------ persistence

    void notifyUi() {
        Listener l = listener;
        if (l != null) Net.UI.post(l::changed);
    }

    void saveBmp(Bitmap b, String name, boolean jpg) {
        try {
            java.io.FileOutputStream o = new java.io.FileOutputStream(new File(dir, name));
            b.compress(jpg ? Bitmap.CompressFormat.JPEG : Bitmap.CompressFormat.PNG, jpg ? 90 : 100, o);
            o.close();
        } catch (Exception ignored) {}
    }

    synchronized void saveAll() {
        try {
            JSONArray h = new JSONArray();
            for (Msg m : history) {
                JSONObject o = new JSONObject();
                o.put("role", m.role);
                o.put("text", m.text);
                if (m.prompt != null) o.put("prompt", m.prompt);
                if (m.fx != null) o.put("fx", m.fx);
                if (m.fmt != null) o.put("fmt", m.fmt);
                if (m.imageFile != null) o.put("img", m.imageFile);
                if (m.attachFile != null) o.put("att", m.attachFile);
                h.put(o);
            }
            JSONArray q = new JSONArray();
            for (JSONObject j : queue) q.put(j);
            prefs.edit().putString("chat_history", h.toString()).putString("chat_queue", q.toString()).putInt("chat_session", sessionStart).apply();
        } catch (Exception ignored) {}
    }

    void load() {
        try {
            JSONArray h = new JSONArray(prefs.getString("chat_history", "[]"));
            for (int i = 0; i < h.length(); i++) {
                JSONObject o = h.getJSONObject(i);
                Msg m = new Msg();
                m.role = o.optString("role");
                m.text = o.optString("text");
                m.prompt = o.has("prompt") ? o.optString("prompt") : null;
                m.fx = o.has("fx") ? o.optString("fx") : null;
                m.fmt = o.has("fmt") ? o.optString("fmt") : null;
                if (o.has("img")) {
                    m.imageFile = o.optString("img");
                    m.image = android.graphics.BitmapFactory.decodeFile(new File(dir, m.imageFile).getAbsolutePath());
                }
                if (o.has("att")) {
                    m.attachFile = o.optString("att");
                    m.attach = android.graphics.BitmapFactory.decodeFile(new File(dir, m.attachFile).getAbsolutePath());
                }
                history.add(m);
            }
            sessionStart = prefs.getInt("chat_session", 0);
            JSONArray q = new JSONArray(prefs.getString("chat_queue", "[]"));
            for (int i = 0; i < q.length(); i++) queue.add(q.getJSONObject(i));
        } catch (Exception ignored) {}
    }
}
