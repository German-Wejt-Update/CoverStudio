package com.coverstudio;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Interface language. The app is written in Russian; other languages come from a dictionary
 * (assets/lang/&lt;code&gt;.tsv: Russian text TAB translation). Whole texts are looked up first; texts glued from
 * pieces at run time are translated piece by piece.
 */
public final class L {
    private L() {}

    /** codes and their own names; "" = as on the device */
    public static final String[] CODES = {"", "ru", "en", "en_GB", "de", "fr", "es", "it", "pt", "da", "fi", "sl", "tr", "hi", "zh", "ja", "ko"};
    public static final String[] NAMES = {"Как в системе", "Русский", "English (US)", "English (UK)", "Deutsch", "Français", "Español", "Italiano",
            "Português", "Dansk", "Suomi", "Slovenščina", "Türkçe", "हिन्दी", "中文（简体）", "日本語", "한국어"};
    /** the language's name in English — for the AI chat («Answer in …») */
    static final String[] AI = {"", "Russian", "English", "British English", "German", "French", "Spanish", "Italian",
            "Portuguese", "Danish", "Finnish", "Slovenian", "Turkish", "Hindi", "Simplified Chinese", "Japanese", "Korean"};

    static String lang = "ru";
    static final Map<String, String> dict = new HashMap<>();
    static final List<String> pieces = new ArrayList<>();
    static final Map<String, String> cache = new HashMap<>();

    public static String code() { return lang; }

    public static boolean ru() { return "ru".equals(lang); }

    /** is there a dictionary for this language in the app */
    public static boolean has(Context c, String code) {
        if ("ru".equals(code) || code.isEmpty()) return true;
        try { c.getAssets().open("lang/" + code + ".tsv").close(); return true; } catch (Exception e) { return false; }
    }

    /** chosen setting ("" = system) */
    public static String setting(SharedPreferences p) { return p.getString("lang", ""); }

    /** Loads the language from the settings (call before building any screen). */
    public static void init(Context c, SharedPreferences p) {
        String s = setting(p);
        if (s.isEmpty()) {
            String sys = java.util.Locale.getDefault().getLanguage(), land = java.util.Locale.getDefault().getCountry();
            if ("ru".equals(sys) || "uk".equals(sys) || "be".equals(sys) || "kk".equals(sys)) s = "ru";
            else if ("en".equals(sys) && ("GB".equals(land) || "IE".equals(land))) s = "en_GB";
            else {
                s = "en";
                for (String code : CODES) if (!code.isEmpty() && code.equals(sys) && has(c, code)) s = code;
            }
        }
        if (!"ru".equals(s) && !has(c, s)) s = "en";        // a language without its dictionary: English
        lang = s;
        dict.clear();
        pieces.clear();
        cache.clear();
        if (ru()) return;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("lang/" + lang + ".tsv"), "UTF-8"))) {
            for (String line; (line = r.readLine()) != null; ) {
                int tab = line.indexOf('\t');
                if (tab <= 0) continue;
                String k = line.substring(0, tab).replace("\\n", "\n"), v = line.substring(tab + 1).replace("\\n", "\n");
                dict.put(k, v);
                if (k.length() >= 3 && !k.trim().isEmpty()) pieces.add(k);
            }
        } catch (Exception e) {
            lang = "ru";            // no dictionary: stay in Russian rather than show half-translated screens
            return;
        }
        Collections.sort(pieces, (a, b) -> b.length() - a.length());
    }

    static boolean cyr(String s) {
        for (int i = 0; i < s.length(); i++) { char ch = s.charAt(i); if (ch >= 'А' && ch <= 'я' || ch == 'ё' || ch == 'Ё') return true; }
        return false;
    }

    /** Translates a text for the screen (Russian is returned as is). */
    public static String t(String s) {
        if (s == null || ru() || s.isEmpty() || !cyr(s)) return s;
        String d = dict.get(s);
        if (d != null) return d;
        synchronized (cache) {
            String c = cache.get(s);
            if (c != null) return c;
        }
        String r = s;
        for (String k : pieces) {
            if (r.indexOf(k) >= 0) { r = r.replace(k, dict.get(k)); if (!cyr(r)) break; }
        }
        // short pieces only at the start or the end ("В Grid", "12 КБ")
        if (cyr(r)) for (Map.Entry<String, String> e : dict.entrySet()) {
            String k = e.getKey();
            if (k.length() >= 3 || k.trim().isEmpty()) continue;
            if (r.startsWith(k)) r = e.getValue() + r.substring(k.length());
            else if (r.endsWith(k) && k.length() >= 2) r = r.substring(0, r.length() - k.length()) + e.getValue();
        }
        synchronized (cache) {
            if (cache.size() > 600) cache.clear();
            cache.put(s, r);
        }
        return r;
    }

    public static CharSequence t(CharSequence s) { return s instanceof String ? t((String) s) : s; }

    public static String[] t(String[] a) {
        String[] r = new String[a.length];
        for (int i = 0; i < a.length; i++) r[i] = t(a[i]);
        return r;
    }

    /** a line for the AI so it answers in the interface language */
    public static String aiLang() {
        if (ru()) return "Отвечай по-русски";
        for (int i = 0; i < CODES.length; i++) if (CODES[i].equals(lang) && !AI[i].isEmpty()) return "Answer in " + AI[i];
        return "Answer in English";
    }
}
