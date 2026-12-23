package cc.swelink.renderer;

import cc.swelink.settings.ModeSetting;

import net.minecraft.util.ARGB;

public final class HudPopAnimation {
    public static final float SPEED = 12;
    public static final float ZOOM_SPEED = 20;
    private static final String BLUR = "Blur";
    private static final String ZOOM = "Zoom";
    private static final float FAR = 0.25f;
    private static final float MIN_BLUR = 0.01f;
    private static final int BLUR_DOWNSAMPLE = 3;
    private static final int MAX_BLUR_PASSES = 6;
    private static final float BLUR_FADE = 3;
    private final SpringAnimation motion = new SpringAnimation();
    private final FrameClock clock = new FrameClock();
    private final ModeSetting style;
    private boolean open;
    private float value;

    public HudPopAnimation(ModeSetting style) {
        this.style = style;
    }

    public static ModeSetting setting() {
        return new ModeSetting("Animation", ZOOM, BLUR, ZOOM);
    }

    public static boolean zoom(ModeSetting style) {
        return style.get().equals(ZOOM);
    }

    public static float speed(ModeSetting style) {
        return zoom(style) ? ZOOM_SPEED : SPEED;
    }

    public static float scale(float value, float far) {
        return far + value * (1 - far) + 0.06f * (float) Math.sin(Math.PI * value);
    }

    public static void reveal(Renderer2D renderer, ModeSetting style, float value, float x, float y, float width, float height,
                              int edges) {
        if (!zoom(style)) {
            blur(renderer, value);
            return;
        }
        renderer.opacity(value);
        float pivotX = (edges & BlurRenderer.LEFT) != 0 ? x : (edges & BlurRenderer.RIGHT) != 0 ? x + width : x + width / 2;
        float pivotY = (edges & BlurRenderer.TOP) != 0 ? y : (edges & BlurRenderer.BOTTOM) != 0 ? y + height : y + height / 2;
        var pose = renderer.graphics.pose();
        pose.translate(pivotX, pivotY);
        pose.scale(scale(value, FAR));
        pose.translate(-pivotX, -pivotY);
    }

    public void reset() {
        if (!exiting()) {
            motion.reset(0);
            clock.reset();
            value = 0;
        }
        open = true;
    }

    public void close() {
        open = false;
    }

    public boolean exiting() {
        return !open && value > 0.001f;
    }

    public boolean opening() {
        return open && value < 0.99f;
    }

    public float value() {
        return value;
    }

    public static void blur(Renderer2D renderer, float value) {
        boolean blurring = blurring(value);
        renderer.opacity(blurring ? 1 : value);
        renderer.afterContent(group(renderer, value, true));
    }

    public static Runnable blurGroup(Renderer2D renderer, float value) {
        return group(renderer, value, false);
    }

    private static boolean blurring(float value) {
        return 1 - Math.clamp(value, 0, 1) > MIN_BLUR;
    }

    private static Runnable group(Renderer2D renderer, float value, boolean fade) {
        float amount = 1 - Math.clamp(value, 0, 1);
        if (!blurring(value)) return () -> {
        };
        var graphics = renderer.graphics;
        var pose = graphics.pose();
        int passes = Math.clamp(Math.round(amount * MAX_BLUR_PASSES), 1, MAX_BLUR_PASSES);
        var background = BlurRenderer.snapshot(graphics, 1, 0);
        var blurredBackground = BlurRenderer.snapshot(graphics, BLUR_DOWNSAMPLE, passes);
        return () -> {
            var blurredScene = BlurRenderer.snapshot(graphics, BLUR_DOWNSAMPLE, passes);
            int shade = fade ? Math.round(255 * (1 - amount)) : 255;
            int tint = ARGB.color(Math.round(255 * Math.clamp(amount * BLUR_FADE, 0, 1)), shade, shade, shade);
            float previous = renderer.opacity();
            pose.pushMatrix();
            pose.identity();
            renderer.opacity(1);
            try {
                renderer.blur.contentBlur(renderer, 0, 0, graphics.guiWidth(), graphics.guiHeight(), background,
                        blurredBackground, blurredScene, tint);
            } finally {
                renderer.opacity(previous);
                pose.popMatrix();
            }
        };
    }

    public void apply(Renderer2D renderer, float x, float y, float width, float height, int edges) {
        float delta = clock.nextDelta();
        value = Math.clamp(motion.update(open ? 1 : 0, speed(style), 0.85f, delta), 0, 1);
        reveal(renderer, style, value, x, y, width, height, edges);
    }
}
