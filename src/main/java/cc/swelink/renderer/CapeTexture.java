package cc.swelink.renderer;

import cc.swelink.Paradox;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.ARGB;

public final class CapeTexture {
    public static final int FULL_BRIGHT = 0xF000F0;

    private static final int SCALE = 12;
    private static final int WIDTH = 64 * SCALE;
    private static final int HEIGHT = 32 * SCALE;
    private static final int PAINT_SCALE = 32;
    private static final int PAINT_WIDTH = 64 * PAINT_SCALE;
    private static final int PAINT_HEIGHT = 32 * PAINT_SCALE;
    private static final int MIP_LEVELS = 6;
    private static final int TEXTURE_USAGE = 5;
    private static final int GLOW_RADIUS = PAINT_SCALE;
    private static final int GLOW_PADDING = GLOW_RADIUS * 3;
    private static final int RIM_RADIUS = PAINT_SCALE / 6;
    private static final float GLOW_STRENGTH = 1.3f;
    private static final String LOGO = "icons/paradox-logo.png";
    private static final int LOGO_SIZE = 1024;
    private static final int LOGO_X = 92;
    private static final int LOGO_Y = 253;
    private static final int LOGO_WIDTH = 840;
    private static final int LOGO_HEIGHT = 518;
    private static final float LOGO_FILL = 0.78f;
    private static final Map<String, ClientAsset.Texture> IMAGES = new HashMap<>();
    private static final Map<String, Clip> CLIPS = new HashMap<>();
    private static final int FACE_WIDTH = 10 * SCALE;
    private static final int FACE_HEIGHT = 16 * SCALE;
    private static final int CLIP_BACKGROUND = 0xFF1A1A1A;
    private static Accent accent;

    private CapeTexture() {
    }

    public static ClientAsset.Texture paradox(int primary, int secondary, int header) {
        if (accent == null) accent = new Accent(logoPixels(), primary, secondary, header);
        accent.show(primary, secondary, header);
        return accent.asset;
    }

    public static ClientAsset.Texture image(String name) {
        return IMAGES.computeIfAbsent(name, CapeTexture::load);
    }

    public static ClientAsset.Texture clip(String name, int columns, int frames, long frameNanos) {
        Clip clip = CLIPS.computeIfAbsent(name, key -> loadClip(key, columns, frames));
        clip.show(System.nanoTime() % (frameNanos * frames) / (double) frameNanos);
        return clip.asset;
    }

    public static void mipped(Identifier id, int[] pixels, int width, int height) {
        new MippedTexture(id, pixels, width, height);
    }

    public static boolean owns(Identifier texture) {
        return texture != null && texture.getNamespace().equals(Paradox.id("cape").getNamespace());
    }

    private static int[] logoPixels() {
        try (var input = Minecraft.getInstance().getResourceManager().open(Paradox.id(LOGO));
             var image = NativeImage.read(input)) {
            return image.getPixels();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static ClientAsset.Texture load(String name) {
        Identifier id = Paradox.id("cape/" + name);
        try (var input = Minecraft.getInstance().getResourceManager().open(Paradox.id("cape/" + name + ".png"));
             var image = NativeImage.read(input)) {
            register(id, image, FilterMode.LINEAR);
            return new ClientAsset.ResourceTexture(id, id);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static Clip loadClip(String name, int columns, int frames) {
        Identifier id = Paradox.id("cape/" + name);
        try (var input = Minecraft.getInstance().getResourceManager().open(Paradox.id("cape/" + name + ".png"))) {
            NativeImage sheet = NativeImage.read(input);
            var image = new NativeImage(WIDTH, HEIGHT, false);
            image.fillRect(0, 0, WIDTH, HEIGHT, CLIP_BACKGROUND);
            var texture = register(id, image, FilterMode.LINEAR);
            return new Clip(new ClientAsset.ResourceTexture(id, id), texture, image, sheet, columns, frames);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    public static TextureResources register(Identifier id, NativeImage image, FilterMode filter) {
        var texture = TextureResources.from2dImage(id::toString, image, RenderSystem.getSamplerCache().getClampToEdge(filter));
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
        return texture;
    }

    private static void drawLogo(float[] mask, int width, int height, int[] logo, float left, float top,
                                 float logoWidth, float logoHeight) {
        float step = LOGO_WIDTH / logoWidth;
        int endX = Math.min(width, (int) Math.ceil(left + logoWidth));
        int endY = Math.min(height, (int) Math.ceil(top + logoHeight));
        for (int y = Math.max(0, (int) top); y < endY; y++) {
            for (int x = Math.max(0, (int) left); x < endX; x++) {
                mask[x + y * width] = logoCoverage(logo, LOGO_X + (x - left) * step, LOGO_Y + (y - top) * step, step);
            }
        }
    }

    private static float logoCoverage(int[] logo, float x, float y, float size) {
        int endX = Math.min(LOGO_SIZE, (int) Math.ceil(x + size));
        int endY = Math.min(LOGO_SIZE, (int) Math.ceil(y + size));
        float sum = 0;
        int count = 0;
        for (int row = Math.max(0, (int) y); row < endY; row++) {
            for (int column = Math.max(0, (int) x); column < endX; column++) {
                sum += (logo[column + row * LOGO_SIZE] >>> 24) / 255f;
                count++;
            }
        }
        return count == 0 ? 0 : sum / count;
    }

    private static float[] blur(float[] source, int width, int height, int radius) {
        float[] current = source.clone();
        for (int pass = 0; pass < 3; pass++) {
            float[] next = new float[current.length];
            for (int y = 0; y < height; y++) {
                blurLine(current, next, y * width, 1, width, radius);
            }
            current = new float[next.length];
            for (int x = 0; x < width; x++) {
                blurLine(next, current, x, width, height, radius);
            }
        }
        return current;
    }

    private static void blurLine(float[] source, float[] target, int start, int stride, int length, int radius) {
        double sum = 0;
        for (int offset = -radius; offset <= radius; offset++) {
            sum += source[start + Math.clamp(offset, 0, length - 1) * stride];
        }
        for (int index = 0; index < length; index++) {
            target[start + index * stride] = (float) (sum / (radius * 2 + 1));
            sum += source[start + Math.min(index + radius + 1, length - 1) * stride]
                    - source[start + Math.max(index - radius, 0) * stride];
        }
    }

    private static int[] halve(int[] pixels, int width, int height) {
        int[] half = new int[width / 2 * (height / 2)];
        for (int y = 0; y < height / 2; y++) {
            for (int x = 0; x < width / 2; x++) {
                int first = x * 2 + y * 2 * width;
                int[] corners = {pixels[first], pixels[first + 1], pixels[first + width], pixels[first + width + 1]};
                int color = 0;
                for (int shift = 0; shift < 32; shift += 8) {
                    int sum = 2;
                    for (int corner : corners) sum += corner >>> shift & 255;
                    color |= (sum / 4) << shift;
                }
                half[x + y * (width / 2)] = color;
            }
        }
        return half;
    }

    private static final class MippedTexture {
        private final GpuTexture texture;

        private MippedTexture(Identifier id, int[] pixels, int width, int height) {
            var device = RenderSystem.getDevice();
            texture = device.createTexture(id::toString, TEXTURE_USAGE, GpuFormat.RGBA8_UNORM, width, height, 1, MIP_LEVELS);
            var resources = new TextureResources(texture, device.createTextureView(texture),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, true));
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(resources));
            upload(pixels, 0, 0, width, height);
        }

        private void upload(int[] pixels, int left, int top, int width, int height) {
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            for (int level = 0; level < MIP_LEVELS; level++) {
                try (var image = new NativeImage(width, height, false)) {
                    for (int y = 0; y < height; y++) {
                        for (int x = 0; x < width; x++) {
                            image.setPixel(x, y, pixels[x + y * width]);
                        }
                    }
                    image.writeToGpuTexture(encoder, texture, level, 0, left >> level, top >> level);
                }
                pixels = halve(pixels, width, height);
                width /= 2;
                height /= 2;
            }
        }
    }

    private static final class Accent {
        private static final long REPAINT_NANOS = 66_000_000L;
        private static final int FACE_X = PAINT_SCALE;
        private static final int FACE_Y = PAINT_SCALE;
        private static final int BACK_OFFSET = 11 * PAINT_SCALE;
        private static final int FACE_PIXELS_WIDTH = 10 * PAINT_SCALE;
        private static final int FACE_PIXELS_HEIGHT = 16 * PAINT_SCALE;
        private static final int REGION_WIDTH = BACK_OFFSET + FACE_PIXELS_WIDTH;
        private final ClientAsset.Texture asset;
        private final MippedTexture texture;
        private final float[] glow;
        private final float[] mark;
        private int primary;
        private int secondary;
        private int header;
        private long paintedAt;

        private Accent(int[] logo, int primary, int secondary, int header) {
            mark = logoMask(logo);
            glow = glowMask();
            int[] pixels = new int[PAINT_WIDTH * PAINT_HEIGHT];
            Arrays.fill(pixels, header);
            int[] region = region(primary, secondary, header);
            for (int y = 0; y < FACE_PIXELS_HEIGHT; y++) {
                System.arraycopy(region, y * REGION_WIDTH, pixels, FACE_X + (FACE_Y + y) * PAINT_WIDTH, REGION_WIDTH);
            }
            Identifier id = Paradox.id("cape/paradox");
            texture = new MippedTexture(id, pixels, PAINT_WIDTH, PAINT_HEIGHT);
            asset = new ClientAsset.ResourceTexture(id, id);
            remember(primary, secondary, header);
        }

        private void show(int primary, int secondary, int header) {
            if (primary == this.primary && secondary == this.secondary && header == this.header) return;
            if (System.nanoTime() - paintedAt < REPAINT_NANOS) return;
            texture.upload(region(primary, secondary, header), FACE_X, FACE_Y, REGION_WIDTH, FACE_PIXELS_HEIGHT);
            remember(primary, secondary, header);
        }

        private void remember(int primary, int secondary, int header) {
            this.primary = primary;
            this.secondary = secondary;
            this.header = header;
            paintedAt = System.nanoTime();
        }

        private int[] region(int primary, int secondary, int header) {
            int[] region = new int[REGION_WIDTH * FACE_PIXELS_HEIGHT];
            Arrays.fill(region, header);
            int[] waves = new int[FACE_PIXELS_WIDTH];
            for (int x = 0; x < FACE_PIXELS_WIDTH; x++) {
                waves[x] = ThemeColors.wave(primary, secondary, x * 80f / FACE_PIXELS_WIDTH, 0);
            }
            for (int y = 0; y < FACE_PIXELS_HEIGHT; y++) {
                for (int x = 0; x < FACE_PIXELS_WIDTH; x++) {
                    int index = x + y * FACE_PIXELS_WIDTH;
                    int base = ARGB.opaque(ARGB.srgbLerp(glow[index], header, waves[x]));
                    int color = ARGB.opaque(ARGB.srgbLerp(mark[index], base, waves[x]));
                    region[x + y * REGION_WIDTH] = color;
                    region[BACK_OFFSET + x + y * REGION_WIDTH] = color;
                }
            }
            return region;
        }

        private static float[] logoMask(int[] logo) {
            float[] mask = new float[FACE_PIXELS_WIDTH * FACE_PIXELS_HEIGHT];
            float logoWidth = FACE_PIXELS_WIDTH * LOGO_FILL;
            float logoHeight = logoWidth * LOGO_HEIGHT / LOGO_WIDTH;
            drawLogo(mask, FACE_PIXELS_WIDTH, FACE_PIXELS_HEIGHT, logo, (FACE_PIXELS_WIDTH - logoWidth) / 2,
                    (FACE_PIXELS_HEIGHT - logoHeight) / 2, logoWidth, logoHeight);
            return mask;
        }

        private static float[] glowMask() {
            int paddedWidth = FACE_PIXELS_WIDTH + GLOW_PADDING * 2;
            int paddedHeight = FACE_PIXELS_HEIGHT + GLOW_PADDING * 2;
            float[] outside = new float[paddedWidth * paddedHeight];
            Arrays.fill(outside, 1);
            for (int y = 0; y < FACE_PIXELS_HEIGHT; y++) {
                Arrays.fill(outside, GLOW_PADDING + (y + GLOW_PADDING) * paddedWidth,
                        GLOW_PADDING + FACE_PIXELS_WIDTH + (y + GLOW_PADDING) * paddedWidth, 0);
            }
            float[] glow = blur(outside, paddedWidth, paddedHeight, GLOW_RADIUS);
            float[] line = blur(outside, paddedWidth, paddedHeight, RIM_RADIUS);
            float[] mask = new float[FACE_PIXELS_WIDTH * FACE_PIXELS_HEIGHT];
            for (int y = 0; y < FACE_PIXELS_HEIGHT; y++) {
                for (int x = 0; x < FACE_PIXELS_WIDTH; x++) {
                    int padded = x + GLOW_PADDING + (y + GLOW_PADDING) * paddedWidth;
                    float rim = Math.clamp((line[padded] - 0.14f) / 0.1f, 0, 1);
                    mask[x + y * FACE_PIXELS_WIDTH] = Math.min(1, Math.max(rim, glow[padded] * GLOW_STRENGTH));
                }
            }
            return mask;
        }
    }

    private static final class Clip {
        private static final int BLEND_STEPS = 32;
        private final ClientAsset.Texture asset;
        private final TextureResources texture;
        private final NativeImage target;
        private final int[] sheet;
        private final int sheetWidth;
        private final int columns;
        private final int frames;
        private int shown = -1;

        private Clip(ClientAsset.Texture asset, TextureResources texture, NativeImage target, NativeImage sheet, int columns, int frames) {
            this.asset = asset;
            this.texture = texture;
            this.target = target;
            this.sheet = sheet.getPixels();
            this.sheetWidth = sheet.getWidth();
            this.columns = columns;
            this.frames = frames;
            sheet.close();
        }

        private void show(double position) {
            int frame = (int) position % frames;
            int mix = (int) ((position - Math.floor(position)) * BLEND_STEPS);
            int key = frame * BLEND_STEPS + mix;
            if (key == shown) return;
            shown = key;
            int next = (frame + 1) % frames;
            int fromX = frame % columns * FACE_WIDTH;
            int fromY = frame / columns * FACE_HEIGHT;
            int toX = next % columns * FACE_WIDTH;
            int toY = next / columns * FACE_HEIGHT;
            for (int y = 0; y < FACE_HEIGHT; y++) {
                int fromRow = (fromY + y) * sheetWidth + fromX;
                int toRow = (toY + y) * sheetWidth + toX;
                for (int x = 0; x < FACE_WIDTH; x++) {
                    int color = blend(sheet[fromRow + x], sheet[toRow + x], mix);
                    target.setPixel(SCALE + x, SCALE + y, color);
                    target.setPixel(12 * SCALE + x, SCALE + y, color);
                }
            }
            target.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture.texture());
        }

        private static int blend(int from, int to, int mix) {
            int keep = BLEND_STEPS - mix;
            int result = 0;
            for (int shift = 0; shift < 32; shift += 8) {
                int channel = ((from >>> shift & 0xFF) * keep + (to >>> shift & 0xFF) * mix) / BLEND_STEPS;
                result |= channel << shift;
            }
            return result;
        }
    }

}
