package com.coverstudio;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A screen: builds its view on demand; sub-screens get a back header. */
public abstract class Scr {
    protected final App a;
    View cached;
    /** shown as a section page (no back header) */
    public boolean embedded;

    protected Scr(App a) { this.a = a; }

    /** Build the screen content. */
    protected abstract View build();

    /** Title for pushed screens (null for tabs). */
    protected String title() { return null; }

    protected String subtitle() { return null; }

    public void onShow() {}

    public void onHide() {}

    /** Rebuild on next show (tabs refresh their data). */
    /** the device's Back button: true = handled by the screen (for example, back in a web page) */
    public boolean onBack() { return false; }

    protected boolean rebuildOnShow() { return true; }

    View view() {
        if (cached == null || rebuildOnShow()) {
            View body = build();
            String t = title();
            if (t == null || embedded) cached = body;
            else {
                LinearLayout l = Ui.col(a);
                LinearLayout h = Ui.row(a);
                h.setPadding(Ui.dp(8), Ui.dp(2), Ui.dp(16), Ui.dp(6));
                TextView back = Ui.text(a, "←", 26, Ui.TXT, true);
                back.setPadding(Ui.dp(10), Ui.dp(4), Ui.dp(14), Ui.dp(4));
                back.setOnClickListener(v -> a.pop());
                h.addView(back);
                LinearLayout tl = Ui.col(a);
                tl.addView(Ui.text(a, t, 20, Ui.TXT, true));
                String st = subtitle();
                if (st != null) tl.addView(Ui.text(a, st, 13, Ui.SUB, false));
                h.addView(tl, Ui.lp(0, Ui.WRAP, 1));
                l.addView(h);
                l.addView(body, Ui.lp(Ui.MATCH, 0, 1));
                cached = l;
            }
        }
        return cached;
    }

    /** Standard scrolling page with padding. */
    protected LinearLayout page(ScrollView[] out) {
        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(true);
        LinearLayout l = Ui.col(a);
        l.setPadding(Ui.dp(Ui.wide() ? 24 : 16), Ui.dp(Ui.wide() ? 14 : 8), Ui.dp(Ui.wide() ? 24 : 16), Ui.dp(24));
        sv.addView(l);
        out[0] = sv;
        return l;
    }

    protected TextView section(LinearLayout parent, String s) {
        TextView t = Ui.text(a, s, 16, Ui.TXT, true);
        LinearLayout.LayoutParams p = Ui.lp(Ui.WRAP, Ui.WRAP);
        p.topMargin = Ui.dp(14);
        p.bottomMargin = Ui.dp(6);
        parent.addView(t, p);
        return t;
    }

    protected TextView note(LinearLayout parent, String s) {
        TextView t = Ui.text(a, s, 13, Ui.SUB, false);
        parent.addView(t);
        return t;
    }
}
