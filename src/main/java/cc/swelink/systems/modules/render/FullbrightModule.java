package cc.swelink.systems.modules.render;

import cc.swelink.settings.PercentSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;

public final class FullbrightModule extends Module {
    private final boolean Bypass = true;

    private final PercentSetting brightness = addSetting(new PercentSetting("Brightness", 100));

    public FullbrightModule() {
        super("Fullbright", "Lights up dark areas", Category.RENDER);
    }

    public void apply(LightmapRenderState state) {
        float strength = brightness.get() / 100f;
        if (strength <= state.nightVisionEffectIntensity) return;
        state.nightVisionEffectIntensity = strength;
        state.nightVisionColor = LightmapRenderStateExtractor.WHITE;
        state.brightness = Math.max(state.brightness, strength);
    }
}
