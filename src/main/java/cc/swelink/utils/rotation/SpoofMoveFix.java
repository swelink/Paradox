package cc.swelink.utils.rotation;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

public final class SpoofMoveFix {
    private static final double ALONG_KEEP = 0.8;
    private static final double SIDE_KEEP = 0.98;
    private static final double RELEASE = 0.85;
    private static final double MAX_OFFSET = 1;
    private static final double TELEPORT_DISTANCE = 4;

    private static boolean aimed;
    private static Vec3 intended = Vec3.ZERO;
    private static Vec3 actual = Vec3.ZERO;
    private static Vec3 velocity = Vec3.ZERO;
    private static Vec3 offset = Vec3.ZERO;
    private static Vec3 previous = Vec3.ZERO;

    private SpoofMoveFix() {
    }

    public static void aim(Input intendedInput, float cameraYaw, Input actualInput, float movementYaw) {
        aimed = true;
        intended = direction(intendedInput, cameraYaw);
        actual = direction(actualInput, movementYaw);
    }

    public static void track(Minecraft client) {
        var player = client.player;
        previous = offset;
        if (player == null || player.position().subtract(player.xo, player.yo, player.zo).horizontalDistanceSqr()
                > TELEPORT_DISTANCE * TELEPORT_DISTANCE) {
            reset();
            return;
        }
        if (!aimed || player.horizontalCollision) {
            velocity = Vec3.ZERO;
            offset = offset.scale(RELEASE);
        } else {
            double friction = SilentMoveFix.blockFriction(player);
            double acceleration = player.input.getMoveVector().length() * SilentMoveFix.acceleration(player, friction)
                    * (player.isSprinting() ? SilentMoveFix.SPRINT_SPEED : 1);
            velocity = velocity.add(actual.subtract(intended).scale(acceleration));
            offset = settle(offset.subtract(velocity));
            velocity = velocity.scale(friction * SilentMoveFix.AIR_DRAG);
        }
        aimed = false;
    }

    public static Vec3 offset(float partialTick) {
        return previous.lerp(offset, partialTick);
    }

    private static Vec3 settle(Vec3 value) {
        if (intended.lengthSqr() == 0) {
            return value.scale(RELEASE);
        }
        Vec3 along = intended.scale(value.dot(intended));
        Vec3 kept = along.scale(ALONG_KEEP).add(value.subtract(along).scale(SIDE_KEEP));
        double length = kept.length();
        return length > MAX_OFFSET ? kept.scale(MAX_OFFSET / length) : kept;
    }

    private static Vec3 direction(Input input, float yaw) {
        int forward = (input.forward() ? 1 : 0) - (input.backward() ? 1 : 0);
        int sideways = (input.left() ? 1 : 0) - (input.right() ? 1 : 0);
        if (forward == 0 && sideways == 0) {
            return Vec3.ZERO;
        }
        double radians = Math.toRadians(yaw);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return new Vec3(sideways * cos - forward * sin, 0, forward * cos + sideways * sin).normalize();
    }

    private static void reset() {
        aimed = false;
        velocity = Vec3.ZERO;
        offset = Vec3.ZERO;
        previous = Vec3.ZERO;
    }
}
