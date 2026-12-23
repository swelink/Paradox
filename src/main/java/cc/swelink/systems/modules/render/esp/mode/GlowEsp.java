package cc.swelink.systems.modules.render.esp.mode;

import cc.swelink.Paradox;
import cc.swelink.renderer.TargetEspRenderer;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.systems.modules.render.esp.EspModule;
import cc.swelink.utils.render.GlowSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class GlowEsp extends EspMode {
    public static final Identifier POST_EFFECT = Paradox.id("esp_glow");
    private static final double HALF_SIZE_DISTANCE = 8;
    private static final int SCALE_LEVELS = 63;
    private final GlowSettings glow = new GlowSettings(this::add, () -> true, 12);
    private final BooleanSetting hurt = add(new BooleanSetting("Hurt flash", true));

    public GlowEsp(EspModule module) {
        super(module, "Glow");
    }

    public int color(Entity entity, float partialTicks) {
        int color = module.color();
        return color(hurt.get() ? TargetEspRenderer.hurtColor(entity, color, partialTicks) : color,
                entity.getPosition(partialTicks).add(0, entity.getBbHeight() / 2, 0));
    }

    public static int color(int color, Vec3 center) {
        var camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
        double distance = center.distanceTo(camera);
        int level = (int) Math.round(HALF_SIZE_DISTANCE / (HALF_SIZE_DISTANCE + distance) * SCALE_LEVELS);
        return tag(color) & 0xFFFFF8F8 | (level >> 3) << 8 | level & 7;
    }

    private static int tag(int color) {
        int red = color >>> 16 & 255;
        if (red % 85 == 0) {
            red = red == 255 ? 254 : red + 1;
        }
        return color & 0xFF00FFFF | red << 16;
    }

    public void configure(PostChain chain) {
        if (chain != null && POST_EFFECT.equals(chain.id())) {
            glow.configure(chain, 0xFFFFFF);
        }
    }
}
