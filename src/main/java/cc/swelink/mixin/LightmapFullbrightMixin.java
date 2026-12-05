package cc.swelink.mixin;

import cc.swelink.Paradox;
import cc.swelink.systems.modules.render.FullbrightModule;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightmapFullbrightMixin {
    @Inject(method = "extract", at = @At("RETURN"))
    private void paradox$fullbright(LightmapRenderState state, float partialTick, CallbackInfo ci) {
        var module = Paradox.MODULES.get(FullbrightModule.class);
        if (!module.isEnabled() || !state.needsUpdate) return;
        module.apply(state);
    }
}
