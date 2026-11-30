package cc.swelink.gui.screens;

import cc.swelink.renderer.UiTokens;
import cc.swelink.renderer.ThemeColors;
import cc.swelink.systems.modules.render.PostProcessingModule;
import net.minecraft.util.ARGB;

public final class ClickGuiStyle {
    static final float CARD_RADIUS = UiTokens.RADIUS_PANEL;
    static final float MODULE_FONT_SIZE = UiTokens.TEXT_EMPHASIS;
    static final float SETTING_FONT_SIZE = UiTokens.TEXT_CAPTION;
    static final float FONT_SIZE = UiTokens.TEXT_BODY;
    static final float SETTINGS_SPACING = 4;
    static final float SETTING_ROW_HEIGHT = 24;
    static final float SLIDER_HEIGHT = 36;
    static final float PICKER_HEIGHT = 104;
    static final int PANEL_BODY = 0xE01F1F1F;
    static final int PANEL_INSET = 0xE01A1A1A;
    static final int GLASS_BODY = 0xD81F1F1F;
    static final int GLASS_INSET = 0xE0161616;
    static final int CONTROL = 0xFF161616;
    static final int CONTROL_DARK = 0xFF121212;
    static final int TRACK = 0xFF3A3A3A;
    static final int TITLE = 0xFFF8F8F6;
    static final int MODULE_TEXT = 0xFFB4B4B4;
    static final int MODULE_HOVER = 0xFFE2E2E2;
    static final int LABEL = UiTokens.TEXT_TERTIARY;
    static final int KEY_TEXT = UiTokens.TEXT_TERTIARY;

    static int header() {
        return ThemeColors.theme().header;
    }

    static int raised() {
        return ThemeColors.theme().raised;
    }

    public static int disabled() {
        return ThemeColors.theme().disabled;
    }

    public static int text() {
        return ThemeColors.theme().text;
    }

    static int muted() {
        return ThemeColors.theme().muted;
    }

    private ClickGuiStyle() {
    }

    static boolean glass() {
        return PostProcessingModule.active();
    }

    static int bodyFill() {
        return glass() ? GLASS_BODY : ARGB.opaque(PANEL_BODY);
    }

    static int insetFill() {
        return glass() ? GLASS_INSET : ARGB.opaque(PANEL_INSET);
    }
}
