package cc.swelink.mixin;

import cc.swelink.Paradox;
import cc.swelink.systems.modules.client.NoTelemetryModule;

import net.minecraft.client.telemetry.ClientTelemetryManager;
import net.minecraft.client.telemetry.TelemetryEventSender;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientTelemetryManager.class)
public abstract class ClientTelemetryManagerMixin {
    @Inject(method = "createEventSender", at = @At("RETURN"), cancellable = true)
    private void paradox$noTelemetry(CallbackInfoReturnable<TelemetryEventSender> cir) {
        TelemetryEventSender sender = cir.getReturnValue();
        cir.setReturnValue((type, properties) -> {
            if (!Paradox.MODULES.get(NoTelemetryModule.class).isEnabled()) sender.send(type, properties);
        });
    }
}
