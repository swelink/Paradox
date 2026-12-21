package cc.swelink.systems.modules.render;

import cc.swelink.renderer.AccentSettings;
import cc.swelink.renderer.CombatLagRenderer;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class PopChamsModule extends Module {
    private final boolean Bypass = true;

    private static final long LIFETIME = 1_500_000_000L;
    private static final double RISE = 1.5;
    private final AccentSettings colors = new AccentSettings(this::addSetting);
    private final List<Ghost> ghosts = new ArrayList<>();

    public PopChamsModule() {
        super("PopChams", "Ghost rises where players pop", Category.RENDER);
    }

    public void pop(Entity entity) {
        var client = Minecraft.getInstance();
        if (entity == client.player) return;
        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var state = client.getEntityRenderDispatcher().extractEntity(entity, partialTick);
        if (state instanceof LivingEntityRenderState living) living.hasRedOverlay = false;
        ghosts.add(new Ghost(state, entity.getPosition(partialTick), System.nanoTime()));
    }

    public void submit(PoseStack pose, LevelRenderState state, SubmitNodeCollector collector) {
        if (ghosts.isEmpty()) return;
        long now = System.nanoTime();
        ghosts.removeIf(ghost -> now - ghost.start >= LIFETIME);
        if (state.cameraRenderState.isPanoramicMode) return;
        int accent = colors.primary();
        for (var ghost : ghosts) {
            float fade = 1 - (now - ghost.start) / (float) LIFETIME;
            int alpha = Math.round(ARGB.alpha(CombatLagRenderer.GHOST_COLOR) * fade);
            CombatLagRenderer.submitFlatGhost(ghost.state, ghost.position.add(0, RISE * (1 - fade * fade * fade), 0),
                    ARGB.color(alpha, accent), pose, state, collector);
        }
    }

    @Override
    protected void onDisable() {
        ghosts.clear();
    }

    private record Ghost(EntityRenderState state, Vec3 position, long start) {
    }
}
