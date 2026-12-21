package cc.swelink.mixin;

import cc.swelink.utils.player.SlotSelection;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FirstPersonHandsAndItems.class)
public abstract class FirstPersonHandsAndItemsSilentSwapMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack paradox$shownItem(LocalPlayer player, Operation<ItemStack> original) {
        return SlotSelection.shownItem(player.getInventory(), original.call(player));
    }

    @WrapOperation(method = "evaluateWhichHandsToRender", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack paradox$shownHands(LocalPlayer player, Operation<ItemStack> original) {
        return SlotSelection.shownItem(player.getInventory(), original.call(player));
    }
}
