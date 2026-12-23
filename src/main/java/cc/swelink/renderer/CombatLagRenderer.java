package cc.swelink.renderer;

import cc.swelink.Paradox;
import cc.swelink.systems.modules.combat.BacktrackModule;
import cc.swelink.systems.modules.combat.FakeLagModule;
import cc.swelink.systems.modules.combat.KnockbackDelayModule;
import cc.swelink.utils.network.ServerEntityTracker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class CombatLagRenderer {
    private static final RenderType BOX = RenderType.create("paradox_combat_lag_box",
            RenderSetup.nonOitBuilder(RenderPipeline.builder(Pipelines.LIGHTNING_SNIPPET)
                    .withLocation(Paradox.id("pipeline/combat_lag_box"))
                    .withDepthStencilState(Optional.empty()).withCull(false)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).build()).createRenderSetup());
    private static final RenderPipeline GHOST = RenderPipeline.builder(Pipelines.ENTITY_SNIPPET)
            .withLocation(Paradox.id("pipeline/combat_lag_ghost"))
            .withFragmentShader(Paradox.id("core/combat_lag_ghost"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).build();
    private static final RenderPipeline FLAT_GHOST = RenderPipeline.builder(Pipelines.ENTITY_SNIPPET)
            .withLocation(Paradox.id("pipeline/flat_ghost"))
            .withFragmentShader(Paradox.id("core/combat_lag_ghost"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("FLAT")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).build();
    private static final Map<Identifier, RenderType> GHOST_TYPES = new HashMap<>();
    private static final RenderPipeline FLAT_GHOST_DEPTH = RenderPipeline.builder(Pipelines.ENTITY_SNIPPET)
            .withLocation(Paradox.id("pipeline/flat_ghost_depth"))
            .withFragmentShader(Paradox.id("core/combat_lag_ghost"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("FLAT")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(new ColorTargetState(Optional.empty(), 0)).build();
    private static final Map<Identifier, RenderType> FLAT_GHOST_TYPES = new HashMap<>();
    private static final Map<Identifier, RenderType> FLAT_GHOST_DEPTH_TYPES = new HashMap<>();
    public static final int GHOST_COLOR = ARGB.white(191);
    private static final int GHOST_BOX_COLOR = ARGB.white(60);
    private static final Identifier OPAQUE_TEXTURE = Identifier.withDefaultNamespace("textures/block/white_concrete.png");
    private static final int[][] FACES = {
            {0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1},
            {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}
    };

    private static EntityRenderState ghost;
    private static int ghostColor = GHOST_COLOR;
    private static boolean flatGhost;

    private CombatLagRenderer() {
    }

    public static void submit(PoseStack pose, LevelRenderState state, SubmitNodeCollector collector) {
        if (state.cameraRenderState.isPanoramicMode) return;
        var client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var backtrack = Paradox.MODULES.get(BacktrackModule.class);
        var backtracked = backtrack.ghost(client);
        if (backtracked != null) {
            var tracked = backtrack.serverState(backtracked);
            if (tracked != null) submitTracked(client, backtracked, tracked, partialTick, backtrack.ghostBox(), pose, state, collector);
            else submitGhost(client, client.getEntityRenderDispatcher().extractEntity(backtracked, partialTick),
                    backtrack.serverPosition(backtracked), backtrack.ghostBox(), pose, state, collector);
        }
        var fakeLag = Paradox.MODULES.get(FakeLagModule.class);
        var fakeLagPosition = fakeLag.ghostPosition(client);
        if (fakeLagPosition != null) {
            var snapshot = fakeLag.ghostState(partialTick);
            submitGhost(client, snapshot != null ? snapshot : client.getEntityRenderDispatcher().extractEntity(client.player, partialTick),
                    fakeLagPosition, fakeLag.ghostBox(), pose, state, collector);
        }
        var knockbackDelay = Paradox.MODULES.get(KnockbackDelayModule.class);
        knockbackDelay.ghosts(client).forEach((player, tracked) ->
                submitTracked(client, player, tracked, partialTick, knockbackDelay.ghostBox(), pose, state, collector));
    }

    private static void submitTracked(Minecraft client, Player player, ServerEntityTracker.Tracked tracked, float partialTick,
                                      boolean box, PoseStack pose, LevelRenderState level, SubmitNodeCollector collector) {
        var state = client.getEntityRenderDispatcher().extractEntity(player, partialTick);
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = tracked.bodyRot(partialTick);
            living.yRot = Mth.wrapDegrees(tracked.headYaw(partialTick) - living.bodyRot);
            living.xRot = tracked.xRot(partialTick);
            living.walkAnimationPos = tracked.walkPosition(partialTick);
            living.walkAnimationSpeed = tracked.walkSpeed(partialTick);
        }
        submitGhost(client, state, tracked.shownPosition(partialTick), box, pose, level, collector);
    }

    public static void submitFlatGhost(EntityRenderState state, Vec3 position, int color, PoseStack pose,
                                       LevelRenderState level, SubmitNodeCollector collector) {
        ghostColor = color;
        flatGhost = true;
        try {
            submitGhost(Minecraft.getInstance(), state, position, false, pose, level, collector);
        } finally {
            ghostColor = GHOST_COLOR;
            flatGhost = false;
        }
    }

    private static void submitGhost(Minecraft client, EntityRenderState state, Vec3 position, boolean box, PoseStack pose,
                                    LevelRenderState level, SubmitNodeCollector collector) {
        if (box) {
            float half = state.boundingBoxWidth / 2;
            drawBox(new AABB(position.x - half, position.y, position.z - half,
                    position.x + half, position.y + state.boundingBoxHeight, position.z + half), GHOST_BOX_COLOR, pose, level, collector);
            return;
        }
        var dispatcher = client.getEntityRenderDispatcher();
        state.displayFireAnimation = false;
        state.outlineColor = EntityRenderState.NO_OUTLINE;
        state.nameTag = null;
        state.scoreText = null;
        state.leashStates = null;
        state.shadowPieces.clear();
        var camera = level.cameraRenderState.pos;
        ghost = state;
        try {
            dispatcher.submit(state, level.cameraRenderState, position.x - camera.x, position.y - camera.y,
                    position.z - camera.z, pose, collector);
        } finally {
            ghost = null;
        }
    }

    public static int ghostColor() {
        return ghostColor;
    }

    public static boolean isGhost(Object state) {
        return state != null && state == ghost;
    }

    public static boolean isFlatGhost() {
        return flatGhost;
    }

    public static RenderType flatGhostDepthType(Identifier texture) {
        return FLAT_GHOST_DEPTH_TYPES.computeIfAbsent(texture, id -> RenderType.create("paradox_flat_ghost_depth",
                RenderSetup.nonOitBuilder(FLAT_GHOST_DEPTH).withTexture("Sampler0", id).useLightmap().useOverlay().createRenderSetup()));
    }

    public static RenderType ghostType(Identifier texture) {
        if (flatGhost) {
            return FLAT_GHOST_TYPES.computeIfAbsent(texture, id -> RenderType.create("paradox_flat_ghost",
                    RenderSetup.nonOitBuilder(FLAT_GHOST).withTexture("Sampler0", id).useLightmap().useOverlay().sortOnUpload().createRenderSetup()));
        }
        return GHOST_TYPES.computeIfAbsent(texture, id -> RenderType.create("paradox_combat_lag_ghost",
                RenderSetup.nonOitBuilder(GHOST).withTexture("Sampler0", id).useLightmap().useOverlay().sortOnUpload().createRenderSetup()));
    }

    public static void drawBox(AABB box, int fill, PoseStack pose, LevelRenderState state, SubmitNodeCollector collector) {
        drawBox(box, fill, BOX, pose, state, collector);
    }

    public static void outlineBox(AABB box, int color, PoseStack pose, LevelRenderState state, SubmitNodeCollector collector) {
        drawBox(box, color, RenderTypes.outline(OPAQUE_TEXTURE), pose, state, collector);
    }

    private static void drawBox(AABB box, int fill, RenderType type, PoseStack pose, LevelRenderState state,
                                SubmitNodeCollector collector) {
        if (box == null) return;
        var camera = state.cameraRenderState.pos;
        var corners = new Vec3[8];
        for (int index = 0; index < corners.length; index++) {
            corners[index] = new Vec3((index & 1) == 0 ? box.minX : box.maxX,
                    (index & 2) == 0 ? box.minY : box.maxY,
                    (index & 4) == 0 ? box.minZ : box.maxZ).subtract(camera);
        }
        collector.submitCustomGeometry(pose, type, (transform, vertices) -> {
            var matrix = transform.pose();
            for (var face : FACES) {
                for (int index : face) vertex(vertices, matrix, corners[index], fill);
            }
        });
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix, Vec3 point, int color) {
        vertices.addVertex(matrix, (float) point.x, (float) point.y, (float) point.z).setUv(0.5f, 0.5f).setColor(color);
    }
}
