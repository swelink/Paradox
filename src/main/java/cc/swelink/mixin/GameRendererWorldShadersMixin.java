package cc.swelink.mixin;

import cc.swelink.Paradox;
import cc.swelink.systems.modules.render.BlockHighlightModule;
import cc.swelink.systems.modules.render.TrailModule;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererWorldShadersMixin {
    @Shadow @Final private RenderTarget mainRenderTarget;
    @Shadow @Final private CrossFrameResourcePool resourcePool;
    @Shadow @Final private FeatureRenderDispatcher featureRenderDispatcher;

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Z)V",
            shift = At.Shift.AFTER))
    private void paradox$worldShaders(CallbackInfo ci, @Local CameraRenderState camera) {
        Paradox.MODULES.get(TrailModule.class).render(camera, featureRenderDispatcher, mainRenderTarget, resourcePool);
        Paradox.MODULES.get(BlockHighlightModule.class).render(camera, featureRenderDispatcher, mainRenderTarget, resourcePool);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void paradox$closeWorldShaders(CallbackInfo ci) {
        Paradox.MODULES.get(TrailModule.class).close();
        Paradox.MODULES.get(BlockHighlightModule.class).close();
    }
}
