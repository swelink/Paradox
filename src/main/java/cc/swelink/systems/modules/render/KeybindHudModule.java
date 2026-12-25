package cc.swelink.systems.modules.render;

import cc.swelink.Paradox;
import cc.swelink.gui.screens.ClickGuiStyle;
import cc.swelink.renderer.UiTokens;
import cc.swelink.renderer.AccentWave;
import cc.swelink.renderer.BlurRenderer;
import cc.swelink.renderer.Glass;
import cc.swelink.renderer.FrameClock;
import cc.swelink.renderer.HudPopAnimation;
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
import cc.swelink.systems.modules.client.ClickGuiModule;
import cc.swelink.utils.hud.HudPlacement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;

public final class KeybindHudModule extends Module implements PlacedHudElement {
    private final boolean Bypass = true;

    private static final float MAX_WIDTH = 280;
    private static final float MAX_BIND_WIDTH = 90;
    private static final float ICON_SIZE = UiTokens.PANEL_HEADER_ICON;
    private static final float ICON_GAP = UiTokens.PANEL_ICON_GAP;
    private static final float TITLE_SIZE = UiTokens.TEXT_TITLE;
    private static final Layout DEFAULT_LAYOUT = new Layout(150, UiTokens.PANEL_PADDING, UiTokens.PANEL_HEADER_HEIGHT,
            UiTokens.PANEL_ROW_HEIGHT, 14, UiTokens.TEXT_BODY, UiTokens.RADIUS_HUD);
    private static final Layout SQUARE_LAYOUT = new Layout(100, SquarePanel.INSET, SquarePanel.TITLE_HEIGHT,
            12, 8, SquarePanel.TEXT_SIZE, 0);
    private final ModeSetting style = addSetting(SquarePanel.setting());
    private final BooleanSetting shadow = addSetting(new BooleanSetting("Shadow", true));
    private final ModeSetting animation = addSetting(HudPopAnimation.setting());
    private final HudPlacement placement = new HudPlacement(1, 0.6f, false).withCenterSnap();
    private final SpringAnimation visibility = new SpringAnimation();
    private final SpringAnimation widthMotion = new SpringAnimation();
    private final FrameClock clock = new FrameClock();
    private final Map<Module, BindAnimation> animations = new HashMap<>();

    public KeybindHudModule() {
        super("KeybindHud", "Lists your keybinds", Category.RENDER);
    }

    @Override
    public void render(Minecraft client, GuiGraphicsExtractor graphics) {
        if ((!isEnabled() && visibility.value() == 0) || client.player == null || client.level == null || client.gui.hud.isHidden()) {
            visibility.reset(0);
            animations.clear();
            widthMotion.reset(0);
            placement.clearSize();
            stopDragging();
            clock.reset();
            return;
        }
        var layout = layout();
        boolean chat = HudPlacement.canDrag(client);
        if (!chat || !isEnabled()) stopDragging();
        float delta = clock.nextDelta();
        boolean opening = visibility.value() == 0;
        var bound = new HashSet<Module>();
        for (var module : Paradox.MODULES.modules()) {
            if (!isEnabled() || module instanceof ClickGuiModule || module.bind().get() == -1) continue;
            bound.add(module);
            var animation = animations.computeIfAbsent(module, ignored -> new BindAnimation(opening, module.isEnabled(), layout.fontSize()));
            animation.bind = module.bind().displayValue().toUpperCase(Locale.ROOT);
        }
        boolean showing = isEnabled() && (chat || !bound.isEmpty());
        for (var entry : animations.entrySet()) {
            if (!showing) continue;
            var animation = entry.getValue();
            animation.size.update(bound.contains(entry.getKey()) ? 1 : 0, 26, 1, delta);
            animation.enabled.update(entry.getKey().isEnabled() ? 1 : 0, 26, 1, delta);
        }
        animations.entrySet().removeIf(entry -> !bound.contains(entry.getKey()) && entry.getValue().size.value() == 0);
        float reveal = Math.clamp(visibility.update(showing ? 1 : 0, HudPopAnimation.speed(animation), 0.85f, delta), 0, 1);
        if (!showing && reveal <= 0.001f) {
            visibility.reset(0);
            animations.clear();
            widthMotion.reset(0);
            placement.clearSize();
            stopDragging();
            clock.reset();
            return;
        }
        var rows = new ArrayList<>(animations.entrySet());
        rows.sort(Comparator.comparing(entry -> entry.getKey().name(), String.CASE_INSENSITIVE_ORDER));
        float visibleRows = 0;
        for (var row : rows) visibleRows += row.getValue().size.value();
        float listPadding = layout.listPadding() * Math.min(1, visibleRows);
        float height = layout.headerHeight() + visibleRows * layout.rowHeight() + listPadding * 2;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(placement.renderScale(client));
        try (var renderer = new Renderer2D(graphics)) {
            float targetWidth = headerWidth(renderer);
            for (var row : rows) {
                var animation = row.getValue();
                if (showing && !bound.contains(row.getKey())) continue;
                float bindWidth = Math.min(MAX_BIND_WIDTH, renderer.text.measure(animation.bind, layout.fontSize()).width());
                targetWidth = Math.max(targetWidth, layout.padding() * 2 + renderer.text.measure(row.getKey().name(), layout.fontSize()).width()
                        + layout.bindGap() + bindWidth);
            }
            targetWidth = Math.clamp(targetWidth, layout.minWidth(), MAX_WIDTH);
            if (widthMotion.value() == 0) widthMotion.reset(targetWidth);
            float width = widthMotion.update(targetWidth, 26, 1, delta);
            placement.updateAnchored(client, width, height, layout.headerHeight());
            float x = placement.x();
            float y = placement.y();
            int edges = placement.touchedEdges();
            HudPopAnimation.reveal(renderer, animation, reveal, x, y, width, height, edges);
            drawBackground(renderer, x, y, width, height, edges);
            try (var panelClip = renderer.clips.push(x, y, width, height)) {
                float rowY = y + layout.headerHeight() + listPadding;
                for (var entry : rows) {
                    var module = entry.getKey();
                    var animation = entry.getValue();
                    float rowHeight = layout.rowHeight() * animation.size.value();
                    try (var clip = renderer.clips.push(x, rowY, width, rowHeight)) {
                        float bindSize = layout.fontSize() * Math.min(1,
                                MAX_BIND_WIDTH / Math.max(1, renderer.text.measure(animation.bind, layout.fontSize()).width()));
                        float bindWidth = renderer.text.measure(animation.bind, bindSize).width();
                        float nameWidth = width - layout.padding() * 2 - layout.bindGap() - bindWidth;
                        float targetSize = layout.fontSize() * Math.min(1,
                                nameWidth / Math.max(1, renderer.text.measure(module.name(), layout.fontSize()).width()));
                        float nameSize = bound.contains(module) ? animation.textSize.update(targetSize, 26, 1, delta)
                                : animation.textSize.value();
                        float nameX = x + layout.padding();
                        try (var nameClip = renderer.clips.push(nameX, rowY, nameWidth, rowHeight)) {
                            renderer.text.centeredColoredInBox(module.name(), nameX, rowY,
                                    renderer.text.measure(module.name(), nameSize).width(), layout.rowHeight(), nameSize,
                                    AccentWave.text(ThemeColors.text(), animation.enabled.value()));
                        }
                        renderer.text.centeredInBox(animation.bind, x + width - layout.padding() - bindWidth,
                                rowY, bindWidth, layout.rowHeight(), bindSize, 0xFFB8B7BE);
                    }
                    rowY += rowHeight;
                }
            }
        } finally {
            pose.popMatrix();
        }
    }

    private float headerWidth(Renderer2D renderer) {
        if (square()) return SquarePanel.titleWidth(renderer, name());
        return UiTokens.PANEL_PADDING * 2 + ICON_SIZE + ICON_GAP
                + renderer.text.withFont(TextRenderer.Font.MEDIUM).measure("Keybinds", TITLE_SIZE).width();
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
        var title = renderer.text.withFont(TextRenderer.Font.MEDIUM);
        title.draw("Keybinds", x + layout.padding() + ICON_SIZE + ICON_GAP,
                title.topInBox(y, layout.headerHeight(), TITLE_SIZE), TITLE_SIZE, ThemeColors.text());
        renderer.textures.icon(Paradox.id("icons/hud/keybind.png"), x + layout.padding(),
                y + (layout.headerHeight() - ICON_SIZE) / 2, ICON_SIZE, AccentWave.text());
    }

    private boolean square() {
        return SquarePanel.active(style);
    }

    private Layout layout() {
        return square() ? SQUARE_LAYOUT : DEFAULT_LAYOUT;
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

    private record Layout(float minWidth, float padding, float headerHeight, float rowHeight, float bindGap,
                          float fontSize, float radius) {
        private float listPadding() {
            return padding - (rowHeight - fontSize * 0.727f) / 2;
        }
    }

    private static final class BindAnimation {
        private final SpringAnimation size = new SpringAnimation();
        private final SpringAnimation enabled = new SpringAnimation();
        private final SpringAnimation textSize = new SpringAnimation();
        private String bind = "";

        private BindAnimation(boolean expanded, boolean active, float fontSize) {
            textSize.reset(fontSize);
            if (expanded) size.reset(1);
            enabled.reset(active ? 1 : 0);
        }
    }
}
