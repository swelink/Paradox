package cc.swelink.systems.modules.render;

import cc.swelink.renderer.DigitAnimation;
import cc.swelink.renderer.FrameClock;
import cc.swelink.renderer.Glass;
import cc.swelink.renderer.HudPopAnimation;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.TextRenderer;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.renderer.UiTokens;
import cc.swelink.systems.hud.PlacedHudElement;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.hud.HudPlacement;
import cc.swelink.utils.player.LatencyTracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;

public final class PingModule extends Module implements PlacedHudElement {
    private static final float HEIGHT = UiTokens.PANEL_HEADER_HEIGHT;
    private static final float PADDING = UiTokens.PANEL_PADDING;
    private static final float RADIUS = UiTokens.RADIUS_PANEL;
    private static final float FONT_SIZE = UiTokens.TEXT_TITLE;
    private static final long UPDATE_INTERVAL = 250_000_000L;
    private final HudPlacement placement = new HudPlacement(0, 0.05f, false).withCenterSnap();
    private final HudPopAnimation enablePop = new HudPopAnimation();
    private final FrameClock clock = new FrameClock();
    private final LatencyTracker latency = new LatencyTracker();
    private final DigitAnimation digits = new DigitAnimation(FONT_SIZE);
    private String text = "-- ms";
    private long nextUpdate;

    public PingModule() {
        super("Ping", "Shows your ping", Category.RENDER);
    }

    @Override
    protected void onEnable() {
        reset();
        enablePop.reset();
    }

    @Override
    protected void onDisable() {
        reset();
        enablePop.close();
        stopDragging();
    }

    @Override
    public void render(Minecraft client, GuiGraphicsExtractor graphics) {
        if ((!isEnabled() && !enablePop.exiting()) || client.player == null || client.level == null
                || client.gui.hud.isHidden()) {
            placement.clearSize();
            stopDragging();
            clock.reset();
            return;
        }
        if (!HudPlacement.canDrag(client)) stopDragging();
        float delta = clock.nextDelta();
        updateText(client);
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(placement.renderScale(client));
        try (var renderer = new Renderer2D(graphics, TextRenderer.Font.MEDIUM)) {
            drawPanel(client, renderer, delta);
        } finally {
            pose.popMatrix();
        }
    }

    public void onLatencyPong(ClientPacketListener source, long token) {
        latency.onPong(source, token);
    }

    @Override
    public float cornerRadius() {
        return RADIUS;
    }

    @Override
    public HudPlacement placement() {
        return placement;
    }

    private void reset() {
        nextUpdate = 0;
        latency.reset();
        digits.reset();
        clock.reset();
    }

    private void updateText(Minecraft client) {
        latency.update(client, isEnabled());
        long now = System.nanoTime();
        if (now < nextUpdate) return;
        long ping = latency.milliseconds(client);
        text = ping < 0 ? "-- ms" : ping + " ms";
        nextUpdate = now + UPDATE_INTERVAL;
    }

    private void drawPanel(Minecraft client, Renderer2D renderer, float delta) {
        digits.update(renderer, text, delta);
        float width = PADDING * 2 + digits.width();
        placement.updateAnchored(client, width, HEIGHT, HEIGHT);
        float x = placement.x();
        float y = placement.y();
        int edges = placement.touchedEdges();
        enablePop.apply(renderer, x, y, width, HEIGHT, edges);
        renderer.opacity(enablePop.value());
        renderer.blur.frostedGlass(renderer, Glass.HUD, x, y, width, HEIGHT, RADIUS, ThemeColors.hudHeader(), edges);
        digits.draw(renderer, x + PADDING, renderer.text.topInBox(y, HEIGHT, FONT_SIZE), (glyphX, glyphY) -> ThemeColors.text());
    }
}
