package cc.swelink.systems.modules.render;

import cc.swelink.Paradox;
import cc.swelink.renderer.AccentSettings;
import cc.swelink.renderer.DigitAnimation;
import cc.swelink.renderer.FrameClock;
import cc.swelink.renderer.HudPopAnimation;
import cc.swelink.renderer.HudSegments;
import cc.swelink.renderer.ParadoxLogo;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.SquarePanel;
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
    private static final float LOGO_HEIGHT = 12;
    private static final float SQUARE_LOGO_HEIGHT = 9;
    private static final long FPS_INTERVAL = 250_000_000L;
    private final ModeSetting style = addSetting(SquarePanel.setting());
    private final BooleanSetting fps = addSetting(new BooleanSetting("FPS", true));
    private final BooleanSetting ping = addSetting(new BooleanSetting("Ping", true));
    private final AccentSettings colors = new AccentSettings(this::addSetting);
    private final BooleanSetting shadow = addSetting(new BooleanSetting("Shadow", true));
    private final ModeSetting animation = addSetting(HudPopAnimation.setting());
    private final HudPlacement placement = new HudPlacement(0, 0, false).withCenterSnap();
    private final HudPopAnimation enablePop = new HudPopAnimation(animation);
    private final FrameClock clock = new FrameClock();
    private final DigitAnimation fpsDigits = new DigitAnimation(HudSegments.DEFAULT.fontSize());
    private final DigitAnimation pingDigits = new DigitAnimation(HudSegments.DEFAULT.fontSize());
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
        return segments().radius();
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

    private boolean square() {
        return SquarePanel.active(style);
    }

    private HudSegments segments() {
        return square() ? HudSegments.SQUARE : HudSegments.DEFAULT;
    }

    private float logoHeight() {
        return square() ? SQUARE_LOGO_HEIGHT : LOGO_HEIGHT;
    }

    private void drawPanel(Minecraft client, Renderer2D renderer, float delta) {
        String name = client.player.getGameProfile().name();
        var segments = segments();
        fpsDigits.resize(segments.fontSize());
        pingDigits.resize(segments.fontSize());
        fpsDigits.update(renderer, fpsText, delta);
        pingDigits.update(renderer, latency.label(client), delta);
        float width = segments.textWidth(ParadoxLogo.width(logoHeight()))
                - segments.overlap() + segments.width(renderer.text.measure(name, segments.fontSize()).width());
        if (fps.get()) width += segments.width(fpsDigits.width()) - segments.overlap();
        if (ping.get()) width += segments.textWidth(pingDigits.width()) - segments.overlap();
        if (square()) width = Math.max(width, SquarePanel.titleWidth(renderer, name()));
        placement.updateAnchored(client, width, segments.height(), segments.height());
        float x = placement.x();
        float y = placement.y();
        enablePop.apply(renderer, x, y, width, segments.height(), placement.touchedEdges());
        segments.background(renderer, name(), x, y, width, placement.touchedEdges(), shadow.get());
        float cursor = drawLogo(renderer, x, y);
        if (fps.get()) cursor = drawFps(renderer, cursor - segments.overlap(), y);
        if (ping.get()) cursor = drawPing(renderer, cursor - segments.overlap(), y);
        drawName(renderer, name, cursor - segments.overlap(), y);
    }

    private float drawLogo(Renderer2D renderer, float x, float y) {
        var segments = segments();
        float logoWidth = ParadoxLogo.width(logoHeight());
        ParadoxLogo.draw(renderer, segments.textX(x), segments.centerY(y, logoHeight()), logoHeight(), colors.primary());
        return x + segments.textWidth(logoWidth);
    }

    private float drawFps(Renderer2D renderer, float x, float y) {
        var segments = segments();
        renderer.textures.icon(FPS_ICON, segments.iconX(x), segments.iconY(y), segments.iconSize(), colors.primary());
        fpsDigits.draw(renderer, segments.contentX(x), segments.contentY(renderer, y), (glyphX, glyphY) -> ThemeColors.text());
        return x + segments.width(fpsDigits.width());
    }

    private float drawPing(Renderer2D renderer, float x, float y) {
        var segments = segments();
        pingDigits.draw(renderer, segments.textX(x), segments.contentY(renderer, y), (glyphX, glyphY) -> ThemeColors.text());
        return x + segments.textWidth(pingDigits.width());
    }

    private void drawName(Renderer2D renderer, String name, float x, float y) {
        var segments = segments();
        renderer.textures.icon(USER_ICON, segments.iconX(x), segments.iconY(y), segments.iconSize(), colors.primary());
        renderer.text.draw(name, segments.contentX(x), segments.contentY(renderer, y), segments.fontSize(), ThemeColors.text());
    }
}
