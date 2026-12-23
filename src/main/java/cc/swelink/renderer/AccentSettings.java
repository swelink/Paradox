package cc.swelink.renderer;

import cc.swelink.settings.ColorSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.Setting;

import java.util.function.Consumer;

public final class AccentSettings {
    private static final String THEME = "Theme";
    private static final String CUSTOM = "Custom";
    private static final String GRADIENT = "Gradient";
    private static final String FADE = "Fade";

    private final ModeSetting mode;
    private final ColorSetting colors = new ColorSetting("Colors", Theme.PARADOX.primary, Theme.PARADOX.secondary);

    public AccentSettings(Consumer<Setting<?>> register) {
        this(register, false);
    }

    public AccentSettings(Consumer<Setting<?>> register, boolean twoTone) {
        mode = new ModeSetting("Color", THEME, THEME, CUSTOM, twoTone ? GRADIENT : FADE);
        register.accept(mode);
        register.accept(colors);
        colors.visibleWhen(() -> !is(THEME));
        colors.dualWhen(() -> !is(CUSTOM));
    }

    public int primary() {
        if (is(CUSTOM) || is(GRADIENT)) return colors.color(0);
        if (is(FADE)) return ThemeColors.wave(colors.color(0), colors.color(1), 0, ThemeColors.wavePhase());
        return ThemeColors.primary();
    }

    public int secondary() {
        if (is(GRADIENT)) return colors.color(1);
        return is(THEME) ? ThemeColors.secondary() : primary();
    }

    public int textPrimary() {
        return is(THEME) ? ThemeColors.readable(primary()) : primary();
    }

    public int textSecondary() {
        return is(THEME) ? ThemeColors.readable(secondary()) : secondary();
    }

    private boolean is(String choice) {
        return mode.get().equals(choice);
    }
}
