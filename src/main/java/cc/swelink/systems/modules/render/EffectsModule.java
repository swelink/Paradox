package cc.swelink.systems.modules.render;

import cc.swelink.Paradox;
import cc.swelink.gui.screens.ClickGuiStyle;
import cc.swelink.renderer.UiTokens;
import cc.swelink.renderer.DigitAnimation;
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
import cc.swelink.renderer.PixelSnap;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.hud.PlacedHudElement;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.hud.HudPlacement;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

public final class EffectsModule extends Module implements PlacedHudElement {
    private final boolean Bypass = true;

    private static final float MAX_WIDTH = 300;
    private static final float HEADER_ICON = UiTokens.PANEL_HEADER_ICON;
    private static final float TITLE_SIZE = UiTokens.TEXT_TITLE;
    private static final Layout DEFAULT_LAYOUT = new Layout(150, UiTokens.PANEL_PADDING, UiTokens.PANEL_HEADER_HEIGHT,
            UiTokens.PANEL_ROW_HEIGHT, UiTokens.PANEL_ICON, UiTokens.PANEL_ICON_GAP, 12, UiTokens.TEXT_BODY,
            UiTokens.RADIUS_HUD);
    private static final Layout SQUARE_LAYOUT = new Layout(100, SquarePanel.INSET, SquarePanel.TITLE_HEIGHT,
            15, 12, 4, 8, SquarePanel.TEXT_SIZE, 0);
    private static final int MUTED_TEXT = 0xFFB8B7BE;
    private final ModeSetting style = addSetting(SquarePanel.setting());
    private final BooleanSetting shadow = addSetting(new BooleanSetting("Shadow", true));
    private final ModeSetting animation = addSetting(HudPopAnimation.setting());
    private final HudPlacement placement = new HudPlacement(1, 0.35f, false).withCenterSnap();
    private final SpringAnimation visibility = new SpringAnimation();
    private final SpringAnimation widthMotion = new SpringAnimation();
    private final FrameClock clock = new FrameClock();
    private final Map<String, EffectAnimation> effectAnimations = new HashMap<>();

    public EffectsModule() {
        super("EffectsHud", "Shows your potion effects", Category.RENDER);
    }

    @Override
    public void render(Minecraft client, GuiGraphicsExtractor graphics) {
        if (!isEnabled() && visibility.value() == 0) {
            placement.clearSize();
            stopDragging();
            clock.reset();
            return;
        }
        if (client.player == null || client.level == null || client.gui.hud.isHidden()) {
            placement.clearSize();
            stopDragging();
            effectAnimations.clear();
            visibility.reset(0);
            widthMotion.reset(0);
            clock.reset();
            return;
        }
        var layout = layout();
        boolean chat = HudPlacement.canDrag(client);
        if (!chat || !isEnabled()) stopDragging();
        float delta = clock.nextDelta();

        boolean opening = visibility.value() == 0;
        var active = new HashSet<String>();
        float tickRate = client.level.tickRateManager().tickrate();
        for (var effect : client.player.getActiveEffects()) {
            if (!isEnabled()) break;
            String id = effect.getEffect().getRegisteredName();
            active.add(id);
            var animation = effectAnimations.computeIfAbsent(id, ignored -> new EffectAnimation(opening, layout.fontSize()));
            animation.row = new EffectRow(effect, effectName(effect),
                    MobEffectUtil.formatDuration(effect, 1, tickRate).getString());
        }
        boolean showing = isEnabled() && (chat || !active.isEmpty());
        for (var entry : effectAnimations.entrySet()) {
            if (!showing) continue;
            var animation = entry.getValue();
            animation.update(active.contains(entry.getKey()), delta);
        }
        effectAnimations.entrySet().removeIf(entry -> !active.contains(entry.getKey())
                && entry.getValue().space() == 0);
        float reveal = Math.clamp(visibility.update(showing ? 1 : 0, HudPopAnimation.speed(animation), 0.85f, delta), 0, 1);
        if (!showing && reveal <= 0.001f) {
            visibility.reset(0);
            widthMotion.reset(0);
            effectAnimations.clear();
            placement.clearSize();
            stopDragging();
            clock.reset();
            return;
        }
        var rows = new ArrayList<>(effectAnimations.values());
        rows.sort(Comparator.comparing((EffectAnimation animation) -> animation.row.name())
                .thenComparing(animation -> animation.row.effect().getEffect().getRegisteredName()));

        var pose = graphics.pose();
        pose.pushMatrix();
        float scale = placement.renderScale(client);
        pose.scale(scale);
        try (var renderer = new Renderer2D(graphics)) {
            float digitWidth = 0;
            for (int digit = 0; digit <= 9; digit++) {
                digitWidth = Math.max(digitWidth, renderer.text.measure(Integer.toString(digit), layout.fontSize()).width());
            }
            float timerColumnWidth = digitWidth * 6 + renderer.text.measure(":", layout.fontSize()).width() * 2;
            float targetWidth = headerWidth(renderer);
            for (var animation : rows) {
                if (showing && !animation.active) continue;
                targetWidth = Math.max(targetWidth, layout.padding() * 2 + layout.iconSize() + layout.iconGap()
                        + renderer.text.measure(animation.row.name(), layout.fontSize()).width() + layout.timerGap() + timerColumnWidth);
            }
            targetWidth = Math.clamp(targetWidth, layout.minWidth(), MAX_WIDTH);
            if (widthMotion.value() == 0) widthMotion.reset(targetWidth);
            float width = widthMotion.update(targetWidth, 26, 1, delta);
            float visibleRows = 0;
            for (var animation : rows) {
                visibleRows += animation.space();
            }
            float listPadding = layout.listPadding() * Math.min(1, visibleRows);
            float height = layout.headerHeight() + visibleRows * layout.rowHeight() + listPadding * 2;
            placement.updateAnchored(client, width, height, layout.headerHeight());
            float x = placement.x();
            float y = placement.y();
            int edges = placement.touchedEdges();
            HudPopAnimation.reveal(renderer, animation, reveal, x, y, width, height, edges);
            drawBackground(renderer, x, y, width, height, edges);
            try (var panelClip = renderer.clips.push(x, y, width, height)) {
                float rowY = y + layout.headerHeight() + listPadding;
                for (var animation : rows) {
                    var row = animation.row;
                    float rowHeight = layout.rowHeight() * animation.space();
                    try (var rowClip = renderer.clips.push(x, rowY, width, rowHeight)) {
                        float iconX = x + layout.padding();
                        float iconY = rowY + (layout.rowHeight() - layout.iconSize()) / 2;
                        if (reveal >= 0.999f && animation.space() >= 0.999f) {
                            PixelSnap.push(graphics, iconX, iconY, layout.iconSize());
                        } else {
                            pose.pushMatrix();
                            pose.translate(iconX + layout.iconSize() / 2, iconY + layout.iconSize() / 2);
                            pose.scale(PixelSnap.ratio(scale, layout.iconSize()));
                            pose.translate(-layout.iconSize() / 2, -layout.iconSize() / 2);
                        }
                        try {
                            graphics.blitSprite(GuiPipeline.TEXTURED, Hud.getMobEffectSprite(row.effect().getEffect()),
                                    0, 0, (int) layout.iconSize(), (int) layout.iconSize(), Math.round(renderer.opacity() * 255) << 24 | 0xFFFFFF);
                        } finally {
                            pose.popMatrix();
                        }
                        float nameWidth = width - layout.padding() * 2 - layout.iconSize() - layout.iconGap() - layout.timerGap() - timerColumnWidth;
                        float targetNameSize = layout.fontSize() * Math.min(1, Math.max(1, nameWidth)
                                / Math.max(1, renderer.text.measure(row.name(), layout.fontSize()).width()));
                        float nameSize = animation.active ? animation.textSize.update(targetNameSize, 26, 1, delta)
                                : animation.textSize.value();
                        float nameTextWidth = renderer.text.measure(row.name(), nameSize).width();
                        float nameX = x + layout.padding() + layout.iconSize() + layout.iconGap();
                        try (var nameClip = renderer.clips.push(nameX, rowY, Math.max(1, nameWidth), rowHeight)) {
                            renderer.text.centeredInBox(row.name(), nameX,
                                    rowY, nameTextWidth, layout.rowHeight(), nameSize, ThemeColors.text());
                        }
                        float timerRight = x + width - layout.padding();
                        try (var timerClip = renderer.clips.push(timerRight - timerColumnWidth, rowY, timerColumnWidth, rowHeight)) {
                            animation.timer.resize(layout.fontSize());
                            animation.timer.update(renderer, row.timer(), delta);
                            animation.timer.drawRight(renderer, timerRight,
                                    renderer.text.topInBox(rowY, layout.rowHeight(), layout.fontSize()), (glyphX, glyphY) -> MUTED_TEXT);
                        }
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
        return UiTokens.PANEL_PADDING * 2 + HEADER_ICON + UiTokens.PANEL_ICON_GAP
                + renderer.text.withFont(TextRenderer.Font.MEDIUM).measure("Effects", TITLE_SIZE).width();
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
        title.draw("Effects", x + layout.padding() + HEADER_ICON + layout.iconGap(),
                title.topInBox(y, layout.headerHeight(), TITLE_SIZE), TITLE_SIZE, ThemeColors.text());
        renderer.textures.icon(Paradox.id("icons/hud/effect.png"), x + layout.padding(),
                y + (layout.headerHeight() - HEADER_ICON) / 2, HEADER_ICON, AccentWave.text());
    }

    private boolean square() {
        return SquarePanel.active(style);
    }

    private Layout layout() {
        return square() ? SQUARE_LAYOUT : DEFAULT_LAYOUT;
    }

    private static String effectName(MobEffectInstance effect) {
        String name = effect.getEffect().value().getDisplayName().getString();
        if (effect.getAmplifier() > 0) {
            int level = effect.getAmplifier() + 1;
            name += " " + (level <= 10 ? Component.translatable("enchantment.level." + level).getString() : level);
        }
        return name;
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

    private record Layout(float minWidth, float padding, float headerHeight, float rowHeight, float iconSize,
                          float iconGap, float timerGap, float fontSize, float radius) {
        private float listPadding() {
            return padding - (rowHeight - iconSize) / 2;
        }
    }

    private record EffectRow(MobEffectInstance effect, String name, String timer) {
    }

    private static final class EffectAnimation {
        private final SpringAnimation textSize = new SpringAnimation();
        private final SpringAnimation size = new SpringAnimation();
        private final DigitAnimation timer;
        private EffectRow row;
        private boolean active = true;

        private EffectAnimation(boolean expanded, float fontSize) {
            textSize.reset(fontSize);
            timer = new DigitAnimation(fontSize);
            if (expanded) size.reset(1);
        }

        private void update(boolean active, float delta) {
            this.active = active;
            size.update(active ? 1 : 0, 26, 1, delta);
        }

        private float space() {
            return Math.clamp(size.value(), 0, 1);
        }
    }
}
