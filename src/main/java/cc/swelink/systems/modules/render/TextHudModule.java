package cc.swelink.systems.modules.render;

import cc.swelink.renderer.HudPopAnimation;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.SquarePanel;
import cc.swelink.renderer.TextRenderer;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.renderer.UiTokens;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.StringSetting;
import cc.swelink.systems.hud.PlacedHudElement;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.hud.HudPlacement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class TextHudModule extends Module implements PlacedHudElement {
    private final boolean Bypass = true;

    private static final float FONT_SIZE = UiTokens.TEXT_TITLE;
    private final ModeSetting style = addSetting(SquarePanel.setting());
    private final StringSetting text = addSetting(new StringSetting("Text", "Paradox", 64));
    private final BooleanSetting shadow = addSetting(new BooleanSetting("Shadow", true));
    private final ModeSetting animation = addSetting(HudPopAnimation.setting());
    private final HudPlacement placement = new HudPlacement(0, 0.1f, false).withCenterSnap();
    private final HudPopAnimation enablePop = new HudPopAnimation(animation);

    public TextHudModule() {
        super("TextHud", "Shows your own text", Category.RENDER);
        shadow.visibleWhen(this::square);
    }

    @Override
    public void render(Minecraft client, GuiGraphicsExtractor graphics) {
        if ((!isEnabled() && !enablePop.exiting()) || client.player == null || client.level == null
                || client.gui.hud.isHidden() || text.get().isBlank()) {
            placement.clearSize();
            stopDragging();
            return;
        }
        if (!HudPlacement.canDrag(client)) stopDragging();
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(placement.renderScale(client));
        try (var renderer = new Renderer2D(graphics)) {
            TextRenderer title = renderer.text.withFont(TextRenderer.Font.MEDIUM);
            float fontSize = square() ? SquarePanel.TEXT_SIZE : FONT_SIZE;
            float inset = square() ? SquarePanel.INSET : 0;
            float titleHeight = square() ? SquarePanel.TITLE_HEIGHT : 0;
            float width = title.measure(text.get(), fontSize).width() + inset * 2;
            if (square()) width = Math.max(width, SquarePanel.titleWidth(renderer, name()));
            float height = titleHeight + title.lineHeight(fontSize) + inset * 2;
            placement.updateAnchored(client, width, height, height);
            float x = placement.x();
            float y = placement.y();
            enablePop.apply(renderer, x, y, width, height, placement.touchedEdges());
            if (square()) SquarePanel.draw(renderer, name(), x, y, width, height, placement.touchedEdges(), shadow.get());
            title.draw(text.get(), x + inset, y + titleHeight + inset, fontSize, ThemeColors.text());
        } finally {
            pose.popMatrix();
        }
    }

    @Override
    public HudPlacement placement() {
        return placement;
    }

    private boolean square() {
        return SquarePanel.active(style);
    }

    @Override
    protected void onEnable() {
        enablePop.reset();
    }

    @Override
    protected void onDisable() {
        enablePop.close();
        stopDragging();
    }
}
