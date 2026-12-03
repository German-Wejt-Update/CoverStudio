package com.coverstudio;

/** Cover formats used by Steam / SteamGridDB. */
public final class Fmt {
    public final String id, tag, name, size, use, sgdbType;
    public final int w, h;
    /** extra export sizes {w,h} besides the main one */
    public final int[][] extra;
    public final String[] extraNote;

    Fmt(String id, String tag, String name, int w, int h, String use, String sgdbType, int[][] extra, String[] extraNote) {
        this.id = id; this.tag = tag; this.name = name; this.w = w; this.h = h; this.use = use; this.sgdbType = sgdbType;
        this.extra = extra; this.extraNote = extraNote;
        this.size = id.equals("logo") ? "прозрачный" : (w + "×" + h);
    }

    public float aspect() { return w / (float) h; }

    public boolean isLogo() { return id.equals("logo"); }

    public boolean isIcon() { return id.equals("icon"); }

    public static final Fmt GRID = new Fmt("grid", "GRID", "Grid", 600, 900, "обложка в библиотеке", "grids",
            new int[][]{{342, 482}, {660, 930}}, new String[]{"старый размер", "GOG Galaxy"});
    public static final Fmt WIDE = new Fmt("wide", "WIDE", "Grid широкий", 920, 430, "«недавние игры»", "grids",
            new int[][]{{460, 215}}, new String[]{"маленький"});
    public static final Fmt HERO = new Fmt("hero", "ГЕРОЙ", "Hero", 1920, 620, "фон страницы игры", "heroes",
            new int[][]{{3840, 1240}, {1600, 650}}, new String[]{"4K", "GOG Galaxy"});
    public static final Fmt LOGO = new Fmt("logo", "ЛОГО", "Лого", 1000, 380, "PNG с прозрачным фоном", "logos",
            new int[0][], new String[0]);
    public static final Fmt ICON = new Fmt("icon", "ИКОНКА", "Иконка", 256, 256, "PNG / ICO", "icons",
            new int[0][], new String[0]);
    public static final Fmt SQUARE = new Fmt("square", "КВАДРАТ", "Квадрат", 1024, 1024, "квадратный grid", "grids",
            new int[][]{{512, 512}}, new String[]{"маленький"});

    public static final Fmt[] ALL = {GRID, WIDE, SQUARE, HERO, LOGO, ICON};

    public static Fmt byId(String id) {
        for (Fmt f : ALL) if (f.id.equals(id)) return f;
        return null;
    }

    /** SGDB "dimensions" filter for this format's main size. */
    public String sgdbDims() {
        if (id.equals("grid")) return "600x900";
        if (id.equals("wide")) return "920x430,460x215";
        if (id.equals("square")) return "1024x1024,512x512";
        if (id.equals("hero")) return "1920x620,3840x1240,1600x650";
        return null;
    }

    /** SGDB styles for uploading. */
    public String[] sgdbStyles() {
        if (sgdbType.equals("grids")) return new String[]{"alternate", "blurred", "white_logo", "no_logo", "material"};
        if (sgdbType.equals("heroes")) return new String[]{"alternate", "blurred", "material"};
        if (sgdbType.equals("logos")) return new String[]{"official", "white", "black", "custom"};
        return new String[]{"official", "custom"};
    }
}
