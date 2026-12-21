package cc.swelink.systems.modules.movement;

import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.movement.speed.mode.SpeedMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

public final class FlyModule extends Module {
    private final boolean Bypass = true;

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Custom", "Custom", "Creative"));
    private final IntSetting speed = addSetting(new IntSetting("Speed", 109, 10, 500) {
        @Override
        protected String formatValue(int value) {
            return String.format(Locale.ROOT, "%.1f b/s", value / 10f);
        }
    });
    private final IntSetting vertical = addSetting(new IntSetting("Vertical speed", 80, 10, 500) {
        @Override
        protected String formatValue(int value) {
            return String.format(Locale.ROOT, "%.1f b/s", value / 10f);
        }
    });
    private LocalPlayer flying;
    private float flyingSpeed;

    public FlyModule() {
        super("Fly", "Lets you fly", Category.MOVEMENT);
        vertical.visibleWhen(this::custom);
    }

    private boolean custom() {
        return mode.get().equals("Custom");
    }

    private boolean usable(LocalPlayer player) {
        return isEnabled() && player != null && player.isAlive() && !player.isSpectator() && !player.isPassenger();
    }

    public Vec3 movement(Minecraft client, Vec3 input, Vec3 original) {
        var player = client.player;
        if (!usable(player) || !custom() || player.isFallFlying()) return original;
        var keys = player.input.keyPresses;
        double up = (keys.jump() ? 1 : 0) - (keys.shift() ? 1 : 0);
        double length = Math.sqrt(input.x * input.x + input.z * input.z);
        Vec3 motion = length > 1.0e-5
                ? SpeedMode.horizontal(client, input.multiply(1 / length, 1, 1 / length), speed.get() / 10.0 / 20.0)
                : Vec3.ZERO;
        return new Vec3(motion.x, up * vertical.get() / 10.0 / 20.0, motion.z);
    }

    @Override
    public void tick(Minecraft client) {
        var player = client.player;
        if (!usable(player) || custom()) {
            restore();
            return;
        }
        if (flying != player) {
            restore();
            flying = player;
            flyingSpeed = player.getAbilities().getFlyingSpeed();
        }
        var abilities = player.getAbilities();
        abilities.mayfly = true;
        abilities.flying = true;
        abilities.setFlyingSpeed(speed.get() / 10f * 0.0045f);
    }

    @Override
    protected void onDisable() {
        restore();
    }

    private void restore() {
        if (flying == null) return;
        var abilities = flying.getAbilities();
        abilities.setFlyingSpeed(flyingSpeed);
        if (!flying.isCreative() && !flying.isSpectator()) {
            abilities.mayfly = false;
            abilities.flying = false;
        }
        flying = null;
    }
}
