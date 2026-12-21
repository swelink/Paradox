package cc.swelink.systems.modules.player.multiactions.mode;

import cc.swelink.mixin.MinecraftAttackInvoker;
import cc.swelink.systems.modules.player.multiactions.MultiActionsModule;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.HitResult;

public final class GrimMultiActions extends MultiActionsMode {
    public GrimMultiActions(MultiActionsModule module) {
        super(module, "Grim");
    }

    @Override
    public void click(Minecraft client) {
        if (client.hitResult == null || client.hitResult.getType() != HitResult.Type.ENTITY) return;
        module.attackWhileUsing(client, ((MinecraftAttackInvoker) client)::paradox$attack);
    }

    @Override
    public boolean attackWhileUsing(Minecraft client, Runnable attack) {
        var player = client.player;
        var hand = player.getUsedItemHand();
        client.gameMode.releaseUsingItem(player);
        attack.run();
        client.gameMode.useItem(player, hand);
        return true;
    }
}
