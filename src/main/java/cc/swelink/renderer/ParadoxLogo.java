package cc.swelink.renderer;

import cc.swelink.Paradox;

import net.minecraft.resources.Identifier;

public final class ParadoxLogo {
    public static final float ASPECT = 840 / 518f;
    private static final Identifier TEXTURE = Paradox.id("icons/paradox-logo.png");
    private static final float U0 = 92 / 1024f;
    private static final float V0 = 253 / 1024f;
    private static final float U1 = 932 / 1024f;
    private static final float V1 = 771 / 1024f;

    private ParadoxLogo() {
    }

    public static float width(float height) {
        return height * ASPECT;
    }

    public static void draw(Renderer2D renderer, float x, float y, float height, int tint) {
        renderer.textures.iconRegion(TEXTURE, x, y, width(height), height, U0, V0, U1, V1, tint);
    }
}
