package cc.swelink.mixin;

import cc.swelink.Paradox;
import cc.swelink.systems.modules.client.ClickGuiModule;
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
}
