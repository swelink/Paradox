package cc.swelink.gui.screens;

import cc.swelink.renderer.ClipStack;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.renderer.TextRenderer;
import net.minecraft.util.ARGB;

final class ClickGuiDraw {
    private static final float SCROLLBAR_WIDTH = 2;
    private static final float SCROLLBAR_INSET = 2;
    private static final float SCROLLBAR_MIN = 16;
    private static final int SCROLLBAR_ALPHA = 56;
    private static final int SCROLLBAR_HOVER_ALPHA = 150;

    private ClickGuiDraw() {
    }

    static int mix(int from, int to, float amount) {
        amount = Math.clamp(amount, 0, 1);
        int color = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = (from >>> shift) & 255;
            int b = (to >>> shift) & 255;
            color |= Math.round(a + (b - a) * amount) << shift;
        }
        return color;
    }

    static String fitLabel(Renderer2D renderer, String text, float size, float width) {
        return fitLabel(renderer.text, text, size, width);
    }

    static String fitLabel(TextRenderer renderer, String text, float size, float width) {
        if (renderer.measure(text, size).width() <= width) return text;
        int end = text.length();
        while (end > 0 && renderer.measure(text.substring(0, end), size).width() > width) {
            end = text.offsetByCodePoints(end, -1);
        }
        return text.substring(0, end);
    }

    static void label(Renderer2D renderer, String text, float x, float centerY, int color) {
        label(renderer, text, x, centerY, ClickGuiStyle.FONT_SIZE, color);
    }

    static void label(Renderer2D renderer, String text, float x, float centerY, float size, int color) {
        renderer.text.draw(text, x, renderer.text.topInBox(centerY, 0, size), size, color);
    }

    static void label(Renderer2D renderer, String text, float x, float centerY, float size,
                      TextRenderer.ColorFunction colors) {
        renderer.text.drawColored(text, x, renderer.text.topInBox(centerY, 0, size), size, colors);
    }

    static ClipStack.Scope clip(Renderer2D renderer, float x, float y, float width, float height) {
        return renderer.clips.push(x, y, Math.max(0, width), Math.max(0, height));
    }

    static boolean inside(float x, float y, float left, float top, float width, float height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    static void scrollbar(Renderer2D renderer, float right, float top, float height, float content, float scroll, float visibility,
                          float hover) {
        if (!scrollable(height, content) || visibility <= 0.01f) return;
        renderer.sdf.roundedRect(right - SCROLLBAR_INSET - SCROLLBAR_WIDTH, thumbTop(top, height, content, scroll),
                SCROLLBAR_WIDTH, thumbHeight(height, content), SCROLLBAR_WIDTH / 2,
                ARGB.color(Math.round((SCROLLBAR_ALPHA + (SCROLLBAR_HOVER_ALPHA - SCROLLBAR_ALPHA) * hover) * visibility), 0xFFFFFF));
    }

    static boolean onScrollbar(float x, float y, float right, float top, float height, float content) {
        return scrollable(height, content) && inside(x, y, right - ClickGuiStyle.EDGE, top, ClickGuiStyle.EDGE, height);
    }

    private static boolean scrollable(float height, float content) {
        return content > height && height - SCROLLBAR_INSET * 2 > thumbHeight(height, content);
    }

    static float scrollbarGrab(float y, float top, float height, float content, float scroll) {
        float thumbTop = thumbTop(top, height, content, scroll);
        float thumb = thumbHeight(height, content);
        return y >= thumbTop && y < thumbTop + thumb ? y - thumbTop : thumb / 2;
    }

    static float scrollbarScroll(float y, float grab, float top, float height, float content) {
        float travel = height - SCROLLBAR_INSET * 2 - thumbHeight(height, content);
        if (travel <= 0) return 0;
        return Math.clamp((y - grab - top - SCROLLBAR_INSET) / travel, 0, 1) * (content - height);
    }

    private static float thumbHeight(float height, float content) {
        return Math.max(SCROLLBAR_MIN, (height - SCROLLBAR_INSET * 2) * height / content);
    }

    private static float thumbTop(float top, float height, float content, float scroll) {
        float travel = height - SCROLLBAR_INSET * 2 - thumbHeight(height, content);
        return top + SCROLLBAR_INSET + travel * Math.clamp(scroll / (content - height), 0, 1);
    }
}
