package cc.swelink.systems.modules.player.scaffold.mode;

import cc.swelink.systems.modules.player.scaffold.ScaffoldModule;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.world.BlockPlacement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

public final class GodbridgeScaffold extends ScaffoldMode {
    private static final int[] RIGHT = {1, -1, 0, 2, -2};
    private static final int[] LEFT = {-1, 1, 0, 2, -2};

    public GodbridgeScaffold(ScaffoldModule module) {
        super(module, "Godbridge");
    }

    @Override
    public Rotation adjustAim(Minecraft client, BlockPlacement.Target target, Rotation aim) {
        var player = client.player;
        float back = module.backYaw(player, aim);
        if (!module.moving()) back = (float) Math.floor(aim.yaw() / 90) * 90 + 45;
        int[] steps = switch (module.moving() ? side(player, back) : 0) {
            case 1 -> RIGHT;
            case -1 -> LEFT;
            default -> YAW_STEPS;
        };
        return module.stepAim(client, target, back, steps);
    }

    @Override
    public Rotation movingRest(LocalPlayer player, float back, Rotation rest) {
        return module.steadyRest(back, side(player, back));
    }

    @Override
    public boolean fixedAim() {
        return true;
    }

    @Override
    public float pitch(float yaw) {
        return bridgePitch(yaw);
    }

    @Override
    public boolean ledgeJumps() {
        return true;
    }

    private static int side(LocalPlayer player, float back) {
        if (Math.round(back / 45) % 2 != 0) return 0;
        double radians = Math.toRadians(back);
        boolean right = Mth.floor(player.getX() + Math.cos(radians) * 0.5) != Mth.floor(player.getX())
                || Mth.floor(player.getZ() + Math.sin(radians) * 0.5) != Mth.floor(player.getZ());
        return right ? 1 : -1;
    }
}
