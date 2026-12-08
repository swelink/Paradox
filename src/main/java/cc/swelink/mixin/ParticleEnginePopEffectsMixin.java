package cc.swelink.mixin;

import cc.swelink.Paradox;
import cc.swelink.systems.modules.render.PopChamsModule;
import cc.swelink.systems.modules.render.PopEffectsModule;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleEngine.class)
public abstract class ParticleEnginePopEffectsMixin {
    @Inject(method = "createTrackingEmitter(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/particles/ParticleOptions;I)V",
            at = @At("HEAD"), cancellable = true)
    private void paradox$replaceTotemPop(Entity entity, ParticleOptions options, int lifetime, CallbackInfo ci) {
        if (options != ParticleTypes.TOTEM_OF_UNDYING) return;
        var chams = Paradox.MODULES.get(PopChamsModule.class);
        if (chams.isEnabled()) chams.pop(entity);
        var module = Paradox.MODULES.get(PopEffectsModule.class);
        if (!module.isEnabled()) return;
        module.pop(entity);
        ci.cancel();
    }
}
