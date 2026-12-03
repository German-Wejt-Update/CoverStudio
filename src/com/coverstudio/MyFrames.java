package com.coverstudio;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * The user's own frames in the frame lists: own templates ("tpl:") and own pictures ("user:"). A long press on one
 * of them deletes it or moves it to another section of the list.
 */
public final class MyFrames {
    private MyFrames() {}

    public static boolean mine(String id) { return id != null && (id.startsWith("tpl:") || id.startsWith("user:")); }

    /** section of an own picture frame ("Мои" until it is moved) */
    public static String userCat(App a, String file) { return a.prefs.getString("ufcat:" + file, "Мои"); }

    /** is this own picture frame shown in the chosen section of the list */
    public static boolean userIn(App a, String file, String cat) {
        // «Мои» holds only what was not moved to another section — a moved frame lives in its new section alone
        return cat.equals("Все") || cat.equals(userCat(a, file));
    }

    /** Long press on an own frame: delete it or move it to another section. */
    public static void manage(final App a, final String id, final String name, final Runnable after) {
        a.choose(name, "Свой шаблон. Удалить его или перенести в другой раздел списка рамок?",
                "Удалить", () -> a.confirm("Удалить шаблон?", "«" + name + "» пропадёт из списка рамок. Обложки с ним останутся без этой рамки.", "Удалить", () -> {
                    delete(a, id);
                    a.toast("Шаблон удалён");
                    after.run();
                }),
                "В другой раздел", () -> {
                    final List<String> cats = new ArrayList<>();
                    for (String c : Frames.CATS) if (!c.equals("Все")) cats.add(c);
                    a.menu("В какой раздел перенести «" + name + "»?", cats.toArray(new String[0]), i -> {
                        move(a, id, cats.get(i));
                        a.toast("Шаблон перенесён в «" + cats.get(i) + "»");
                        after.run();
                    });
                });
    }

    static void delete(App a, String id) {
        try {
            if (id.startsWith("tpl:")) UserTpl.delete(a.getFilesDir(), id.substring(4));
            else {
                String f = id.substring(5);
                new File(Proj.userFrameDir(a), f).delete();
                a.prefs.edit().remove("ufcat:" + f).apply();
            }
        } catch (Exception ignored) {}
        // covers of the open project that used it lose the frame (nothing points to a missing file)
        boolean ch = false;
        for (Fmt f : Fmt.ALL) {
            Proj.Item it = a.proj.item(f);
            if (it != null && id.equals(it.frameId)) { it.frameId = null; it.raw = null; ch = true; }
        }
        if (ch) a.saveProject();
        if (a.editor != null) a.editor.cached = null;
    }

    /**
     * Adds several pictures at once as own frames for a format. Pictures with transparency are kept as they are;
     * for the others the middle and the background around are cut out (like «Удалить фон → Середину и фон вокруг»),
     * so the photo is not covered.
     */
    public static void addMany(final App a, final Fmt fmt, final Runnable after) {
        a.pickImages(list -> saveMany(a, fmt, list, after));
    }

    /** saves pictures already read (from the device) as own frames for the format */
    public static void saveMany(final App a, final Fmt fmt, final java.util.List<byte[]> list, final Runnable after) {
        {
            if (list.isEmpty()) return;
            a.toast("Добавляю рамки: " + list.size() + "…");
            Net.WORK.execute(() -> {
                int ok = 0, cut = 0;
                long ts = System.currentTimeMillis();
                for (int k = 0; k < list.size(); k++) {
                    try {
                        android.graphics.Bitmap b = Img.decode(list.get(k), 2400);
                        if (b == null) continue;
                        boolean alpha = Img.hasAlpha(b);
                        android.graphics.Bitmap c = Img.convert(b, fmt.w, fmt.h, Img.MODE_CROP, new Img.Crop(), 0, null);
                        int[] px = new int[fmt.w * fmt.h];
                        c.getPixels(px, 0, fmt.w, 0, 0, fmt.w, fmt.h);
                        if (!alpha) { px = BgOps.apply(px, fmt.w, fmt.h, "color_both", null, 1); cut++; }
                        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(fmt.w, fmt.h, android.graphics.Bitmap.Config.ARGB_8888);
                        out.setPixels(px, 0, fmt.w, 0, 0, fmt.w, fmt.h);
                        java.io.FileOutputStream o = new java.io.FileOutputStream(new File(Proj.userFrameDir(a), fmt.id + "_" + (ts + k) + ".png"));
                        out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
                        o.close();
                        ok++;
                    } catch (Throwable ignored) {}
                }
                final int fo = ok, fc = cut;
                Net.UI.post(() -> {
                    if (a.editor != null) a.editor.cached = null;
                    a.toast(fo == 0 ? "Не удалось добавить рамки" : "Добавлено рамок для " + fmt.name + ": " + fo
                            + (fc > 0 ? ". У картинок без прозрачности середина вырезана сама — точнее можно через «+ Свой шаблон»." : ""));
                    after.run();
                });
            });
        }
    }

    static void move(App a, String id, String cat) {
        if (id.startsWith("tpl:")) {
            UserTpl t = UserTpl.byId(a.getFilesDir(), id);
            if (t == null) return;
            UserTpl c = t.copy();
            c.cat = cat;
            try { UserTpl.save(a.getFilesDir(), c); } catch (Exception ignored) {}
        } else a.prefs.edit().putString("ufcat:" + id.substring(5), cat).apply();
        if (a.editor != null) a.editor.cached = null;
    }
}
