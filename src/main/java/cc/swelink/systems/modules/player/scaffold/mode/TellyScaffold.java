package cc.swelink.systems.modules.player.scaffold.mode;

import cc.swelink.systems.modules.player.scaffold.ScaffoldModule;
import cc.swelink.utils.player.FallPrediction;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.rotation.RotationUtils;
import cc.swelink.utils.world.BlockPlacement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

public final class TellyScaffold extends ScaffoldMode {
    private static final float HELD_PITCH_MARGIN = 1.5f;
    private static final float HELD_YAW_STEP = 5;
    private static final int HELD_YAW_RANGE = 9;
    private static final float SPIN_THRESHOLD = 90;
    private static final float SIDE_OFFSET = 90;
    private static final float TURN_RESTART = 30;
    private static final float FORWARD_TOLERANCE = 1;
    private static final int TURN_TICKS = 3;
    private static final int MAX_BACK_TICKS = 4;
    private static final int MIN_TURN_DELAY = 1;
    private static final int MAX_TURN_DELAY = 2;
    private static final int DELAY_MARGIN = 4;
    private static final double MIN_TIME_WARP = 0.65;
    private static final double MAX_TIME_WARP = 0.95;
    private static final double MIN_TURN_ARC = 0.08;
    private static final double MAX_TURN_ARC = 0.14;
    private static final double MIN_TELLY_PITCH = 76;
    private static final double MAX_TELLY_PITCH = 81;
    private static final double MIN_TELLY_TURN = 165;
    private static final double MAX_TELLY_TURN = 178;
    private static final double JUMP_TURN_SPREAD = 4;
    private static final double JUMP_PITCH_SPREAD = 1.5;
    private static final int CORRECTION_TICKS = 1;
    private static final int MAX_AIR_TICKS = 14;
    private static final int PLACE_RANGE = 3;
    private static final int PLAN_RANGE = 2;
    private static final int MAX_CANDIDATES = 3;
    private static final int MAX_BRIDGE = 128;
    private static final double FACE_CLEARANCE = 0.06;
    private static final double MIN_COUNTER_SPEED = 0.02;
    private static final double SECTOR_EDGE = 0.38;
    private static final double MIN_TRAVEL_SPEED = 0.05;
    private static final double AIM_CONE = 0.72;
    private static final double UNDERFOOT = 0.7;
    private static final double AIM_CLEARANCE = 0.03;
    private static final double[] FACE_SAMPLES = {0.05, 0.2, 0.35, 0.5, 0.65, 0.8, 0.95};
    private static final double EXTRA_CLEARANCE = 0.1;
    private static final double LANDING_OVERLAP = 0.05;
    private static final double DRIFT_YAW = 3;
    private static final double DRIFT_PITCH = 1.5;
    private static final float DRIFT_SMOOTHING = 0.35f;
    private static final int MIN_DRIFT_TICKS = 2;
    private static final int MAX_DRIFT_TICKS = 5;
    private static final double MIN_OVERSHOOT = 0.02;
    private static final double MAX_OVERSHOOT = 0.05;
    private static final double OVERSHOOT_PITCH = 1.5;
    private static final float SETTLE_DECAY = 0.5f;
    private static final float HOLD_RANGE = 10;
    private static final float AXIS_STEP = 45;
    private static final float AXIS_GAP = 4;
    private static final float AXIS_SLACK = 0.5f;
    private static final float GLIDE_PULL = 0.3f;
    private static final float GLIDE_MOMENTUM = 0.4f;
    private static final float GLIDE_CATCH_UP = 0.25f;
    private static final float GLIDE_HIT_MARGIN = 0.3f;
    private static final float PITCH_FOLLOW = 0.35f;
    private final float turnSide = ThreadLocalRandom.current().nextBoolean() ? 1 : -1;
    private final float baseTurn = (float) ThreadLocalRandom.current().nextDouble(MIN_TELLY_TURN, MAX_TELLY_TURN);
    private final float basePitch = (float) ThreadLocalRandom.current().nextDouble(MIN_TELLY_PITCH, MAX_TELLY_PITCH);
    private Rotation turnFrom;
    private Rotation turnEnd;
    private float turnArc;
    private double turnWarp = 1;
    private float driftYaw;
    private float driftPitch;
    private float driftTargetYaw;
    private float driftTargetPitch;
    private int driftTicks;
    private boolean exactAim;
    private float glideYaw;
    private float glidePitch;
    private float settleYaw;
    private float settlePitch;
    private int turnElapsed;
    private int turnTick;
    private int turnLength = 1;
    private float heldYaw = Float.NaN;
    private float travelYaw = Float.NaN;
    private float heldPitch;
    private float tellyPitch;
    private float tellyTurn;
    private int jumpTurnTicks;
    private int turnDelay;
    private int landingTurnTicks;
    private boolean turningForward = true;
    private BlockPos extra;
    private int extras;
    private final Set<BlockPos> bridge = new LinkedHashSet<>();

    public TellyScaffold(ScaffoldModule module) {
        super(module, "Telly");
    }

    public void reset() {
        heldYaw = Float.NaN;
        travelYaw = Float.NaN;
        turnEnd = null;
        turningForward = true;
        settleYaw = 0;
        settlePitch = 0;
        bridge.clear();
        rerollJump();
    }

    public void rerollJump() {
        var random = ThreadLocalRandom.current();
        tellyTurn = turnSide * (baseTurn + (float) random.nextDouble(-JUMP_TURN_SPREAD, JUMP_TURN_SPREAD));
        tellyPitch = basePitch + (float) random.nextDouble(-JUMP_PITCH_SPREAD, JUMP_PITCH_SPREAD);
        jumpTurnTicks = module.jumpHeld() ? TURN_TICKS : random.nextInt(TURN_TICKS, MAX_BACK_TICKS + 1);
        landingTurnTicks = TURN_TICKS;
        turnDelay = module.jumpHeld() ? 0 : random.nextInt(MIN_TURN_DELAY, MAX_TURN_DELAY + 1);
        extra = null;
        extras = 0;
    }

    @Override
    public boolean forwardPhase(Minecraft client, LocalPlayer player) {
        if (player.onGround() || delaysTurn(player)) return true;
        return module.landingTicks(client, player, landingTurnTicks + CORRECTION_TICKS) > 0;
    }

    private boolean delaysTurn(LocalPlayer player) {
        int remaining = turnDelay - module.airTicks();
        if (remaining < 0 || !module.moving() || module.jumpHeld()) return false;
        var path = FallPrediction.path(player, module.airPush(player), MAX_AIR_TICKS, true);
        return touchdown(path, module.level(player) + 1) >= remaining + jumpTurnTicks + DELAY_MARGIN;
    }

    @Override
    public boolean keepsY(boolean keepY) {
        return true;
    }

    @Override
    public boolean placing(Minecraft client, LocalPlayer player) {
        return !forwardPhase(client, player);
    }

    @Override
    public Rotation adjustAim(Minecraft client, BlockPlacement.Target target, Rotation aim) {
        var player = client.player;
        return heldAim(client, target, travelBackYaw(player));
    }

    @Override
    public Rotation movingRest(LocalPlayer player, float back, Rotation rest) {
        float yaw = travelBackYaw(player);
        var current = module.rotations().current(Minecraft.getInstance());
        if (rest != null && settled() && offAxis(current.yaw()) && holdsYaw(yaw) && turnAngle(current, rest) <= HOLD_RANGE) return hold(current);
        return new Rotation(clearAxis((holdsYaw(yaw) ? heldYaw : yaw) + module.jitterYaw()), rest != null ? rest.pitch() : tellyPitch);
    }

    @Override
    public Rotation planned(Minecraft client, Rotation target, boolean forward) {
        return planned(client, target, forward, rotation -> true);
    }

    private Rotation planned(Minecraft client, Rotation target, boolean forward, Predicate<Rotation> usable) {
        boolean settled = !forward && settled();
        if (turnEnd == null || turnAngle(turnEnd, target) > (settled ? SPIN_THRESHOLD : TURN_RESTART)) startTurn(client, forward);
        turnEnd = target;
        turningForward = forward;
        float yawDelta = sideDelta(client.player, turnFrom.yaw(), target.yaw());
        if (turnTick != client.player.tickCount) {
            turnTick = client.player.tickCount;
            turnElapsed++;
            if (!forward && turnElapsed == turnLength) overshoot(yawDelta);
        }
        exactAim = forward && client.player.onGround() && turnElapsed >= turnLength;
        if (!forward && turnElapsed > turnLength) return glide(client, target, usable);
        float pitchDelta = target.pitch() - turnFrom.pitch();
        float progress = forward && client.player.onGround() && !module.supportedAhead(client.player) ? 1 : Math.min(1, turnElapsed / (float) turnLength);
        float travel = minimumJerk(Math.pow(progress, turnWarp));
        float arc = turnArc * (float) Math.sin(Math.PI * progress);
        return new Rotation(turnFrom.yaw() + yawDelta * travel - pitchDelta * arc,
                Math.clamp(turnFrom.pitch() + pitchDelta * travel + yawDelta * arc, -90, 90));
    }

    private static float axisOffset(float yaw) {
        return yaw - Math.round(yaw / AXIS_STEP) * AXIS_STEP;
    }

    private static boolean offAxis(float yaw) {
        return Math.abs(axisOffset(yaw)) >= AXIS_GAP - AXIS_SLACK;
    }

    private float clearAxis(float yaw) {
        float offset = axisOffset(yaw);
        return Math.abs(offset) >= AXIS_GAP ? yaw : yaw - offset - turnSide * AXIS_GAP;
    }

    private boolean settled() {
        return !turningForward && turnElapsed >= turnLength;
    }

    private Rotation hold(Rotation current) {
        glideYaw = 0;
        glidePitch = 0;
        turnEnd = current;
        module.rest(current);
        return current;
    }

    private Rotation glide(Minecraft client, Rotation target, Predicate<Rotation> usable) {
        var current = module.rotations().current(client);
        float yawDelta = RotationUtils.yawDifference(current.yaw(), target.yaw());
        float pitchDelta = target.pitch() - current.pitch();
        float yawStep = glideYaw * GLIDE_MOMENTUM + yawDelta * GLIDE_PULL;
        float pitchStep = glidePitch * GLIDE_MOMENTUM + pitchDelta * GLIDE_PULL;
        for (float blend = 0; blend <= 1; blend += GLIDE_CATCH_UP) {
            glideYaw = yawStep + (yawDelta - yawStep) * blend;
            glidePitch = pitchStep + (pitchDelta - pitchStep) * blend;
            var next = new Rotation(current.yaw() + glideYaw, Math.clamp(current.pitch() + glidePitch, -90, 90));
            if (usable.test(next)) return next;
        }
        return new Rotation(current.yaw() + yawDelta, target.pitch());
    }

    @Override
    public void tick() {
        exactAim = false;
        trackBridge();
        var random = ThreadLocalRandom.current();
        if (--driftTicks <= 0) {
            driftTicks = random.nextInt(MIN_DRIFT_TICKS, MAX_DRIFT_TICKS + 1);
            driftTargetYaw = (float) random.nextDouble(-DRIFT_YAW, DRIFT_YAW);
            driftTargetPitch = (float) random.nextDouble(-DRIFT_PITCH, DRIFT_PITCH);
        }
        driftYaw += (driftTargetYaw - driftYaw) * DRIFT_SMOOTHING;
        driftPitch += (driftTargetPitch - driftPitch) * DRIFT_SMOOTHING;
        module.jitter(driftYaw + settleYaw, driftPitch + settlePitch);
        settleYaw *= SETTLE_DECAY;
        settlePitch *= SETTLE_DECAY;
    }

    private void overshoot(float yawDelta) {
        var random = ThreadLocalRandom.current();
        settleYaw = yawDelta * (float) random.nextDouble(MIN_OVERSHOOT, MAX_OVERSHOOT);
        settlePitch = (float) random.nextDouble(-OVERSHOOT_PITCH, OVERSHOOT_PITCH);
    }

    @Override
    public boolean autoJump(Minecraft client, LocalPlayer player) {
        float yaw = module.rotations().current(client).yaw();
        return Math.abs(RotationUtils.yawDifference(yaw, player.getYRot())) <= FORWARD_TOLERANCE
                || !module.supportedAhead(player);
    }

    @Override
    public boolean trusts(Minecraft client, BlockPos support) {
        return support.getY() < module.level(client.player) || bridged(client, support);
    }

    @Override
    public boolean climbs() {
        return true;
    }

    @Override
    public boolean timesJumps() {
        return true;
    }

    @Override
    public boolean edgeSneak(LocalPlayer player) {
        return player.onGround() && !module.moving() && !module.supportedAhead(player);
    }

    @Override
    public BlockPlacement.Target findTarget(Minecraft client, Item item) {
        var player = client.player;
        int level = module.level(player);
        var path = FallPrediction.path(player, module.airPush(player), MAX_AIR_TICKS, true);
        var axis = Vec3.directionFromRotation(0, travelBackYaw(player));
        if (module.jumpHeld() && player.getY() >= level + 2) {
            int raised = touchdown(path, level + 2);
            if (raised > 0) {
                var footprint = footprint(player, path.get(raised), level + 1, ScaffoldModule.LANDING_INSET);
                if (footprint.stream().anyMatch(pos -> bridged(client, pos))) return null;
                boolean blocked = footprint.stream().anyMatch(pos -> solid(client, pos));
                var steps = new ArrayList<>(footprint.stream().filter(pos -> !blocked && bridged(client, pos.below())
                        && BlockPlacement.open(client, pos, item)).toList());
                steps.sort(Comparator.comparingDouble(pos -> BlockPlacement.horizontalDistanceSqr(pos, path.get(raised))));
                var target = module.visibleTarget(client, steps, item, path.subList(0, raised),
                        support -> bridged(client, support), (pos, eyes) -> onTop(pos, eyes, axis));
                if (target != null) return target;
            }
        }
        int touchdown = touchdown(path, level + 1);
        if (touchdown == 0) return null;
        var landing = path.get(touchdown);
        var footprint = footprint(player, landing, level, ScaffoldModule.LANDING_INSET);
        boolean foreign = footprint.stream().anyMatch(pos -> solid(client, pos));
        if (footprint.stream().anyMatch(pos -> bridged(client, pos) || foreign && besideBridge(client, pos))) return null;
        var ahead = path.subList(0, touchdown);
        Predicate<BlockPos> own = support -> support.getY() < level || bridged(client, support);
        var target = closestTarget(client, item, ahead, landing, footprint, own,
                (pos, eyes) -> aimable(client, pos, eyes, axis, AIM_CLEARANCE, Set.of()), !foreign);
        return target != null ? target : closestTarget(client, item, ahead, landing, footprint, support -> bridged(client, support),
                (pos, eyes) -> true, false);
    }

    private BlockPlacement.Target closestTarget(Minecraft client, Item item, List<Vec3> path, Vec3 landing, List<BlockPos> footprint,
                                                Predicate<BlockPos> allowed, BiPredicate<BlockPos, Vec3> aimable, boolean detours) {
        var candidates = new ArrayList<BlockPos>();
        int nearest = Integer.MAX_VALUE;
        for (var pos : around(path.getFirst(), footprint.getFirst().getY(), PLACE_RANGE)) {
            if (!supported(client, pos, allowed) || !BlockPlacement.open(client, pos, item)) continue;
            nearest = Math.min(nearest, distance(pos, footprint));
            candidates.add(pos);
        }
        candidates.sort(Comparator.comparingDouble(pos -> BlockPlacement.horizontalDistanceSqr(pos, landing)));
        int closest = nearest;
        var direct = candidates.stream().filter(pos -> distance(pos, footprint) == closest).limit(MAX_CANDIDATES).toList();
        var now = path.subList(0, 1);
        var target = module.visibleTarget(client, direct, item, now, allowed, aimable);
        if (target == null && detours) {
            var near = candidates.stream().filter(pos -> distance(pos, footprint) == closest + 1).toList();
            target = module.visibleTarget(client, near, item, now, allowed, aimable);
        }
        return target != null ? target : module.visibleTarget(client, direct, item, path, allowed, aimable);
    }

    private boolean bridged(Minecraft client, BlockPos pos) {
        return bridge.contains(pos) && solid(client, pos);
    }

    private boolean besideBridge(Minecraft client, BlockPos pos) {
        return Direction.Plane.HORIZONTAL.stream().anyMatch(direction -> bridged(client, pos.relative(direction)));
    }

    private void remember(BlockPos pos) {
        bridge.remove(pos);
        bridge.add(pos.immutable());
        if (bridge.size() > MAX_BRIDGE) bridge.remove(bridge.iterator().next());
    }

    private void trackBridge() {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || client.level == null) return;
        int level = module.level(player);
        for (var pos : footprint(player, player.position(), level, 0)) {
            if (solid(client, pos)) remember(pos);
        }
        var nearby = around(player.position(), level, PLACE_RANGE);
        if (nearby.stream().anyMatch(pos -> bridged(client, pos))) return;
        var axis = Vec3.directionFromRotation(0, travelBackYaw(player));
        for (var pos : nearby) {
            if (solid(client, pos) && onTop(pos, player.position(), axis)) remember(pos);
        }
    }

    @Override
    public BlockPlacement.Target extraTarget(Minecraft client, Item item, BlockHitResult hit) {
        var player = client.player;
        if (extras >= module.extraBlocks() || !module.moving() || hit.getType() != HitResult.Type.BLOCK
                || hit.getDirection() != Direction.UP) return null;
        var support = hit.getBlockPos();
        var pos = support.above();
        if (support.getY() != module.level(player) || !bridged(client, support) || !BlockPlacement.open(client, pos, item)
                || !client.level.getBlockState(support.below()).canBeReplaced()) return null;
        for (var at : FallPrediction.path(player, module.airPush(player), MAX_AIR_TICKS, true)) {
            if (footprint(player, at, pos.getY(), -EXTRA_CLEARANCE).contains(pos)) return null;
        }
        extra = pos;
        return new BlockPlacement.Target(pos, hit, hit.getLocation(), item);
    }

    @Override
    public void interacted(BlockPlacement.Target target) {
        remember(target.position());
        if (target.position().equals(extra)) extras++;
    }

    @Override
    public Input steer(Minecraft client, LocalPlayer player) {
        if (player.onGround()) return null;
        if (outrunsClimb(client, player)) return Input.EMPTY;
        if (reachable(client, player, module.airPush(player))) return null;
        var motion = player.getDeltaMovement();
        if (motion.horizontalDistance() < MIN_COUNTER_SPEED || reachable(client, player, Vec3.ZERO)) return Input.EMPTY;
        double yaw = Math.toDegrees(Math.atan2(motion.z, motion.x)) + 90;
        double angle = Math.toRadians(RotationUtils.yawDifference(player.getYRot(), (float) yaw));
        double along = Math.cos(angle);
        double side = Math.sin(angle);
        return new Input(along > SECTOR_EDGE, along < -SECTOR_EDGE, side < -SECTOR_EDGE, side > SECTOR_EDGE, false, false, false);
    }

    private boolean outrunsClimb(Minecraft client, LocalPlayer player) {
        return module.jumpHeld() && module.moving() && !climbs(client, player, module.airPush(player))
                && climbs(client, player, Vec3.ZERO);
    }

    private boolean climbs(Minecraft client, LocalPlayer player, Vec3 push) {
        int level = module.level(player);
        var path = FallPrediction.path(player, push, MAX_AIR_TICKS, true);
        int raised = touchdown(path, level + 2);
        if (raised == 0) return false;
        var steps = footprint(player, path.get(raised), level + 1, ScaffoldModule.LANDING_INSET);
        if (steps.stream().anyMatch(pos -> solid(client, pos))) return true;
        var supports = steps.stream().map(BlockPos::below).toList();
        var placed = new HashSet<BlockPos>();
        var axis = Vec3.directionFromRotation(0, travelBackYaw(player));
        for (int tick = firstPlaceTick(); tick < raised; tick++) {
            var eyes = path.get(tick);
            if (eyes.y >= level + 2 && steps.stream().anyMatch(pos -> (placed.contains(pos.below()) || bridged(client, pos.below()))
                    && onTop(pos, eyes, axis))) return true;
            var next = nextPlacement(client, eyes, level, supports, axis, placed);
            if (next != null) placed.add(next);
        }
        return false;
    }

    private int firstPlaceTick() {
        if (!turningForward) return Math.max(1, turnLength - turnElapsed + 1);
        return jumpTurnTicks + Math.max(0, turnDelay - module.airTicks());
    }

    private BlockPos nextPlacement(Minecraft client, Vec3 eyes, int level, List<BlockPos> goal, Vec3 axis, Set<BlockPos> placed) {
        BlockPos best = null;
        for (var pos : around(eyes, level, PLAN_RANGE)) {
            if (placed.contains(pos) || !client.level.getBlockState(pos).canBeReplaced()
                    || !aimable(client, pos, eyes, axis, FACE_CLEARANCE, placed)) continue;
            if (best == null || distance(pos, goal) < distance(best, goal)) best = pos;
        }
        return best;
    }

    private boolean reachable(Minecraft client, LocalPlayer player, Vec3 push) {
        int level = module.level(player);
        var path = FallPrediction.path(player, push, MAX_AIR_TICKS, true);
        int touchdown = touchdown(path, level + 1);
        if (touchdown == 0 || module.landingTicks(client, player, touchdown, push) > 0) return true;
        var footprint = footprint(player, path.get(touchdown), level, LANDING_OVERLAP);
        var placed = new HashSet<BlockPos>();
        var axis = Vec3.directionFromRotation(0, travelBackYaw(player));
        for (int tick = firstPlaceTick(); tick < touchdown; tick++) {
            var next = nextPlacement(client, path.get(tick), level, footprint, axis, placed);
            if (next != null) placed.add(next);
            if (footprint.stream().anyMatch(placed::contains)) return true;
        }
        return footprint.stream().anyMatch(pos -> solid(client, pos));
    }

    private static List<BlockPos> footprint(LocalPlayer player, Vec3 at, int level, double inset) {
        return BlockPlacement.columns(at, player.getBbWidth() - 2 * inset, level);
    }

    private static List<BlockPos> around(Vec3 center, int level, int range) {
        var origin = BlockPos.containing(center.x, level, center.z);
        var around = new ArrayList<BlockPos>();
        for (int x = -range; x <= range; x++) {
            for (int z = -range; z <= range; z++) around.add(origin.offset(x, 0, z));
        }
        return around;
    }

    private static int distance(BlockPos pos, List<BlockPos> footprint) {
        int nearest = Integer.MAX_VALUE;
        for (var next : footprint) nearest = Math.min(nearest, next.distManhattan(pos));
        return nearest;
    }

    private static boolean solid(Minecraft client, BlockPos pos) {
        return BlockPlacement.supports(client, pos, client.level.getBlockState(pos));
    }

    private static boolean supported(Minecraft client, BlockPos pos, Predicate<BlockPos> allowed) {
        for (var direction : Direction.values()) {
            var support = pos.relative(direction);
            if (direction != Direction.UP && allowed.test(support) && solid(client, support)) return true;
        }
        return false;
    }

    private static boolean onTop(BlockPos pos, Vec3 eyes, Vec3 axis) {
        double x = pos.getX() + 0.5 - eyes.x;
        double z = pos.getZ() + 0.5 - eyes.z;
        double distance = Math.hypot(x, z);
        return distance <= UNDERFOOT || x * axis.x + z * axis.z >= AIM_CONE * distance;
    }

    private boolean aimable(Minecraft client, BlockPos pos, Vec3 eyes, Vec3 axis, double clearance, Set<BlockPos> placed) {
        if (solid(client, pos.below()) && onTop(pos, eyes, axis)) return true;
        for (var direction : Direction.Plane.HORIZONTAL) {
            var support = pos.relative(direction);
            if (!placed.contains(support) && !bridged(client, support)) continue;
            int stepX = direction.getStepX();
            int stepZ = direction.getStepZ();
            double depth = stepX * (pos.getX() + 0.5 - eyes.x) + stepZ * (pos.getZ() + 0.5 - eyes.z) + 0.5;
            if (depth <= clearance) continue;
            for (double sample : FACE_SAMPLES) {
                double x = pos.getX() + (stepX == 0 ? sample : (stepX + 1) / 2.0) - eyes.x;
                double z = pos.getZ() + (stepZ == 0 ? sample : (stepZ + 1) / 2.0) - eyes.z;
                if (x * axis.x + z * axis.z >= AIM_CONE * Math.hypot(x, z)) return true;
            }
        }
        return false;
    }

    private static int touchdown(List<Vec3> path, double height) {
        for (int tick = 1; tick < path.size(); tick++) {
            if (path.get(tick - 1).y >= height && path.get(tick).y <= height) return tick;
        }
        return 0;
    }

    @Override
    public boolean usesLedge() {
        return false;
    }

    @Override
    public Float bridgeYaw(LocalPlayer player) {
        return travelBackYaw(player);
    }

    private float travelBackYaw(LocalPlayer player) {
        var motion = player.getDeltaMovement();
        if (!player.onGround() && motion.horizontalDistance() > MIN_TRAVEL_SPEED) {
            travelYaw = (float) Math.toDegrees(Math.atan2(motion.z, motion.x)) - 90;
        } else if (Float.isNaN(travelYaw) || module.moving()) {
            travelYaw = module.movementYaw(player);
        }
        return travelYaw + tellyTurn;
    }

    private Rotation heldAim(Minecraft client, BlockPlacement.Target target, float back) {
        float jitterYaw = module.jitterYaw();
        boolean holding = holdsYaw(back);
        float pitch = holding ? heldPitch : tellyPitch;
        var eyes = module.aimEyes(client, target);
        boolean reachable = eyes.equals(client.player.getEyePosition());
        var current = module.rotations().current(client);
        if (settled() && offAxis(current.yaw()) && module.hits(client, target, eyes, current, GLIDE_HIT_MARGIN)) {
            heldYaw = current.yaw();
            heldPitch = current.pitch();
            return hold(current);
        }
        for (float yaw : heldYaws(back, holding ? heldYaw : back)) {
            float aimYaw = clearAxis(yaw + jitterYaw);
            float[] run = module.pitchRun(client, target, eyes, aimYaw);
            if (run == null) continue;
            float margin = Math.min(HELD_PITCH_MARGIN, (run[1] - run[0]) / 2);
            heldYaw = yaw;
            heldPitch = Math.clamp(pitch + ((run[0] + run[1]) / 2 - pitch) * PITCH_FOLLOW, run[0] + margin, run[1] - margin);
            var rest = new Rotation(aimYaw, Math.clamp(heldPitch + module.jitterPitch(), run[0], run[1]));
            module.rest(rest);
            Predicate<Rotation> usable = rotation -> !reachable
                    || offAxis(rotation.yaw()) && module.hits(client, target, eyes, rotation, GLIDE_HIT_MARGIN);
            var aim = planned(client, rest, false, usable);
            exactAim = usable.test(aim) && !usable.test(module.rotations().interpolate(client, aim));
            return aim;
        }
        var rest = module.rest();
        return planned(client, new Rotation(clearAxis(back + jitterYaw), rest != null ? rest.pitch() : tellyPitch), false);
    }

    public boolean exactAim() {
        return exactAim;
    }

    private boolean holdsYaw(float back) {
        return !Float.isNaN(heldYaw) && Math.abs(RotationUtils.yawDifference(back, heldYaw)) <= HELD_YAW_RANGE * HELD_YAW_STEP;
    }

    private static List<Float> heldYaws(float back, float preferredYaw) {
        var yaws = new ArrayList<Float>();
        yaws.add(preferredYaw);
        for (int i = -HELD_YAW_RANGE; i <= HELD_YAW_RANGE; i++) yaws.add(back + i * HELD_YAW_STEP);
        yaws.sort(Comparator.comparingDouble(yaw -> Math.abs(RotationUtils.yawDifference(preferredYaw, yaw))));
        for (int step : YAW_STEPS) {
            if (Math.abs(step) > 1) yaws.add(back + step * 45);
        }
        return yaws;
    }

    private void startTurn(Minecraft client, boolean forward) {
        var player = client.player;
        turnFrom = module.rotations().current(client);
        turnElapsed = 0;
        glideYaw = 0;
        glidePitch = 0;
        turnLength = forward ? landingTurnTicks : jumpTurnTicks;
        if (!forward) {
            int touchdown = touchdown(FallPrediction.path(player, module.airPush(player), MAX_AIR_TICKS, true), module.level(player) + 1);
            if (touchdown > 0) turnLength = Math.clamp(touchdown - 1, 1, jumpTurnTicks);
        }
        turnArc = (float) ThreadLocalRandom.current().nextDouble(MIN_TURN_ARC, MAX_TURN_ARC);
        turnWarp = ThreadLocalRandom.current().nextDouble(MIN_TIME_WARP, MAX_TIME_WARP);
    }

    private static float minimumJerk(double t) {
        return (float) (t * t * t * (10 - 15 * t + 6 * t * t));
    }

    private float sideDelta(LocalPlayer player, float from, float to) {
        float delta = RotationUtils.yawDifference(from, to);
        if (Math.abs(delta) <= SPIN_THRESHOLD) return delta;
        float other = delta - Math.signum(delta) * 360;
        float side = player.getYRot() + SIDE_OFFSET * turnSide;
        return Math.abs(RotationUtils.yawDifference(side, from + delta / 2))
                <= Math.abs(RotationUtils.yawDifference(side, from + other / 2)) ? delta : other;
    }

    private static float turnAngle(Rotation from, Rotation to) {
        return (float) Math.hypot(RotationUtils.yawDifference(from.yaw(), to.yaw()), to.pitch() - from.pitch());
    }
}
