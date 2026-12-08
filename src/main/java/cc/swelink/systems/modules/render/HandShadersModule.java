package cc.swelink.systems.modules.render;

import cc.swelink.renderer.HandShaderRenderer;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.render.GlowSettings;
import cc.swelink.utils.render.PostEffectUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;

public final class HandShadersModule extends Module {
    private static final long FIRE_LOOP_NANOS = 3_600_000_000_000L;
    private final GlowSettings shader = new GlowSettings(this::addSetting, () -> true, 0);
    private final BooleanSetting thirdPerson = addSetting(new BooleanSetting("Third person", false));
    private final BooleanSetting fire = addSetting(new BooleanSetting("Fire", false));
    private final HandShaderRenderer renderer = new HandShaderRenderer();

    public HandShadersModule() {
        super("HandShaders", "ESP shaders on your hands", Category.RENDER);
    }

    public boolean active() {
        var client = Minecraft.getInstance();
        return isEnabled() && client.player != null && client.level != null
                && client.getCameraEntity() == client.player
                && !client.player.isSpectator() && !client.player.isSleeping() && !client.gui.hud.isHidden();
    }

    public boolean handsActive() {
        return active() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    public boolean thirdPersonActive() {
        return active() && thirdPerson.get() && !Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    public HandShaderRenderer renderer() {
        return renderer;
    }

    public void configure(PostChain chain) {
        shader.configure(chain, ThemeColors.primary());
    }

    public Identifier handChain() {
        return fire.get() ? HandShaderRenderer.FIRE_EFFECT : HandShaderRenderer.POST_EFFECT;
    }

    public void configureHands(PostChain chain) {
        configure(chain);
        PostEffectUtils.writeUniform(chain, "FireConfig", System.nanoTime() % FIRE_LOOP_NANOS / 1e9f, 0, 0, 0);
    }

    @Override
    protected void onDisable() {
        renderer.requestRelease();
    }
}
