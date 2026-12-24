package cc.swelink.systems.modules.render;

import cc.swelink.events.EventHandler;
import cc.swelink.events.OverlayRenderEvent;
import cc.swelink.events.WorldRenderEvent;
import cc.swelink.renderer.AccentSettings;
import cc.swelink.renderer.CombatLagRenderer;
import cc.swelink.renderer.EspProjection;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.PercentSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.render.esp.mode.GlowEsp;
import cc.swelink.systems.modules.render.esp.mode.TwoDEsp;
import cc.swelink.utils.render.GlowSettings;
import cc.swelink.utils.world.BedScanner;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.util.ARGB;

import org.joml.Matrix4f;

public final class BedEspModule extends Module {
    private final boolean Bypass = true;

    private static final String TWO_D = "2D";
    private static final String GLOW = "Glow";
    private static final String BOX = "Box";
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", TWO_D, TWO_D, GLOW, BOX));
    private final AccentSettings colors = new AccentSettings(this::addSetting);
    private final IntSetting thickness = addSetting(new IntSetting("Box width", 1, 1, 4));
    private final PercentSetting fill = addSetting(new PercentSetting("Box fill", 10));
    private final GlowSettings glow = new GlowSettings(this::addSetting, () -> selected(GLOW), 12);
    private final PercentSetting opacity = addSetting(new PercentSetting("Box opacity", 18));
    private final BedScanner scanner = new BedScanner();

    public BedEspModule() {
        super("BedESP", "Highlights beds", Category.RENDER);
        thickness.visibleWhen(() -> selected(TWO_D));
        fill.visibleWhen(() -> selected(TWO_D));
        opacity.visibleWhen(() -> selected(BOX));
    }

    @Override
    protected void onDisable() {
        scanner.clear();
    }

    @Override
    public void tick(Minecraft client) {
        scanner.tick(client);
    }

    public boolean glowActive() {
        return isEnabled() && selected(GLOW);
    }

    public void configureGlow(PostChain chain) {
        if (chain != null) glow.configure(chain, 0xFFFFFF);
    }

    @EventHandler
    private void onWorldRender(WorldRenderEvent event) {
        if (!selected(TWO_D)) submit(event);
    }

    @EventHandler(priority = 20)
    private void onOverlayRender(OverlayRenderEvent event) {
        if (selected(TWO_D)) render(event.client(), event.graphics());
    }

    private boolean selected(String choice) {
        return mode.get().equals(choice);
    }

    private void submit(WorldRenderEvent event) {
        var state = event.state();
        if (Minecraft.getInstance().gui.hud.isHidden() || state.cameraRenderState.isPanoramicMode) return;
        int color = colors.primary();
        for (var bed : scanner.beds()) {
            if (selected(BOX)) {
                CombatLagRenderer.drawBox(bed.bounds(), ARGB.multiplyAlpha(color, opacity.get() / 100f), event.pose(), state,
                        event.collector());
                continue;
            }
            int glowColor = GlowEsp.color(color, bed.bounds().getCenter());
            for (var part : bed.parts()) CombatLagRenderer.outlineBox(part, glowColor, event.pose(), state, event.collector());
        }
    }

    private void render(Minecraft client, GuiGraphicsExtractor graphics) {
        if (client.level == null || client.gui.hud.isHidden()) return;
        var camera = client.gameRenderer.mainCamera();
        var matrix = camera.getViewRotationProjectionMatrix(new Matrix4f());
        try (var renderer = new Renderer2D(graphics)) {
            for (var bed : scanner.beds()) {
                var bounds = EspProjection.project(bed.bounds(), camera.position(), matrix, graphics.guiWidth(), graphics.guiHeight());
                if (bounds != null) TwoDEsp.drawFrame(renderer, bounds.x(), bounds.y(), bounds.width(), bounds.height(),
                        colors.primary(), fill.get(), thickness.get());
            }
        }
    }
}
