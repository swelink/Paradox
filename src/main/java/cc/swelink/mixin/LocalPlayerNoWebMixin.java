package cc.swelink.mixin;

import cc.swelink.Paradox;
import cc.swelink.systems.modules.movement.NoWebModule;

import net.minecraft.client.player.LocalPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerNoWebMixin {
    @Inject(method = "sendPosition", at = @At("HEAD"))
    private void paradox$passWebs(CallbackInfo ci) {
        Paradox.MODULES.get(NoWebModule.class).beforeMovementPacket((LocalPlayer) (Object) this);
    }
}
