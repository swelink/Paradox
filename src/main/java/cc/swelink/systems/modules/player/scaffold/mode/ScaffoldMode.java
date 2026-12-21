package cc.swelink.systems.modules.player.scaffold.mode;

import cc.swelink.systems.modules.player.scaffold.ScaffoldModule;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.world.BlockPlacement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public abstract class ScaffoldMode {
    protected static final float REST_PITCH = 80;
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
        return module.stepAim(client, target, module.backYaw(client.player, aim), YAW_STEPS, Float.NaN, Float.NaN, REST_PITCH);
    }

    public Rotation movingRest(LocalPlayer player, float back, Rotation rest) {
        return new Rotation(back + module.jitterYaw(), rest != null ? rest.pitch() : REST_PITCH);
    }

    public Rotation planned(Minecraft client, Rotation target, boolean forward) {
        return target;
    }

    public void interacted() {
        module.rerollJitter();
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

    public Float bridgeYaw(LocalPlayer player) {
        return null;
    }
}
