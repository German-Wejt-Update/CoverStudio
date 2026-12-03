package com.coverstudio;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small view-building helpers. All UI is built in code (no XML). */
public final class Ui {
    private Ui() {}

    public static final int BG = 0xFF0E1118, CARD = 0xFF181C24, STROKE = 0xFF282E3A, TXT = 0xFFE8ECF1, SUB = 0xFF9AA4B2,
            ACC = 0xFF3D8BFF, OK = 0xFF22C55E, WARN = 0xFFF59E0B, ERR = 0xFFEF4444, CHIP = 0xFF20252F, SEL = 0xFF1E2C46,
            DIS = 0xFF242833, DIS_T = 0xFF5A6270;
    // constants mirrored from the SDK (literal values)
    public static final int MATCH = -1, WRAP = -2, VERTICAL = 1, HORIZONTAL = 0, GONE = 8, VISIBLE = 0, INVISIBLE = 4;
    public static final int G_CENTER = 17, G_CENTER_V = 16, G_CENTER_H = 1, G_START = 8388611, G_END = 8388613, G_TOP = 48, G_BOTTOM = 80;

    public static float density = 3f;
    /** screen width in dp (updated on rotation) */
    public static float screenDp = 400;

    /** tablet / landscape layout with two columns */
    public static boolean wide() { return screenDp >= 820; }

    public static int dp(float v) { return (int) (v * density + 0.5f); }

    public static GradientDrawable round(int fill, float radiusDp, int stroke, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) g.setStroke(dp(strokeDp), stroke);
        return g;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TV(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** Text shown exactly as given (chat messages, names) — not translated. */
    public static TextView plain(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(HORIZONTAL);
        l.setGravity(G_CENTER_V);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    public static LinearLayout.LayoutParams lp(int w, int h, float weight) { return new LinearLayout.LayoutParams(w, h, weight); }

    public static LinearLayout.LayoutParams lpm(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    /** Rounded card container. */
    public static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        l.setBackground(round(CARD, 18, STROKE, 1));
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        return l;
    }

    public static TextView chip(Context c, String s, boolean on) {
        TextView t = text(c, s, 14, on ? 0xFFFFFFFF : SUB, false);
        t.setPadding(dp(14), dp(7), dp(14), dp(7));
        t.setGravity(G_CENTER);
        setChip(t, on);
        return t;
    }

    public static void setChip(TextView t, boolean on) {
        t.setBackground(round(on ? ACC : CHIP, 18, STROKE, on ? 0 : 1));
        t.setTextColor(on ? 0xFFFFFFFF : SUB);
    }

    /** Big pill button. */
    public static TextView button(Context c, String s, int color) {
        TextView t = text(c, s, 17, 0xFFFFFFFF, true);
        t.setGravity(G_CENTER);
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        t.setBackground(round(color, 26, 0, 0));
        return t;
    }

    public static void setEnabledLook(TextView b, boolean en, int color) {
        b.setEnabled(en);
        b.setBackground(round(en ? color : DIS, 26, 0, 0));
        b.setTextColor(en ? 0xFFFFFFFF : DIS_T);
    }

    /** Small secondary pill button. */
    public static TextView small(Context c, String s, boolean primary) {
        TextView t = text(c, s, 14, primary ? 0xFFFFFFFF : TXT, true);
        t.setGravity(G_CENTER);
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        t.setBackground(round(primary ? ACC : CHIP, 18, STROKE, primary ? 0 : 1));
        return t;
    }

    public static EditText input(Context c, String hint, boolean secret) {
        EditText e = new EditText(c);
        e.setHint(L.t(hint));
        e.setHintTextColor(SUB);
        e.setTextColor(TXT);
        e.setTextSize(16);
        e.setSingleLine(true);
        e.setInputType(secret ? 0x81 : (1 | 0x80000));
        e.setBackground(round(0xFF0B0D12, 14, STROKE, 1));
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        return e;
    }

    /** Horizontal scroll strip of chips. */
    public static HorizontalScrollView strip(Context c, LinearLayout inner) {
        HorizontalScrollView h = new HorizontalScrollView(c);
        h.setHorizontalScrollBarEnabled(false);
        h.addView(inner);
        return h;
    }

    public static View gap(Context c, int dpH) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(dpH)));
        return v;
    }

    public static void addGapped(LinearLayout parent, View child, int leftDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(WRAP, WRAP);
        p.leftMargin = dp(leftDp);
        parent.addView(child, p);
    }

    public static void pad(View v, int dp) { v.setPadding(dp(dp), dp(dp), dp(dp), dp(dp)); }

    public static ViewGroup.LayoutParams full() { return new ViewGroup.LayoutParams(MATCH, MATCH); }

    /** Card with a title row (and optional view on the right of the title). */
    public static LinearLayout card(Context c, String title, View right) {
        LinearLayout l = card(c);
        l.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout h = row(c);
        h.addView(text(c, title, 18, TXT, true), lp(0, WRAP, 1));
        if (right != null) h.addView(right);
        l.addView(h, lpm(MATCH, WRAP, 0, 0, 0, 6));
        return l;
    }

    /** Text link (accent colour). */
    public static TextView link(Context c, String s) {
        TextView t = text(c, s, 15, ACC, true);
        t.setPadding(dp(6), dp(4), dp(6), dp(4));
        return t;
    }

    /**
     * Two columns side by side on wide screens, stacked on phones. Returns {left, right}.
     * On phones both point into the same vertical flow.
     */
    public static LinearLayout[] split(Context c, LinearLayout parent, float lw, float rw, int topDp) {
        if (!wide()) {
            LinearLayout a = col(c), b = col(c);
            parent.addView(a, lpm(MATCH, WRAP, 0, topDp, 0, 0));
            parent.addView(b, lpm(MATCH, WRAP, 0, 12, 0, 0));
            return new LinearLayout[]{a, b};
        }
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(HORIZONTAL);
        LinearLayout a = col(c), b = col(c);
        r.addView(a, lp(0, WRAP, lw));
        LinearLayout.LayoutParams bp = lp(0, WRAP, rw);
        bp.leftMargin = dp(14);
        r.addView(b, bp);
        parent.addView(r, lpm(MATCH, WRAP, 0, topDp, 0, 0));
        return new LinearLayout[]{a, b};
    }

    /** Adds a child filling the width with a top margin. */
    public static void add(LinearLayout parent, View v, int topDp) { parent.addView(v, lpm(MATCH, WRAP, 0, topDp, 0, 0)); }

    /** Row of chips that wraps onto new lines (simple flow layout made of rows). */
    public static LinearLayout flow(Context c, View[] items, int maxPerRow) {
        LinearLayout l = col(c);
        LinearLayout r = null;
        for (int i = 0; i < items.length; i++) {
            if (i % maxPerRow == 0) { r = row(c); l.addView(r, lpm(WRAP, WRAP, 0, i == 0 ? 0 : 8, 0, 0)); }
            LinearLayout.LayoutParams p = lp(WRAP, WRAP);
            p.rightMargin = dp(8);
            r.addView(items[i], p);
        }
        return l;
    }

    public static String mb(long bytes) {
        if (bytes < 1024 * 100) return String.format(java.util.Locale.US, "%.0f КБ", bytes / 1024f);
        return String.format(java.util.Locale.US, "%.1f МБ", bytes / 1048576f).replace('.', ',');
    }
}
