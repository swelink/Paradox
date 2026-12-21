package cc.swelink.systems.modules.movement.noslow.mode;

import cc.swelink.settings.Setting;
import cc.swelink.systems.modules.movement.noslow.NoSlowModule;

import net.minecraft.client.player.LocalPlayer;

import java.util.ArrayList;
import java.util.List;

public abstract class NoSlowMode {
    protected final NoSlowModule module;
    private final String name;
    private final List<Setting<?>> settings = new ArrayList<>();

    protected NoSlowMode(NoSlowModule module, String name) {
        this.module = module;
        this.name = name;
    }

    protected <T extends Setting<?>> T add(T setting) {
        setting.visibleAlsoWhen(() -> module.selected(this));
        settings.add(setting);
        return setting;
    }

    public final String name() {
        return name;
    }

    public final List<Setting<?>> settings() {
        return List.copyOf(settings);
    }

    public boolean itemSlowdown(LocalPlayer player, boolean using) {
        return using;
    }

    public float speedMultiplier(float original) {
        return original;
    }
}
