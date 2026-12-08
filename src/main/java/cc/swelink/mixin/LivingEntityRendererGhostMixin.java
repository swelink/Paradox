package cc.swelink.mixin;

import cc.swelink.renderer.CapeTexture;
import cc.swelink.renderer.CombatLagRenderer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererGhostMixin<S extends LivingEntityRenderState> {
    @WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V"))
    private void paradox$ghostModel(SubmitNodeCollector collector, Model<?> model, Object renderState, PoseStack pose,
                                    RenderType type, int light, int overlay, int color, UvMapping mapping, int outline,
                                    Operation<Void> original) {
        if (!CombatLagRenderer.isGhost(renderState)) {
            original.call(collector, model, renderState, pose, type, light, overlay, color, mapping, outline);
            return;
        }
        @SuppressWarnings("unchecked")
        var texture = ((LivingEntityRenderer<?, S, ?>) (Object) this).getTextureLocation((S) renderState);
        if (CombatLagRenderer.isFlatGhost()) {
            @SuppressWarnings("unchecked")
            var typed = (Model<Object>) model;
            collector.order(1).submitModel(typed, renderState, pose, CombatLagRenderer.flatGhostDepthType(texture),
                    CapeTexture.FULL_BRIGHT, overlay, CombatLagRenderer.ghostColor(), mapping, 0);
            collector.order(2).submitModel(typed, renderState, pose, CombatLagRenderer.ghostType(texture),
                    CapeTexture.FULL_BRIGHT, overlay, CombatLagRenderer.ghostColor(), mapping, 0);
            return;
        }
        original.call(collector, model, renderState, pose, CombatLagRenderer.ghostType(texture), CapeTexture.FULL_BRIGHT,
                overlay, CombatLagRenderer.ghostColor(), mapping, 0);
    }

    @ModifyExpressionValue(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;shouldRenderLayers(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)Z"))
    private boolean paradox$ghostLayers(boolean render, S state) {
        return render && !CombatLagRenderer.isGhost(state);
    }
}
