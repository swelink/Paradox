package cc.swelink.systems.modules.player;

import cc.swelink.Paradox;
import cc.swelink.events.EventHandler;
import cc.swelink.events.InputEvent;
import cc.swelink.events.ManualUseEvent;
import cc.swelink.events.PreTickEvent;
import cc.swelink.events.TickBoundaryEvent;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.RaycastSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.render.DynamicIslandModule;
import cc.swelink.utils.player.FallPrediction;
import cc.swelink.utils.rotation.Rotation;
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
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class ScaffoldModule extends Module {
    private static final int LOOKAHEAD_TICKS = 3;
    private static final int ROTATION_PRIORITY = 8;
    private static final float REST_PITCH = 80;
    private static final double STEP_HEIGHT = 0.6;
    private static final double EDGE_MARGIN = 0.1;
    private static final double NINJA_EDGE = 0.05;
    private static final double YAW_JITTER = 0.25;
    private static final double PITCH_JITTER = 0.6;
    private static final float MIN_PITCH = 30;
    private static final float PITCH_STEP = 0.5f;
    private static final int[] YAW_STEPS = {0, 1, -1, 2, -2, 3, -3, 4};
    private static final int[] GODBRIDGE_RIGHT = {1, -1, 0, 2, -2};
    private static final int[] GODBRIDGE_LEFT = {-1, 1, 0, 2, -2};
    private static final float GODBRIDGE_STRAIGHT_PITCH = 75.7f;
    private static final float GODBRIDGE_DIAGONAL_PITCH = 75.6f;
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Normal", "Normal", "Godbridge", "Ninja", "Telly"));
    private final BooleanSetting keepY = addSetting(new BooleanSetting("Keep Y", false));
    private final BooleanSetting ledge = addSetting(new BooleanSetting("Ledge", true));
    private final IntSetting straightTicks = addSetting(new IntSetting("Straight ticks", 0, 0, 5));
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
            return ScaffoldModule.this.adjustAim(client, target, aim);
        }

        @Override
        protected InteractionResult interact(Minecraft client, BlockPlacement.Target target, InteractionHand hand,
                                             BlockHitResult hit, Rotation rotation) {
            rerollJitter();
            return super.interact(client, target, hand, hit, rotation);
        }

        @Override
        protected BlockPlacement.Target findTarget(Minecraft client) {
            current = ScaffoldModule.this.findTarget(client);
            return current;
        }

        @Override
        protected boolean validTarget(Minecraft client, BlockPlacement.Target target) {
            return true;
        }

        @Override
        protected boolean matches(BlockPlacement.Target target, BlockHitResult hit) {
            return BlockPlacement.places(target, hit);
        }

        @Override
        protected BlockHitResult traceTarget(Minecraft client, BlockPlacement.Target target, Rotation rotation) {
            return trace(client, client.player.getEyePosition(), target, rotation);
        }
    };

    private Input movement = Input.EMPTY;
    private BlockPlacement.Target current;
    private Vec3 predictedEyes;
    private int keptLevel = Integer.MIN_VALUE;
    private int startBlocks;
    private int airTicks;
    private boolean rightSide;
    private float jitterYaw;
    private float jitterPitch;
    private Rotation rest;

    public ScaffoldModule() {
        super("Scaffold", "Places blocks under you", Category.PLAYER);
        interaction.setDefaultDelays(0, 0);
        keepY.visibleWhen(() -> !ninja() && !godbridge());
        ledge.visibleWhen(() -> !ninja());
        straightTicks.visibleWhen(this::telly);
    }

    @Override
    protected void onEnable() {
        keptLevel = Integer.MIN_VALUE;
        startBlocks = 0;
        airTicks = 0;
        current = null;
        rest = null;
        rerollJitter();
    }

    @Override
    public void tick(Minecraft client) {
        var player = client.player;
        if (player != null) {
            airTicks = player.onGround() ? 0 : airTicks + 1;
            if (player.onGround() || keptLevel == Integer.MIN_VALUE) keptLevel = Mth.floor(player.getY()) - 1;
        }
        interaction.tick(client);
        if (!isEnabled() || player == null) return;
        int blocks = BlockPlacement.hotbarBlocks(player.getInventory());
        startBlocks = Math.max(startBlocks, blocks);
        Paradox.MODULES.get(DynamicIslandModule.class).counter("scaffold", name(), blocks, startBlocks, "");
        if (!interaction.hasTarget() && BlockInteractionController.active(client)) holdAim(client, player, blocks > 0);
    }

    private void holdAim(Minecraft client, LocalPlayer player, boolean blocks) {
        var rotations = interaction.rotations();
        if (telly() && (player.onGround() || airTicks <= straightTicks.get())) {
            if (moving()) rotations.request(client, new Rotation(player.getYRot(), player.getXRot()), ROTATION_PRIORITY);
            rest = null;
            return;
        }
        if (!blocks) return;
        if (moving()) {
            float back = movementYaw(player) + 180;
            float yaw = godbridge() ? back + (rightSide ? 45 : -45) : back;
            float pitch = rest != null ? rest.pitch() : godbridge() ? GODBRIDGE_STRAIGHT_PITCH : REST_PITCH;
            rest = new Rotation(yaw + jitterYaw, pitch);
        }
        if (rest != null) rotations.request(client, rest, ROTATION_PRIORITY);
    }

    @Override
    public void tickInput(Minecraft client) {
        interaction.tickInput(client);
    }

    @Override
    protected void onDisable() {
        interaction.disable();
        movement = Input.EMPTY;
        current = null;
    }

    private boolean godbridge() {
        return mode.get().equals("Godbridge");
    }

    private boolean ninja() {
        return mode.get().equals("Ninja");
    }

    private boolean telly() {
        return mode.get().equals("Telly");
    }

    private boolean keepsY() {
        return godbridge() || keepY.get() && !ninja();
    }

    private int level(LocalPlayer player) {
        int below = Mth.floor(player.getY()) - 1;
        if (!keepsY() || keptLevel == Integer.MIN_VALUE || player.getY() < keptLevel + 1) return below;
        return movement.jump() && !moving() ? below : keptLevel;
    }

    private BlockHitResult trace(Minecraft client, Vec3 eyes, BlockPlacement.Target target, Rotation rotation) {
        return BlockPlacement.trace(client, eyes, rotation.direction(),
                raycast.target() ? target.hit().getBlockPos() : null);
    }

    private BlockPlacement.Target findTarget(Minecraft client) {
        var player = client.player;
        if (telly() && (player.onGround() || airTicks <= straightTicks.get())) return null;
        if (ninja() && !player.isCrouching()) return null;
        var item = BlockPlacement.placeableItem(player.getInventory());
        if (item == null) return null;
        int level = level(player);
        for (int tick = 0; tick <= LOOKAHEAD_TICKS; tick++) {
            var at = FallPrediction.positionAfter(player, tick);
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
        around.sort(Comparator.comparingDouble(next -> BlockPlacement.horizontalDistanceSqr(next, at)));
        return BlockPlacement.findFirst(client, around, item, raycast.target());
    }

    private Rotation adjustAim(Minecraft client, BlockPlacement.Target target, Rotation aim) {
        var player = client.player;
        float back = moving() ? movementYaw(player) + 180 : aim.yaw();
        if (godbridge()) {
            if (!moving()) back = (float) Math.floor(aim.yaw() / 90) * 90 + 45;
            else if (player.onGround()) updateSide(player, back);
        }
        int[] steps = godbridge() && moving() ? (rightSide ? GODBRIDGE_RIGHT : GODBRIDGE_LEFT) : YAW_STEPS;
        for (int step : steps) {
            float yaw = back + step * 45 + jitterYaw;
            float[] run = pitchRun(client, target, player.getEyePosition(), yaw);
            if (run == null && predictedEyes != null) run = pitchRun(client, target, predictedEyes, yaw);
            if (run == null) continue;
            float preferred = godbridge() ? (step % 2 == 0 ? GODBRIDGE_DIAGONAL_PITCH : GODBRIDGE_STRAIGHT_PITCH)
                    : (run[0] + run[1]) / 2;
            float pitch = preferred >= run[0] && preferred <= run[1] ? preferred : (run[0] + run[1]) / 2;
            rest = new Rotation(yaw, Math.clamp(pitch + jitterPitch, run[0], run[1]));
            return rest;
        }
        float pitch = rest != null ? rest.pitch() : godbridge() ? GODBRIDGE_STRAIGHT_PITCH : REST_PITCH;
        return new Rotation(back + jitterYaw, pitch);
    }

    private float[] pitchRun(Minecraft client, BlockPlacement.Target target, Vec3 eyes, float yaw) {
        float high = Float.NaN;
        for (float pitch = 90; pitch >= MIN_PITCH; pitch -= PITCH_STEP) {
            boolean hits = BlockPlacement.places(target, trace(client, eyes, target, new Rotation(yaw, pitch)));
            if (hits && Float.isNaN(high)) high = pitch;
            if (!hits && !Float.isNaN(high)) return new float[]{pitch + PITCH_STEP, high};
        }
        return Float.isNaN(high) ? null : new float[]{MIN_PITCH, high};
    }

    private void updateSide(LocalPlayer player, float movingYaw) {
        double radians = Math.toRadians(movingYaw);
        boolean right = Mth.floor(player.getX() + Math.cos(radians) * 0.5) != Mth.floor(player.getX())
                || Mth.floor(player.getZ() + Math.sin(radians) * 0.5) != Mth.floor(player.getZ());
        var level = player.level();
        var ahead = BlockPos.containing(player.position().add(Vec3.directionFromRotation(0, movingYaw).scale(0.6)));
        if (level.getBlockState(player.blockPosition().below()).isAir() && level.getBlockState(ahead.below()).isAir()) {
            right = !right;
        }
        if (right != rightSide) rerollJitter();
        rightSide = right;
    }

    private void rerollJitter() {
        var random = ThreadLocalRandom.current();
        jitterYaw = (float) random.nextDouble(-YAW_JITTER, YAW_JITTER);
        jitterPitch = (float) random.nextDouble(-PITCH_JITTER, PITCH_JITTER);
    }

    private float movementYaw(LocalPlayer player) {
        int forward = (movement.forward() ? 1 : 0) - (movement.backward() ? 1 : 0);
        int sideways = (movement.left() ? 1 : 0) - (movement.right() ? 1 : 0);
        if (forward == 0 && sideways == 0) return player.getYRot();
        return player.getYRot() + (float) Math.toDegrees(Math.atan2(-sideways, forward));
    }

    private boolean moving() {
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
        var next = FallPrediction.positionAfter(player, 1).add(0, player.getEyeHeight(), 0);
        var rotation = interaction.rotations().current(client);
        return BlockPlacement.places(target, trace(client, next, target, rotation))
                || BlockPlacement.places(target, trace(client, player.getEyePosition(), target, rotation));
    }

    private Input prepareInput(Minecraft client, Input input) {
        movement = input;
        var player = client.player;
        if (!isEnabled() || player == null || client.level == null || !BlockInteractionController.active(client)
                || player.getAbilities().flying) {
            return input;
        }
        boolean jump = input.jump();
        boolean shift = input.shift();
        boolean blocks = BlockPlacement.placeableItem(player.getInventory()) != null;
        if (telly() && blocks && player.onGround() && moving()) jump = true;
        if (ninja() && nearEdge(player, NINJA_EDGE)) {
            shift = true;
        } else if (!jump && ledge.get() && nearEdge(player, EDGE_MARGIN) && !(blocks && ready(client, player))) {
            if (godbridge() && blocks) jump = true;
            else shift = true;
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
