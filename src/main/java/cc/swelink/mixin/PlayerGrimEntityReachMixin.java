package cc.swelink.mixin;

import cc.swelink.Paradox;
import cc.swelink.systems.modules.exploit.GrimEntityReachModule;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
public abstract class PlayerGrimEntityReachMixin {
    @ModifyReturnValue(method = "entityInteractionRange", at = @At("RETURN"))
    private double paradox$grimEntityReach(double original) {
        if (!((Object) this instanceof LocalPlayer player)) return original;
        return Paradox.MODULES.get(GrimEntityReachModule.class).reach(player, original);
    }
}
