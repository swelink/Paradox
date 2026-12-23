package cc.swelink.systems.modules.player.scaffold;

import cc.swelink.Paradox;
import cc.swelink.events.EventHandler;
import cc.swelink.events.InputEvent;
import cc.swelink.events.ManualUseEvent;
import cc.swelink.events.PreTickEvent;
import cc.swelink.events.TickBoundaryEvent;
import cc.swelink.settings.BindModeSetting;
import cc.swelink.settings.BindSetting;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.RaycastSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.player.scaffold.mode.GodbridgeScaffold;
import cc.swelink.systems.modules.player.scaffold.mode.HypixelScaffold;
import cc.swelink.systems.modules.player.scaffold.mode.NormalScaffold;
import cc.swelink.systems.modules.player.scaffold.mode.ScaffoldMode;
import cc.swelink.utils.player.FallPrediction;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.rotation.RotationSettings;
import cc.swelink.utils.rotation.RotationUtils;
import cc.swelink.utils.world.BlockInteractionController;
import cc.swelink.utils.world.BlockPlacement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

public final class ScaffoldModule extends Module {
    private final boolean Bypass = true;

    private static final int LOOKAHEAD_TICKS = 3;
    private static final int ROTATION_PRIORITY = 8;
    private static final float RETURN_SPEED = 60;
    private static final double AIR_PUSH = 0.0196;
    private static final double[] GROUND_PUSHES = {0.07, 0.1, 0.13};
    public static final double LANDING_INSET = 0.08;
    private static final double STEP_HEIGHT = 0.6;
    private static final double EDGE_MARGIN = 0.1;
    private static final double YAW_JITTER = 0.25;
    private static final double PITCH_JITTER = 0.6;
    private static final float MIN_PITCH = 30;
    private static final float PITCH_STEP = 0.5f;
    private static final float HOLD_MARGIN = 0.15f;
    private static final float SAFE_MARGIN = 0.5f;
    private static final float AXIS_TOLERANCE = 30;
    private static final float DIRECTION_TOLERANCE = 22.5f;
    private static final float YAW_STEP = 45;
    private static final float[] YAW_NUDGES = {8, -8, 16, -16};
    private static final double MAX_STEP = 1.5;
    private static final int PATH_TICKS = 2;
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Normal", "Normal", "Godbridge", "Hypixel"));
    private final BooleanSetting keepY = addSetting(new BooleanSetting("Keep Y", false));
    private final BooleanSetting ledge = addSetting(new BooleanSetting("Ledge", true));
    private final IntSetting extraBlocks = addSetting(new IntSetting("Extra blocks", 2, 0, 5));
    private final RaycastSetting raycast = addSetting(new RaycastSetting());
    private final BlockInteractionController<BlockPlacement.Target> interaction = new BlockInteractionController<>(
            this, this::isEnabled, this::addSetting, true) {
        @Override
        protected boolean keepAimingBetweenInteractions() {
            return true;
        }

        @Override
        protected int rotationPriority() {
            return ROTATION_PRIORITY;
        }

        @Override
        protected boolean restoreAfterUse() {
            return false;
        }

        @Override
        protected boolean holdSelection() {
            return true;
        }

        @Override
        protected boolean useCamera() {
            return false;
        }

        @Override
        protected int aimGraceTicks() {
            return 0;
        }

        @Override
        protected Rotation adjustAim(Minecraft client, BlockPlacement.Target target, Rotation aim) {
            return selectedMode().adjustAim(client, target, aim);
        }

        @Override
        protected InteractionResult interact(Minecraft client, BlockPlacement.Target target, InteractionHand hand,
                                             BlockHitResult hit, Rotation rotation) {
            selectedMode().interacted(target);
            return super.interact(client, target, hand, hit, rotation);
        }

        @Override
        protected BlockPlacement.Target findTarget(Minecraft client) {
            current = stocked(client, ScaffoldModule.this.findTarget(client));
            return current;
        }

        @Override
        protected boolean validTarget(Minecraft client, BlockPlacement.Target target) {
            return true;
        }

        @Override
        protected boolean matches(BlockPlacement.Target target, BlockHitResult hit) {
            return accepts(Minecraft.getInstance(), target, hit);
        }

        @Override
        protected BlockHitResult traceTarget(Minecraft client, BlockPlacement.Target target, Rotation rotation) {
            return trace(client, client.player.getEyePosition(), target, rotation);
        }
    };
    private final NormalScaffold normal = new NormalScaffold(this);
    private final GodbridgeScaffold godbridge = new GodbridgeScaffold(this);
    private final HypixelScaffold hypixel = new HypixelScaffold(this);
    private final List<ScaffoldMode> modes = List.of(normal, godbridge, hypixel);

    private Input movement = Input.EMPTY;
    private BlockPlacement.Target current;
    private Vec3 predictedEyes;
    private int keptLevel = Integer.MIN_VALUE;
    private int airTicks;
    private float jitterYaw;
    private float jitterPitch;
    private Rotation rest;
    private boolean clicking;
    private float heldPitch = Float.NaN;
    private float heldBack = Float.NaN;
    private float heldAxis = Float.NaN;
    private int heldStep;
    private Vec3 lastPosition;
    private Vec3 lastStep = Vec3.ZERO;

    public ScaffoldModule() {
        super("Scaffold", "Places blocks under you", Category.PLAYER);
        interaction.setDefaultDelays(0, 0);
        extraBlocks.visibleWhen(() -> selected(hypixel));
        interaction.rotations().exactWhen(() -> selected(hypixel) && hypixel.exactAim());
        for (var setting : settings()) {
            if (setting != mode && setting != extraBlocks && setting != interaction.rotations().speedSetting()
                    && setting != interaction.rotations().modeSetting()
                    && setting != interaction.placeDelaySetting()
                    && !interaction.rotations().moveFixSetting(setting) && !(setting instanceof BindSetting)
                    && !(setting instanceof BindModeSetting)) setting.visibleAlsoWhen(() -> !selected(hypixel));
        }
    }

    @Override
    protected void onEnable() {
        keptLevel = Integer.MIN_VALUE;
        airTicks = 0;
        current = null;
        rest = null;
        heldPitch = Float.NaN;
        heldBack = Float.NaN;
        heldAxis = Float.NaN;
        lastPosition = null;
        lastStep = Vec3.ZERO;
        hypixel.reset();
        rerollJitter();
    }

    @Override
    public void tick(Minecraft client) {
        var player = client.player;
        if (player != null) {
            trackStep(player);
            airTicks = player.onGround() ? 0 : airTicks + 1;
            if (airTicks == 1) hypixel.rerollJump();
            selectedMode().tick();
            if (player.onGround() || keptLevel == Integer.MIN_VALUE) keptLevel = Mth.floor(player.getY()) - 1;
        }
        interaction.tick(client);
        if (!isEnabled() || player == null) return;
        int blocks = BlockPlacement.hotbarBlocks(player.getInventory());
        if (!interaction.hasTarget() && BlockInteractionController.active(client)) holdAim(client, player, blocks > 0);
    }

    private void trackStep(LocalPlayer player) {
        var position = player.position();
        var step = lastPosition == null ? Vec3.ZERO : position.subtract(lastPosition);
        lastStep = step.lengthSqr() > MAX_STEP * MAX_STEP ? Vec3.ZERO : new Vec3(step.x, 0, step.z);
        lastPosition = position;
    }

    private void holdAim(Minecraft client, LocalPlayer player, boolean blocks) {
        var rotations = interaction.rotations();
        var scaffoldMode = selectedMode();
        if (scaffoldMode.forwardPhase(client, player)) {
            if (!moving() && rest != null) {
                rotations.request(client, scaffoldMode.planned(client, rest, false), ROTATION_PRIORITY);
                return;
            }
            rotations.request(client, scaffoldMode.planned(client, new Rotation(player.getYRot(), player.getXRot()), true), ROTATION_PRIORITY);
            rest = null;
            return;
        }
        if (!blocks) return;
        if (moving() || scaffoldMode.climbs() && !player.onGround() && rest == null) {
            rest = scaffoldMode.movingRest(player, movementYaw(player) + 180, rest);
        }
        if (rest != null) rotations.request(client, scaffoldMode.planned(client, rest, false), ROTATION_PRIORITY);
    }

    @Override
    public void tickInput(Minecraft client) {
        clicking = true;
        try {
            interaction.tickInput(client);
        } finally {
            clicking = false;
        }
    }

    @Override
    protected void onDisable() {
        interaction.disable();
        Paradox.ROTATIONS.limitReturnSpeed(RETURN_SPEED);
        movement = Input.EMPTY;
        current = null;
    }

    public boolean selected(ScaffoldMode candidate) {
        return mode.get().equals(candidate.name());
    }

    private ScaffoldMode selectedMode() {
        for (var scaffoldMode : modes) {
            if (selected(scaffoldMode)) return scaffoldMode;
        }
        return normal;
    }

    public RotationSettings rotations() {
        return interaction.rotations();
    }

    public Rotation rest() {
        return rest;
    }

    public void rest(Rotation rotation) {
        rest = rotation;
    }

    public float jitterYaw() {
        return jitterYaw;
    }

    public float jitterPitch() {
        return jitterPitch;
    }

    public void jitter(float yaw, float pitch) {
        jitterYaw = yaw;
        jitterPitch = pitch;
    }

    public int airTicks() {
        return airTicks;
    }

    public int extraBlocks() {
        return extraBlocks.get();
    }

    public boolean jumpHeld() {
        return movement.jump();
    }

    public int landingTicks(Minecraft client, LocalPlayer player, int maxTicks) {
        return landingTicks(client, player, maxTicks, airPush(player));
    }

    public int landingTicks(Minecraft client, LocalPlayer player, int maxTicks, Vec3 push) {
        if (maxTicks < 1 || FallPrediction.predict(client.level, player, maxTicks, push, LANDING_INSET, true).kind()
                != FallPrediction.Kind.GROUND) return 0;
        for (int ticks = 1; ticks <= maxTicks; ticks++) {
            var landing = FallPrediction.predict(client.level, player, ticks, push, LANDING_INSET, true);
            if (landing.kind() == FallPrediction.Kind.GROUND) return landing.top() > keptLevel ? ticks : 0;
        }
        return 0;
    }

    public Vec3 airPush(LocalPlayer player) {
        return moving() ? Vec3.directionFromRotation(0, movementYaw(player)).scale(AIR_PUSH) : Vec3.ZERO;
    }

    public boolean supportedAhead(LocalPlayer player) {
        var step = player.getDeltaMovement();
        if (!moving()) return supported(player, step);
        var direction = Vec3.directionFromRotation(0, movementYaw(player));
        for (double push : GROUND_PUSHES) {
            if (!supported(player, step.add(direction.scale(push)))) return false;
        }
        return true;
    }

    public int level(LocalPlayer player) {
        int below = Mth.floor(player.getY()) - 1;
        if (!selectedMode().keepsY(keepY.get()) || keptLevel == Integer.MIN_VALUE || player.getY() < keptLevel + 1) return below;
        return movement.jump() && !moving() && !selectedMode().climbs() ? below : keptLevel;
    }

    private BlockHitResult trace(Minecraft client, Vec3 eyes, BlockPlacement.Target target, Rotation rotation) {
        return BlockPlacement.trace(client, eyes, rotation.direction(),
                raycast.target() ? target.hit().getBlockPos() : null);
    }

    private boolean accepts(Minecraft client, BlockPlacement.Target target, BlockHitResult hit) {
        return BlockPlacement.places(target, hit) && selectedMode().trusts(client, hit.getBlockPos());
    }

    private BlockPlacement.Target stocked(Minecraft client, BlockPlacement.Target target) {
        return target == null ? null : target.withSlot(BlockPlacement.stockedSlot(client.player.getInventory()));
    }

    private Item blockItem(LocalPlayer player) {
        var inventory = player.getInventory();
        int slot = BlockPlacement.stockedSlot(inventory);
        return slot < 0 ? null : inventory.getItem(slot).getItem();
    }

    private BlockPlacement.Target findTarget(Minecraft client) {
        if (!selectedMode().placing(client, client.player)) return null;
        return searchTarget(client);
    }

    private BlockPlacement.Target searchTarget(Minecraft client) {
        var item = blockItem(client.player);
        if (item == null) return null;
        var target = selectedMode().findTarget(client, item);
        if (!clicking) return target;
        var eyes = client.player.getEyePosition();
        var rotation = interaction.rotations().current(client);
        if (target != null && accepts(client, target, trace(client, eyes, target, rotation))) return target;
        var extra = selectedMode().extraTarget(client, item, BlockPlacement.trace(client, eyes, rotation.direction()));
        return extra != null ? extra : target;
    }

    public BlockPlacement.Target visibleTarget(Minecraft client, List<BlockPos> positions, Item item, List<Vec3> path,
                                               Predicate<BlockPos> allowed, BiPredicate<BlockPos, Vec3> aimable) {
        for (var at : path) {
            var eyes = at.add(0, client.player.getEyeHeight(), 0);
            for (var pos : positions) {
                if (!aimable.test(pos, eyes)) continue;
                var target = BlockPlacement.find(client, pos, item, eyes, raycast.target(), allowed);
                if (target == null) continue;
                predictedEyes = eyes;
                return target;
            }
        }
        return null;
    }

    public BlockPlacement.Target pathTarget(Minecraft client, Item item) {
        var player = client.player;
        int level = level(player);
        for (int tick = 0; tick <= LOOKAHEAD_TICKS; tick++) {
            var at = positionAhead(player, tick);
            var pos = BlockPos.containing(at.x, level, at.z);
            if (!BlockPlacement.open(client, pos, item)) continue;
            predictedEyes = at.add(0, player.getEyeHeight(), 0);
            var target = BlockPlacement.findFirst(client, List.of(pos), item, raycast.target());
            if (target != null) return target;
            target = BlockPlacement.facing(client, pos, item, predictedEyes);
            if (target != null) return target;
            target = bridge(client, pos, at, item);
            if (target != null) return target;
        }
        return null;
    }

    private BlockPlacement.Target bridge(Minecraft client, BlockPos pos, Vec3 at, Item item) {
        var around = new ArrayList<BlockPos>();
        for (var direction : Direction.Plane.HORIZONTAL) around.add(pos.relative(direction));
        Float lookYaw = selectedMode().bridgeYaw(client.player);
        if (lookYaw != null) {
            var look = Vec3.directionFromRotation(0, lookYaw);
            around.sort(Comparator.comparingDouble(next -> -look.x * (next.getX() - pos.getX()) - look.z * (next.getZ() - pos.getZ())));
        } else {
            around.sort(Comparator.comparingDouble(next -> BlockPlacement.horizontalDistanceSqr(next, at)));
        }
        return BlockPlacement.findFirst(client, around, item, raycast.target());
    }

    public float backYaw(LocalPlayer player, Rotation aim) {
        return moving() ? axisYaw(movementYaw(player) + 180) : aim.yaw();
    }

    private float axisYaw(float yaw) {
        if (Float.isNaN(heldAxis) || Math.abs(RotationUtils.yawDifference(heldAxis, yaw)) > AXIS_TOLERANCE) {
            heldAxis = Math.round(yaw / YAW_STEP) * YAW_STEP;
            heldPitch = Float.NaN;
        }
        return heldAxis;
    }

    public Rotation stepAim(Minecraft client, BlockPlacement.Target target, float back, int[] steps) {
        var player = client.player;
        var eyes = reachableEyes(player, target);
        if (!moving() && rest != null && hits(client, target, eyes.getFirst(), rest, HOLD_MARGIN)) return rest;
        Rotation offset = interaction.aimOffset();
        var scaffoldMode = selectedMode();
        int first = moving() ? heldStep(back, steps[0]) : steps[0];
        if (moving() && !jumpHeld()) {
            float yaw = back + first * YAW_STEP;
            float pitch = steadyPitch(yaw);
            var held = new Rotation(yaw + offset.yaw(), pitch + offset.pitch());
            if (ledge.get() && scaffoldMode.fixedAim() && !climbing(player) || !lastChance(player, target)
                    || eyes.stream().anyMatch(eye -> hits(client, target, eye, held, HOLD_MARGIN))) {
                return hold(held, pitch, first * YAW_STEP);
            }
        }
        for (float turn : turns(player, first, steps)) {
            float yaw = back + turn;
            float home = scaffoldMode.pitch(yaw);
            float preferred = moving() || Float.isNaN(heldPitch) ? home : heldPitch;
            float aimYaw = yaw + offset.yaw();
            float pitch = safePitch(client, target, eyes, aimYaw, preferred + offset.pitch());
            if (Float.isNaN(pitch) && turn == first * YAW_STEP) {
                aimYaw = yaw;
                pitch = safePitch(client, target, eyes, aimYaw, preferred + offset.pitch());
            }
            if (!Float.isNaN(pitch)) return hold(new Rotation(aimYaw, pitch), pitch - offset.pitch(), turn);
        }
        float yaw = back + first * YAW_STEP;
        return new Rotation(yaw + offset.yaw(), Float.isNaN(heldPitch) ? scaffoldMode.pitch(yaw) : heldPitch);
    }

    private List<Float> turns(LocalPlayer player, int first, int[] steps) {
        var turns = new ArrayList<Float>();
        turns.add(first * YAW_STEP);
        for (float nudge : YAW_NUDGES) turns.add(first * YAW_STEP + nudge);
        if (moving() && player.onGround() && supported(player, lastStep.scale(PATH_TICKS))) return turns;
        Arrays.stream(steps).filter(step -> step != first).boxed().sorted(Comparator.comparingInt(step -> Math.abs(step - first)))
                .forEach(step -> turns.add(step * YAW_STEP));
        return turns;
    }

    private Rotation hold(Rotation rotation, float pitch, float turn) {
        heldPitch = pitch;
        int step = Math.round(turn / YAW_STEP);
        if (moving() && turn == step * YAW_STEP && Math.abs(step) <= 1) heldStep = step;
        rest = rotation;
        return rest;
    }

    private int heldStep(float back, int defaultStep) {
        if (Float.isNaN(heldBack) || Math.abs(RotationUtils.yawDifference(heldBack, back)) > DIRECTION_TOLERANCE) {
            heldStep = Float.isNaN(heldBack) ? defaultStep : nearestSide(back, defaultStep);
            heldBack = back;
        }
        return heldStep;
    }

    private int nearestSide(float back, int step) {
        float yaw = interaction.rotations().current(Minecraft.getInstance()).yaw();
        float near = Math.abs(RotationUtils.yawDifference(yaw, back + step * YAW_STEP));
        float other = Math.abs(RotationUtils.yawDifference(yaw, back - step * YAW_STEP));
        return other < near ? -step : step;
    }

    public Rotation steadyRest(float back, int defaultStep) {
        float axis = axisYaw(back);
        float yaw = axis + heldStep(axis, defaultStep) * YAW_STEP;
        return new Rotation(yaw, steadyPitch(yaw));
    }

    private float steadyPitch(float yaw) {
        return selectedMode().fixedAim() || Float.isNaN(heldPitch) ? selectedMode().pitch(yaw) : heldPitch;
    }

    private boolean lastChance(LocalPlayer player, BlockPlacement.Target target) {
        if (player.onGround()) return !supported(player, lastStep.scale(PATH_TICKS)) || nearEdge(player, EDGE_MARGIN);
        return climbing(player) || positionAhead(player, PATH_TICKS).y < target.position().getY() + 1;
    }

    private boolean climbing(LocalPlayer player) {
        return !player.onGround() && !selectedMode().keepsY(keepY.get());
    }

    private List<Vec3> reachableEyes(LocalPlayer player, BlockPlacement.Target target) {
        var eyes = new ArrayList<Vec3>();
        eyes.add(player.getEyePosition());
        boolean ground = player.onGround();
        for (int tick = 1; tick <= PATH_TICKS; tick++) {
            if (ground && !supported(player, lastStep.scale(tick - 1))) break;
            var at = positionAhead(player, tick);
            if (!ground && at.y < target.position().getY() + 1) break;
            eyes.add(at.add(0, player.getEyeHeight(), 0));
        }
        return eyes;
    }

    private Vec3 positionAhead(LocalPlayer player, int ticks) {
        return player.onGround() ? player.position().add(lastStep.scale(ticks)) : FallPrediction.positionAfter(player, ticks);
    }

    private boolean supported(LocalPlayer player, Vec3 offset) {
        var box = player.getBoundingBox().move(offset.x, 0, offset.z);
        var below = new AABB(box.minX, box.minY - STEP_HEIGHT, box.minZ, box.maxX, box.minY, box.maxZ).deflate(1.0E-7);
        return !player.level().noCollision(player, below);
    }

    public boolean hits(Minecraft client, BlockPlacement.Target target, Vec3 eye, Rotation rotation, float margin) {
        return accepts(client, target, trace(client, eye, target, new Rotation(rotation.yaw(), rotation.pitch() - margin)))
                && accepts(client, target, trace(client, eye, target, new Rotation(rotation.yaw(), rotation.pitch() + margin)));
    }

    private float safePitch(Minecraft client, BlockPlacement.Target target, List<Vec3> eyes, float yaw, float preferred) {
        float closest = Float.NaN;
        for (var eye : eyes) {
            float[] run = pitchRun(client, target, eye, yaw);
            if (run == null) continue;
            float margin = Math.min(SAFE_MARGIN, (run[1] - run[0]) / 2);
            float pitch = Math.clamp(preferred, run[0] + margin, Math.max(run[0] + margin, run[1] - margin));
            if (Float.isNaN(closest) || Math.abs(pitch - preferred) < Math.abs(closest - preferred)) closest = pitch;
        }
        return closest;
    }

    public Vec3 aimEyes(Minecraft client, BlockPlacement.Target target) {
        var eyes = client.player.getEyePosition();
        boolean visible = BlockPlacement.find(client, target.position(), target.item(), eyes, raycast.target(),
                target.hit().getBlockPos()::equals) != null;
        return visible || predictedEyes == null ? eyes : predictedEyes;
    }

    public float[] pitchRun(Minecraft client, BlockPlacement.Target target, Vec3 eyes, float yaw) {
        float high = Float.NaN;
        for (float pitch = 90; pitch >= MIN_PITCH; pitch -= PITCH_STEP) {
            boolean hits = accepts(client, target, trace(client, eyes, target, new Rotation(yaw, pitch)));
            if (hits && Float.isNaN(high)) high = pitch;
            if (!hits && !Float.isNaN(high)) return new float[]{pitch + PITCH_STEP, high};
        }
        return Float.isNaN(high) ? null : new float[]{MIN_PITCH, high};
    }

    public void rerollJitter() {
        var random = ThreadLocalRandom.current();
        jitterYaw = (float) random.nextDouble(-YAW_JITTER, YAW_JITTER);
        jitterPitch = (float) random.nextDouble(-PITCH_JITTER, PITCH_JITTER);
    }

    public float movementYaw(LocalPlayer player) {
        int forward = (movement.forward() ? 1 : 0) - (movement.backward() ? 1 : 0);
        int sideways = (movement.left() ? 1 : 0) - (movement.right() ? 1 : 0);
        if (forward == 0 && sideways == 0) return player.getYRot();
        return player.getYRot() + (float) Math.toDegrees(Math.atan2(-sideways, forward));
    }

    public boolean moving() {
        return movement.forward() != movement.backward() || movement.left() != movement.right();
    }

    private boolean nearEdge(LocalPlayer player, double extra) {
        if (!player.onGround() || !moving()) return false;
        var motion = player.getDeltaMovement();
        double distance = Math.sqrt(motion.x * motion.x + motion.z * motion.z) + extra;
        var direction = Vec3.directionFromRotation(0, movementYaw(player)).scale(distance);
        var box = player.getBoundingBox();
        var below = new AABB(box.minX + 1.0E-7 + direction.x, box.minY - STEP_HEIGHT - 1.0E-7, box.minZ + 1.0E-7 + direction.z,
                box.maxX - 1.0E-7 + direction.x, box.minY, box.maxZ - 1.0E-7 + direction.z);
        return player.level().noCollision(player, below);
    }

    private boolean ready(Minecraft client, LocalPlayer player) {
        var target = current;
        if (target == null) return false;
        var rotation = interaction.rotations().current(client);
        var next = positionAhead(player, 1).add(0, player.getEyeHeight(), 0);
        return accepts(client, target, trace(client, player.getEyePosition(), target, rotation))
                || accepts(client, target, trace(client, next, target, rotation));
    }

    private Input prepareInput(Minecraft client, Input input) {
        movement = input;
        var player = client.player;
        if (!isEnabled() || player == null || client.level == null || !BlockInteractionController.active(client)
                || player.getAbilities().flying) {
            return input;
        }
        var scaffoldMode = selectedMode();
        boolean jump = input.jump();
        boolean shift = input.shift();
        boolean blocks = BlockPlacement.placeableItem(player.getInventory()) != null;
        if (blocks && player.onGround() && moving()) {
            if (scaffoldMode.autoJump(client, player)) jump = true;
            else if (scaffoldMode.timesJumps()) jump = false;
        }
        if (scaffoldMode.edgeSneak(player)) {
            shift = true;
        } else if (!jump && ledge.get() && scaffoldMode.usesLedge() && nearEdge(player, EDGE_MARGIN) && !(blocks && ready(client, player))) {
            if (scaffoldMode.ledgeJumps() && blocks) jump = true;
            else shift = true;
        }
        var steered = blocks ? scaffoldMode.steer(client, player) : null;
        if (steered != null) {
            return new Input(steered.forward(), steered.backward(), steered.left(), steered.right(), jump, shift, input.sprint());
        }
        if (jump == input.jump() && shift == input.shift()) return input;
        return new Input(input.forward(), input.backward(), input.left(), input.right(), jump, shift, input.sprint());
    }

    @Override
    protected boolean alwaysListening() {
        return true;
    }

    @EventHandler(priority = 15)
    private void onInput(InputEvent event) {
        event.input(prepareInput(event.client(), event.input()));
    }

    @EventHandler(priority = 193)
    private void onPreTick(PreTickEvent event) {
        interaction.tickSwap(event.client());
    }

    @EventHandler(priority = 10)
    private void onManualUse(ManualUseEvent event) {
        if (!interaction.allowManualUse(event.client())) event.cancel();
    }

    @EventHandler(priority = 10)
    private void onTickBoundary(TickBoundaryEvent event) {
        interaction.afterTickBoundary();
    }
}
