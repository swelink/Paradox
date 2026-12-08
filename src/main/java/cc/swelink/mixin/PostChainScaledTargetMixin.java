package cc.swelink.mixin;

import cc.swelink.utils.render.PostEffectUtils;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.resource.RenderTargetDescriptor;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PostChain.class)
public abstract class PostChainScaledTargetMixin {
    @WrapOperation(method = "addToFrame", at = @At(value = "NEW",
            target = "(IILcom/mojang/blaze3d/resource/RenderTargetDescriptor$TextureProperties;Lcom/mojang/blaze3d/resource/RenderTargetDescriptor$TextureProperties;)Lcom/mojang/blaze3d/resource/RenderTargetDescriptor;"))
    private RenderTargetDescriptor paradox$scaleTarget(int width, int height, RenderTargetDescriptor.TextureProperties color,
                                                       RenderTargetDescriptor.TextureProperties depth,
                                                       Operation<RenderTargetDescriptor> original, @Local Identifier id) {
        return original.call(PostEffectUtils.scaledSize(id, width), PostEffectUtils.scaledSize(id, height), color, depth);
    }
}
