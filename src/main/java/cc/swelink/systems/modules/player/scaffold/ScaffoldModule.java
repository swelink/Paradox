package cc.swelink.systems.modules.player.scaffold;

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
import cc.swelink.systems.modules.player.scaffold.mode.NinjaScaffold;
import cc.swelink.systems.modules.player.scaffold.mode.NormalScaffold;
import cc.swelink.systems.modules.player.scaffold.mode.ScaffoldMode;
import cc.swelink.systems.modules.player.scaffold.mode.TellyScaffold;
import cc.swelink.utils.player.FallPrediction;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.rotation.RotationSettings;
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
    private final boolean Bypass = true;

    private static final int LOOKAHEAD_TICKS = 3;
    private static final int ROTATION_PRIORITY = 8;
    private static final double STEP_HEIGHT = 0.6;
    private static final double EDGE_MARGIN = 0.1;
    private static final double YAW_JITTER = 0.25;
    private static final double PITCH_JITTER = 0.6;
    private static final float MIN_PITCH = 30;
    private static final float PITCH_STEP = 0.5f;
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Normal", "Normal", "Godbridge", "Ninja", "Telly", "Hypixel"));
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
            return selectedMode().adjustAim(client, target, aim);
        }

        @Override
        protected InteractionResult interact(Minecraft client, BlockPlacement.Target target, InteractionHand hand,
                                             BlockHitResult hit, Rotation rotation) {
            selectedMode().interacted();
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
            return BlockPlacement.places(target, hit);
        }

        @Override
        protected BlockHitResult traceTarget(Minecraft client, BlockPlacement.Target target, Rotation rotation) {
            return trace(client, client.player.getEyePosition(), target, rotation);
        }
    };
    private final NormalScaffold normal = new NormalScaffold(this);
    private final GodbridgeScaffold godbridge = new GodbridgeScaffold(this);
    private final NinjaScaffold ninja = new NinjaScaffold(this);
    private final TellyScaffold telly = new TellyScaffold(this);
    private final HypixelScaffold hypixel = new HypixelScaffold(this);
    private final List<ScaffoldMode> modes = List.of(normal, godbridge, ninja, telly, hypixel);

    private Input movement = Input.EMPTY;
    private BlockPlacement.Target current;
    private Vec3 predictedEyes;
    private int keptLevel = Integer.MIN_VALUE;
    private int airTicks;
    private float jitterYaw;
    private float jitterPitch;
    private Rotation rest;

    public ScaffoldModule() {
        super("Scaffold", "Places blocks under you", Category.PLAYER);
        interaction.setDefaultDelays(0, 0);
        keepY.visibleWhen(() -> !selected(ninja) && !selected(godbridge));
        ledge.visibleWhen(() -> !selected(ninja));
        straightTicks.visibleWhen(() -> selected(telly));
        interaction.rotations().exactWhen(() -> selected(hypixel));
        for (var setting : settings()) {
            if (setting != mode && setting != interaction.rotations().speedSetting()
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
        hypixel.reset();
        rerollJitter();
    }

    @Override
    public void tick(Minecraft client) {
        var player = client.player;
        if (player != null) {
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

    private void holdAim(Minecraft client, LocalPlayer player, boolean blocks) {
        var rotations = interaction.rotations();
        var scaffoldMode = selectedMode();
        if (scaffoldMode.forwardPhase(client, player)) {
            if (moving()) rotations.request(client, scaffoldMode.planned(client, new Rotation(player.getYRot(), player.getXRot()), true), ROTATION_PRIORITY);
            rest = null;
            return;
        }
        if (!blocks) return;
        if (moving()) rest = scaffoldMode.movingRest(player, movementYaw(player) + 180, rest);
        if (rest != null) rotations.request(client, scaffoldMode.planned(client, rest, false), ROTATION_PRIORITY);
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

    public int straightTicks() {
        return straightTicks.get();
    }

    public boolean jumpHeld() {
        return movement.jump();
    }

    public int landingTicks(Minecraft client, LocalPlayer player, int maxTicks) {
        for (int ticks = 1; ticks <= maxTicks; ticks++) {
            var landing = FallPrediction.predict(client.level, player, ticks);
            if (landing.kind() == FallPrediction.Kind.GROUND) return landing.top() > keptLevel ? ticks : 0;
        }
        return 0;
    }

    private int level(LocalPlayer player) {
        int below = Mth.floor(player.getY()) - 1;
        if (!selectedMode().keepsY(keepY.get()) || keptLevel == Integer.MIN_VALUE || player.getY() < keptLevel + 1) return below;
        return movement.jump() && !moving() ? below : keptLevel;
    }

    private BlockHitResult trace(Minecraft client, Vec3 eyes, BlockPlacement.Target target, Rotation rotation) {
        return BlockPlacement.trace(client, eyes, rotation.direction(),
                raycast.target() ? target.hit().getBlockPos() : null);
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
        var player = client.player;
        var item = blockItem(player);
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
        return moving() ? movementYaw(player) + 180 : aim.yaw();
    }

    public Rotation stepAim(Minecraft client, BlockPlacement.Target target, float back, int[] steps,
                            float straightPitch, float diagonalPitch, float restPitch) {
        Rotation offset = interaction.aimOffset();
        for (int step : steps) {
            float yaw = back + step * 45 + jitterYaw + offset.yaw();
            float[] run = pitchRun(client, target, yaw);
            if (run == null) continue;
            float preferred = step % 2 == 0 ? diagonalPitch : straightPitch;
            float pitch = preferred >= run[0] && preferred <= run[1] ? preferred : (run[0] + run[1]) / 2;
            rest = new Rotation(yaw, Math.clamp(pitch + jitterPitch + offset.pitch(), run[0], run[1]));
            return rest;
        }
        float pitch = rest != null ? rest.pitch() : restPitch;
        return new Rotation(back + jitterYaw + offset.yaw(), pitch);
    }

    public float[] pitchRun(Minecraft client, BlockPlacement.Target target, float yaw) {
        float[] run = pitchRun(client, target, client.player.getEyePosition(), yaw);
        return run == null && predictedEyes != null ? pitchRun(client, target, predictedEyes, yaw) : run;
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

    public boolean nearEdge(LocalPlayer player, double extra) {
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
        var scaffoldMode = selectedMode();
        boolean jump = input.jump();
        boolean shift = input.shift();
        boolean blocks = BlockPlacement.placeableItem(player.getInventory()) != null;
        if (blocks && player.onGround() && moving() && scaffoldMode.autoJump(client, player)) jump = true;
        if (scaffoldMode.edgeSneak(player)) {
            shift = true;
        } else if (!jump && ledge.get() && scaffoldMode.usesLedge() && nearEdge(player, EDGE_MARGIN) && !(blocks && ready(client, player))) {
            if (scaffoldMode.ledgeJumps() && blocks) jump = true;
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
