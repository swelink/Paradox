package cc.swelink.utils.rotation;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public record NearestAim(HitResult hit, double angle) {
    private static final double INSET = 0.05;
    private static final int PROJECTION_STEPS = 24;
    private static final int FACE_SAMPLES = 5;

    public static NearestAim find(Minecraft client, Rotation from, AABB box, double range,
                                  Function<Rotation, HitResult> trace) {
        Vec3 eyes = client.player.getEyePosition();
        if (eyes.distanceTo(RotationUtils.nearestPoint(eyes, box)) > range) return null;
        HitResult current = trace.apply(from);
        if (current != null) return new NearestAim(current, 0);
        AABB inner = inset(box);
        Rotation nearest = RotationUtils.lookAt(eyes, nearestOnCone(eyes, from.direction(), inner));
        HitResult direct = trace.apply(nearest);
        if (direct != null) return new NearestAim(direct, angle(from, nearest));
        return sampledAim(eyes, from, box, range, trace);
    }

    private static NearestAim sampledAim(Vec3 eyes, Rotation from, AABB box, double range, Function<Rotation, HitResult> trace) {
        NearestAim best = null;
        for (Vec3 point : facingSamples(eyes, box)) {
            if (eyes.distanceTo(point) > range) continue;
            Rotation rotation = RotationUtils.lookAt(eyes, point);
            double angle = angle(from, rotation);
            if (best != null && angle >= best.angle()) continue;
            HitResult hit = trace.apply(rotation);
            if (hit != null) best = new NearestAim(hit, angle);
        }
        return best;
    }

    public static Vec3 visiblePoint(Minecraft client, Vec3 eyes, Vec3 desired, AABB box) {
        if (clear(client, eyes, desired)) return desired;
        Rotation wanted = RotationUtils.lookAt(eyes, desired);
        Vec3 best = null;
        double bestAngle = Double.POSITIVE_INFINITY;
        for (Vec3 point : facingSamples(eyes, inset(box))) {
            double angle = angle(wanted, RotationUtils.lookAt(eyes, point));
            if (angle >= bestAngle || !clear(client, eyes, point)) continue;
            best = point;
            bestAngle = angle;
        }
        return best;
    }

    private static boolean clear(Minecraft client, Vec3 eyes, Vec3 point) {
        return client.level.clip(new ClipContext(eyes, point, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player))
                .getType() == HitResult.Type.MISS;
    }

    private static List<Vec3> facingSamples(Vec3 eyes, AABB box) {
        List<Vec3> points = new ArrayList<>();
        for (Direction face : Direction.values()) {
            double plane = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box.max(face.getAxis()) : box.min(face.getAxis());
            double eye = face.getAxis().choose(eyes.x, eyes.y, eyes.z);
            if (face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? eye <= plane : eye >= plane) continue;
            for (int u = 0; u < FACE_SAMPLES; u++) {
                for (int v = 0; v < FACE_SAMPLES; v++) {
                    points.add(facePoint(box, face, plane, (u + 0.5) / FACE_SAMPLES, (v + 0.5) / FACE_SAMPLES));
                }
            }
        }
        return points;
    }

    private static Vec3 facePoint(AABB box, Direction face, double plane, double u, double v) {
        return switch (face.getAxis()) {
            case X -> new Vec3(plane, Mth.lerp(u, box.minY, box.maxY), Mth.lerp(v, box.minZ, box.maxZ));
            case Y -> new Vec3(Mth.lerp(u, box.minX, box.maxX), plane, Mth.lerp(v, box.minZ, box.maxZ));
            case Z -> new Vec3(Mth.lerp(u, box.minX, box.maxX), Mth.lerp(v, box.minY, box.maxY), plane);
        };
    }

    public static Vec3 nearestOnCone(Vec3 eyes, Vec3 look, AABB box) {
        Vec3 point = RotationUtils.nearestPoint(eyes.add(look.scale(eyes.distanceTo(box.getCenter()))), box);
        for (int i = 0; i < PROJECTION_STEPS; i++) {
            Vec3 offset = point.subtract(eyes);
            double along = offset.dot(look);
            if (along <= 1.0E-6) break;
            Vec3 next = RotationUtils.nearestPoint(eyes.add(look.scale(offset.lengthSqr() / along)), box);
            if (next.distanceToSqr(point) < 1.0E-10) break;
            point = next;
        }
        return point;
    }

    private static AABB inset(AABB box) {
        double x = Math.min(INSET, box.getXsize() / 2);
        double y = Math.min(INSET, box.getYsize() / 2);
        double z = Math.min(INSET, box.getZsize() / 2);
        return new AABB(box.minX + x, box.minY + y, box.minZ + z, box.maxX - x, box.maxY - y, box.maxZ - z);
    }

    private static double angle(Rotation from, Rotation to) {
        return Math.hypot(RotationUtils.yawDifference(from.yaw(), to.yaw()), to.pitch() - from.pitch());
    }
}
