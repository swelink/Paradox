package cc.swelink.gui.screens;

final class MomentumScroll {
    private static final float IMPULSE = 5;
    private static final float SPEEDUP = 900;
    private static final float MAX_BOOST = 1.2f;
    private static final float MAX_SPEED = 3000;
    private static final float FRICTION = 7;
    private static final float REST_SPEED = 3;

    private float position;
    private float velocity;

    void push(float amount, float maximum) {
        float impulse = amount * IMPULSE;
        if (Math.signum(impulse) != Math.signum(velocity)) velocity = 0;
        float boost = 1 + Math.min(Math.abs(velocity) / SPEEDUP, MAX_BOOST);
        velocity = Math.clamp(velocity + impulse * boost, -MAX_SPEED, MAX_SPEED);
        if (position <= 0 && velocity < 0 || position >= maximum && velocity > 0) velocity = 0;
    }

    float update(float maximum, float delta) {
        velocity *= (float) Math.exp(-FRICTION * delta);
        if (Math.abs(velocity) < REST_SPEED) velocity = 0;
        position += velocity * delta;
        if (position <= 0 || position >= maximum) {
            position = Math.clamp(position, 0, maximum);
            velocity = 0;
        }
        return position;
    }

    boolean resting() {
        return velocity == 0;
    }

    void set(float value, float maximum) {
        position = Math.clamp(value, 0, maximum);
        velocity = 0;
    }

    void clamp(float maximum) {
        if (position >= 0 && position <= maximum) return;
        position = Math.clamp(position, 0, maximum);
        velocity = 0;
    }
}
