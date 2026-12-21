package cc.swelink.mixin;

import cc.swelink.utils.player.SlotSelection;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Hud.class)
public abstract class HudSilentSwapMixin {
    @WrapOperation(method = "extractItemHotbar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;getSelectedSlot()I"))
    private int paradox$shownSlot(Inventory inventory, Operation<Integer> original) {
        return SlotSelection.shownSlot(inventory, original.call(inventory));
    }

    @WrapOperation(method = "tick()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;getSelectedItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack paradox$shownItem(Inventory inventory, Operation<ItemStack> original) {
        return SlotSelection.shownItem(inventory, original.call(inventory));
    }
}
