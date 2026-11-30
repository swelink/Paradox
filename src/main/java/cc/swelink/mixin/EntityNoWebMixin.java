package cc.swelink.mixin;

import cc.swelink.Paradox;
import cc.swelink.systems.modules.movement.NoWebModule;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityNoWebMixin {
    @Inject(method = "makeStuckInBlock", at = @At("HEAD"), cancellable = true)
    private void paradox$stuck(BlockState state, Vec3 multiplier, CallbackInfo ci) {
        if (!((Object) this instanceof LocalPlayer player) || player != Minecraft.getInstance().player) return;
        var module = Paradox.MODULES.get(NoWebModule.class);
        if (!state.is(Blocks.COBWEB)) module.slowedByOther(player);
        if (module.stuck()) ci.cancel();
    }
}
