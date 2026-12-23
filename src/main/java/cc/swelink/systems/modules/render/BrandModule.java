package cc.swelink.systems.modules.render;

import cc.swelink.Paradox;
import cc.swelink.renderer.AccentSettings;
import cc.swelink.renderer.DigitAnimation;
import cc.swelink.renderer.FrameClock;
import cc.swelink.renderer.HudPopAnimation;
import cc.swelink.renderer.HudSegments;
import cc.swelink.renderer.ParadoxLogo;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.TextRenderer;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.hud.PlacedHudElement;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.hud.HudPlacement;
import cc.swelink.utils.player.LatencyTracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.Identifier;

public final class BrandModule extends Module implements PlacedHudElement {
    private final boolean Bypass = true;

    private static final Identifier USER_ICON = Paradox.id("icons/clickgui/player.png");
    private static final Identifier FPS_ICON = Paradox.id("icons/hud/chart.png");
    private static final float HEIGHT = HudSegments.HEIGHT;
    private static final float FONT_SIZE = HudSegments.FONT_SIZE;
    private static final float LOGO_HEIGHT = 12;
    private static final long FPS_INTERVAL = 250_000_000L;
    private final BooleanSetting fps = addSetting(new BooleanSetting("FPS", true));
    private final BooleanSetting ping = addSetting(new BooleanSetting("Ping", true));
    private final AccentSettings colors = new AccentSettings(this::addSetting);
    private final BooleanSetting shadow = addSetting(new BooleanSetting("Shadow", true));
    private final ModeSetting animation = addSetting(HudPopAnimation.setting());
    private final HudPlacement placement = new HudPlacement(0, 0, false).withCenterSnap();
    private final HudPopAnimation enablePop = new HudPopAnimation(animation);
    private final FrameClock clock = new FrameClock();
    private final DigitAnimation fpsDigits = new DigitAnimation(FONT_SIZE);
    private final DigitAnimation pingDigits = new DigitAnimation(FONT_SIZE);
    private final LatencyTracker latency = new LatencyTracker();
    private String fpsText = "0";
    private long nextFpsUpdate;

    public BrandModule() {
        super("Watermark", "Shows the Paradox logo, your name, FPS and ping", Category.RENDER);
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

    public void onLatencyPong(ClientPacketListener source, long token) {
        latency.onPong(source, token);
    }

    @Override
    public void tick(Minecraft client) {
        if (client.player == null || client.level == null) return;
        latency.update(client, ping.get());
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
        updateFps(client);
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(placement.renderScale(client));
        try (var renderer = new Renderer2D(graphics, TextRenderer.Font.MEDIUM)) {
            drawPanel(client, renderer, delta);
        } finally {
            pose.popMatrix();
        }
    }

    @Override
    public float cornerRadius() {
        return HudSegments.RADIUS;
    }

    @Override
    public HudPlacement placement() {
        return placement;
    }

    private void reset() {
        nextFpsUpdate = 0;
        fpsDigits.reset();
        pingDigits.reset();
        latency.reset();
        clock.reset();
    }

    private void updateFps(Minecraft client) {
        long now = System.nanoTime();
        if (now < nextFpsUpdate) return;
        fpsText = Integer.toString(Math.max(0, client.getFps()));
        nextFpsUpdate = now + FPS_INTERVAL;
    }

    private void drawPanel(Minecraft client, Renderer2D renderer, float delta) {
        String name = client.player.getGameProfile().name();
        fpsDigits.update(renderer, fpsText, delta);
        pingDigits.update(renderer, latency.label(client), delta);
        float width = HudSegments.textWidth(ParadoxLogo.width(LOGO_HEIGHT))
                - HudSegments.OVERLAP + HudSegments.width(renderer.text.measure(name, FONT_SIZE).width());
        if (fps.get()) width += HudSegments.width(fpsDigits.width()) - HudSegments.OVERLAP;
        if (ping.get()) width += HudSegments.textWidth(pingDigits.width()) - HudSegments.OVERLAP;
        placement.updateAnchored(client, width, HEIGHT, HEIGHT);
        float x = placement.x();
        float y = placement.y();
        enablePop.apply(renderer, x, y, width, HEIGHT, placement.touchedEdges());
        HudSegments.background(renderer, x, y, width, placement.touchedEdges(), shadow.get());
        float cursor = drawLogo(renderer, x, y);
        if (fps.get()) cursor = drawFps(renderer, cursor - HudSegments.OVERLAP, y);
        if (ping.get()) cursor = drawPing(renderer, cursor - HudSegments.OVERLAP, y);
        drawName(renderer, name, cursor - HudSegments.OVERLAP, y);
    }

    private float drawLogo(Renderer2D renderer, float x, float y) {
        float logoWidth = ParadoxLogo.width(LOGO_HEIGHT);
        ParadoxLogo.draw(renderer, HudSegments.textX(x), y + (HEIGHT - LOGO_HEIGHT) / 2, LOGO_HEIGHT, colors.primary());
        return x + HudSegments.textWidth(logoWidth);
    }

    private float drawFps(Renderer2D renderer, float x, float y) {
        renderer.textures.icon(FPS_ICON, HudSegments.iconX(x), HudSegments.iconY(y), HudSegments.iconSize(), colors.primary());
        fpsDigits.draw(renderer, HudSegments.contentX(x), HudSegments.contentY(renderer, y), (glyphX, glyphY) -> ThemeColors.text());
        return x + HudSegments.width(fpsDigits.width());
    }

    private float drawPing(Renderer2D renderer, float x, float y) {
        pingDigits.draw(renderer, HudSegments.textX(x), HudSegments.contentY(renderer, y), (glyphX, glyphY) -> ThemeColors.text());
        return x + HudSegments.textWidth(pingDigits.width());
    }

    private void drawName(Renderer2D renderer, String name, float x, float y) {
        renderer.textures.icon(USER_ICON, HudSegments.iconX(x), HudSegments.iconY(y), HudSegments.iconSize(), colors.primary());
        renderer.text.draw(name, HudSegments.contentX(x), HudSegments.contentY(renderer, y), FONT_SIZE, ThemeColors.text());
    }
}
