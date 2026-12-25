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
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.ThreadLocalRandom;

public final class ParticlesModule extends Module {
    private final boolean Bypass = true;

    private static final String RAIN = "Rain";
    private static final String FLOAT = "Float";
    private static final String RISE = "Rise";
    private static final String SHOOTING_STARS = "Shooting Stars";
    private static final double RADIUS = 128;
    private static final double HEIGHT = 48;
    private static final double LIFT = 8;
    private static final double RAIN_LIFT = 20;
    private static final double NEAR_BIAS = 1.5;
    private static final double FLOAT_SPEED = 0.15;
    private static final double RISE_SPEED = 0.3;
    private static final double SWAY = 0.06;
    private static final float LIFETIME = 5;
    private static final float TICKS_PER_SECOND = 20;
    private static final double STAR_RADIUS = 80;
    private static final double STAR_MIN_HEIGHT = 35;
    private static final double STAR_MAX_HEIGHT = 70;
    private static final double STAR_SPEED = 12;
    private static final double STAR_DROP = 0.35;
    private static final float STAR_SCALE = 16;
    private static final float STAR_TAIL = 90;
    private static final float STAR_LIFETIME = 1.4f;
    private static final float STAR_WHITENESS = 0.7f;
    private static final float STAR_RARITY = 2000;

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", RAIN, RAIN, FLOAT, RISE, SHOOTING_STARS));
    private final ModeSetting effect = addSetting(new ModeSetting("Effect", "Star", GlowParticles.Shape.titles()));
    private final IntSetting amount = addSetting(new IntSetting("Amount", 2000, 50, 5000));
    private final IntSetting speed = addSetting(new IntSetting("Speed", 25, 1, 100));
    private final IntSetting size = addSetting(new IntSetting("Size", 20, 5, 100));
    private final AccentSettings colors = new AccentSettings(this::addSetting);
    private final GlowParticles particles = new GlowParticles(true);

    public ParticlesModule() {
        super("Particles", "Fills the air with particles", Category.RENDER);
    }

    @Override
    protected void onDisable() {
        particles.clear();
    }

    public void submit(PoseStack pose, LevelRenderState state, SubmitNodeCollector collector) {
        particles.submit(pose, state, collector, colors.primary());
    }

    @EventHandler(priority = 0)
    private void onPreTick(PreTickEvent event) {
        spawn(event.client());
    }

    private void spawn(Minecraft client) {
        if (client.level == null || client.player == null) return;
        if (mode.get().equals(SHOOTING_STARS)) {
            spawnStar(client);
            return;
        }
        var shape = GlowParticles.Shape.named(effect.get());
        var center = client.gameRenderer.mainCamera().position();
        float rate = amount.get() / (LIFETIME * TICKS_PER_SECOND);
        int count = (int) (rate + ThreadLocalRandom.current().nextFloat());
        for (int i = 0; i < count; i++) {
            var start = center.add(offset());
            if (!client.level.getBlockState(BlockPos.containing(start)).isAir()) continue;
            particles.drift(client.level, start, velocity(), size.get() / 100f, shape, LIFETIME, 0, 0);
        }
    }

    private void spawnStar(Minecraft client) {
        var random = ThreadLocalRandom.current();
        if (random.nextFloat() >= amount.get() / (STAR_RARITY * TICKS_PER_SECOND)) return;
        var start = client.gameRenderer.mainCamera().position().add(random.nextDouble(-STAR_RADIUS, STAR_RADIUS),
                random.nextDouble(STAR_MIN_HEIGHT, STAR_MAX_HEIGHT), random.nextDouble(-STAR_RADIUS, STAR_RADIUS));
        double yaw = random.nextDouble(Math.PI * 2);
        var velocity = new Vec3(Math.cos(yaw), -STAR_DROP, Math.sin(yaw)).scale(STAR_SPEED * speed.get() / 5.0);
        float scale = size.get() / 100f;
        particles.drift(client.level, start, velocity, scale * STAR_SCALE, GlowParticles.Shape.named(effect.get()),
                STAR_LIFETIME, scale * STAR_TAIL, ARGB.srgbLerp(STAR_WHITENESS, colors.primary(), 0xFFFFFFFF));
    }

    private Vec3 offset() {
        var random = ThreadLocalRandom.current();
        double yaw = random.nextDouble(Math.PI * 2);
        double distance = RADIUS * Math.pow(random.nextDouble(), NEAR_BIAS);
        double height = HEIGHT * Math.pow(random.nextDouble(), NEAR_BIAS) * (random.nextBoolean() ? 1 : -1);
        double lift = mode.get().equals(RAIN) ? RAIN_LIFT : LIFT;
        return new Vec3(Math.cos(yaw) * distance, height + lift, Math.sin(yaw) * distance);
    }

    private Vec3 velocity() {
        var random = ThreadLocalRandom.current();
        var direction = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian());
        var motion = switch (mode.get()) {
            case FLOAT -> direction.normalize().scale(FLOAT_SPEED);
            case RISE -> new Vec3(direction.x * SWAY, RISE_SPEED, direction.z * SWAY);
            default -> new Vec3(direction.x * SWAY, -1, direction.z * SWAY);
        };
        return motion.scale(speed.get() / 5.0);
    }
}
