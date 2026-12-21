package cc.swelink.systems.modules.player.scaffold.mode;

import cc.swelink.systems.modules.player.scaffold.ScaffoldModule;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.world.BlockPlacement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class GodbridgeScaffold extends ScaffoldMode {
    private static final int[] RIGHT = {1, -1, 0, 2, -2};
    private static final int[] LEFT = {-1, 1, 0, 2, -2};
    private static final float STRAIGHT_PITCH = 75.7f;
    private static final float DIAGONAL_PITCH = 75.6f;
    private boolean rightSide;

    public GodbridgeScaffold(ScaffoldModule module) {
        super(module, "Godbridge");
    }

    @Override
    public boolean keepsY(boolean keepY) {
        return true;
    }

    @Override
    public Rotation adjustAim(Minecraft client, BlockPlacement.Target target, Rotation aim) {
        var player = client.player;
        float back = module.backYaw(player, aim);
        if (!module.moving()) back = (float) Math.floor(aim.yaw() / 90) * 90 + 45;
        else if (player.onGround()) updateSide(player, back);
        int[] steps = module.moving() ? (rightSide ? RIGHT : LEFT) : YAW_STEPS;
        return module.stepAim(client, target, back, steps, STRAIGHT_PITCH, DIAGONAL_PITCH, STRAIGHT_PITCH);
    }

    @Override
    public Rotation movingRest(LocalPlayer player, float back, Rotation rest) {
        float yaw = back + (rightSide ? 45 : -45);
        return new Rotation(yaw + module.jitterYaw(), rest != null ? rest.pitch() : STRAIGHT_PITCH);
    }

    @Override
    public boolean ledgeJumps() {
        return true;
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
        if (right != rightSide) module.rerollJitter();
        rightSide = right;
    }
}
