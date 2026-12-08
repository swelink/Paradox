package cc.swelink.utils.player;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

public final class ItemUse {
    private ItemUse() {
    }

    public static boolean useHeld(Minecraft client, InteractionHand hand) {
        var player = client.player;
        var animation = player.getItemInHand(hand).getInteractAnimation();
        if (!(client.gameMode.useItem(player, hand) instanceof InteractionResult.Success success)) return false;
        if (success.swingSource() == InteractionResult.SwingSource.PREDICTED) player.swing(hand, animation, false);
        player.itemUsed(hand);
        return true;
    }

    public static boolean canUse(LocalPlayer player) {
        return player != null && player.isAlive() && !player.isUsingItem() && !player.isHandsBusy();
    }
}
