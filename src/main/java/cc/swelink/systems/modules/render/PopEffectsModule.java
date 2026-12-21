package cc.swelink.systems.modules.render;

import cc.swelink.renderer.AccentSettings;
import cc.swelink.renderer.GlowParticles;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.SecondsSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class PopEffectsModule extends Module {
    private final boolean Bypass = true;

    private final IntSetting amount = addSetting(new IntSetting("Amount", 20, 1, 60));
    private final IntSetting speed = addSetting(new IntSetting("Speed", 35, 1, 100));
    private final IntSetting size = addSetting(new IntSetting("Size", 30, 5, 100));
    private final IntSetting gravity = addSetting(new IntSetting("Gravity", 6, 0, 30));
    private final SecondsSetting duration = addSetting(new SecondsSetting("Duration", 22, 5, 100));
    private final ModeSetting effect = addSetting(new ModeSetting("Effect", "Star", GlowParticles.Shape.titles()));
    private final AccentSettings colors = new AccentSettings(this::addSetting);
    private final GlowParticles particles = new GlowParticles();

    public PopEffectsModule() {
        super("PopEffects", "Replaces totem pop particles", Category.RENDER);
    }

    public void pop(Entity entity) {
        var client = Minecraft.getInstance();
        if (client.level == null) return;
        particles.spawn(client.level, entity.getBoundingBox().getCenter(), amount.get(), speed.get() / 10f,
                size.get() / 100f, gravity.get(),
                List.of(GlowParticles.Shape.named(effect.get())), (float) duration.seconds(),
                PopEffectsModule::totemColor);
    }

    private static int totemColor() {
        var random = ThreadLocalRandom.current();
        return random.nextInt(4) == 0
                ? ARGB.colorFromFloat(1, 0.6f + random.nextFloat() * 0.2f, 0.6f + random.nextFloat() * 0.3f,
                random.nextFloat() * 0.2f)
                : ARGB.colorFromFloat(1, 0.1f + random.nextFloat() * 0.2f, 0.4f + random.nextFloat() * 0.3f,
                random.nextFloat() * 0.2f);
    }

    public void submit(PoseStack pose, LevelRenderState state, SubmitNodeCollector collector) {
        particles.submit(pose, state, collector, colors.primary());
    }

    @Override
    protected void onDisable() {
        particles.clear();
    }
}
