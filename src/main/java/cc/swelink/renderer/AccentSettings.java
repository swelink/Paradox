package cc.swelink.renderer;

import cc.swelink.settings.ColorSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.Setting;

import java.util.function.Consumer;

public final class AccentSettings {
    private static final String THEME = "Theme";
    private static final String CUSTOM = "Custom";
    private static final String GRADIENT = "Gradient";

    private final ModeSetting mode = new ModeSetting("Color", THEME, THEME, CUSTOM, GRADIENT);
    private final ColorSetting colors = new ColorSetting("Colors", Theme.PARADOX.primary, Theme.PARADOX.secondary);
    private final boolean twoTone;

    public AccentSettings(Consumer<Setting<?>> register) {
        this(register, false);
    }

    public AccentSettings(Consumer<Setting<?>> register, boolean twoTone) {
        this.twoTone = twoTone;
        register.accept(mode);
        register.accept(colors);
        colors.visibleWhen(() -> is(CUSTOM) || is(GRADIENT));
        colors.dualWhen(() -> !is(CUSTOM) || twoTone);
    }

    public int primary() {
        if (is(CUSTOM)) return colors.color(0);
        if (is(GRADIENT)) return animated(0);
        return ThemeColors.primary();
    }

    public int secondary() {
        if (is(CUSTOM)) return twoTone ? colors.color(1) : colors.color(0);
        if (is(GRADIENT)) return twoTone ? animated((float) Math.PI) : primary();
        return ThemeColors.secondary();
    }

    private int animated(float offset) {
        return ThemeColors.wave(colors.color(0), colors.color(1), 0, ThemeColors.wavePhase() + offset);
    }

    private boolean is(String choice) {
        return mode.get().equals(choice);
    }
}
