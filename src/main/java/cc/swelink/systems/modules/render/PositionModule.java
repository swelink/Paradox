package cc.swelink.systems.modules.render;

import cc.swelink.Paradox;
import cc.swelink.renderer.AccentSettings;
import cc.swelink.renderer.DigitAnimation;
import cc.swelink.renderer.FrameClock;
import cc.swelink.renderer.HudPopAnimation;
import cc.swelink.renderer.HudSegments;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.TextRenderer;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.hud.PlacedHudElement;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.hud.HudPlacement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

public final class PositionModule extends Module implements PlacedHudElement {
    private final boolean Bypass = true;

    private static final Identifier ICON = Paradox.id("icons/hud/position.png");
    private static final float HEIGHT = HudSegments.HEIGHT;
    private static final float NEEDLE_ANGLE = (float) Math.toRadians(45);
    private final AccentSettings colors = new AccentSettings(this::addSetting);
    private final BooleanSetting shadow = addSetting(new BooleanSetting("Shadow", true));
    private final ModeSetting animation = addSetting(HudPopAnimation.setting());
    private final HudPlacement placement = new HudPlacement(0, 1, false).withCenterSnap();
    private final HudPopAnimation enablePop = new HudPopAnimation(animation);
    private final FrameClock clock = new FrameClock();
    private final DigitAnimation digits = new DigitAnimation(HudSegments.FONT_SIZE);

    public PositionModule() {
        super("Position", "Shows your coordinates", Category.RENDER);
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
        digits.reset();
        clock.reset();
    }

    private void drawPanel(Minecraft client, Renderer2D renderer, float delta) {
        var player = client.player;
        digits.update(renderer, player.getBlockX() + " " + player.getBlockY() + " " + player.getBlockZ(), delta);
        float width = HudSegments.width(digits.width());
        placement.updateAnchored(client, width, HEIGHT, HEIGHT);
        float x = placement.x();
        float y = placement.y();
        enablePop.apply(renderer, x, y, width, HEIGHT, placement.touchedEdges());
        HudSegments.background(renderer, x, y, width, placement.touchedEdges(), shadow.get());
        drawCompass(client, renderer, HudSegments.iconX(x), HudSegments.iconY(y));
        digits.draw(renderer, HudSegments.contentX(x), HudSegments.contentY(renderer, y), (glyphX, glyphY) -> ThemeColors.text());
    }

    private void drawCompass(Minecraft client, Renderer2D renderer, float x, float y) {
        float size = HudSegments.iconSize();
        float north = (float) (Math.PI - Math.toRadians(client.gameRenderer.mainCamera().yRot()));
        var pose = renderer.graphics().pose();
        pose.pushMatrix();
        try {
            pose.translate(x + size / 2, y + size / 2);
            pose.rotate(north - NEEDLE_ANGLE);
            renderer.textures.icon(ICON, -size / 2, -size / 2, size, colors.primary());
        } finally {
            pose.popMatrix();
        }
    }
}
