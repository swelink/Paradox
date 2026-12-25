package cc.swelink.systems.modules.render;

import cc.swelink.renderer.UiTokens;
import cc.swelink.Paradox;
import cc.swelink.gui.screens.ClickGuiStyle;
import cc.swelink.gui.screens.MenuText;
import cc.swelink.renderer.FrameClock;
import cc.swelink.renderer.Glass;
import cc.swelink.renderer.HudPopAnimation;
import cc.swelink.renderer.AccentWave;
import cc.swelink.renderer.BlurRenderer;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.SpringAnimation;
import cc.swelink.renderer.SquarePanel;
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
import net.minecraft.world.entity.player.Inventory;


public final class InventoryHudModule extends Module implements PlacedHudElement {
    private final boolean Bypass = true;

    private static final int COLUMNS = 9;
    private static final int ROWS = 3;
    private static final float ITEM_SIZE = 16;
    private static final float ICON_SIZE = UiTokens.PANEL_HEADER_ICON;
    private static final float ICON_GAP = UiTokens.PANEL_ICON_GAP;
    private static final Layout DEFAULT_LAYOUT = new Layout(20, 2, UiTokens.PANEL_PADDING, UiTokens.PANEL_HEADER_HEIGHT,
            UiTokens.RADIUS_HUD, UiTokens.RADIUS_CONTROL);
    private static final Layout SQUARE_LAYOUT = new Layout(18, 1, SquarePanel.INSET, SquarePanel.TITLE_HEIGHT, 0, 0);
    private final ModeSetting style = addSetting(SquarePanel.setting());
    private final BooleanSetting shadow = addSetting(new BooleanSetting("Shadow", true));
    private final ModeSetting animation = addSetting(HudPopAnimation.setting());
    private final HudPlacement placement = new HudPlacement(1, 0.2f, false).withCenterSnap();
    private final SpringAnimation visibility = new SpringAnimation();
    private final FrameClock clock = new FrameClock();

    public InventoryHudModule() {
        super("InventoryHud", "Shows your inventory", Category.RENDER);
    }

    @Override
    public void render(Minecraft client, GuiGraphicsExtractor graphics) {
        if ((!isEnabled() && visibility.value() == 0) || client.player == null || client.level == null || client.gui.hud.isHidden()) {
            hide();
            return;
        }
        if (!HudPlacement.canDrag(client) || !isEnabled()) stopDragging();
        float delta = clock.nextDelta();
        float reveal = Math.clamp(visibility.update(isEnabled() ? 1 : 0, HudPopAnimation.speed(animation), 0.85f, delta), 0, 1);
        if (!isEnabled() && reveal <= 0.001f) {
            hide();
            return;
        }
        var layout = layout();
        float width = layout.width();
        float height = layout.height();
        var inventory = client.player.getInventory();
        var pose = graphics.pose();
        pose.pushMatrix();
        float scale = placement.renderScale(client);
        pose.scale(scale);
        try {
            placement.updateAnchored(client, width, height, layout.headerHeight());
            float x = placement.x();
            float y = placement.y();
            try (var renderer = new Renderer2D(graphics)) {
                int edges = placement.touchedEdges();
                HudPopAnimation.reveal(renderer, animation, reveal, x, y, width, height, edges);
                drawBackground(renderer, x, y, width, height, edges);
                for (int i = 0; i < COLUMNS * ROWS; i++) {
                    renderer.sdf.roundedRect(layout.slotX(x, i), layout.slotY(y, i), layout.slot(), layout.slot(),
                            layout.slotRadius(), ClickGuiStyle.bodyFill());
                }
                drawItems(client, renderer, inventory, layout, x, y);
            }
        } finally {
            pose.popMatrix();
        }
    }

    private static void drawItems(Minecraft client, Renderer2D renderer, Inventory inventory, Layout layout, float x, float y) {
        var graphics = renderer.graphics();
        graphics.nextStratum();
        for (int i = 0; i < COLUMNS * ROWS; i++) {
            var stack = inventory.getItem(COLUMNS + i);
            if (stack.isEmpty()) continue;
            float inset = (layout.slot() - ITEM_SIZE) / 2;
            renderer.item(client.player, stack, layout.slotX(x, i) + inset, layout.slotY(y, i) + inset,
                    ITEM_SIZE, i, () -> {
                        MenuText.enable(graphics);
                        graphics.itemDecorations(client.font, stack, 0, 0);
                        MenuText.end();
                    });
        }
    }

    private void drawBackground(Renderer2D renderer, float x, float y, float width, float height, int edges) {
        if (square()) {
            SquarePanel.draw(renderer, name(), x, y, width, height, edges, shadow.get());
            return;
        }
        var layout = layout();
        if (shadow.get()) BlurRenderer.shadow(renderer, x, y, width, height, layout.radius());
        renderer.blur.frostedGlassWithHeader(renderer, Glass.HUD, x, y, width, height, layout.radius(),
                ThemeColors.hudPanel(), layout.headerHeight(), ClickGuiStyle.bodyFill(), edges);
        renderer.textures.icon(Paradox.id("icons/hud/inventory.png"), x + layout.padding(),
                y + (layout.headerHeight() - ICON_SIZE) / 2, ICON_SIZE, AccentWave.text());
        var title = renderer.text.withFont(TextRenderer.Font.MEDIUM);
        title.draw("Inventory", x + layout.padding() + ICON_SIZE + ICON_GAP,
                title.topInBox(y, layout.headerHeight(), UiTokens.TEXT_TITLE), UiTokens.TEXT_TITLE, ThemeColors.text());
    }

    private boolean square() {
        return SquarePanel.active(style);
    }

    private Layout layout() {
        return square() ? SQUARE_LAYOUT : DEFAULT_LAYOUT;
    }

    private void hide() {
        visibility.reset(0);
        placement.clearSize();
        stopDragging();
        clock.reset();
    }

    @Override
    public float cornerRadius() {
        return layout().radius();
    }

    @Override
    public HudPlacement placement() {
        return placement;
    }

    @Override
    public boolean visibleForDragging() {
        return isEnabled() && visibility.value() > 0.001f;
    }

    @Override
    protected void onDisable() {
        stopDragging();
    }

    private record Layout(float slot, float gap, float padding, float headerHeight, float radius, float slotRadius) {
        private float width() {
            return COLUMNS * slot + (COLUMNS - 1) * gap + padding * 2;
        }

        private float height() {
            return headerHeight + ROWS * slot + (ROWS - 1) * gap + padding * 2;
        }

        private float slotX(float x, int index) {
            return x + padding + index % COLUMNS * (slot + gap);
        }

        private float slotY(float y, int index) {
            return y + headerHeight + padding + index / COLUMNS * (slot + gap);
        }
    }
}
