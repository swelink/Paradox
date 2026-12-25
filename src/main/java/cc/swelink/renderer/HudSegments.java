package cc.swelink.renderer;

public record HudSegments(float titleHeight, float bodyHeight, float radius, float fontSize, float padding, float gap,
                          float iconSize, float iconGap) {
    public static final HudSegments DEFAULT = new HudSegments(0, UiTokens.PANEL_HEADER_HEIGHT, UiTokens.RADIUS_HUD,
            UiTokens.TEXT_TITLE, UiTokens.PANEL_PADDING, UiTokens.SPACE_M, 14, 5);
    public static final HudSegments SQUARE = new HudSegments(SquarePanel.TITLE_HEIGHT, 16, 0,
            SquarePanel.TEXT_SIZE, SquarePanel.INSET, 7, 10, 3);

    public float height() {
        return titleHeight + bodyHeight;
    }

    public float overlap() {
        return padding * 2 - gap;
    }

    public float width(float contentWidth) {
        return padding + iconSize + iconGap + contentWidth + padding;
    }

    public float textWidth(float contentWidth) {
        return padding + contentWidth + padding;
    }

    public float textX(float x) {
        return x + padding;
    }

    public float iconX(float x) {
        return x + padding;
    }

    public float iconY(float y) {
        return centerY(y, iconSize);
    }

    public float centerY(float y, float size) {
        return y + titleHeight + (bodyHeight - size) / 2;
    }

    public float contentX(float x) {
        return x + padding + iconSize + iconGap;
    }

    public float contentY(Renderer2D renderer, float y) {
        return renderer.text.topInBox(y + titleHeight, bodyHeight, fontSize);
    }

    public void background(Renderer2D renderer, String title, float x, float y, float width, int edges, boolean shadow) {
        if (titleHeight > 0) {
            SquarePanel.draw(renderer, title, x, y, width, height(), edges, shadow);
            return;
        }
        boolean top = (edges & BlurRenderer.TOP) != 0;
        boolean bottom = (edges & BlurRenderer.BOTTOM) != 0;
        boolean left = (edges & BlurRenderer.LEFT) != 0;
        boolean right = (edges & BlurRenderer.RIGHT) != 0;
        float[] corners = {
                top || left ? 0 : radius,
                top || right ? 0 : radius,
                bottom || right ? 0 : radius,
                bottom || left ? 0 : radius};
        if (shadow) BlurRenderer.shadow(renderer, x, y, width, bodyHeight, radius);
        renderer.blur.frostedGlassShape(renderer, x, y, width, bodyHeight, ThemeColors.hudPanel(), corners, new float[4], 0);
    }
}
