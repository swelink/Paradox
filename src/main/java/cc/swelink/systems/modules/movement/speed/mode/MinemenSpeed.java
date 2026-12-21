package cc.swelink.systems.modules.movement.speed.mode;

import cc.swelink.settings.BooleanSetting;
import cc.swelink.systems.modules.movement.speed.SpeedModule;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

public final class MinemenSpeed extends SpeedMode {
    private static final double SLOW_AIR_SPEED = 0.2;

    private final BooleanSetting hop = add(new BooleanSetting("Hop", true));

    public MinemenSpeed(SpeedModule module) {
        super(module, "Minemen Strafe");
    }

    @Override
    public Input prepareInput(Minecraft client, Input input) {
        boolean moving = input.forward() != input.backward() || input.left() != input.right();
        if (!hop.get() || !moving || !client.player.onGround() || client.player.hurtTime > 0) return input;
        return new Input(input.forward(), input.backward(), input.left(), input.right(),
                true, input.shift(), input.sprint());
    }

    @Override
    public Vec3 movement(Minecraft client, Vec3 direction, Vec3 original) {
        if (client.player.hurtTime > 0) return original;
        double speed = Math.hypot(original.x, original.z);
        if (!client.player.onGround() && speed >= SLOW_AIR_SPEED) return original;
        Vec3 motion = horizontal(client, direction, speed);
        return new Vec3(motion.x, original.y, motion.z);
    }
}
