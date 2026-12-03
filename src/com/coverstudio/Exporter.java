package com.coverstudio;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/** Renders items to files (PNG / animated PNG) and saves them to Downloads/SteamGrid/<game>. */
public final class Exporter {
    private Exporter() {}

    public interface Progress { void at(String what, float k); }

    /** Encodes one item at W x H. Animated items become APNG; untouched SteamGridDB files are kept as they are. */
    public static byte[] encode(Context c, Proj p, Proj.Item it, int W, int H, Progress pr) throws Exception {
        if (it.rawUsable() && it.raw != null && (W == it.fmt.w && H == it.fmt.h || it.fmt.isLogo())) return it.raw;
        if (it.fmt.isLogo() && "none".equals(it.logoFx)) return Img.png(it.src);
        int fps = c.getSharedPreferences("cs", 0).getInt("anim_fps", 12), sec = c.getSharedPreferences("cs", 0).getInt("anim_sec", 2);
        Compose.Job job = new Compose.Job(it, p.logo, p.textLogo, W, H, Proj.userFrameDir(c));
        if (!it.animated()) {
            Bitmap b = job.frame(0, 0);
            byte[] d = Img.png(b);
            b.recycle();
            return d;
        }
        int n = fps * sec;
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        Apng ap = new Apng(bo, W, H, n, fps);
        int[] px = new int[W * H];
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(b);
        for (int i = 0; i < n; i++) {
            b.eraseColor(0);
            job.render(cv, i / (float) fps, sec);
            b.getPixels(px, 0, W, 0, 0, W, H);
            ap.add(px);
            if (pr != null) pr.at(it.fmt.name + " " + W + "×" + H, (i + 1) / (float) n);
        }
        ap.finish();
        b.recycle();
        return bo.toByteArray();
    }

    /** For SteamGridDB: animated items as animated WebP (the site takes WebP for animation), the rest as for Steam. */
    public static byte[] encodeForSite(Context c, Proj p, Proj.Item it, int W, int H, Progress pr) throws Exception {
        return encodeForSite(c, p, it, W, H, pr, 82, 1);
    }

    /** Same, with WebP quality and a frame-rate divider (used to make a file lighter when the site refuses it). */
    public static byte[] encodeForSite(Context c, Proj p, Proj.Item it, int W, int H, Progress pr, int quality, int fpsDiv) throws Exception {
        if (!it.animated() || (it.rawUsable() && it.raw != null)) return encode(c, p, it, W, H, pr);
        int fps = c.getSharedPreferences("cs", 0).getInt("anim_fps", 12), sec = c.getSharedPreferences("cs", 0).getInt("anim_sec", 2);
        fps = Math.max(4, fps / Math.max(1, fpsDiv));
        if (it.fmt.isLogo()) { W = it.src.getWidth(); H = it.src.getHeight(); float k = Math.min(1f, 1200f / Math.max(W, H)); W = Math.round(W * k / 0.8f); H = Math.round(H * k / 0.72f); }
        Compose.Job job = new Compose.Job(it, p.logo, p.textLogo, W, H, Proj.userFrameDir(c));
        int n = fps * sec;
        java.util.List<byte[]> frames = new java.util.ArrayList<>();
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(b);
        for (int i = 0; i < n; i++) {
            b.eraseColor(0);
            job.render(cv, i / (float) fps, sec);
            frames.add(WebpAnim.still(b, quality));
            if (pr != null) pr.at(it.fmt.name + " WebP", (i + 1) / (float) n);
        }
        b.recycle();
        return WebpAnim.mux(frames, W, H, Math.round(1000f / fps));
    }

    /** true when a file is an animated WebP made by encodeForSite */
    public static boolean isWebp(byte[] d) { return d != null && d.length > 12 && d[0] == 'R' && d[1] == 'I' && d[8] == 'W' && d[9] == 'E'; }

    public static String safe(String s) {
        String r = s == null ? "" : s.replaceAll("[\\\\/:*?\"<>|]+", " ").trim();
        return r.isEmpty() ? "Без названия" : r;
    }

    public static String fileName(Proj p, Proj.Item it, int W, int H) {
        String g = safe(p.game).replace(' ', '_');
        if (it.fmt.isLogo()) return g + "_logo.png";
        return g + "_" + it.fmt.id + "_" + W + "x" + H + ".png";
    }

    /** Saves into Downloads/SteamGrid/<game>/. Returns a human readable location. */
    public static String save(Context c, String game, String name, byte[] data) throws Exception {
        String folder = "SteamGrid/" + safe(game);
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put("_display_name", name);
            v.put("mime_type", "image/png");
            v.put("relative_path", "Download/" + folder);
            Uri u = c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new Exception("не удалось создать файл");
            OutputStream o = c.getContentResolver().openOutputStream(u);
            o.write(data);
            o.close();
        } else {
            File dir = new File(android.os.Environment.getExternalStoragePublicDirectory("Download"), folder);
            dir.mkdirs();
            FileOutputStream o = new FileOutputStream(new File(dir, name));
            o.write(data);
            o.close();
        }
        return "Загрузки/" + folder;
    }
}
