package cc.swelink.renderer;

import cc.swelink.gui.screens.ClickGuiStyle;
import cc.swelink.settings.ModeSetting;

import net.minecraft.util.ARGB;

public final class SquarePanel {
    public static final float TITLE_HEIGHT = 14;
    public static final float INSET = 3;
    public static final float TEXT_SIZE = UiTokens.TEXT_MICRO;
    private static final String DEFAULT = "Default";
    private static final String SQUARE = "Square";
    private static final int TINT_ALPHA = 100;

    private SquarePanel() {
    }

    public static ModeSetting setting() {
        return new ModeSetting("Style", DEFAULT, DEFAULT, SQUARE);
    }

    public static boolean active(ModeSetting style) {
        return style.get().equals(SQUARE);
    }

    public static float titleWidth(Renderer2D renderer, String title) {
        return renderer.text.withFont(TextRenderer.Font.MEDIUM).measure(title, TEXT_SIZE).width() + INSET * 2;
    }

    public static void draw(Renderer2D renderer, String title, float x, float y, float width, float height, int edges,
                            boolean shadow) {
        if (shadow) BlurRenderer.shadow(renderer, Glass.LIGHT, x, y, width, height, 0);
        renderer.blur.frostedGlassWithHeader(renderer, Glass.LIGHT, x, y, width, height, 0, ThemeColors.hudPanel(),
                TITLE_HEIGHT, ClickGuiStyle.bodyFill(), edges);
        renderer.sdf.clippedRoundedRect(x, y, width, height, 0, ARGB.color(TINT_ALPHA, ThemeColors.hudPanel()),
                x - 1, y + TITLE_HEIGHT, x + width + 1, y + height + 1);
        var text = renderer.text.withFont(TextRenderer.Font.MEDIUM);
        text.draw(title, x + INSET, text.topInBox(y, TITLE_HEIGHT, TEXT_SIZE), TEXT_SIZE, ThemeColors.text());
    }
}
