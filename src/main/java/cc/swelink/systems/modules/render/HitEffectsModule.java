package cc.swelink.systems.modules.render;

import cc.swelink.events.AttackEvent;
import cc.swelink.events.EventHandler;
import cc.swelink.events.IncomingPacketEvent;
import cc.swelink.renderer.AccentSettings;
import cc.swelink.renderer.GlowParticles;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.SecondsSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class HitEffectsModule extends Module {
    private final boolean Bypass = true;

    private static final double REACH = 8;
    private static final long CRIT_WINDOW = 1_000_000_000L;

    private final ModeSetting origin = addSetting(new ModeSetting("Origin", "Hit", "Hit", "Center"));
    private final IntSetting amount = addSetting(new IntSetting("Amount", 8, 1, 40));
    private final IntSetting speed = addSetting(new IntSetting("Speed", 25, 1, 100));
    private final IntSetting size = addSetting(new IntSetting("Size", 30, 5, 100));
    private final IntSetting gravity = addSetting(new IntSetting("Gravity", 6, 0, 30));
    private final SecondsSetting duration = addSetting(new SecondsSetting("Duration", 22, 5, 100));
    private final ModeSetting effect = addSetting(new ModeSetting("Effect", "Star", GlowParticles.Shape.titles()));
    private final BooleanSetting onlyCrits = addSetting(new BooleanSetting("Only crits", false));
    private final AccentSettings colors = new AccentSettings(this::addSetting);
    private final GlowParticles particles = new GlowParticles();
    private final Map<Integer, Pending> pending = new HashMap<>();

    public HitEffectsModule() {
        super("HitEffects", "Stars burst out of hit entities", Category.RENDER);
    }

    @EventHandler(priority = 0)
    private void onAttack(AttackEvent event) {
        var client = event.client();
        if (client.level == null || client.player == null
                || !(client.level.getEntity(event.entityId()) instanceof LivingEntity entity)) return;
        Vec3 start = origin.get().equals("Hit") ? hitPoint(client, entity) : entity.getBoundingBox().getCenter();
        if (!onlyCrits.get()) {
            burst(client, start);
            return;
        }
        long now = System.nanoTime();
        pending.values().removeIf(entry -> now - entry.time > CRIT_WINDOW);
        pending.put(entity.getId(), new Pending(start.subtract(entity.position()), now));
    }

    @EventHandler(priority = 0)
    private void onIncomingPacket(IncomingPacketEvent event) {
        if (!(event.packet() instanceof ClientboundAnimatePacket packet)
                || packet.getAction() != ClientboundAnimatePacket.CRITICAL_HIT) return;
        var entry = pending.remove(packet.getId());
        var client = Minecraft.getInstance();
        if (entry == null || System.nanoTime() - entry.time > CRIT_WINDOW || client.level == null) return;
        var entity = client.level.getEntity(packet.getId());
        if (entity != null) burst(client, entity.position().add(entry.offset));
    }

    private void burst(Minecraft client, Vec3 start) {
        particles.spawn(client.level, start, amount.get(), speed.get() / 10f, size.get() / 100f, gravity.get(),
                List.of(GlowParticles.Shape.named(effect.get())), (float) duration.seconds(), () -> 0);
    }

    private static Vec3 hitPoint(Minecraft client, Entity entity) {
        if (client.hitResult instanceof EntityHitResult hit && hit.getEntity() == entity) return hit.getLocation();
        var eye = client.player.getEyePosition();
        var box = entity.getBoundingBox();
        return box.clip(eye, eye.add(client.player.getLookAngle().scale(REACH))).orElseGet(() -> new Vec3(
                Math.clamp(eye.x, box.minX, box.maxX),
                Math.clamp(eye.y, box.minY, box.maxY),
                Math.clamp(eye.z, box.minZ, box.maxZ)));
    }

    public void submit(PoseStack pose, LevelRenderState state, SubmitNodeCollector collector) {
        particles.submit(pose, state, collector, colors.primary());
    }

    @Override
    protected void onDisable() {
        particles.clear();
        pending.clear();
    }

    private record Pending(Vec3 offset, long time) {
    }
}
