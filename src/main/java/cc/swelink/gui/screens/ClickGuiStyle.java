package cc.swelink.gui.screens;

import cc.swelink.renderer.UiTokens;
import cc.swelink.renderer.ThemeColors;
import net.minecraft.util.ARGB;

public final class ClickGuiStyle {
    static final float CARD_RADIUS = UiTokens.RADIUS_PANEL;
    static final float MODULE_FONT_SIZE = UiTokens.TEXT_EMPHASIS;
    static final float SETTING_FONT_SIZE = UiTokens.TEXT_CAPTION;
    static final float FONT_SIZE = UiTokens.TEXT_BODY;
    static final float EDGE = UiTokens.PANEL_PADDING;
    static final float PANEL_WIDTH = 185;
    static final float PANEL_RADIUS = UiTokens.RADIUS_PANEL;
    static final float ROW_HEIGHT = 32;
    static final float MODE_LABEL = 18;
    static final float SETTINGS_SPACING = 4;
    static final float SETTING_ROW_HEIGHT = 24;
    static final float SLIDER_HEIGHT = 36;
    static final float PICKER_HEIGHT = 126;
    static final int PANEL_BODY = 0xFF141414;
    static final int PANEL_INSET = 0xFF0C0C0C;
    static final int PANEL_HEADER = 0xFF0A0A0A;
    static final int CONTROL = 0xFF262626;
    static final int CONTROL_DARK = 0xFF1C1C1C;
    static final int TRACK = 0xFF383838;
    static final int SLIDER_BACK = 0xFF262626;
    static final int TITLE = 0xFFF8F8F6;
    static final int MODULE_TEXT = 0xFFE8E8E8;
    static final int MODULE_IDLE = 0xFFB4B4B4;
    static final int MODULE_HOVER = 0xFFFFFFFF;
    static final int LABEL = UiTokens.TEXT_TERTIARY;
    static final int KEY_TEXT = UiTokens.TEXT_TERTIARY;

    static int headerFill() {
        return PANEL_HEADER;
    }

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

    public static int bodyFill() {
        return ARGB.opaque(PANEL_BODY);
    }

    static int insetFill() {
        return ARGB.opaque(PANEL_INSET);
    }
}
