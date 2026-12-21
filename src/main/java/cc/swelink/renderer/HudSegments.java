package cc.swelink.renderer;

public final class HudSegments {
    public static final float HEIGHT = UiTokens.PANEL_HEADER_HEIGHT;
    public static final float RADIUS = UiTokens.RADIUS_HUD;
    public static final float FONT_SIZE = UiTokens.TEXT_TITLE;
    private static final String SEPARATOR = "|";
    private static final float PADDING = UiTokens.PANEL_PADDING;
    private static final float ICON_SIZE = 14;
    private static final float ICON_GAP = 5;

    private HudSegments() {
    }

    public static float width(float contentWidth) {
        return PADDING + ICON_SIZE + ICON_GAP + contentWidth + PADDING;
    }

    public static float textWidth(float contentWidth) {
        return PADDING + contentWidth + PADDING;
    }

    public static float textX(float x) {
        return x + PADDING;
    }

    public static float iconX(float x) {
        return x + PADDING;
    }

    public static float iconY(float y) {
        return y + (HEIGHT - ICON_SIZE) / 2;
    }

    public static float iconSize() {
        return ICON_SIZE;
    }

    public static float contentX(float x) {
        return x + PADDING + ICON_SIZE + ICON_GAP;
    }

    public static float contentY(Renderer2D renderer, float y) {
        return renderer.text.topInBox(y, HEIGHT, FONT_SIZE);
    }

    public static float separatorWidth(Renderer2D renderer) {
        return renderer.text.measure(SEPARATOR, FONT_SIZE).width();
    }

    public static float separator(Renderer2D renderer, float x, float y) {
        renderer.text.draw(SEPARATOR, x, contentY(renderer, y), FONT_SIZE, UiTokens.TEXT_TERTIARY);
        return x + separatorWidth(renderer);
    }

    public static void background(Renderer2D renderer, float x, float y, float width, int edges) {
        boolean top = (edges & BlurRenderer.TOP) != 0;
        boolean bottom = (edges & BlurRenderer.BOTTOM) != 0;
        boolean left = (edges & BlurRenderer.LEFT) != 0;
        boolean right = (edges & BlurRenderer.RIGHT) != 0;
        float[] corners = {
                top || left ? 0 : RADIUS,
                top || right ? 0 : RADIUS,
                bottom || right ? 0 : RADIUS,
                bottom || left ? 0 : RADIUS};
        renderer.blur.frostedGlassShape(renderer, x, y, width, HEIGHT, ThemeColors.hudPanel(), corners, new float[4], 0);
    }
}
