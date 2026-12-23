package cc.swelink.mixin;

import cc.swelink.renderer.BlurRenderer;
import cc.swelink.renderer.ItemOpacity;
import cc.swelink.renderer.Pipelines;
import cc.swelink.renderer.TextRenderer;
import cc.swelink.renderer.UniformGuiFade;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.FilterMode;

import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.util.ARGB;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {
    @Unique
    private static final int PARADOX_ITEM_RESOLUTION = 192;

    @Unique
    private static final int PARADOX_MIN_ITEM_SUPERSAMPLE = 2;

    @Shadow
    @Final
    private GuiRenderState renderState;

    @Shadow
    @Final
    private List<?> draws;

    @Unique
    private final TreeMap<Integer, Consumer<RenderTarget>> paradox$captures = new TreeMap<>();

    @Inject(method = "render", at = @At("HEAD"))
    private void paradox$prepareBlur(CallbackInfo ci) {
        paradox$captures.clear();
        UniformGuiFade.prepare(renderState);
        BlurRenderer.prepareFrame(renderState);
    }

    @ModifyArg(method = "prepareItemElements", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/render/GuiRenderer;prepareItemAtlas(Ljava/util/Set;I)Lnet/minecraft/client/gui/render/GuiItemAtlas;"),
            index = 1)
    private int paradox$supersampleItems(int slotTextureSize) {
        return slotTextureSize * Math.max(PARADOX_MIN_ITEM_SUPERSAMPLE, Math.ceilDiv(PARADOX_ITEM_RESOLUTION, slotTextureSize));
    }

    @ModifyArg(method = "submitBlitFromItemAtlas", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/SamplerCache;getRepeat(Lcom/mojang/renderpearl/api/textures/FilterMode;)Lcom/mojang/renderpearl/api/textures/GpuSampler;"))
    private FilterMode paradox$smoothItems(FilterMode filter) {
        return FilterMode.LINEAR;
    }

    @ModifyExpressionValue(method = "submitBlitFromItemAtlas", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/GuiPipeline;TEXTURED_PREMULTIPLIED_ALPHA:Lnet/minecraft/client/gui/GuiPipeline;"))
    private GuiPipeline paradox$filterItems(GuiPipeline pipeline) {
        return Pipelines.ITEM;
    }

    @ModifyArg(method = "submitBlitFromItemAtlas", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/state/gui/BlitRenderState;<init>"), index = 11)
    private int paradox$fadeItems(int color, @Local(argsOnly = true) GuiItemRenderState item) {
        int level = Math.round(255 * ((ItemOpacity) (Object) item).paradox$opacity());
        return ARGB.color(level, level, level, level);
    }

    @Inject(method = "addElementToMesh", at = @At("TAIL"))
    private void paradox$recordFadeStart(GuiElementRenderState element, CallbackInfo ci) {
        if (UniformGuiFade.isStart(element)) paradox$captures.merge(draws.size() - 1, UniformGuiFade::capture, Consumer::andThen);
        var blur = BlurRenderer.captureFor(element);
        if (blur != null) paradox$captures.merge(draws.size() - 1, blur, Consumer::andThen);
    }

    @WrapMethod(method = "executeDrawRange")
    private void paradox$drawUniformFade(Supplier<String> label, RenderTarget target, GpuBufferSlice transform,
                                      int first, int last, Operation<Void> original) {
        int start = first;
        for (var capture : paradox$captures.subMap(first, true, last, false).entrySet()) {
            int index = capture.getKey();
            if (start < index) original.call(label, target, transform, start, index);
            capture.getValue().accept(target);
            start = index + 1;
        }
        if (start < last) original.call(label, target, transform, start, last);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void paradox$finishUniformFade(CallbackInfo ci) {
        UniformGuiFade.finish(renderState);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void paradox$releaseBlur(CallbackInfo ci) {
        BlurRenderer.shutdown();
        UniformGuiFade.shutdown();
        TextRenderer.shutdown();
    }
}
