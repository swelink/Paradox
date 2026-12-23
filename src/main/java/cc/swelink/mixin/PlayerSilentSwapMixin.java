package cc.swelink.mixin;

import cc.swelink.utils.player.SlotSelection;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class PlayerSilentSwapMixin {
    @Unique
    private ItemStack paradox$lastShown = ItemStack.EMPTY;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;resetAttackStrengthTicker()V"))
    private void paradox$keepHandUp(Player player, Operation<Void> original) {
        if (player instanceof LocalPlayer
                && ItemStack.isSameItem(paradox$lastShown, SlotSelection.shownItem(player, player.getMainHandItem()))) {
            player.resetOnlyAttackStrengthTicker();
            return;
        }
        original.call(player);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void paradox$trackShown(CallbackInfo ci) {
        var player = (Player) (Object) this;
        if (player instanceof LocalPlayer) paradox$lastShown = SlotSelection.shownItem(player, player.getMainHandItem()).copy();
    }
}
