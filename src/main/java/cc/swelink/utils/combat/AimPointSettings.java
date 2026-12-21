package cc.swelink.utils.combat;

import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.PercentSetting;
import cc.swelink.settings.Setting;
import cc.swelink.utils.rotation.NearestAim;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.rotation.RotationUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

public final class AimPointSettings {
    private static final double STDDEV_SIDE = 0.23886773086830868;
    private static final double MEAN_UP = -0.30075078007595923;
    private static final double STDDEV_UP = 0.3492437109081718;
    private static final double REFERENCE_DISTANCE = 3;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private final ModeSetting mode = new ModeSetting("Aim mode", "Multipoint", "Multipoint", "Head");
    private final PercentSetting inset = new PercentSetting("Aim inset", 25);
    private final BooleanSetting nearest = new BooleanSetting("Nearest", false);
    private final BooleanSetting delay = new BooleanSetting("Delay", false);
    private final IntSetting minDelay = new TicksSetting("Min delay", 2, 0, 5);
    private final IntSetting maxDelay = new TicksSetting("Max delay", 4, 0, 5);
    private final BooleanSetting gaussian = new BooleanSetting("Gaussian", false);
    private final PercentSetting yawOffset = new PercentSetting("Yaw offset", 30);
    private final PercentSetting pitchOffset = new PercentSetting("Pitch offset", 30);
    private final PercentSetting speed = new PercentSetting("Offset speed", 15);
    private final PercentSetting chance = new PercentSetting("Chance", 100);

    private Object target;
    private Vec3 delayPoint;
    private int delayTicks;
    private double side;
    private double up;
    private double sideDrift;
    private double upDrift;

    public AimPointSettings(Consumer<Setting<?>> register) {
        this(register, true);
    }

    public AimPointSettings(Consumer<Setting<?>> register, boolean entities) {
        if (entities) {
            inset.visibleWhen(this::multipoint);
            nearest.visibleWhen(this::multipoint);
        }
        minDelay.visibleWhen(delay::get);
        maxDelay.visibleWhen(delay::get);
        yawOffset.visibleWhen(gaussian::get);
        pitchOffset.visibleWhen(gaussian::get);
        speed.visibleWhen(gaussian::get);
        chance.visibleWhen(gaussian::get);
        if (entities) register.accept(mode);
        register.accept(inset);
        register.accept(nearest);
        register.accept(delay);
        register.accept(minDelay);
        register.accept(maxDelay);
        register.accept(gaussian);
        register.accept(yawOffset);
        register.accept(pitchOffset);
        register.accept(speed);
        register.accept(chance);
    }

    private boolean multipoint() {
        return mode.get().equals("Multipoint");
    }

    public boolean nearest() {
        return nearest.get();
    }

    public void setNearest(boolean value) {
        nearest.setValue(value);
    }

    public Vec3 base(Player target, Vec3 eyes) {
        return AttackUtils.aimPoint(target, eyes, mode.get().equals("Head"), multipoint() ? inset.get() / 200.0 : 0);
    }

    public Vec3 track(Player target, Vec3 eyes, Rotation from) {
        Vec3 base = base(target, eyes);
        var hitbox = target.getBoundingBox();
        if (hitbox.contains(eyes)) return base;
        if (multipoint()) base = nearestPoint(base, inset(hitbox), eyes, from);
        return track(target, base, hitbox, eyes);
    }

    public Vec3 trackVisible(Player target, Vec3 eyes, Rotation from) {
        Vec3 point = track(target, eyes, from);
        Vec3 visible = NearestAim.visiblePoint(Minecraft.getInstance(), eyes, point, inset(target.getBoundingBox()));
        return visible != null ? visible : point;
    }

    public Vec3 track(Object target, Vec3 base, AABB area, Vec3 eyes, Rotation from) {
        return track(target, nearestPoint(base, area, eyes, from), area, eyes);
    }

    public Vec3 track(Object target, Vec3 base, AABB area, Vec3 eyes) {
        if (!Objects.equals(target, this.target)) reset(target);
        Vec3 origin = new Vec3((area.minX + area.maxX) / 2, area.minY, (area.minZ + area.maxZ) / 2);
        Vec3 point = base.subtract(origin);
        if (delay.get()) point = delay(point);
        point = origin.add(point);
        if (gaussian.get()) point = point.add(gaussian(eyes, point));
        return RotationUtils.nearestPoint(point, area);
    }

    public Rotation trackVertical(Object target, Vec3 eyes, AABB area, float yaw, Rotation from) {
        Vec3 base = new Vec3(eyes.x, (area.minY + area.maxY) / 2, eyes.z);
        AABB inner = inset(area);
        Vec3 point = track(target, base, inner, eyes, from);
        double horizontal = Math.hypot(point.x - eyes.x, point.z - eyes.z);
        return new Rotation(yaw, (float) -Math.toDegrees(Math.atan2(point.y - eyes.y, horizontal)));
    }

    public static AABB below(Entity entity) {
        var box = entity.getBoundingBox();
        return new AABB(box.minX, box.minY, box.minZ, box.maxX, box.minY, box.maxZ);
    }

    public AABB inset(AABB area) {
        double fraction = inset.get() / 200.0;
        return area.deflate(area.getXsize() * fraction, area.getYsize() * fraction, area.getZsize() * fraction);
    }

    private Vec3 nearestPoint(Vec3 base, AABB area, Vec3 eyes, Rotation from) {
        return nearest.get() ? NearestAim.nearestOnCone(eyes, from.direction(), area) : base;
    }

    private void reset(Object target) {
        this.target = target;
        delayPoint = null;
        side = up = sideDrift = upDrift = 0;
    }

    private Vec3 delay(Vec3 point) {
        if (delayPoint == null) {
            delayPoint = point;
            delayTicks = rollDelay();
            return point;
        }
        if (--delayTicks > 0) return delayPoint;
        delayPoint = point;
        delayTicks = rollDelay();
        return point;
    }

    private int rollDelay() {
        int low = Math.min(minDelay.get(), maxDelay.get());
        int high = Math.max(minDelay.get(), maxDelay.get());
        return ThreadLocalRandom.current().nextInt(low, high + 1);
    }

    private Vec3 gaussian(Vec3 eyes, Vec3 point) {
        drift();
        Vec3 look = point.subtract(eyes);
        double distance = look.length();
        if (distance < 1.0e-6) return Vec3.ZERO;
        Vec3 right = look.cross(UP);
        right = right.lengthSqr() < 1.0e-12 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 above = right.cross(look).normalize();
        double scale = distance / REFERENCE_DISTANCE;
        return right.scale(side * scale).add(above.scale(up * scale));
    }

    private void drift() {
        var random = ThreadLocalRandom.current();
        double keep = 1 - speed.get() / 100.0;
        double shock = Math.sqrt((1 - keep * keep) * (1 + keep) * (1 + keep) / (1 + keep * keep));
        double yaw = yawOffset.get() / 100.0;
        double pitch = pitchOffset.get() / 100.0;
        double upMean = MEAN_UP * pitch;
        boolean moved = random.nextInt(100) < chance.get();
        sideDrift = keep * sideDrift + (moved ? STDDEV_SIDE * yaw * shock * random.nextGaussian() : 0);
        upDrift = upMean + keep * (upDrift - upMean) + (moved ? STDDEV_UP * pitch * shock * random.nextGaussian() : 0);
        side = keep * side + (1 - keep) * sideDrift;
        up = keep * up + (1 - keep) * upDrift;
    }

    private static final class TicksSetting extends IntSetting {
        TicksSetting(String name, int value, int min, int max) {
            super(name, value, min, max);
        }

        @Override
        protected String formatValue(int value) {
            return value + " ticks";
        }
    }
}
