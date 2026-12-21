package cc.swelink.utils.rotation;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

public final class SilentMoveFix {
    private static final double STEP = Math.PI / 4;
    static final double SPRINT_SPEED = 1.3;
    private static final double MAX_DRIFT = 1;
    static final double AIR_DRAG = 0.91;
    private static final double AIR_ACCELERATION = 0.02;
    private static final double GROUND_ACCELERATION = 0.21600002;
    private static final double MIN_BLOCK_FRICTION = 0.6;

    private static double drift;
    private static double lastAngle = Double.NaN;
    private static Vec3 lastPosition;

    private SilentMoveFix() {
    }

    public static void reset() {
        drift = 0;
        lastAngle = Double.NaN;
        lastPosition = null;
    }

    public static Input correct(Input input, LocalPlayer player, float movementYaw) {
        int forward = (input.forward() ? 1 : 0) - (input.backward() ? 1 : 0);
        int sideways = (input.left() ? 1 : 0) - (input.right() ? 1 : 0);
        if (forward == 0 && sideways == 0) {
            reset();
            return input;
        }
        double offset = Math.toRadians(RotationUtils.yawDifference(movementYaw, player.getYRot()));
        double angle = Math.atan2(sideways, forward) - offset;
        if (!Double.isNaN(lastAngle) && Math.abs(wrap(angle - lastAngle)) > STEP) {
            drift = 0;
            lastPosition = null;
        }
        lastAngle = angle;
        int chosen = choose(player, angle, movementYaw, input.sprint());
        double direction = chosen * STEP;
        int correctedForward = (int) Math.round(Math.cos(direction));
        int correctedSideways = (int) Math.round(Math.sin(direction));
        return new Input(correctedForward > 0, correctedForward < 0, correctedSideways > 0, correctedSideways < 0,
                input.jump(), input.shift(), input.sprint() && correctedForward > 0);
    }

    private static int choose(LocalPlayer player, double angle, float movementYaw, boolean sprintKey) {
        double side = angle + Math.PI / 2 - Math.toRadians(movementYaw);
        var normal = new Vec3(Math.sin(side), 0, Math.cos(side));
        Vec3 position = player.position();
        if (lastPosition != null) {
            drift = Math.clamp(drift + position.subtract(lastPosition).dot(normal), -MAX_DRIFT, MAX_DRIFT);
        }
        lastPosition = position;
        double blockFriction = blockFriction(player);
        double settle = 1 / (1 - blockFriction * AIR_DRAG);
        double projected = drift + player.getDeltaMovement().dot(normal) * settle;
        double scale = acceleration(player, blockFriction) * settle;
        boolean sprinting = player.isSprinting() || sprintKey;
        int low = (int) Math.floor(angle / STEP);
        double lowError = projected + scale * lateral(low, angle, sprinting);
        double highError = projected + scale * lateral(low + 1, angle, sprinting);
        return Math.abs(lowError) <= Math.abs(highError) ? low : low + 1;
    }

    static double blockFriction(LocalPlayer player) {
        return player.onGround()
                ? player.level().getBlockState(player.getBlockPosBelowThatAffectsMyMovement()).getBlock().getFriction() : 1;
    }

    static double acceleration(LocalPlayer player, double blockFriction) {
        if (!player.onGround()) {
            return AIR_ACCELERATION;
        }
        double speed = player.isSprinting() ? player.getSpeed() / SPRINT_SPEED : player.getSpeed();
        double friction = Math.max(blockFriction, MIN_BLOCK_FRICTION);
        return speed * GROUND_ACCELERATION / (friction * friction * friction);
    }

    private static double lateral(int index, double angle, boolean sprinting) {
        double direction = index * STEP;
        boolean forward = Math.round(Math.cos(direction)) > 0;
        double speed = forward && sprinting ? SPRINT_SPEED : 1;
        return speed * Math.sin(direction - angle);
    }

    private static double wrap(double angle) {
        return Math.atan2(Math.sin(angle), Math.cos(angle));
    }
}
