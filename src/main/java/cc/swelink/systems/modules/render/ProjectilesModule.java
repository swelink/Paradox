package cc.swelink.systems.modules.render;

import cc.swelink.events.EventHandler;
import cc.swelink.events.PreTickEvent;
import cc.swelink.renderer.AccentSettings;
import cc.swelink.renderer.GlowParticles;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class ProjectilesModule extends Module {
    private final boolean Bypass = true;

    private static final double MIN_MOVE = 0.05;

    private final IntSetting amount = addSetting(new IntSetting("Amount", 3, 1, 20));
    private final IntSetting spread = addSetting(new IntSetting("Spread", 25, 0, 100));
    private final IntSetting size = addSetting(new IntSetting("Size", 20, 5, 100));
    private final IntSetting gravity = addSetting(new IntSetting("Gravity", 1, 0, 30));
    private final ModeSetting effect = addSetting(new ModeSetting("Effect", "Star", GlowParticles.Shape.titles()));
    private final AccentSettings colors = new AccentSettings(this::addSetting);
    private final GlowParticles particles = new GlowParticles();

    public ProjectilesModule() {
        super("Projectiles", "Leaves particles behind projectiles", Category.RENDER);
    }

    @EventHandler(priority = 0)
    private void onPreTick(PreTickEvent event) {
        var level = event.client().level;
        if (level == null) return;
        var shapes = List.of(GlowParticles.Shape.named(effect.get()));
        int count = amount.get();
        double radius = spread.get() / 100.0;
        var random = ThreadLocalRandom.current();
        for (var entity : level.entitiesForRendering()) {
            if (!(entity instanceof Projectile)) continue;
            var from = new Vec3(entity.xo, entity.yo, entity.zo);
            var to = entity.position();
            if (from.distanceToSqr(to) < MIN_MOVE * MIN_MOVE) continue;
            for (int i = 0; i < count; i++) {
                var offset = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian())
                        .normalize().scale(radius * Math.cbrt(random.nextDouble()));
                particles.spawn(level, from.lerp(to, (i + 1) / (double) count).add(offset), 1, 0,
                        size.get() / 100f, gravity.get(), shapes);
            }
        }
    }

    public void submit(PoseStack pose, LevelRenderState state, SubmitNodeCollector collector) {
        particles.submit(pose, state, collector, colors.primary());
    }

    @Override
    protected void onDisable() {
        particles.clear();
    }
}
