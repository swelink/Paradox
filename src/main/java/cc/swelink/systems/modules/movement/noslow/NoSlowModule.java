package cc.swelink.systems.modules.movement.noslow;

import cc.swelink.events.EventHandler;
import cc.swelink.events.PreTickEvent;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.movement.noslow.mode.CustomNoSlow;
import cc.swelink.systems.modules.movement.noslow.mode.GrimNoSlow;
import cc.swelink.systems.modules.movement.noslow.mode.NoSlowMode;
import cc.swelink.utils.player.GrimItemUse;

import net.minecraft.client.player.LocalPlayer;

import java.util.List;

public final class NoSlowModule extends Module {
    private final boolean Bypass = true;

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Grim", "Grim", "Custom"));
    private final GrimNoSlow grim = new GrimNoSlow(this);
    private final List<NoSlowMode> modes = List.of(grim, new CustomNoSlow(this));
    private final BooleanSetting sprintJump;

    public NoSlowModule() {
        super("NoSlow", "No slowdown when using items", Category.MOVEMENT);
        for (var noSlowMode : modes) {
            for (var setting : noSlowMode.settings()) {
                addSetting(setting);
            }
        }
        sprintJump = addSetting(new BooleanSetting("Sprint jump", true));
    }

    public boolean selected(NoSlowMode candidate) {
        return mode.get().equals(candidate.name());
    }

    public GrimItemUse tracker() {
        return grim.tracker();
    }

    public boolean itemSlowdown(LocalPlayer player, boolean using) {
        return isEnabled() ? active().itemSlowdown(player, using) : using;
    }

    public boolean sprintSlowed(LocalPlayer player, boolean slowed) {
        return slowed && (!isEnabled() || jumpsWithoutSprint(player));
    }

    public boolean stopSprint(LocalPlayer player, boolean slowed) {
        return slowed && isEnabled() && jumpsWithoutSprint(player);
    }

    public float speedMultiplier(float original) {
        return isEnabled() ? active().speedMultiplier(original) : original;
    }

    private NoSlowMode active() {
        for (var noSlowMode : modes) {
            if (selected(noSlowMode)) return noSlowMode;
        }
        return grim;
    }

    private boolean jumpsWithoutSprint(LocalPlayer player) {
        return !sprintJump.get() && player.onGround() && player.input.keyPresses.jump();
    }

    @Override
    protected boolean alwaysListening() {
        return true;
    }

    @EventHandler(priority = 120)
    private void onPreTick(PreTickEvent event) {
        grim.preTick(event.client());
    }
}
