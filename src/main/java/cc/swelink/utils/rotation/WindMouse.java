package cc.swelink.utils.rotation;

import java.util.concurrent.ThreadLocalRandom;

public final class WindMouse {
    private static final float GRAVITY = 0.6f;
    private static final float WIND = 0.2f;
    private static final float TARGET_AREA = 0.8f;
    private static final float NEAR_LIMIT = 1.15f;
    private static final float PITCH_WIND = 0.5f;
    private static final float MIN_PACE = 0.5f;
    private static final float PACE_SMOOTHING = 0.35f;
    private static final float SQRT3 = (float) Math.sqrt(3);
    private static final float SQRT5 = (float) Math.sqrt(5);
    private float velocityYaw;
    private float velocityPitch;
    private float windYaw;
    private float windPitch;
    private float pace = 1;

    public Rotation step(Rotation current, float yawDelta, float pitchDelta, float maxStep) {
        float distance = (float) Math.hypot(yawDelta, pitchDelta);
        if (distance <= 0.0001f) return new Rotation(current.yaw() + yawDelta, current.pitch() + pitchDelta);
        float limit = blow(distance, maxStep);
        velocityYaw += windYaw + maxStep * GRAVITY * yawDelta / distance;
        velocityPitch += windPitch + maxStep * GRAVITY * pitchDelta / distance;
        pace += (ThreadLocalRandom.current().nextFloat(MIN_PACE, 1) - pace) * PACE_SMOOTHING;
        float velocity = (float) Math.hypot(velocityYaw, velocityPitch);
        if (velocity > limit) {
            float scale = limit * pace / velocity;
            velocityYaw *= scale;
            velocityPitch *= scale;
        }
        return new Rotation(current.yaw() + velocityYaw, Math.clamp(current.pitch() + velocityPitch, -90f, 90f));
    }

    public void reset() {
        velocityYaw = 0;
        velocityPitch = 0;
        windYaw = 0;
        windPitch = 0;
        pace = ThreadLocalRandom.current().nextFloat(MIN_PACE, 1);
    }

    private float blow(float distance, float maxStep) {
        if (distance < maxStep * TARGET_AREA) {
            windYaw /= SQRT3;
            windPitch /= SQRT3;
            return Math.min(maxStep, distance * NEAR_LIMIT);
        }
        var random = ThreadLocalRandom.current();
        float strength = Math.min(maxStep * WIND, distance);
        windYaw = windYaw / SQRT3 + (random.nextFloat() * 2 - 1) * strength / SQRT5;
        windPitch = windPitch / SQRT3 + (random.nextFloat() * 2 - 1) * strength * PITCH_WIND / SQRT5;
        return maxStep;
    }
}
