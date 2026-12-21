package cc.swelink.systems.modules.movement.noslow.mode;

import cc.swelink.systems.modules.movement.noslow.NoSlowModule;
import cc.swelink.utils.player.GrimItemUse;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class GrimNoSlow extends NoSlowMode {
    private final GrimItemUse tracker = new GrimItemUse();

    public GrimNoSlow(NoSlowModule module) {
        super(module, "Grim");
    }

    public GrimItemUse tracker() {
        return tracker;
    }

    public void preTick(Minecraft client) {
        if (client.player == null) {
            tracker.reset();
            return;
        }
        tracker.tickPre();
    }

    @Override
    public boolean itemSlowdown(LocalPlayer player, boolean using) {
        if (player.isPassenger() || player.isFallFlying()) return using;
        if (!using && !tracker.grimSlowed()) return false;
        if (!tracker.mayGoFast()) return true;
        if (!player.onGround() && landsThisTick(player)) return true;
        tracker.wentFast();
        return false;
    }

    private static boolean landsThisTick(LocalPlayer player) {
        double vy = player.getDeltaMovement().y;
        return vy < 0 && !player.level().noCollision(player, player.getBoundingBox().move(0, vy, 0));
    }
}
