package cc.swelink.gui.screens;

import static cc.swelink.gui.screens.ClickGuiDraw.mix;

import cc.swelink.renderer.UiTokens;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.settings.ColorSetting;

import net.minecraft.util.ARGB;

final class ClickGuiWidgets {
    static final float SWITCH_WIDTH = 26;
    static final float SWATCH_WIDTH = 22;
    private static final float SWATCH_HEIGHT = 12;
    private static final float SWATCH_RADIUS = 4.5f;
    static final float COLOR_FIELD_HEIGHT = 80;
    static final float HUE_GAP = 8;
    static final float HUE_HEIGHT = 8;
    static final float COLOR_FIELD_WIDTH = ClickGuiStyle.PANEL_WIDTH - ClickGuiStyle.EDGE * 2;
    static final float TOOL_GAP = 8;
    static final float TOOL_HEIGHT = 14;
    static final float TOOL_WIDTH = 20;
    private static final float TOOL_SPACING = 4;
    private static final float ICON_SIZE = 7;
    private static final float SWITCH_HEIGHT = 15;
    private static final float KNOB_STRETCH = 3;
    private static final float PICKER_RADIUS = UiTokens.RADIUS_CONTROL;

    private ClickGuiWidgets() {
    }

    static void chevron(Renderer2D renderer, float centerX, float centerY, float half, float rise, float thickness,
                        float open, int color) {
        double angle = Math.PI * Math.clamp(open, 0, 1);
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float[][] points = {{-half, -rise}, {0, rise}, {half, -rise}};
        float[][] turned = new float[3][];
        for (int i = 0; i < 3; i++) {
            float px = points[i][0];
            float py = points[i][1];
            turned[i] = new float[] {centerX + px * cos - py * sin, centerY + px * sin + py * cos};
        }
        renderer.sdf.roundLine(turned[0][0], turned[0][1], turned[1][0], turned[1][1], thickness, color);
        renderer.sdf.roundLine(turned[1][0], turned[1][1], turned[2][0], turned[2][1], thickness, color);
    }

    static void toggleSwitch(Renderer2D renderer, float right, float centerY, float amount, float velocity) {
        float left = right - SWITCH_WIDTH;
        float on = Math.clamp(amount, 0, 1);
        int track = mix(ClickGuiStyle.TRACK, ARGB.opaque(ThemeColors.primary()), on);
        renderer.sdf.roundedRect(left, centerY - SWITCH_HEIGHT / 2, SWITCH_WIDTH, SWITCH_HEIGHT, SWITCH_HEIGHT / 2, track);
        float travel = SWITCH_WIDTH - SWITCH_HEIGHT;
        float knobX = left + SWITCH_HEIGHT / 2 + travel * Math.clamp(amount, -0.1f, 1.1f);
        float radius = SWITCH_HEIGHT / 2 - 1.5f;
        float stretch = Math.min(KNOB_STRETCH, Math.abs(velocity) * travel * 0.03f);
        float height = radius * 2 - stretch * 0.3f;
        renderer.sdf.roundedRect(knobX - radius - stretch / 2, centerY - height / 2, radius * 2 + stretch, height,
                height / 2, 0xFFFFFFFF);
    }

    static void swatch(Renderer2D renderer, float right, float centerY, ColorSetting color) {
        float left = right - SWATCH_WIDTH;
        float top = centerY - SWATCH_HEIGHT / 2;
        int first = color.color(0);
        int second = color.dual() ? color.color(1) : first;
        renderer.sdf.roundedGradient(left, top, SWATCH_WIDTH, SWATCH_HEIGHT, SWATCH_RADIUS, ARGB.opaque(first), ARGB.opaque(second));
    }

    static void colorPicker(Renderer2D renderer, ColorSetting color, SettingAnimation animation, float x, float y) {
        float left = x + ClickGuiStyle.EDGE;
        float top = y + 4;
        float width = COLOR_FIELD_WIDTH;
        int hue = ColorSetting.rgb(color.hue(), 1, 1);
        renderer.colorField(left, top, width, COLOR_FIELD_HEIGHT, PICKER_RADIUS, hue);
        float hueTop = top + COLOR_FIELD_HEIGHT + HUE_GAP;
        renderer.hueBar(left, hueTop, width, HUE_HEIGHT);
        float cursorX = Math.clamp(left + animation.saturation * width, left + 5, left + width - 5);
        float cursorY = Math.clamp(top + (1 - animation.brightness) * COLOR_FIELD_HEIGHT, top + 5, top + COLOR_FIELD_HEIGHT - 5);
        renderer.sdf.circle(cursorX, cursorY, 4, ClickGuiStyle.header());
        renderer.sdf.circle(cursorX, cursorY, 3, ClickGuiStyle.text());
        float hueX = left + animation.hue * width;
        renderer.sdf.circle(hueX, hueTop + HUE_HEIGHT / 2, 5, ClickGuiStyle.header());
        renderer.sdf.circle(hueX, hueTop + HUE_HEIGHT / 2, 4, ClickGuiStyle.text());
        colorTools(renderer, color, left, hueTop + HUE_HEIGHT + TOOL_GAP);
    }

    static float pasteLeft(float x) {
        return x + ClickGuiStyle.EDGE + COLOR_FIELD_WIDTH - TOOL_WIDTH;
    }

    static float copyLeft(float x) {
        return pasteLeft(x) - TOOL_SPACING - TOOL_WIDTH;
    }

    static float rainbowLeft(float x) {
        return copyLeft(x) - TOOL_SPACING - TOOL_WIDTH;
    }

    static float toolsTop(float y) {
        return y + 4 + COLOR_FIELD_HEIGHT + HUE_GAP + HUE_HEIGHT + TOOL_GAP;
    }

    static float colorChipLeft(float x, int index) {
        return x + ClickGuiStyle.EDGE + index * (TOOL_WIDTH + TOOL_SPACING);
    }

    private static void colorTools(Renderer2D renderer, ColorSetting color, float left, float top) {
        float size = ClickGuiStyle.SETTING_FONT_SIZE;
        float textLeft = left;
        if (color.dual()) {
            for (int index = 0; index < 2; index++) colorChip(renderer, color, index, colorChipLeft(left - ClickGuiStyle.EDGE, index), top);
            textLeft = colorChipLeft(left - ClickGuiStyle.EDGE, 2) + 2;
        }
        renderer.text.draw(color.displayValue(), textLeft, renderer.text.topInBox(top, TOOL_HEIGHT, size), size, ClickGuiStyle.LABEL);
        float x = left - ClickGuiStyle.EDGE;
        rainbowTool(renderer, color, rainbowLeft(x), top);
        copyIcon(renderer, tool(renderer, copyLeft(x), top), top + (TOOL_HEIGHT - ICON_SIZE) / 2);
        pasteIcon(renderer, tool(renderer, pasteLeft(x), top), top + (TOOL_HEIGHT - ICON_SIZE) / 2);
    }

    private static void rainbowTool(Renderer2D renderer, ColorSetting color, float left, float top) {
        boolean on = color.rainbow(color.editing());
        if (on) {
            renderer.sdf.roundedRect(left - 1.5f, top - 1.5f, TOOL_WIDTH + 3, TOOL_HEIGHT + 3, PICKER_RADIUS + 1.5f, ClickGuiStyle.text());
        }
        tool(renderer, left, top);
        float inset = 3;
        renderer.hueBar(left + inset, top + inset, TOOL_WIDTH - inset * 2, TOOL_HEIGHT - inset * 2);
    }

    private static void colorChip(Renderer2D renderer, ColorSetting color, int index, float left, float top) {
        if (color.editing() == index) {
            renderer.sdf.roundedRect(left - 1.5f, top - 1.5f, TOOL_WIDTH + 3, TOOL_HEIGHT + 3, PICKER_RADIUS + 1.5f, ClickGuiStyle.text());
        }
        renderer.sdf.roundedRect(left, top, TOOL_WIDTH, TOOL_HEIGHT, PICKER_RADIUS, ARGB.opaque(color.color(index)));
    }

    private static float tool(Renderer2D renderer, float left, float top) {
        renderer.sdf.roundedRect(left, top, TOOL_WIDTH, TOOL_HEIGHT, PICKER_RADIUS, ClickGuiStyle.TRACK);
        return left + (TOOL_WIDTH - ICON_SIZE) / 2;
    }

    private static void copyIcon(Renderer2D renderer, float x, float y) {
        float square = ICON_SIZE - 2;
        renderer.sdf.border(x, y, square, square, 1.5f, 1, ClickGuiStyle.LABEL);
        renderer.sdf.roundedRect(x + 2, y + 2, square, square, 1.5f, ClickGuiStyle.TRACK);
        renderer.sdf.border(x + 2, y + 2, square, square, 1.5f, 1, ClickGuiStyle.LABEL);
    }

    private static void pasteIcon(Renderer2D renderer, float x, float y) {
        renderer.sdf.border(x, y + 1, ICON_SIZE, ICON_SIZE - 1, 1.5f, 1, ClickGuiStyle.LABEL);
        renderer.sdf.roundedRect(x + 2, y, ICON_SIZE - 4, 2.5f, 1, ClickGuiStyle.LABEL);
    }
}
