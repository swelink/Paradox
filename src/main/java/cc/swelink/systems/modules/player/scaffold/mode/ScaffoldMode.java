package cc.swelink.systems.modules.player.scaffold.mode;

import cc.swelink.systems.modules.player.scaffold.ScaffoldModule;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.world.BlockPlacement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.BlockHitResult;

public abstract class ScaffoldMode {
    protected static final float REST_PITCH = 80;
    private static final float STRAIGHT_PITCH = 78.9f;
    private static final float DIAGONAL_PITCH = 75;
    protected static final int[] YAW_STEPS = {0, 1, -1, 2, -2, 3, -3, 4};
    protected final ScaffoldModule module;
    private final String name;

    protected ScaffoldMode(ScaffoldModule module, String name) {
        this.module = module;
        this.name = name;
    }

    public final String name() {
        return name;
    }

    public boolean placing(Minecraft client, LocalPlayer player) {
        return true;
    }

    public boolean forwardPhase(Minecraft client, LocalPlayer player) {
        return false;
    }

    public boolean keepsY(boolean keepY) {
        return keepY;
    }

    public Rotation adjustAim(Minecraft client, BlockPlacement.Target target, Rotation aim) {
        return module.stepAim(client, target, module.backYaw(client.player, aim), YAW_STEPS);
    }

    public Rotation movingRest(LocalPlayer player, float back, Rotation rest) {
        return module.steadyRest(back, 0);
    }

    public Rotation planned(Minecraft client, Rotation target, boolean forward) {
        return target;
    }

    public boolean fixedAim() {
        return false;
    }

    public float pitch(float yaw) {
        return REST_PITCH;
    }

    protected static float bridgePitch(float yaw) {
        return Math.round(yaw / 45) % 2 == 0 ? STRAIGHT_PITCH : DIAGONAL_PITCH;
    }

    public void interacted(BlockPlacement.Target target) {
    }

    public void tick() {
    }

    public boolean autoJump(Minecraft client, LocalPlayer player) {
        return false;
    }

    public boolean edgeSneak(LocalPlayer player) {
        return false;
    }

    public boolean usesLedge() {
        return true;
    }

    public boolean ledgeJumps() {
        return false;
    }

    public BlockPlacement.Target findTarget(Minecraft client, Item item) {
        return module.pathTarget(client, item);
    }

    public BlockPlacement.Target extraTarget(Minecraft client, Item item, BlockHitResult hit) {
        return null;
    }

    public boolean trusts(Minecraft client, BlockPos support) {
        return true;
    }

    public boolean climbs() {
        return false;
    }

    public boolean timesJumps() {
        return false;
    }

    public Input steer(Minecraft client, LocalPlayer player) {
        return null;
    }

    public Float bridgeYaw(LocalPlayer player) {
        return null;
    }
}
