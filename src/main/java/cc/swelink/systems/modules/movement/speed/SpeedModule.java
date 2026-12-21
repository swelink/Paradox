package cc.swelink.systems.modules.movement.speed;

import cc.swelink.events.EventHandler;
import cc.swelink.events.InputEvent;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.movement.speed.mode.CustomSpeed;
import cc.swelink.systems.modules.movement.speed.mode.GrimSpeed;
import cc.swelink.systems.modules.movement.speed.mode.MinemenSpeed;
import cc.swelink.systems.modules.movement.speed.mode.SpeedMode;
import cc.swelink.utils.player.Gameplay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class SpeedModule extends Module {
    private final boolean Bypass = true;

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Custom", "Custom", "Grim", "Minemen Strafe"));
    private final CustomSpeed custom = new CustomSpeed(this);
    private final GrimSpeed grim = new GrimSpeed(this);
    private final List<SpeedMode> modes = List.of(custom, grim, new MinemenSpeed(this));

    public SpeedModule() {
        super("Speed", "Makes you faster", Category.MOVEMENT);
        for (var speedMode : modes) {
            for (var setting : speedMode.settings()) {
                addSetting(setting);
            }
        }
    }

    public boolean selected(SpeedMode candidate) {
        return mode.get().equals(candidate.name());
    }

    private SpeedMode active(Minecraft client) {
        var player = client.player;
        if (!isEnabled() || player == null || client.level == null || !player.isAlive()
                || player.isSpectator() || player.isPassenger() || player.isFallFlying()
                || player.getAbilities().flying || player.isInWater() || player.isInLava()
                || player.onClimbable() || !Gameplay.focused(client)) return null;
        for (var speedMode : modes) {
            if (selected(speedMode)) return speedMode;
        }
        return null;
    }

    public Input prepareInput(Minecraft client, Input input) {
        var speedMode = active(client);
        return speedMode == null ? input : speedMode.prepareInput(client, input);
    }

    public Vec3 movement(Minecraft client, Vec3 input, Vec3 original) {
        var speedMode = active(client);
        if (speedMode == null) return original;
        double length = Math.sqrt(input.x * input.x + input.z * input.z);
        if (length < 1.0e-5) return original;
        return speedMode.movement(client, input.multiply(1 / length, 1, 1 / length), original);
    }

    public GrimSpeed.PushWindow grimPushWindow(Minecraft client) {
        return active(client) == grim ? grim.pushWindow(client.player) : null;
    }

    public List<AABB> grimContactBoxes(net.minecraft.world.entity.Entity entity) {
        return grim.contactBoxes(entity);
    }

    private boolean grimSelected() {
        return isEnabled() && selected(grim);
    }

    public boolean noPush() {
        return grimSelected();
    }

    public void afterMove(LocalPlayer player) {
        if (grimSelected()) grim.afterMove(player);
    }

    public void sentPosition() {
        if (grimSelected()) grim.sentPosition();
    }

    public void teleported() {
        grim.teleported();
    }

    public boolean customActive(Minecraft client) {
        return active(client) == custom;
    }

    @EventHandler(priority = 40)
    private void onInput(InputEvent event) {
        event.input(prepareInput(event.client(), event.input()));
    }
}
