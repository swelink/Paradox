package cc.swelink.gui.screens;

import static cc.swelink.gui.screens.ClickGuiDraw.label;
import static cc.swelink.gui.screens.ClickGuiDraw.mix;

import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.SpringAnimation;
import cc.swelink.renderer.TextRenderer;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.renderer.UiTokens;
import cc.swelink.settings.BindModeSetting;
import cc.swelink.settings.ChoiceSetting;
import cc.swelink.settings.Setting;

import net.minecraft.util.ARGB;

import java.util.List;

final class Chips {
    static final float HEIGHT = 19;
    static final float ROW_HEIGHT = ClickGuiStyle.SETTING_ROW_HEIGHT / 2 + HEIGHT / 2 + ClickGuiStyle.SETTINGS_SPACING;
    private static final float PAD = 6;
    private static final float GAP = 4;
    private static final float RADIUS = UiTokens.RADIUS_CONTROL;
    private static final float FONT = UiTokens.TEXT_MICRO;
    private static final float EDGE = ClickGuiStyle.EDGE;

    private Chips() {
    }

    static boolean fits(TextRenderer measure, Setting<?> setting) {
        if (!(setting instanceof BindModeSetting choice)) return false;
        float width = width(choice);
        for (String option : choice.choices()) {
            if (measure.measure(option, FONT).width() + PAD * 2 > width) return false;
        }
        return true;
    }

    static float width(ChoiceSetting choice) {
        int count = Math.max(1, choice.choices().size());
        return (ClickGuiStyle.PANEL_WIDTH - EDGE * 2 - GAP * (count - 1)) / count;
    }

    static float left(ChoiceSetting choice, float rowX, int index) {
        return rowX + EDGE + index * (width(choice) + GAP);
    }

    static void draw(Renderer2D renderer, ChoiceSetting choice, SpringAnimation motion, float x, float centerY,
                     float deltaTime) {
        List<String> options = choice.choices();
        float width = width(choice);
        float top = centerY - HEIGHT / 2;
        int selectedIndex = Math.max(0, options.indexOf(choice.selectedChoice()));
        if (motion.value() < 0) motion.reset(selectedIndex);
        float position = motion.update(selectedIndex, 26, 1, deltaTime);
        for (int i = 0; i < options.size(); i++) {
            renderer.sdf.roundedRect(left(choice, x, i), top, width, HEIGHT, RADIUS, ClickGuiStyle.CONTROL);
        }
        float highlightX = x + EDGE + Math.clamp(position, 0, options.size() - 1) * (width + GAP);
        renderer.sdf.roundedRect(highlightX, top, width, HEIGHT, RADIUS, ARGB.opaque(ThemeColors.primary()));
        for (int i = 0; i < options.size(); i++) {
            String option = options.get(i);
            float active = Math.clamp(1 - Math.abs(position - i), 0, 1);
            float textWidth = renderer.text.measure(option, FONT).width();
            label(renderer, option, left(choice, x, i) + (width - textWidth) / 2, centerY, FONT,
                    mix(ClickGuiStyle.LABEL, 0xFFFFFFFF, active));
        }
    }
}
