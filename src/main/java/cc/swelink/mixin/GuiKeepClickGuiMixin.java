package cc.swelink.mixin;

import cc.swelink.Paradox;
import cc.swelink.gui.screens.ClickGuiScreen;
import cc.swelink.systems.modules.client.ClickGuiModule;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiKeepClickGuiMixin {
    @Shadow
    public abstract Screen screen();

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void paradox$keepClickGui(Screen next, CallbackInfo ci) {
        if (Paradox.MODULES.get(ClickGuiModule.class).keepOpen(screen(), next)) ci.cancel();
    }

    @WrapWithCondition(method = "setScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;removed()V"))
    private boolean paradox$keepScreenBehind(Screen old, @Local(argsOnly = true) Screen next) {
        return !ClickGuiScreen.keepsBehind(old, next);
    }
}
