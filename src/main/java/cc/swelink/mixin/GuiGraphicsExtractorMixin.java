package cc.swelink.mixin;

import cc.swelink.renderer.GuiGraphicsAccess;
import cc.swelink.renderer.ItemOpacity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.util.ARGB;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorMixin implements GuiGraphicsAccess {
    @Shadow
    @Final
    private GuiRenderState guiRenderState;

    @Unique
    private ScissorStackInvoker paradox$scissors;

    @Unique
    private float paradox$itemOpacity = 1;

    @ModifyExpressionValue(method = "<init>", at = @At(value = "NEW",
            target = "net/minecraft/client/gui/GuiGraphicsExtractor$ScissorStack"))
    private @Coerce Object paradox$captureScissors(@Coerce Object scissors) {
        paradox$scissors = (ScissorStackInvoker) scissors;
        return scissors;
    }

    @Override
    public GuiRenderState paradox$renderState() {
        return guiRenderState;
    }

    @Override
    public ScreenRectangle paradox$scissorArea() {
        return paradox$scissors.paradox$peek();
    }

    @Override
    public void paradox$pushScissor(ScreenRectangle rectangle) {
        paradox$scissors.paradox$push(rectangle);
    }

    @Override
    public void paradox$itemOpacity(float opacity) {
        paradox$itemOpacity = opacity;
    }

    @ModifyArg(method = "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;addItem(Lnet/minecraft/client/renderer/state/gui/GuiItemRenderState;)V"))
    private GuiItemRenderState paradox$fadeItem(GuiItemRenderState state) {
        ((ItemOpacity) (Object) state).paradox$opacity(paradox$itemOpacity);
        return state;
    }

    @ModifyArg(method = "fill(Lnet/minecraft/client/gui/GuiPipeline;IIIII)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;innerFill(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/client/gui/render/TextureSetup;IIIIILjava/lang/Integer;)V"),
            index = 6)
    private int paradox$fadeItemBar(int color) {
        return paradox$fade(color);
    }

    @ModifyArg(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/gui/GuiTextRenderState;<init>"), index = 5)
    private int paradox$fadeItemCount(int color) {
        return paradox$fade(color);
    }

    @Unique
    private int paradox$fade(int color) {
        return paradox$itemOpacity == 1 ? color : ARGB.multiplyAlpha(color, paradox$itemOpacity);
    }
}
