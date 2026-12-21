package cc.swelink.systems.modules.player.scaffold.mode;

import cc.swelink.systems.modules.player.scaffold.ScaffoldModule;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.rotation.RotationUtils;
import cc.swelink.utils.world.BlockPlacement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class HypixelScaffold extends ScaffoldMode {
    private static final float HELD_PITCH_MARGIN = 1.5f;
    private static final float HELD_YAW_STEP = 5;
    private static final int HELD_YAW_RANGE = 9;
    private static final float SPIN_THRESHOLD = 90;
    private static final float SIDE_OFFSET = 90;
    private static final float TURN_RESTART = 30;
    private static final float FORWARD_TOLERANCE = 1;
    private static final int MIN_TURN_TICKS = 2;
    private static final int MAX_TURN_TICKS = 4;
    private static final double TURN_TIME_WARP = 0.75;
    private static final double MIN_TURN_ARC = 0.08;
    private static final double MAX_TURN_ARC = 0.14;
    private static final double MIN_TELLY_PITCH = 76;
    private static final double MAX_TELLY_PITCH = 81;
    private static final double MIN_TELLY_TURN = 165;
    private static final double MAX_TELLY_TURN = 178;
    private static final double JUMP_TURN_SPREAD = 4;
    private static final double JUMP_PITCH_SPREAD = 1.5;
    private static final int CORRECTION_TICKS = 1;
    private static final double TREMOR_YAW = 0.7;
    private static final double TREMOR_PITCH = 0.5;
    private static final float TREMOR_SMOOTHING = 0.3f;
    private final float turnSide = ThreadLocalRandom.current().nextBoolean() ? 1 : -1;
    private final float baseTurn = (float) ThreadLocalRandom.current().nextDouble(MIN_TELLY_TURN, MAX_TELLY_TURN);
    private final float basePitch = (float) ThreadLocalRandom.current().nextDouble(MIN_TELLY_PITCH, MAX_TELLY_PITCH);
    private Rotation turnFrom;
    private Rotation turnEnd;
    private float turnArc;
    private int turnElapsed;
    private int turnTick;
    private int turnLength = 1;
    private float heldYaw = Float.NaN;
    private float heldPitch;
    private float tellyPitch;
    private float tellyTurn;
    private int jumpTurnTicks;

    public HypixelScaffold(ScaffoldModule module) {
        super(module, "Hypixel");
    }

    public void reset() {
        heldYaw = Float.NaN;
        turnEnd = null;
        rerollJump();
    }

    public void rerollJump() {
        var random = ThreadLocalRandom.current();
        tellyTurn = turnSide * (baseTurn + (float) random.nextDouble(-JUMP_TURN_SPREAD, JUMP_TURN_SPREAD));
        tellyPitch = basePitch + (float) random.nextDouble(-JUMP_PITCH_SPREAD, JUMP_PITCH_SPREAD);
        jumpTurnTicks = turnTicks();
    }

    @Override
    public boolean forwardPhase(Minecraft client, LocalPlayer player) {
        if (player.onGround()) return true;
        return module.landingTicks(client, player, jumpTurnTicks + CORRECTION_TICKS) > 0;
    }

    @Override
    public boolean keepsY(boolean keepY) {
        return !module.jumpHeld();
    }

    @Override
    public boolean placing(Minecraft client, LocalPlayer player) {
        return !forwardPhase(client, player);
    }

    @Override
    public Rotation adjustAim(Minecraft client, BlockPlacement.Target target, Rotation aim) {
        var player = client.player;
        return heldAim(client, target, module.moving() ? hypixelYaw(player) : module.backYaw(player, aim));
    }

    @Override
    public Rotation movingRest(LocalPlayer player, float back, Rotation rest) {
        return new Rotation(hypixelYaw(player) + module.jitterYaw(), rest != null ? rest.pitch() : tellyPitch);
    }

    @Override
    public Rotation planned(Minecraft client, Rotation target, boolean forward) {
        if (turnEnd == null || turnAngle(turnEnd, target) > TURN_RESTART) startTurn(client, forward);
        turnEnd = target;
        if (turnTick != client.player.tickCount) {
            turnTick = client.player.tickCount;
            turnElapsed++;
        }
        float yawDelta = sideDelta(client.player, turnFrom.yaw(), target.yaw());
        float pitchDelta = target.pitch() - turnFrom.pitch();
        float progress = forward && client.player.onGround() ? 1 : Math.min(1, turnElapsed / (float) turnLength);
        float travel = minimumJerk(Math.pow(progress, TURN_TIME_WARP));
        float arc = turnArc * (float) Math.sin(Math.PI * progress);
        return new Rotation(turnFrom.yaw() + yawDelta * travel - pitchDelta * arc,
                Math.clamp(turnFrom.pitch() + pitchDelta * travel + yawDelta * arc, -90, 90));
    }

    @Override
    public void interacted() {
    }

    @Override
    public void tick() {
        var random = ThreadLocalRandom.current();
        float yaw = module.jitterYaw();
        float pitch = module.jitterPitch();
        yaw += ((float) random.nextDouble(-TREMOR_YAW, TREMOR_YAW) - yaw) * TREMOR_SMOOTHING;
        pitch += ((float) random.nextDouble(-TREMOR_PITCH, TREMOR_PITCH) - pitch) * TREMOR_SMOOTHING;
        module.jitter(yaw, pitch);
    }

    @Override
    public boolean autoJump(Minecraft client, LocalPlayer player) {
        float yaw = module.rotations().current(client).yaw();
        return Math.abs(RotationUtils.yawDifference(yaw, player.getYRot())) <= FORWARD_TOLERANCE;
    }

    @Override
    public boolean usesLedge() {
        return false;
    }

    @Override
    public Float bridgeYaw(LocalPlayer player) {
        return hypixelYaw(player);
    }

    private float hypixelYaw(LocalPlayer player) {
        return module.movementYaw(player) + tellyTurn;
    }

    private Rotation heldAim(Minecraft client, BlockPlacement.Target target, float back) {
        float jitterYaw = module.jitterYaw();
        boolean holding = !Float.isNaN(heldYaw) && Math.abs(RotationUtils.yawDifference(back, heldYaw)) <= HELD_YAW_RANGE * HELD_YAW_STEP;
        float pitch = holding ? heldPitch : tellyPitch;
        for (float yaw : heldYaws(back, holding ? heldYaw : back)) {
            float[] run = module.pitchRun(client, target, yaw + jitterYaw);
            if (run == null) continue;
            float margin = Math.min(HELD_PITCH_MARGIN, (run[1] - run[0]) / 2);
            heldYaw = yaw;
            heldPitch = Math.clamp(pitch, run[0] + margin, run[1] - margin);
            var rest = new Rotation(yaw + jitterYaw, Math.clamp(heldPitch + module.jitterPitch(), run[0], run[1]));
            module.rest(rest);
            return planned(client, rest, false);
        }
        var rest = module.rest();
        return planned(client, new Rotation(back + jitterYaw, rest != null ? rest.pitch() : tellyPitch), false);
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
        int landing = forward ? module.landingTicks(client, player, jumpTurnTicks) : 0;
        turnLength = landing > 0 ? landing : jumpTurnTicks;
        turnArc = (float) ThreadLocalRandom.current().nextDouble(MIN_TURN_ARC, MAX_TURN_ARC);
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

    private int turnTicks() {
        float slow = 1 - (module.rotations().speedSetting().get() - 1) / 99f;
        return Math.round(MIN_TURN_TICKS + (MAX_TURN_TICKS - MIN_TURN_TICKS) * slow);
    }
}
