package cc.swelink.utils.network;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

public final class ServerEntityTracker {
    private final Map<Integer, Tracked> entities = new HashMap<>();
    private final Predicate<Entity> filter;

    public ServerEntityTracker(Predicate<Entity> filter) {
        this.filter = filter;
    }

    public void track(Level level, Packet<?> packet) {
        if (packet instanceof ClientboundMoveEntityPacket move) {
            var tracked = tracked(move.getEntity(level));
            if (tracked == null) return;
            if (move.hasPosition()) {
                tracked.codec.setBase(move.getPositionDelta().decode(tracked.codec).endPosition());
                tracked.moved();
            }
            if (move.hasRotation()) tracked.rotate(move.getYRot(), move.getXRot());
        } else if (packet instanceof ClientboundEntityPositionSyncPacket sync) {
            var tracked = tracked(level.getEntity(sync.id()));
            if (tracked == null) return;
            tracked.codec.setBase(sync.position().endPosition());
            tracked.moved();
            tracked.rotate(sync.yRot(), sync.xRot());
        } else if (packet instanceof ClientboundTeleportEntityPacket teleport) {
            var entity = level.getEntity(teleport.id());
            var tracked = tracked(entity);
            if (tracked == null) return;
            var current = new PositionMoveRotation(tracked.codec.getBase(), entity.getDeltaMovement(), tracked.yRot, tracked.xRot);
            var result = PositionMoveRotation.calculateAbsolute(current, teleport.change(), teleport.relatives());
            tracked.codec.setBase(result.position());
            tracked.moved();
            tracked.rotate(result.yRot(), result.xRot());
        } else if (packet instanceof ClientboundRotateHeadPacket head) {
            var tracked = tracked(head.getEntity(level));
            if (tracked != null) tracked.turnHead(head.getYHeadRot());
        } else if (packet instanceof ClientboundRemoveEntitiesPacket removed) {
            removed.entityIds().forEach(id -> entities.remove(id));
        }
    }

    public void tick() {
        entities.values().forEach(Tracked::tick);
    }

    public Tracked get(int id) {
        return entities.get(id);
    }

    public void forEach(BiConsumer<Integer, Tracked> action) {
        entities.forEach(action);
    }

    public void clear() {
        entities.clear();
    }

    private Tracked tracked(Entity entity) {
        if (entity == null || !filter.test(entity)) return null;
        return entities.computeIfAbsent(entity.getId(), ignored -> new Tracked(entity));
    }

    public static final class Tracked {
        private static final int STEPS = 3;
        private static final float MOVING_SQR = 0.0025f;
        private static final float BODY_TURN = 0.3f;
        private static final float MAX_HEAD_TURN = 50;
        private static final float BLOCKING_HEAD_TURN = 15;
        private final LivingEntity living;
        private final VecDeltaCodec codec = new VecDeltaCodec();
        private final WalkAnimationState walk = new WalkAnimationState();
        private float yRot;
        private float xRot;
        private float headYaw;
        private Vec3 shown;
        private Vec3 shownOld;
        private float shownYRot;
        private float shownXRot;
        private float shownXRotOld;
        private float shownHead;
        private float shownHeadOld;
        private float body;
        private float bodyOld;
        private float walkOffset;
        private int steps;
        private int headSteps;

        public static Tracked of(Entity entity) {
            return new Tracked(entity);
        }

        private Tracked(Entity entity) {
            codec.setBase(entity.getPositionCodec().getBase());
            yRot = entity.getYRot();
            xRot = entity.getXRot();
            headYaw = entity.getYHeadRot();
            shown = shownOld = entity.position();
            shownYRot = entity.getYRot();
            living = entity instanceof LivingEntity livingEntity ? livingEntity : null;
            shownXRot = shownXRotOld = entity.getXRot();
            shownHead = shownHeadOld = entity.getYHeadRot();
            body = bodyOld = entity.getYRot();
            if (entity instanceof LivingEntity living) {
                body = bodyOld = living.yBodyRot;
                walk.setSpeed(living.walkAnimation.speed());
                walkOffset = living.walkAnimation.position();
            }
        }

        public void tick() {
            shownOld = shown;
            shownXRotOld = shownXRot;
            shownHeadOld = shownHead;
            bodyOld = body;
            if (steps > 0) {
                shown = shown.add(codec.getBase().subtract(shown).scale(1.0 / steps));
                shownYRot += Mth.wrapDegrees(yRot - shownYRot) / steps;
                shownXRot += (xRot - shownXRot) / steps;
                steps--;
            }
            if (headSteps > 0) {
                shownHead += Mth.wrapDegrees(headYaw - shownHead) / headSteps;
                headSteps--;
            }
            double dx = shown.x - shownOld.x;
            double dz = shown.z - shownOld.z;
            turnBody(dx, dz);
            walk.update(Math.min((float) Math.hypot(dx, dz) * 4, 1), 0.4f, 1);
        }

        private void turnBody(double dx, double dz) {
            float target = body;
            if (dx * dx + dz * dz > MOVING_SQR) {
                float moveYaw = (float) Mth.atan2(dz, dx) * Mth.RAD_TO_DEG - 90;
                float away = Math.abs(Mth.wrapDegrees(shownYRot) - moveYaw);
                target = away > 95 && away < 265 ? moveYaw - 180 : moveYaw;
            }
            if (living != null && living.getSwingAnimation(1) > 0) target = shownYRot;
            body += Mth.wrapDegrees(target - body) * BODY_TURN;
            float max = living != null && living.isBlocking() ? BLOCKING_HEAD_TURN : MAX_HEAD_TURN;
            float head = Mth.wrapDegrees(shownYRot - body);
            if (Math.abs(head) > max) body += head - Math.signum(head) * max;
        }

        private void moved() {
            steps = STEPS;
        }

        public void moveTo(Vec3 position) {
            codec.setBase(position);
            moved();
        }

        public void rotate(float yRot, float xRot) {
            this.yRot = yRot;
            this.xRot = xRot;
            steps = STEPS;
        }

        public void turnHead(float headYaw) {
            this.headYaw = headYaw;
            headSteps = STEPS;
        }

        public Vec3 position() {
            return codec.getBase();
        }

        public Vec3 shownPosition(float partialTick) {
            return shownOld.lerp(shown, partialTick);
        }

        public float xRot(float partialTick) {
            return Mth.lerp(partialTick, shownXRotOld, shownXRot);
        }

        public float headYaw(float partialTick) {
            return Mth.rotLerp(partialTick, shownHeadOld, shownHead);
        }

        public float bodyRot(float partialTick) {
            return Mth.rotLerp(partialTick, bodyOld, body);
        }

        public float walkPosition(float partialTick) {
            return walkOffset + walk.position(partialTick);
        }

        public float walkSpeed(float partialTick) {
            return walk.speed(partialTick);
        }
    }
}
