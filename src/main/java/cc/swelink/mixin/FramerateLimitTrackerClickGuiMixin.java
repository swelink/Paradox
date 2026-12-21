package cc.swelink.mixin;

import cc.swelink.gui.screens.ClickGuiScreen;
import cc.swelink.gui.screens.HudEditorScreen;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FramerateLimitTracker.class)
public abstract class FramerateLimitTrackerClickGuiMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "getThrottleReason", at = @At("HEAD"), cancellable = true)
    private void paradox$uncappedClickGui(CallbackInfoReturnable<FramerateLimitTracker.FramerateThrottleReason> cir) {
        if (minecraft.gui != null && (minecraft.gui.screen() instanceof ClickGuiScreen || minecraft.gui.screen() instanceof HudEditorScreen)
                && !minecraft.getWindow().isIconified()) {
            cir.setReturnValue(FramerateLimitTracker.FramerateThrottleReason.NONE);
        }
    }
}
