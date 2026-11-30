package cc.swelink.mixin;

import cc.swelink.Paradox;
import cc.swelink.systems.modules.movement.NoWebModule;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WebBlock.class)
public abstract class WebBlockNoWebMixin {
    @Inject(method = "entityInside", at = @At("HEAD"))
    private void paradox$touched(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects,
                                 boolean intersects, CallbackInfo ci) {
        if (entity instanceof LocalPlayer player) Paradox.MODULES.get(NoWebModule.class).touchedWeb(player, pos);
    }
}
