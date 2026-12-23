package cc.swelink.renderer;

public enum Theme {
    PARADOX("Paradox", 0xFF720000, 0xFF000355),
    CANDY("Candy", 0xFFD60700, 0xFF7A0400),
    FROST("Frost", 0xFF3E7CB1, 0xFF1B3A6B),
    AMETHYST("Amethyst", 0xFF6B4FA8, 0xFF35245E),
    EMERALD("Emerald", 0xFF1F7A54, 0xFF0C3B2A);

    private static final int BASE = 0xFF101010;
    private static final int TEXT = 0xFFF2F1F5;

    public final String title;
    public final int primary;
    public final int secondary;
    public final int header;
    public final int raised;
    public final int disabled;
    public final int muted;
    public final int text;
    public final int hudPanel;
    public final int hudHeader;

    Theme(String title, int primary, int secondary) {
        int base = BASE;
        int text = TEXT;
        this.title = title;
        this.primary = primary;
        this.secondary = secondary;
        this.text = text;
        header = base;
        raised = layer(base, text, 0.18f);
        disabled = layer(base, text, 0.4f);
        muted = layer(base, text, 0.7f);
        hudPanel = base & 0xFFFFFF | 0xDC000000;
        hudHeader = 0xFF060606;
    }

    private static int layer(int base, int text, float amount) {
        int color = 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int from = base >>> shift & 255;
            int to = text >>> shift & 255;
            color |= Math.round(from + (to - from) * amount) << shift;
        }
        return color;
    }

    public static Theme named(String title) {
        for (Theme theme : values()) if (theme.title.equals(title)) return theme;
        return PARADOX;
    }
}
