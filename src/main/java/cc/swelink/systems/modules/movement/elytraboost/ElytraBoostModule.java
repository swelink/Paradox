package cc.swelink.systems.modules.movement.elytraboost;

import cc.swelink.mixin.FireworkRocketAccessor;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.movement.elytraboost.mode.BoostElytraBoost;
import cc.swelink.systems.modules.movement.elytraboost.mode.ElytraBoostMode;
import cc.swelink.systems.modules.movement.elytraboost.mode.GrimElytraBoost;
import cc.swelink.utils.rotation.Rotation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;

public final class ElytraBoostModule extends Module {
    private final boolean Bypass = true;

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Grim", "Grim", "Boost"));
    private final IntSetting speed = addSetting(new IntSetting("Speed", 15, 1, 30) {
        @Override
        protected String formatValue(int value) {
            return String.format(Locale.ROOT, "%d b/s", value * 2);
        }
    });
    private final GrimElytraBoost grim = new GrimElytraBoost(this);
    private final List<ElytraBoostMode> modes = List.of(grim, new BoostElytraBoost(this));

    public ElytraBoostModule() {
        super("ElytraBoost", "Faster elytra with fireworks", Category.MOVEMENT);
        for (var boostMode : modes) {
            for (var setting : boostMode.settings()) {
                addSetting(setting);
            }
        }
    }

    public boolean selected(ElytraBoostMode candidate) {
        return mode.get().equals(candidate.name());
    }

    public int speed() {
        return speed.get();
    }

    public void afterMove(LocalPlayer player) {
        grim.afterMove(player);
    }

    @Override
    protected void onDisable() {
        grim.reset();
    }

    public double rocketScale(LocalPlayer player) {
        return isEnabled() && player.isFallFlying() ? active().rocketScale() : 1;
    }

    public Rotation boostRotation(LocalPlayer player) {
        return grim.boostRotation(player);
    }

    @Override
    public void tickInput(Minecraft client) {
        grim.tickInput(client);
    }

    public void sent(Packet<?> packet) {
        grim.sent(packet);
    }

    public Vec3 glide(LocalPlayer player) {
        return grim.glide(player);
    }

    private ElytraBoostMode active() {
        for (var boostMode : modes) {
            if (selected(boostMode)) return boostMode;
        }
        return grim;
    }

    public static boolean hasRocket(LocalPlayer player) {
        return !player.level().getEntitiesOfClass(FireworkRocketEntity.class, player.getBoundingBox().inflate(4),
                rocket -> ((FireworkRocketAccessor) rocket).paradox$attachedToEntity() == player && !rocket.isRemoved()).isEmpty();
    }
}
