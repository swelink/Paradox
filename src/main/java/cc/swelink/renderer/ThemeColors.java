package cc.swelink.renderer;

import cc.swelink.Paradox;
import cc.swelink.systems.modules.client.ClickGuiModule;

import net.minecraft.util.ARGB;

public final class ThemeColors {
    private static final float READABLE_LUMA = 68;
    private static final float READABLE_PEAK = 170;
    private static final float WAVE_SHADE = 0.75f;
    private static final float WAVE_CONTRAST = 90;

    public static Theme theme() {
        return Paradox.MODULES.get(ClickGuiModule.class).theme();
    }

    public static int primary() {
        return Paradox.MODULES.get(ClickGuiModule.class).primary();
    }

    public static int secondary() {
        return Paradox.MODULES.get(ClickGuiModule.class).secondary();
    }

    public static int waveStart() {
        return readable(Paradox.MODULES.get(ClickGuiModule.class).start());
    }

    public static int waveEnd() {
        int start = waveStart();
        int end = readable(Paradox.MODULES.get(ClickGuiModule.class).end());
        float contrast = Math.max(Math.abs(ARGB.red(start) - ARGB.red(end)),
                Math.max(Math.abs(ARGB.green(start) - ARGB.green(end)), Math.abs(ARGB.blue(start) - ARGB.blue(end))));
        return ARGB.scaleRGB(end, WAVE_SHADE + (1 - WAVE_SHADE) * Math.min(1, contrast / WAVE_CONTRAST));
    }

    public static boolean shadows() {
        return Paradox.MODULES.get(ClickGuiModule.class).shadows();
    }

    public static int hudPanel() {
        return theme().hudPanel;
    }

    public static int hudHeader() {
        return theme().hudHeader;
    }

    public static int text() {
        return theme().text;
    }

    public static int muted() {
        return theme().muted;
    }

    public static int readable(int color) {
        float red = ARGB.red(color);
        float green = ARGB.green(color);
        float blue = ARGB.blue(color);
        float peak = Math.max(red, Math.max(green, blue));
        float luma = 0.299f * red + 0.587f * green + 0.114f * blue;
        if (peak == 0) return color;
        float scale = Math.clamp(Math.max(READABLE_LUMA / luma, READABLE_PEAK / peak), 1, 255 / peak);
        return ARGB.color(ARGB.alpha(color), Math.round(red * scale), Math.round(green * scale), Math.round(blue * scale));
    }

    public static float wavePhase() {
        return (System.nanoTime() % 4_000_000_000L) / 4_000_000_000f * (float) (Math.PI * 2);
    }

    public static int wave(int first, int second, float y, float phase) {
        float amount = (float) (0.5 - 0.5 * Math.cos(y / 160f * Math.PI * 2 - phase));
        int alpha = Math.round((first >>> 24) + ((second >>> 24) - (first >>> 24)) * amount);
        int red = Math.round((first >> 16 & 255) + ((second >> 16 & 255) - (first >> 16 & 255)) * amount);
        int green = Math.round((first >> 8 & 255) + ((second >> 8 & 255) - (first >> 8 & 255)) * amount);
        int blue = Math.round((first & 255) + ((second & 255) - (first & 255)) * amount);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private ThemeColors() {
    }
}
