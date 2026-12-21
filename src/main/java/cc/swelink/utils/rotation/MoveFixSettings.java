package cc.swelink.utils.rotation;

import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.Setting;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class MoveFixSettings {
    private final BooleanSetting enabled = new BooleanSetting("Movefix", true);
    private final ModeSetting mode = new ModeSetting("Movefix mode", "Silent", "Strict", "Silent", "Spoof");

    public MoveFixSettings(Consumer<Setting<?>> register, BooleanSupplier visible) {
        enabled.visibleWhen(visible);
        mode.visibleWhen(() -> visible.getAsBoolean() && enabled.get());
        register.accept(enabled);
        register.accept(mode);
    }

    public boolean owns(Setting<?> setting) {
        return setting == enabled || setting == mode;
    }

    public MoveFix get() {
        if (!enabled.get()) return MoveFix.OFF;
        return switch (mode.get()) {
            case "Strict" -> MoveFix.STRICT;
            case "Spoof" -> MoveFix.SPOOF;
            default -> MoveFix.SILENT;
        };
    }
}
