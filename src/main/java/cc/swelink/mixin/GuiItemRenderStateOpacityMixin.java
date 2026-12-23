package cc.swelink.mixin;

import cc.swelink.renderer.ItemOpacity;

import net.minecraft.client.renderer.state.gui.GuiItemRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GuiItemRenderState.class)
public abstract class GuiItemRenderStateOpacityMixin implements ItemOpacity {
    @Unique
    private float paradox$opacity = 1;

    @Override
    public float paradox$opacity() {
        return paradox$opacity;
    }

    @Override
    public void paradox$opacity(float opacity) {
        paradox$opacity = opacity;
    }
}
