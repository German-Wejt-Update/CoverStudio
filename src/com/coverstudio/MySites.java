package com.coverstudio;

import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/**
 * «Мои сайты»: other sites the user saved to take text styles or animations from. Each kind has its own list:
 * FONTS — text styles, ANIM_TEXT — text animations, ANIM_LOGO — game logo animations.
 */
final class MySites {
    private MySites() {}

    static final String FONTS = "fonts", ANIM_TEXT = "anim_t", ANIM_LOGO = "anim_l";

    static SharedPreferences prefs;

    static List<String> list(String kind) {
        List<String> l = new ArrayList<>();
        if (prefs == null) return l;
        try {
            JSONArray a = new JSONArray(prefs.getString("mysites_" + kind, "[]"));
            for (int i = 0; i < a.length(); i++) l.add(a.getString(i));
        } catch (Exception ignored) {}
        return l;
    }

    static void put(String kind, List<String> l) {
        if (prefs == null) return;
        JSONArray a = new JSONArray();
        for (String s : l) a.put(s);
        prefs.edit().putString("mysites_" + kind, a.toString()).apply();
    }

    /** the saved address with the same site (host), or null */
    static String find(String kind, String url) {
        String h = host(url);
        if (h.isEmpty()) return null;
        for (String s : list(kind)) if (host(s).equals(h)) return s;
        return null;
    }

    /** new sites come at the end of the row */
    static void add(String kind, String url) {
        if (url == null || url.isEmpty() || find(kind, url) != null) return;
        List<String> l = list(kind);
        l.add(url);
        put(kind, l);
    }

    static void remove(String kind, java.util.Collection<String> urls) {
        List<String> l = list(kind);
        l.removeAll(urls);
        put(kind, l);
    }

    /** «cssanimation.io» out of «https://www.cssanimation.io/page» */
    static String host(String url) {
        if (url == null) return "";
        String s = url.trim().replaceFirst("^[a-zA-Z]+://", "");
        int k = s.indexOf('/');
        if (k >= 0) s = s.substring(0, k);
        k = s.indexOf('?');
        if (k >= 0) s = s.substring(0, k);
        s = s.toLowerCase(java.util.Locale.US);
        if (s.startsWith("www.")) s = s.substring(4);
        return s;
    }

    /** an address typed by hand: «site.com» → «https://site.com/» */
    static String normal(String s) {
        if (s == null) return "";
        s = s.trim();
        if (s.isEmpty()) return "";
        if (!s.matches("(?i)^https?://.*")) s = "https://" + s;
        if (s.indexOf('/', 8) < 0) s += "/";
        return s;
    }
}
