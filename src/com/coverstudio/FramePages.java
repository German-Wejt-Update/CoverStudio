package com.coverstudio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Pieces of the frame list in Конструктор → Рамка: pages of templates swiped sideways (snapping smoothly to a page)
 * with dots under them, the round «⋮» button and the icons of its mini menu.
 */
public final class FramePages {
    private FramePages() {}

    public interface PageListener { void page(int p); }

    /** Pages side by side; a swipe moves smoothly to the next / previous page. */
    public static class Pager extends HorizontalScrollView {
        final LinearLayout inner;
        int page, startPage;
        boolean flung;
        PageListener listener;

        public Pager(Context c) {
            super(c);
            setHorizontalScrollBarEnabled(false);
            setOverScrollMode(2);                      // OVER_SCROLL_NEVER
            inner = new LinearLayout(c);
            inner.setOrientation(Ui.HORIZONTAL);
            addView(inner);
        }

        public void addPage(View v) {
            inner.addView(v, new LinearLayout.LayoutParams(getWidth() > 0 ? getWidth() : Ui.dp(300), Ui.WRAP));
        }

        public int pages() { return inner.getChildCount(); }

        /** opens a page at once (no animation) — after the list is rebuilt */
        public void openPage(int p) {
            page = Math.max(0, Math.min(pages() - 1, p));
            if (getWidth() > 0) scrollTo(page * getWidth(), 0);
        }

        /** every page is exactly as wide as the visible area (set while measuring, so no page shows half of the next) */
        @Override
        protected void onMeasure(int ws, int hs) {
            int w = View.MeasureSpec.getSize(ws) - getPaddingLeft() - getPaddingRight();
            if (w > 0)
                for (int i = 0; i < inner.getChildCount(); i++) {
                    LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) inner.getChildAt(i).getLayoutParams();
                    if (p.width != w) p.width = w;
                }
            super.onMeasure(ws, hs);
        }

        /** a new list opens straight on its page (set during layout, before it is drawn — no jump from the first page) */
        boolean placed;

        @Override
        protected void onLayout(boolean ch, int l, int t, int r, int b) {
            super.onLayout(ch, l, t, r, b);
            if (!placed && getWidth() > 0) { placed = true; scrollTo(page * getWidth(), 0); }
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            if (w <= 0 || w == ow) return;
            if (ow > 0) post(() -> scrollTo(page * getWidth(), 0));
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == 0) startPage = page;              // ACTION_DOWN
            return super.onInterceptTouchEvent(e);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int act = e.getActionMasked();
            if (act == 0) startPage = page;
            flung = false;
            boolean r = super.onTouchEvent(e);
            if ((act == 1 || act == 3) && !flung) {                      // ACTION_UP / ACTION_CANCEL without a fling
                int w = Math.max(1, getWidth()), dx = getScrollX() - startPage * w, p = startPage;
                if (dx > w / 5) p++;
                else if (dx < -w / 5) p--;
                snap(p);
            }
            return r;
        }

        /** a fling goes exactly one page in its direction */
        @Override
        public void fling(int vx) {
            flung = true;
            snap(startPage + (vx > 0 ? 1 : vx < 0 ? -1 : 0));
        }

        void snap(int p) {
            p = Math.max(0, Math.min(pages() - 1, p));
            page = p;
            smoothScrollTo(p * getWidth(), 0);
            if (listener != null) listener.page(p);
        }
    }

    /** dots under the pages: the current page is the bright one */
    public static class Dots extends View {
        int n, cur;

        public Dots(Context c) { super(c); }

        public void set(int n, int cur) { this.n = n; this.cur = cur; invalidate(); }

        @Override
        protected void onMeasure(int ws, int hs) { setMeasuredDimension(View.MeasureSpec.getSize(ws), Ui.dp(20)); }

        @Override
        protected void onDraw(Canvas c) {
            if (n < 2) return;
            float d = Ui.density, gap = 14 * d, x0 = getWidth() / 2f - gap * (n - 1) / 2f, y = getHeight() / 2f;
            Paint p = new Paint(1);
            for (int i = 0; i < n; i++) {
                p.setColor(i == cur ? 0xFFFFFFFF : 0xFF3A4050);
                c.drawCircle(x0 + i * gap, y, (i == cur ? 4.5f : 3.5f) * d, p);
            }
        }
    }

    /** the round button with three dots (✕ while templates are being picked) */
    public static class MoreBtn extends View {
        public boolean close;

        public MoreBtn(Context c) {
            super(c);
            setClickable(true);
        }

        @Override
        protected void onMeasure(int ws, int hs) { setMeasuredDimension(Ui.dp(34), Ui.dp(34)); }

        @Override
        protected void onDraw(Canvas c) {
            float d = Ui.density, w = getWidth(), h = getHeight(), cx = w / 2, cy = h / 2;
            Paint p = new Paint(1);
            p.setColor(0xFF2A2E3A);
            c.drawCircle(cx, cy, Math.min(w, h) / 2, p);
            p.setColor(0xFFFFFFFF);
            if (close) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.2f * d);
                p.setStrokeCap(Paint.Cap.ROUND);
                float r = 5.5f * d;
                c.drawLine(cx - r, cy - r, cx + r, cy + r, p);
                c.drawLine(cx + r, cy - r, cx - r, cy + r, p);
            } else
                for (int i = -1; i <= 1; i++) c.drawCircle(cx, cy + i * 6 * d, 2f * d, p);
        }
    }

    /**
     * A row of section chips (scrolling sideways) with the «⋮» button right after them. The button is measured first,
     * so it is always on screen: next to the last chip, or at the right edge when the chips don't all fit.
     */
    public static class EndRow extends android.view.ViewGroup {
        final View strip, end;
        final int gap, endTop;

        public EndRow(Context c, View strip, View end, int gapPx, int endTopPx) {
            super(c);
            this.strip = strip;
            this.end = end;
            gap = gapPx;
            endTop = endTopPx;
            addView(strip);
            addView(end);
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            int w = View.MeasureSpec.getSize(ws);
            end.measure(View.MeasureSpec.makeMeasureSpec(Ui.dp(34), 1073741824), View.MeasureSpec.makeMeasureSpec(Ui.dp(34), 1073741824));   // EXACTLY
            int room = Math.max(0, w - end.getMeasuredWidth() - gap);
            strip.measure(View.MeasureSpec.makeMeasureSpec(room, -2147483648), View.MeasureSpec.makeMeasureSpec(0, 0));                    // AT_MOST, UNSPECIFIED
            int h = Math.max(strip.getMeasuredHeight(), end.getMeasuredHeight() + endTop);
            setMeasuredDimension(w, h);
        }

        @Override
        protected void onLayout(boolean ch, int l, int t, int r, int b) {
            int sw = strip.getMeasuredWidth(), h = b - t;
            strip.layout(0, 0, sw, strip.getMeasuredHeight());
            int ex = sw + gap, eh = end.getMeasuredHeight(), ey = endTop + (h - endTop - eh) / 2;
            end.layout(ex, ey, ex + end.getMeasuredWidth(), ey + eh);
        }
    }

    public interface Act { void run(); }

    /**
     * Mini menu like in Claude: a dark rounded box under the «⋮» button, a grey title on top, items with line icons.
     * icons: 0 — move, 1 — delete (bin), 2 — rename (pencil); a red colour for deleting.
     */
    public static void menu(Context a, View anchor, String head, String[] names, int[] icons, int[] colors, Act[] acts) {
        LinearLayout box = Ui.col(a);
        box.setPadding(0, Ui.dp(10), 0, Ui.dp(6));
        box.setBackground(Ui.round(0xFF1C1F26, 14, 0xFF343945, 1));
        TextView h = Ui.text(a, head, 13, 0xFF8F96A3, false);
        h.setPadding(Ui.dp(16), 0, Ui.dp(16), Ui.dp(6));
        h.setMaxLines(2);
        box.addView(h);
        final int w = Ui.dp(270);
        final android.widget.PopupWindow pw = new android.widget.PopupWindow(box, w, Ui.WRAP, true);
        for (int k = 0; k < names.length; k++) {
            final Act act = acts[k];
            LinearLayout r = Ui.row(a);
            r.setGravity(Ui.G_CENTER_V);
            r.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(12));
            r.addView(new MenuIcon(a, icons[k], colors[k]));
            Ui.addGapped(r, Ui.text(a, names[k], 16, colors[k], false), 16);
            r.setClickable(true);
            r.setOnClickListener(v -> { pw.dismiss(); act.run(); });
            box.addView(r, Ui.lp(Ui.MATCH, Ui.WRAP));
        }
        pw.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        pw.setOutsideTouchable(true);
        pw.setElevation(Ui.dp(12));
        pw.showAsDropDown(anchor, anchor.getWidth() - w, Ui.dp(6));
    }

    /** Search line like in Telegram: a long oval with a magnifier inside, the text, ✕ to clear it. */
    public static class SearchPill extends LinearLayout {
        public final android.widget.EditText input;

        public SearchPill(Context c, String hint) {
            super(c);
            setOrientation(Ui.HORIZONTAL);
            setGravity(Ui.G_CENTER_V);
            setBackground(Ui.round(0xFF1E2430, 24, 0xFF2A3140, 1));
            setPadding(Ui.dp(14), 0, Ui.dp(10), 0);
            addView(new MenuIcon(c, 3, Ui.SUB));
            input = Ui.input(c, hint, false);
            input.setBackground(null);
            input.setPadding(Ui.dp(10), Ui.dp(8), Ui.dp(8), Ui.dp(8));
            input.setTextSize(15);
            input.setImeOptions(3);                                     // IME_ACTION_SEARCH
            addView(input, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
            final MenuIcon clear = new MenuIcon(c, 4, Ui.SUB);
            clear.setClickable(true);
            clear.setVisibility(Ui.GONE);
            clear.setOnClickListener(v -> input.setText(""));
            addView(clear);
            input.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence x, int st, int n, int af) {}

                public void onTextChanged(CharSequence x, int st, int b, int n) {}

                public void afterTextChanged(android.text.Editable e) { clear.setVisibility(e.length() > 0 ? Ui.VISIBLE : Ui.GONE); }
            });
        }
    }

    /** blue round button with a download arrow, on a picture: takes it */
    public static class DownloadBtn extends View {
        public DownloadBtn(Context c) {
            super(c);
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), d = Ui.density, cx = w / 2, cy = h / 2;
            Paint p = new Paint(1);
            p.setColor(0x66000000);
            c.drawCircle(cx, cy + d, Math.min(w, h) / 2 - d, p);
            p.setColor(Ui.ACC);
            c.drawCircle(cx, cy, Math.min(w, h) / 2 - d, p);
            p.setColor(0xFFFFFFFF);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.2f * d);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            float k = w / 32f;
            Path s = new Path();
            s.moveTo(cx, cy - 8 * k); s.lineTo(cx, cy + 4 * k);
            s.moveTo(cx - 5 * k, cy - 1 * k); s.lineTo(cx, cy + 4 * k); s.lineTo(cx + 5 * k, cy - 1 * k);
            s.moveTo(cx - 7 * k, cy + 8 * k); s.lineTo(cx + 7 * k, cy + 8 * k);
            c.drawPath(s, p);
        }
    }

    /** round «refresh the page» button: two arrows chasing each other in a circle (like on recyclable packaging) */
    public static class RefreshBtn extends View {
        public RefreshBtn(Context c) {
            super(c);
            setClickable(true);
            setBackground(Ui.round(Ui.CHIP, 22, Ui.STROKE, 1));
        }

        @Override
        protected void onMeasure(int ws, int hs) { setMeasuredDimension(Ui.dp(40), Ui.dp(40)); }

        @Override
        protected void onDraw(Canvas c) {
            float d = Ui.density, cx = getWidth() / 2f, cy = getHeight() / 2f, R = 9 * d;
            Paint p = new Paint(1);
            p.setColor(Ui.TXT);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.2f * d);
            p.setStrokeCap(Paint.Cap.ROUND);
            android.graphics.RectF o = new android.graphics.RectF(cx - R, cy - R, cx + R, cy + R);
            Paint h = new Paint(1);
            h.setColor(Ui.TXT);
            for (int k = 0; k < 2; k++) {
                float start = -60 + k * 180;
                c.drawArc(o, start, 140, false, p);
                // arrow head at the end of the arc, pointing along it (clockwise)
                double e = Math.toRadians(start + 140);
                float ex = cx + R * (float) Math.cos(e), ey = cy + R * (float) Math.sin(e);
                float tx = -(float) Math.sin(e), ty = (float) Math.cos(e);           // direction of travel
                float nx = (float) Math.cos(e), ny = (float) Math.sin(e);            // outward
                float a = 4.2f * d;
                Path t = new Path();
                t.moveTo(ex + tx * a, ey + ty * a);
                t.lineTo(ex - tx * a * 0.4f + nx * a, ey - ty * a * 0.4f + ny * a);
                t.lineTo(ex - tx * a * 0.4f - nx * a, ey - ty * a * 0.4f - ny * a);
                t.close();
                c.drawPath(t, h);
            }
        }
    }

    public interface GamePick { void game(Sgdb.Game g); }

    /** Finds games on SteamGridDB by name (also typed in Russian letters) and lists up to 6 of them to tap. */
    public static void findGames(final App a, final String t, final LinearLayout games, final TextView status, final GamePick pick) {
        games.removeAllViews();
        if (t.length() < 2) return;
        final Sgdb api = a.sgdb();
        if (!api.hasKey()) { status.setText("Поиск работает через ваш аккаунт SteamGridDB — войдите в разделе «Профиль»"); status.setTextColor(Ui.WARN); return; }
        Net.IO.execute(() -> {
            java.util.List<Sgdb.Game> res;
            try {
                res = api.search(t);
                String tl = LibraryScr.translit(t);
                if (!tl.equals(t)) for (Sgdb.Game g : api.search(tl)) if (!LibraryScr.contains(res, g.id)) res.add(g);
            } catch (Exception e) { Net.UI.post(() -> { status.setText(e.getMessage()); status.setTextColor(Ui.ERR); }); return; }
            final java.util.List<Sgdb.Game> fr = res;
            Net.UI.post(() -> {
                games.removeAllViews();
                if (fr.isEmpty()) { status.setText("Ничего не нашлось — попробуйте другое название"); status.setTextColor(Ui.SUB); return; }
                int n = 0;
                for (final Sgdb.Game g : fr) {
                    if (n++ >= 6) break;
                    TextView row = Ui.plain(a, g.name + (g.year.isEmpty() ? "" : "  · " + g.year), 15, Ui.TXT, false);
                    row.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
                    row.setBackground(Ui.round(Ui.CARD, 12, Ui.STROKE, 1));
                    row.setOnClickListener(v -> {
                        games.removeAllViews();
                        try {
                            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) a.getSystemService("input_method");
                            if (im != null) im.hideSoftInputFromWindow(v.getWindowToken(), 0);
                        } catch (Throwable ignored) {}
                        pick.game(g);
                    });
                    games.addView(row, Ui.lpm(Ui.MATCH, Ui.WRAP, 0, 5, 0, 0));
                }
            });
        });
    }

    /** line icons: 0 — move (two arrows), 1 — delete (bin), 2 — rename (pencil), 3 — search (magnifier), 4 — clear (✕) */
    public static class MenuIcon extends View {
        final int kind, color;

        public MenuIcon(Context c, int kind, int color) {
            super(c);
            this.kind = kind;
            this.color = color;
        }

        @Override
        protected void onMeasure(int ws, int hs) { setMeasuredDimension(Ui.dp(22), Ui.dp(22)); }

        @Override
        protected void onDraw(Canvas c) {
            float k = getWidth() / 24f;
            Paint p = new Paint(1);
            p.setColor(color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * k);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            Path s = new Path();
            if (kind == 3) {
                s.addCircle(11, 11, 7, Path.Direction.CW);
                s.moveTo(16.5f, 16.5f); s.lineTo(21, 21);
            } else if (kind == 4) {
                s.moveTo(6, 6); s.lineTo(18, 18);
                s.moveTo(18, 6); s.lineTo(6, 18);
            } else if (kind == 2) {
                s.moveTo(16, 4); s.lineTo(20, 8); s.lineTo(8, 20); s.lineTo(4, 20); s.lineTo(4, 16); s.close();
                s.moveTo(14, 6); s.lineTo(18, 10);
            } else if (kind == 0) {
                s.moveTo(3, 7); s.lineTo(15, 7);
                s.moveTo(11, 3); s.lineTo(15, 7); s.lineTo(11, 11);
                s.moveTo(21, 17); s.lineTo(9, 17);
                s.moveTo(13, 13); s.lineTo(9, 17); s.lineTo(13, 21);
            } else {
                s.moveTo(4, 7); s.lineTo(20, 7);
                s.moveTo(9, 7); s.lineTo(9, 4); s.lineTo(15, 4); s.lineTo(15, 7);
                s.moveTo(6, 7); s.lineTo(7, 20); s.lineTo(17, 20); s.lineTo(18, 7);
                s.moveTo(10, 11); s.lineTo(10, 17);
                s.moveTo(14, 11); s.lineTo(14, 17);
            }
            c.save();
            c.scale(k, k);
            p.setStrokeWidth(2);
            c.drawPath(s, p);
            c.restore();
        }
    }
}
