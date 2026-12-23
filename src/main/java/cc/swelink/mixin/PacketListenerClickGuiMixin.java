package cc.swelink.mixin;

import cc.swelink.gui.screens.ClickGuiScreen;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientPacketListener;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({ClientCommonPacketListenerImpl.class, ClientConfigurationPacketListenerImpl.class, ClientPacketListener.class})
public abstract class PacketListenerClickGuiMixin {
    @ModifyExpressionValue(method = "*", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;screen()Lnet/minecraft/client/gui/screens/Screen;"))
    private Screen paradox$screenUnderClickGui(Screen original) {
        return ClickGuiScreen.under(original);
    }
}
