package cc.swelink.gui.screens;

import cc.swelink.renderer.UiTokens;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.settings.ChoiceSetting;

import net.minecraft.util.ARGB;

import java.util.List;

final class PanelBackground {
    private static final float PANEL_WIDTH = ClickGuiStyle.PANEL_WIDTH;
    private static final float PANEL_RADIUS = ClickGuiStyle.PANEL_RADIUS;
    private static final float HEADER_HEIGHT = ClickGuiStyle.ROW_HEIGHT;
    private static final float SETTING_ROW_HEIGHT = ClickGuiStyle.SETTING_ROW_HEIGHT;
    private static final float RIPPLE_BLEED = 2;
    private static final float MODE_BOX_INSET = ClickGuiStyle.EDGE;
    private static final float MODE_BOX_RADIUS = UiTokens.RADIUS_CONTROL;

    private final GuiAnimations animations;
    private final ClickGuiRows layout;

    PanelBackground(GuiAnimations animations, ClickGuiRows layout) {
        this.animations = animations;
        this.layout = layout;
    }

    void draw(Renderer2D renderer, Panel panel, List<Row> rows, float body) {
        float shapeTop = panel.y - HEADER_HEIGHT;
        float shapeHeight = HEADER_HEIGHT + body;
        float shapeBottom = shapeTop + shapeHeight;
        float viewTop = panel.y;
        float viewBottom = panel.y + body;
        fillStrip(renderer, panel, shapeTop, shapeHeight, shapeTop, viewTop, ClickGuiStyle.headerFill());
        float cursor = viewTop;
        List<ClickGuiRows.Block> blocks = ClickGuiRows.blocks(rows);
        for (int index = 0; index < blocks.size(); index++) {
            ClickGuiRows.Block block = blocks.get(index);
            float y = panel.y - panel.scroll + block.y();
            float headerBottom = y + rows.get(block.start()).height();
            float blockBottom = y + block.height();
            if (index == blocks.size() - 1) {
                boolean headerOnly = headerBottom >= blockBottom;
                blockBottom = Math.max(blockBottom, viewBottom);
                if (headerOnly) headerBottom = blockBottom;
            }
            float headerTop = Math.max(y, viewTop);
            float headerClip = Math.min(headerBottom, viewBottom);
            if (headerClip > headerTop) {
                fillStrip(renderer, panel, shapeTop, shapeHeight, cursor, headerTop, ClickGuiStyle.bodyFill());
                drawModuleFill(renderer, panel, shapeTop, shapeHeight, headerTop, headerClip, y,
                        rows.get(block.start()).height(), animations.module(rows.get(block.start()).module()));
                cursor = headerClip;
            }
            float settingsTop = Math.max(headerBottom, viewTop);
            float settingsBottom = Math.min(blockBottom, viewBottom);
            if (settingsBottom > settingsTop) {
                fillStrip(renderer, panel, shapeTop, shapeHeight, cursor, settingsTop, ClickGuiStyle.bodyFill());
                fillStrip(renderer, panel, shapeTop, shapeHeight, settingsTop, settingsBottom, ClickGuiStyle.insetFill());
                cursor = settingsBottom;
            }
        }
        fillStrip(renderer, panel, shapeTop, shapeHeight, cursor, shapeBottom, ClickGuiStyle.bodyFill());
    }

    void modeBoxes(Renderer2D renderer, List<Row> rows, ClickGuiRows.Block block, float x, float y) {
        float groupY = y;
        for (int i = block.start(); i < block.end(); i++) {
            Row row = rows.get(i);
            if (row.setting() instanceof ChoiceSetting mode && !layout.chips(row.setting()) && !row.spacer() && row.groupOffset() == 0) {
                float boxX = x + MODE_BOX_INSET;
                float boxWidth = PANEL_WIDTH - MODE_BOX_INSET * 2;
                float boxTop = groupY + ClickGuiStyle.MODE_LABEL;
                float boxHeight = SETTING_ROW_HEIGHT
                        + mode.choices().size() * SETTING_ROW_HEIGHT * animations.setting(row.setting()).dropdown;
                float visibleBottom = groupY + row.groupHeight();
                float optionsTop = boxTop + SETTING_ROW_HEIGHT;
                float headerBottom = visibleBottom > optionsTop + 0.5f ? optionsTop : visibleBottom;
                if (headerBottom > boxTop) {
                    renderer.sdf.clippedRoundedRect(boxX, boxTop, boxWidth, boxHeight, MODE_BOX_RADIUS,
                            ClickGuiStyle.CONTROL, boxX, boxTop, boxX + boxWidth, headerBottom);
                }
                if (visibleBottom > optionsTop + 0.5f) {
                    renderer.sdf.clippedRoundedRect(boxX, boxTop, boxWidth, boxHeight, MODE_BOX_RADIUS,
                            ClickGuiStyle.CONTROL_DARK, boxX, optionsTop, boxX + boxWidth, visibleBottom);
                }
            }
            groupY += row.height();
        }
    }

    private static void fillStrip(Renderer2D renderer, Panel panel, float shapeTop, float shapeHeight, float top, float bottom,
                                  int color) {
        if (bottom <= top || ARGB.alpha(color) == 0) return;
        renderer.sdf.clippedRoundedRect(panel.x, shapeTop, PANEL_WIDTH, shapeHeight, PANEL_RADIUS, color,
                panel.x, top, panel.x + PANEL_WIDTH, bottom);
    }

    private static void drawModuleFill(Renderer2D renderer, Panel panel, float shapeTop, float shapeHeight, float top,
                                       float bottom, float rowTop, float rowHeight, ModuleAnimation animation) {
        if (animation.ripples.isEmpty()) {
            fillStrip(renderer, panel, shapeTop, shapeHeight, top, bottom, moduleFill(animation.fillOn));
            return;
        }
        float left = panel.x;
        float right = panel.x + PANEL_WIDTH;
        try (var shape = renderer.clips.pushRounded(panel.x, shapeTop, PANEL_WIDTH, shapeHeight, PANEL_RADIUS)) {
            boolean base = true;
            for (ModuleAnimation.Ripple ripple : animation.ripples) {
                float originX = panel.x + PANEL_WIDTH * ripple.x;
                float originY = rowTop + rowHeight * ripple.y;
                float radius = rippleRadius(panel, ripple, originX, originY, top, bottom, rowTop, rowHeight);
                if (base) {
                    renderer.sdf.clippedCutout(originX - radius, originY - radius, radius * 2, radius * 2, radius,
                            moduleFill(animation.fillOn), left, top, right, bottom);
                    base = false;
                }
                rippleCircle(renderer, originX, originY, radius, moduleFill(ripple.on), left, top, right, bottom);
            }
        }
    }

    private static float rippleRadius(Panel panel, ModuleAnimation.Ripple ripple, float originX, float originY, float top,
                                      float bottom, float rowTop, float rowHeight) {
        float across = Math.max(originX - panel.x, panel.x + PANEL_WIDTH - originX);
        float reach = (float) Math.hypot(across, Math.max(originY - top, bottom - originY));
        float rowReach = (float) Math.hypot(across, Math.max(originY - rowTop, rowTop + rowHeight - originY));
        float spread = 1 + (reach / rowReach - 1) * ripple.progress * ripple.progress * ripple.progress;
        return (rowReach + RIPPLE_BLEED) * spread * (1 - (float) Math.pow(1 - ripple.progress, 3));
    }

    private static int moduleFill(boolean on) {
        return on ? ARGB.opaque(ThemeColors.primary()) : ClickGuiStyle.bodyFill();
    }

    private static void rippleCircle(Renderer2D renderer, float originX, float originY, float radius, int color,
                                     float left, float top, float right, float bottom) {
        renderer.sdf.clippedRoundedRect(originX - radius, originY - radius, radius * 2, radius * 2, radius, color,
                left, top, right, bottom);
    }

    private static int lerpColor(float amount, int from, int to) {
        float t = Math.clamp(amount, 0, 1);
        int a = Math.round(ARGB.alpha(from) + (ARGB.alpha(to) - ARGB.alpha(from)) * t);
        int r = Math.round(ARGB.red(from) + (ARGB.red(to) - ARGB.red(from)) * t);
        int g = Math.round(ARGB.green(from) + (ARGB.green(to) - ARGB.green(from)) * t);
        int b = Math.round(ARGB.blue(from) + (ARGB.blue(to) - ARGB.blue(from)) * t);
        return ARGB.color(a, r, g, b);
    }
}
