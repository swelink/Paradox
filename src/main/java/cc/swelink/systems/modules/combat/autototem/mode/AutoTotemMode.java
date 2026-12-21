package cc.swelink.systems.modules.combat.autototem.mode;

import cc.swelink.settings.Setting;
import cc.swelink.systems.modules.combat.autototem.AutoTotemModule;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

public abstract class AutoTotemMode {
    protected final AutoTotemModule module;
    private final String name;
    private final List<Setting<?>> settings = new ArrayList<>();

    protected AutoTotemMode(AutoTotemModule module, String name) {
        this.module = module;
        this.name = name;
    }

    protected <T extends Setting<?>> T add(T setting, BooleanSupplier condition) {
        setting.visibleWhen(() -> module.selected(this) && condition.getAsBoolean());
        settings.add(setting);
        return setting;
    }

    public final String name() {
        return name;
    }

    public final List<Setting<?>> settings() {
        return List.copyOf(settings);
    }

    public abstract long hoverWait();

    public abstract long closeDelayNanos();

    public abstract int pool(int totems);

    public boolean mouseMovement() {
        return false;
    }

    public boolean lockMouse() {
        return false;
    }
}
