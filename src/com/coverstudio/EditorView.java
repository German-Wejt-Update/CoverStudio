package com.coverstudio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/**
 * Live preview of an item with direct logo editing: drag to move, two fingers to resize and rotate,
 * magnetic guides to the centre and the edges. Animation effects play in the preview.
 */
public class EditorView extends View {
    public interface Listener { void placeChanged(boolean finished); }

    Proj.Item item;
    Proj proj;
    Compose.Job job;
    int building = 0;
    public Listener listener;
    float T = 2f;
    final long t0 = System.nanoTime();
    final Paint guide = new Paint(1), sel = new Paint(1), bgP = new Paint();
    boolean dragging, showGuideX, showGuideY;
    float lastX, lastY, lastDist, lastAng;
    int mode; // 0 none, 1 drag, 2 pinch
    /** «Лого» is open: the text logo is taken first where both logos are under the finger */
    public boolean preferText, preferGame;
    /** called when a new preview is ready */
    public Runnable onBuilt;
    /** «Рамка» is open: a finger on the photo (not on a logo) moves the photo in the frame's window */
    public boolean photoMove;
    /** what the finger holds: the text logo layer (true) or the game logo (false); photo — the photo in the window */
    boolean holdText, holdPhoto;
    Img.Crop pc;
    /** after the finger lifts the moved photo stays as it is until the full picture is ready (no jump back) */
    boolean liveUntilBuilt;

    public EditorView(Context c) {
        super(c);
        guide.setColor(0xFFFF5AA0);
        guide.setStrokeWidth(Ui.dp(1));
        sel.setStyle(Paint.Style.STROKE);
        sel.setColor(0xFFFFFFFF);
        sel.setStrokeWidth(Ui.dp(1.5f));
        sel.setPathEffect(new DashPathEffect(new float[]{Ui.dp(6), Ui.dp(5)}, 0));
    }

    public void set(Proj p, Proj.Item it, float seconds) {
        proj = p;
        item = it;
        T = seconds;
        rebuild();
    }

    /** height (dp) kept free on a tablet for everything around the cover; more when the example banner is shown above it */
    public int reserve = 310;

    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        float a = item == null ? 1 : item.fmt.aspect();
        int h = (int) (w / a);
        int max = Ui.dp(item != null && item.fmt.aspect() < 1 ? 380 : 300);
        if (Ui.wide()) max = Math.max(max, getResources().getDisplayMetrics().heightPixels - Ui.dp(reserve));   // room left for the hint and «Готово → в Экспорт» under it
        if (h > max) h = max;
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) { rebuild(); }

    RectF area() {
        float a = item.fmt.aspect();
        float w = getWidth(), h = w / a;
        if (h > getHeight()) { h = getHeight(); w = h * a; }
        return new RectF((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
    }

    /** Re-creates the preview renderer in the background (frame / logo / effect changed). */
    public void rebuild() {
        if (item == null || item.src == null || getWidth() == 0) return;
        final RectF ar = area();
        final int pw = Math.max(16, Math.min(item.fmt.w, Math.round(ar.width()))), ph = Math.max(16, Math.round(pw / item.fmt.aspect()));
        final int my = ++building;
        final Proj.Item it = item;
        final android.graphics.Bitmap logo = proj.logo, text = proj.textLogo;
        Net.WORK.execute(() -> {
            if (my != building) return;
            final Compose.Job j;
            try { j = new Compose.Job(it, logo, text, pw, ph, Proj.userFrameDir(getContext())); } catch (Throwable e) { return; }
            post(() -> { if (my == building) { job = j; liveUntilBuilt = false; invalidate(); if (onBuilt != null) onBuilt.run(); } });
        });
    }

    /** Cheap update while dragging: only the logo box moves. */
    public void relayout() {
        if (job != null) {
            job.relayout(proj.logo);
            if (job.tj != null) job.tj.relayout(proj.textLogo);
        }
        invalidate();
    }

    /** the layer the finger holds */
    Compose.Job held() { return holdText ? job.tj : job; }

    Proj.Place heldPlace() { return holdText ? item.text().place : item.place; }

    boolean hit(Compose.Job j, boolean on, float x, float y, float grow) {
        if (j == null || !on || j.logoBox() == null) return false;
        RectF lb = new RectF(j.logoBox());
        lb.inset(-grow, -grow);
        return lb.contains(x, y);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (item == null) return;
        RectF ar = area();
        if (job == null) {
            bgP.setColor(0xFF1A1E27);
            c.drawRect(ar, bgP);
            return;
        }
        float t = ((System.nanoTime() - t0) / 1e9f) % T;
        boolean anim = !"none".equals(item.effect) || item.logoAnimated() || item.textAnimated();
        c.save();
        c.translate(ar.left, ar.top);
        float k = ar.width() / job.W;
        c.scale(k, k);
        // the picture's edges are the border for the logos: past them nothing is seen (as at the top and bottom)
        c.save();
        c.clipRect(0, 0, job.W, job.H);
        if ((holdPhoto || liveUntilBuilt) && pc != null && job.photoWin != null && item.src != null)
            job.renderLive(c, anim ? t : 0, T, Img.cropRect(item.src.getWidth(), item.src.getHeight(), job.photoWin.width() / job.photoWin.height(), pc));
        else job.render(c, anim ? t : 0, T);
        c.restore();
        RectF lb = holdPhoto ? null : held() == null ? null : held().logoBox();
        if (lb != null && (dragging || mode != 0)) c.drawRect(lb, sel);
        if (showGuideX) c.drawLine(job.W / 2f, 0, job.W / 2f, job.H, guide);
        if (showGuideY) c.drawLine(0, job.H / 2f, job.W, job.H / 2f, guide);
        c.restore();
        if (anim) postInvalidateOnAnimation();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (job == null) return false;
        RectF ar = area();
        float k = ar.width() / job.W;
        int act = e.getActionMasked();
        if (act == 0) {
            float x = (e.getX() - ar.left) / k, y = (e.getY() - ar.top) / k;
            float grow = Ui.dp(24) / k;
            boolean gOn = item.logoOn && proj.logo != null, tOn = item.textOn() && proj.textLogo != null;
            // which logo: the open tab's one first, otherwise the one lying on top
            boolean textFirst = preferText || (!preferGame && !"game".equals(item.logoTop));
            boolean hT = hit(job.tj, tOn, x, y, grow), hG = hit(job, gOn, x, y, grow);
            holdPhoto = false;
            if (hT && (textFirst || !hG)) holdText = true;
            else if (hG) holdText = false;
            else if (photoMove && job.photoWin != null && job.photoWin.contains(x, y) && item.src != null) {
                holdPhoto = true;
                pc = Compose.photoCrop(item);
            } else return false;
            getParent().requestDisallowInterceptTouchEvent(true);
            mode = 1;
            dragging = true;
            lastX = e.getX();
            lastY = e.getY();
            if (holdPhoto) return true;
            item.logoTop = holdText ? "text" : "game";          // the logo being moved goes over the other one
            Proj.Place p = heldPlace();
            if (!"free".equals(p.preset)) p.preset = "free";
            invalidate();
            return true;
        }
        if (holdPhoto) return photoTouch(e, act, k);
        Proj.Place p = heldPlace();
        if (act == 5 && e.getPointerCount() >= 2) {
            mode = 2;
            lastDist = CropView.dist(e);
            lastAng = ang(e);
            return true;
        }
        if (act == 2) {
            if (mode == 2 && e.getPointerCount() >= 2) {
                float d = CropView.dist(e), an = ang(e);
                if (lastDist > 0) p.size = Math.max(0.05f, Math.min(1.2f, p.size * d / lastDist));
                float da = an - lastAng;
                if (da > 180) da -= 360;
                if (da < -180) da += 360;
                p.rot = norm(p.rot + da);
                // magnetic angles
                for (float s : new float[]{0, 90, -90, 180}) if (Math.abs(p.rot - s) < 4) p.rot = s;
                lastDist = d;
                lastAng = an;
            } else if (mode == 1) {
                p.cx += (e.getX() - lastX) / ar.width();
                p.cy += (e.getY() - lastY) / ar.height();
                lastX = e.getX();
                lastY = e.getY();
            }
            snap(p, held());
            relayout();
            if (listener != null) listener.placeChanged(false);
            return true;
        }
        if (act == 6) { mode = 1; lastX = e.getX(e.getActionIndex() == 0 ? 1 : 0); lastY = e.getY(e.getActionIndex() == 0 ? 1 : 0); return true; }
        if (act == 1 || act == 3) {
            mode = 0;
            dragging = false;
            showGuideX = showGuideY = false;
            rebuild();
            if (listener != null) listener.placeChanged(true);
            return true;
        }
        return true;
    }

    /** the photo in the frame's window: one finger moves it, two fingers zoom it */
    boolean photoTouch(MotionEvent e, int act, float k) {
        if (act == 5 && e.getPointerCount() >= 2) { mode = 2; lastDist = CropView.dist(e); return true; }
        if (act == 2) {
            int sw = item.src.getWidth(), sh = item.src.getHeight();
            RectF w = job.photoWin;
            if (mode == 2 && e.getPointerCount() >= 2) {
                float d = CropView.dist(e);
                if (lastDist > 0) pc.zoom = Math.max(1f, Math.min(4f, pc.zoom * d / lastDist));
                lastDist = d;
            } else if (mode == 1) {
                RectF r = Img.cropRect(sw, sh, w.width() / w.height(), pc);
                float s = r.width() / w.width() / k;           // photo pixels per screen pixel
                pc.cx = (r.centerX() - (e.getX() - lastX) * s) / sw;
                pc.cy = (r.centerY() - (e.getY() - lastY) * s) / sh;
                lastX = e.getX();
                lastY = e.getY();
            }
            RectF r = Img.cropRect(sw, sh, w.width() / w.height(), pc);   // kept inside the photo
            pc.cx = r.centerX() / sw;
            pc.cy = r.centerY() / sh;
            item.pcx = pc.cx;
            item.pcy = pc.cy;
            item.pz = pc.zoom;
            item.raw = null;
            invalidate();                                      // drawn at once; the full picture is made when the finger lifts
            return true;
        }
        if (act == 6) { mode = 1; lastX = e.getX(e.getActionIndex() == 0 ? 1 : 0); lastY = e.getY(e.getActionIndex() == 0 ? 1 : 0); return true; }
        if (act == 1 || act == 3) {
            mode = 0;
            dragging = false;
            holdPhoto = false;
            liveUntilBuilt = true;
            rebuild();
            if (listener != null) listener.placeChanged(true);
            return true;
        }
        return true;
    }

    void snap(Proj.Place p, Compose.Job j) {
        showGuideX = Math.abs(p.cx - 0.5f) < 0.015f;
        showGuideY = Math.abs(p.cy - 0.5f) < 0.015f;
        if (showGuideX) p.cx = 0.5f;
        if (showGuideY) p.cy = 0.5f;
        // magnetic edges (respecting the margin)
        RectF b = Compose.logoRect(p, j.logoAspect, job.W, job.H);
        float M = p.margin * Math.min(job.W, job.H), tol = Math.min(job.W, job.H) * 0.015f;
        if (Math.abs(b.left - M) < tol) p.cx += (M - b.left) / job.W;
        if (Math.abs(job.W - M - b.right) < tol) p.cx += (job.W - M - b.right) / job.W;
        if (Math.abs(b.top - M) < tol) p.cy += (M - b.top) / job.H;
        if (Math.abs(job.H - M - b.bottom) < tol) p.cy += (job.H - M - b.bottom) / job.H;
        p.cx = Math.max(0f, Math.min(1f, p.cx));
        p.cy = Math.max(0f, Math.min(1f, p.cy));
    }

    static float norm(float a) {
        while (a > 180) a -= 360;
        while (a <= -180) a += 360;
        return a;
    }

    static float ang(MotionEvent e) {
        return (float) Math.toDegrees(Math.atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0)));
    }
}
