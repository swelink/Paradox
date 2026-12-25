package cc.swelink.systems.modules.render;

import cc.swelink.Paradox;
import cc.swelink.renderer.BlurRenderer;
import cc.swelink.renderer.DigitAnimation;
import cc.swelink.renderer.FrameClock;
import cc.swelink.renderer.Glass;
import cc.swelink.renderer.HudPopAnimation;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.SpringAnimation;
import cc.swelink.renderer.SquarePanel;
import cc.swelink.renderer.TextRenderer;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.renderer.UiTokens;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.hud.PlacedHudElement;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.player.scaffold.ScaffoldModule;
import cc.swelink.utils.hud.HudPlacement;
import cc.swelink.utils.world.BlockPlacement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

public final class BlockCounterModule extends Module implements PlacedHudElement {
    private final boolean Bypass = true;

    private static final float SQUARE_HEIGHT = 22;
    private static final float HEIGHT = UiTokens.PANEL_HEADER_HEIGHT;
    private static final float PADDING = UiTokens.PANEL_PADDING;
    private static final float RADIUS = UiTokens.RADIUS_HUD;
    private static final float FONT_SIZE = UiTokens.TEXT_TITLE;
    private static final float ITEM_SIZE = 16;
    private static final float TEXT_GAP = 6;
    private final ModeSetting style = addSetting(SquarePanel.setting());
    private final BooleanSetting shadow = addSetting(new BooleanSetting("Shadow", true));
    private final ModeSetting animation = addSetting(HudPopAnimation.setting());
    private final HudPlacement placement = new HudPlacement(0.5f, 0.65f, false).withCenterSnap();
    private final SpringAnimation visibility = new SpringAnimation();
    private final SpringAnimation widthMotion = new SpringAnimation();
    private final DigitAnimation digits = new DigitAnimation(FONT_SIZE);
    private final FrameClock clock = new FrameClock();
    private ItemStack block = ItemStack.EMPTY;

    public BlockCounterModule() {
        super("BlockCounter", "Shows your blocks while scaffolding", Category.RENDER);
        placement.restore(0.5f, 0.65f, 1, true);
        setEnabled(true);
    }

    @Override
    protected void onDisable() {
        stopDragging();
    }

    @Override
    public void render(Minecraft client, GuiGraphicsExtractor graphics) {
        if (!isEnabled() && visibility.value() == 0 || client.player == null || client.level == null || client.gui.hud.isHidden()) {
            reset();
            return;
        }
        float delta = clock.nextDelta();
        boolean showing = isEnabled() && (Paradox.MODULES.get(ScaffoldModule.class).isEnabled() || HudPlacement.canDrag(client));
        float reveal = Math.clamp(visibility.update(showing ? 1 : 0, HudPopAnimation.speed(animation), 0.85f, delta), 0, 1);
        if (!showing && reveal <= 0.001f) {
            reset();
            return;
        }
        var inventory = client.player.getInventory();
        var item = BlockPlacement.placeableItem(inventory);
        if (showing) block = item == null ? ItemStack.EMPTY : new ItemStack(item);
        int count = block.isEmpty() ? 0 : BlockPlacement.hotbarCount(inventory, block.getItem());
        draw(client, graphics, count, reveal, delta);
    }

    @Override
    public float cornerRadius() {
        return square() ? 0 : RADIUS;
    }

    @Override
    public HudPlacement placement() {
        return placement;
    }

    @Override
    public boolean visibleForDragging() {
        return isEnabled() && visibility.value() > 0.001f;
    }

    private void draw(Minecraft client, GuiGraphicsExtractor graphics, int count, float reveal, float delta) {
        var pose = graphics.pose();
        pose.pushMatrix();
        float scale = placement.renderScale(client);
        pose.scale(scale);
        try {
            drawPanel(client, graphics, count, reveal, delta);
        } finally {
            pose.popMatrix();
        }
    }

    private void drawPanel(Minecraft client, GuiGraphicsExtractor graphics, int count, float reveal, float delta) {
        try (var renderer = new Renderer2D(graphics, TextRenderer.Font.MEDIUM)) {
            float titleHeight = square() ? SquarePanel.TITLE_HEIGHT : 0;
            float bodyHeight = square() ? SQUARE_HEIGHT : HEIGHT;
            float height = titleHeight + bodyHeight;
            float itemInset = (bodyHeight - ITEM_SIZE) / 2;
            float fontSize = square() ? SquarePanel.TEXT_SIZE : FONT_SIZE;
            digits.resize(fontSize);
            digits.update(renderer, Integer.toString(count), delta);
            float textX = itemInset + ITEM_SIZE + TEXT_GAP;
            float targetWidth = textX + digits.width() + (square() ? SquarePanel.INSET : PADDING);
            if (square()) targetWidth = Math.max(targetWidth, SquarePanel.titleWidth(renderer, name()));
            if (widthMotion.value() == 0) widthMotion.reset(targetWidth);
            float width = widthMotion.update(targetWidth, 26, 1, delta);
            placement.updateAnchored(client, width, height, height);
            float x = placement.x();
            float y = placement.y();
            HudPopAnimation.reveal(renderer, animation, reveal, x, y, width, height, placement.touchedEdges());
            drawBackground(renderer, x, y, width, height);
            digits.draw(renderer, x + textX, renderer.text.topInBox(y + titleHeight, bodyHeight, fontSize), (glyphX, glyphY) -> ThemeColors.text());
            drawBlock(client, renderer, x + itemInset, y + titleHeight + itemInset);
        }
    }

    private void drawBackground(Renderer2D renderer, float x, float y, float width, float height) {
        if (square()) {
            SquarePanel.draw(renderer, name(), x, y, width, height, placement.touchedEdges(), shadow.get());
            return;
        }
        if (shadow.get()) BlurRenderer.shadow(renderer, x, y, width, height, RADIUS);
        renderer.blur.frostedGlass(renderer, Glass.HUD, x, y, width, height, RADIUS, ThemeColors.hudPanel());
    }

    private boolean square() {
        return SquarePanel.active(style);
    }

    private void drawBlock(Minecraft client, Renderer2D renderer, float x, float y) {
        if (block.isEmpty()) return;
        renderer.graphics().nextStratum();
        renderer.item(client.player, block, x, y, ITEM_SIZE, 0);
    }

    private void reset() {
        visibility.reset(0);
        widthMotion.reset(0);
        digits.reset();
        block = ItemStack.EMPTY;
        placement.clearSize();
        stopDragging();
        clock.reset();
    }
}
