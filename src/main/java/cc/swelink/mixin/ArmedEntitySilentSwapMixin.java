package cc.swelink.mixin;

import cc.swelink.utils.player.SlotSelection;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ArmedEntityRenderState.class)
public abstract class ArmedEntitySilentSwapMixin {
    @WrapOperation(method = "extractArmedEntityRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getItemHeldByArm(Lnet/minecraft/world/entity/HumanoidArm;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack paradox$shownItem(LivingEntity entity, HumanoidArm arm, Operation<ItemStack> original) {
        var held = original.call(entity, arm);
        return arm == entity.getMainArm() ? SlotSelection.shownItem(entity, held) : held;
    }
}
