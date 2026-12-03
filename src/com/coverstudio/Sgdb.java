package com.coverstudio;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** SteamGridDB API v2 client (key from the user's account, sent as Bearer token). */
public final class Sgdb {
    public static final String BASE = "https://www.steamgriddb.com/api/v2";
    public static final String SITE = "https://www.steamgriddb.com";

    public static final class Game {
        public int id;
        public String name, year = "";
        public List<String> types = new ArrayList<>();
        public boolean verified;
    }

    public static final class Asset {
        public int id, w, h;
        public String url, thumb, style = "", mime = "", author = "";
        public boolean animated, nsfw, humor;
    }

    public static final class ApiErr extends Exception {
        public final int code;
        public ApiErr(int code, String m) { super(m); this.code = code; }
    }

    final String key;

    public Sgdb(String key) { this.key = key == null ? "" : key.trim(); }

    public boolean hasKey() { return key.length() > 0; }

    Map<String, String> auth() {
        Map<String, String> h = new HashMap<>();
        h.put("Authorization", "Bearer " + key);
        return h;
    }

    JSONObject call(String path) throws Exception {
        if (!hasKey()) throw new ApiErr(401, "Нет ключа SteamGridDB — войдите в аккаунт в Настройках");
        Net.Resp r = Net.get(BASE + path, auth());
        if (r.code == 401 || r.code == 403) throw new ApiErr(r.code, "Ключ SteamGridDB не подходит — войдите в аккаунт заново");
        if (r.code == 404) return new JSONObject("{\"success\":true,\"data\":[]}");
        if (r.code == 429) throw new ApiErr(429, "SteamGridDB просит подождать (слишком много запросов)");
        if (r.code >= 400) throw new ApiErr(r.code, "SteamGridDB: ошибка " + r.code);
        return new JSONObject(r.text());
    }

    public List<Game> search(String term) throws Exception {
        JSONObject o = call("/search/autocomplete/" + Net.enc(term));
        JSONArray a = o.optJSONArray("data");
        List<Game> res = new ArrayList<>();
        if (a == null) return res;
        for (int i = 0; i < a.length(); i++) {
            JSONObject g = a.getJSONObject(i);
            Game x = new Game();
            x.id = g.optInt("id");
            x.name = g.optString("name");
            long rd = g.optLong("release_date", 0);
            if (rd > 0) {
                java.util.Calendar cal = java.util.Calendar.getInstance();
                cal.setTimeInMillis(rd * 1000);
                x.year = String.valueOf(cal.get(java.util.Calendar.YEAR));
            }
            JSONArray t = g.optJSONArray("types");
            if (t != null) for (int k = 0; k < t.length(); k++) x.types.add(t.optString(k));
            x.verified = g.optBoolean("verified");
            res.add(x);
        }
        return res;
    }

    /** kind: "grids", "heroes", "logos", "icons". animated: 0 = all, 1 = static only, 2 = animated only. */
    public List<Asset> assets(String kind, int gameId, String dims, int animated, int page) throws Exception {
        StringBuilder q = new StringBuilder("/" + kind + "/game/" + gameId + "?page=" + page);
        if (dims != null) q.append("&dimensions=").append(dims);
        q.append("&types=").append(animated == 1 ? "static" : animated == 2 ? "animated" : "static,animated");
        q.append("&nsfw=false&humor=any");
        JSONObject o = call(q.toString());
        JSONArray a = o.optJSONArray("data");
        List<Asset> res = new ArrayList<>();
        if (a == null) return res;
        for (int i = 0; i < a.length(); i++) {
            JSONObject g = a.getJSONObject(i);
            Asset x = new Asset();
            x.id = g.optInt("id");
            x.url = g.optString("url");
            x.thumb = g.optString("thumb", x.url);
            x.w = g.optInt("width");
            x.h = g.optInt("height");
            x.style = g.optString("style");
            x.mime = g.optString("mime");
            x.nsfw = g.optBoolean("nsfw");
            x.humor = g.optBoolean("humor");
            JSONObject au = g.optJSONObject("author");
            if (au != null) x.author = au.optString("name");
            x.animated = x.mime.contains("webp") || x.url.endsWith(".webp") || "animated".equals(g.optString("type"));
            res.add(x);
        }
        return res;
    }

    public int count(String kind, int gameId, String dims) {
        try { return assets(kind, gameId, dims, 0, 0).size(); } catch (Exception e) { return -1; }
    }

    public static byte[] download(String url) throws Exception {
        Net.Resp r = Net.request("GET", url, null, null, null, 15000, 60000, null);
        if (r.code != 200) throw new ApiErr(r.code, "Не удалось скачать (" + r.code + ")");
        return r.body;
    }

    /** Uploads under the user's account. kind = grids/heroes/logos/icons. */
    public String upload(String kind, int gameId, String style, byte[] data, String filename, String mime, boolean nsfw, boolean humor, boolean epilepsy) throws Exception {
        if (!hasKey()) throw new ApiErr(401, "Сначала войдите в аккаунт SteamGridDB (Настройки)");
        // the site takes the picture in the field «asset» for every section (grids / heroes / logos / icons)
        String field = "asset";
        Net.Multipart m = new Net.Multipart().field("game_id", String.valueOf(gameId));
        if (style != null) m.field("style", style);
        if (nsfw) m.field("nsfw", "true");
        if (humor) m.field("humor", "true");
        if (epilepsy) m.field("epilepsy", "true");
        m.file(field, filename, mime, data);
        byte[] body = m.build();
        Net.Resp r = Net.request("POST", BASE + "/" + kind, auth(), body, m.type(), 20000, 180000, null);
        String txt = r.text();
        if (r.code >= 200 && r.code < 300) {
            try {
                JSONObject o = new JSONObject(txt);
                if (o.optBoolean("success", true)) return "ok";
                return errText(o, r.code);
            } catch (Exception e) { return "ok"; }
        }
        try { return errText(new JSONObject(txt), r.code); } catch (Exception e) {
            if (r.code == 413) return "Файл слишком большой для сайта";
            return "Ошибка " + r.code;
        }
    }

    static String errText(JSONObject o, int code) {
        JSONArray e = o.optJSONArray("errors");
        if (e != null && e.length() > 0) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < e.length(); i++) { if (i > 0) sb.append("; "); sb.append(e.opt(i)); }
            return sb.toString();
        }
        return "Ошибка " + code;
    }

    public static boolean validKey(String key) {
        try {
            Map<String, String> h = new HashMap<>();
            h.put("Authorization", "Bearer " + key.trim());
            Net.Resp r = Net.get(BASE + "/search/autocomplete/portal", h);
            return r.code == 200;
        } catch (Exception e) { return false; }
    }
}
