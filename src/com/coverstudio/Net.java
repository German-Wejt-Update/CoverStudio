package com.coverstudio;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** HTTP helpers (HttpURLConnection), background executors and a small thumbnail loader. */
public final class Net {
    private Net() {}

    public static final ExecutorService IO = Executors.newFixedThreadPool(4);
    public static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    public static final ExecutorService SAVE = Executors.newSingleThreadExecutor();
    public static final Handler UI = new Handler(Looper.getMainLooper());

    public static final class Resp {
        public int code;
        public byte[] body;
        public Map<String, java.util.List<String>> headers;

        public String text() {
            try { return new String(body == null ? new byte[0] : body, "UTF-8"); } catch (Exception e) { return ""; }
        }

        public String header(String k) {
            if (headers == null) return null;
            for (Map.Entry<String, java.util.List<String>> e : headers.entrySet())
                if (e.getKey() != null && e.getKey().equalsIgnoreCase(k) && !e.getValue().isEmpty()) return e.getValue().get(0);
            return null;
        }
    }

    /** Thrown for network trouble (no answer, timeout, broken connection). */
    public static final class NetErr extends Exception {
        public NetErr(String m, Throwable c) { super(m, c); }
    }

    /** Lets another thread abort a request that hangs. */
    public static final class Call {
        volatile HttpURLConnection conn;
        public volatile boolean cancelled;

        public void cancel() {
            cancelled = true;
            HttpURLConnection c = conn;
            if (c != null) try { c.disconnect(); } catch (Throwable ignored) {}
        }
    }

    public static Resp request(String method, String url, Map<String, String> headers, byte[] body, String contentType,
                               int connectMs, int readMs, Call call) throws NetErr {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            if (call != null) call.conn = c;
            c.setRequestMethod(method);
            c.setConnectTimeout(connectMs);
            c.setReadTimeout(readMs);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "CoverStudio/1.0 (Android)");
            if (headers != null) for (Map.Entry<String, String> e : headers.entrySet()) c.setRequestProperty(e.getKey(), e.getValue());
            if (body != null) {
                c.setDoOutput(true);
                if (contentType != null) c.setRequestProperty("Content-Type", contentType);
                c.setFixedLengthStreamingMode(body.length);
                OutputStream o = c.getOutputStream();
                o.write(body);
                o.close();
            }
            Resp r = new Resp();
            r.code = c.getResponseCode();
            r.headers = c.getHeaderFields();
            InputStream in = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
            r.body = in == null ? new byte[0] : Img.readAll(in);
            return r;
        } catch (Exception e) {
            if (call != null && call.cancelled) throw new NetErr("cancelled", e);
            throw new NetErr(e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        } finally {
            if (c != null) c.disconnect();
        }
    }

    public static Resp get(String url, Map<String, String> headers) throws NetErr {
        return request("GET", url, headers, null, null, 15000, 30000, null);
    }

    public static String enc(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20"); } catch (Exception e) { return s; }
    }

    /** multipart/form-data body builder */
    public static final class Multipart {
        public final String boundary = "----CoverStudio" + Long.toHexString(System.nanoTime());
        final ByteArrayOutputStream bo = new ByteArrayOutputStream();

        public Multipart field(String name, String value) {
            w("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n");
            return this;
        }

        public Multipart file(String name, String filename, String mime, byte[] data) {
            w("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"; filename=\"" + filename + "\"\r\nContent-Type: " + mime + "\r\n\r\n");
            bo.write(data, 0, data.length);
            w("\r\n");
            return this;
        }

        public byte[] build() { w("--" + boundary + "--\r\n"); return bo.toByteArray(); }

        public String type() { return "multipart/form-data; boundary=" + boundary; }

        void w(String s) {
            try { byte[] b = s.getBytes("UTF-8"); bo.write(b, 0, b.length); } catch (Exception ignored) {}
        }
    }

    // ------------------------------------------------------------------ thumbnails

    @SuppressWarnings({"rawtypes", "unchecked"})
    static final LruCache CACHE = new LruCache(24 * 1024 * 1024) {
        @Override
        protected int sizeOf(Object k, Object v) { return ((Bitmap) v).getByteCount(); }
    };

    public interface BmpCb { void done(Bitmap b); }

    public static void thumb(final String url, final int maxSide, final BmpCb cb) {
        Bitmap c = (Bitmap) CACHE.get(url);
        if (c != null) { cb.done(c); return; }
        IO.execute(() -> {
            Bitmap b = null;
            try {
                Resp r = get(url, null);
                if (r.code == 200) {
                    b = Img.decode(r.body, maxSide);
                    if (b != null) CACHE.put(url, b);
                }
            } catch (Throwable ignored) {}
            final Bitmap fb = b;
            UI.post(() -> cb.done(fb));
        });
    }

    public static void into(final ImageView v, String url, int maxSide) {
        v.setTag(url);
        thumb(url, maxSide, b -> {
            if (b != null && url.equals(v.getTag())) v.setImageBitmap(b);
        });
    }

    public static Bitmap decodeBytes(byte[] d) { return BitmapFactory.decodeByteArray(d, 0, d.length); }
}
