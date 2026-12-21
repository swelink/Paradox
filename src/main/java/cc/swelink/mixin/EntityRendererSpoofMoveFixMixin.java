package cc.swelink.mixin;

import cc.swelink.utils.rotation.SpoofMoveFix;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererSpoofMoveFixMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void paradox$spoofRenderPosition(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
        if (entity != Minecraft.getInstance().player) return;
        var offset = SpoofMoveFix.offset(partialTick);
        state.x += offset.x;
        state.z += offset.z;
    }
}
