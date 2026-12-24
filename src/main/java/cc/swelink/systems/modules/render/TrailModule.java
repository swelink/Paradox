package cc.swelink.systems.modules.render;

import cc.swelink.renderer.AccentSettings;
import cc.swelink.renderer.GlowParticles;
import cc.swelink.renderer.HandShaderRenderer;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.render.GlowSettings;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

public final class TrailModule extends Module {
    private final boolean Bypass = true;

    private static final String NORMAL = "Normal";
    private static final String SHADER = "Shader";
    private static final double MIN_MOVE = 0.05;
    private static final double MAX_MOVE = 8;
    private static final float OPACITY = 0.6f;

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", NORMAL, NORMAL, SHADER));
    private final IntSetting length = addSetting(new IntSetting("Trail length", 25, 10, 40));
    private final IntSetting height = addSetting(new IntSetting("Height", 100, 5, 200));
    private final IntSetting position = addSetting(new IntSetting("Position", 0, -100, 100));
    private final AccentSettings colors = new AccentSettings(this::addSetting);
    private final GlowSettings glow = new GlowSettings(this::addSetting, this::shader, 12);

    private final HandShaderRenderer renderer = new HandShaderRenderer();
    private final List<Point> points = new ArrayList<>();
    private LocalPlayer player;

    public TrailModule() {
        super("Trail", "Leaves a trail behind you", Category.RENDER);
    }

    @Override
    protected void onDisable() {
        points.clear();
        player = null;
        renderer.requestRelease();
    }

    public void submit(PoseStack pose, LevelRenderState state, SubmitNodeCollector collector) {
        if (!isEnabled() || state.cameraRenderState.isPanoramicMode) return;
        track(Minecraft.getInstance(), state.worldPartialTicks);
        if (shader() || points.size() < 2) return;
        var camera = state.cameraRenderState.pos;
        collector.submitCustomGeometry(pose, GlowParticles.TAIL,
                (transform, vertices) -> ribbon(vertices, transform.pose(), camera, 0, 1));
    }

    public void render(CameraRenderState camera, FeatureRenderDispatcher dispatcher, RenderTarget output,
                       GraphicsResourceAllocator allocator) {
        if (!isEnabled() || !shader() || camera.isPanoramicMode || points.size() < 2) return;
        var storage = new SubmitNodeStorage();
        storage.submitCustomGeometry(new PoseStack(), RenderTypes.lightning(), (transform, vertices) -> {
            ribbon(vertices, transform.pose(), camera.pos, 0, 1);
            ribbon(vertices, transform.pose(), camera.pos, 1, 0);
        });
        renderer.renderWorld(camera, dispatcher, storage, output, allocator,
                chain -> glow.configure(chain, colors.primary()));
    }

    public void close() {
        renderer.close();
    }

    private boolean shader() {
        return mode.get().equals(SHADER);
    }

    private void track(Minecraft client, float partialTicks) {
        if (client.player != player) {
            points.clear();
            player = client.player;
        }
        if (player == null) return;
        var position = player.getPosition(partialTicks);
        if (!points.isEmpty() && points.getLast().position().distanceTo(position) > MAX_MOVE) points.clear();
        int size = points.size();
        if (size > 1 && points.get(size - 2).position().distanceTo(position) < MIN_MOVE) points.removeLast();
        points.add(new Point(position, player.getBbHeight(), player.tickCount + (double) partialTicks));
        trimEnd(points.getLast().time() - length.get());
    }

    private void trimEnd(double cutoff) {
        while (points.size() > 1 && points.get(1).time() <= cutoff) points.removeFirst();
        var end = points.getFirst();
        if (points.size() < 2 || end.time() >= cutoff) return;
        var next = points.get(1);
        double progress = (cutoff - end.time()) / (next.time() - end.time());
        points.set(0, new Point(end.position().lerp(next.position(), progress),
                Mth.lerp((float) progress, end.height(), next.height()), cutoff));
    }

    private float life(Point point) {
        return Math.clamp(1 - (float) (points.getLast().time() - point.time()) / length.get(), 0, 1);
    }

    private void ribbon(VertexConsumer vertices, Matrix4f matrix, Vec3 camera, float from, float to) {
        int color = colors.primary();
        for (int i = 1; i < points.size(); i++) {
            var older = points.get(i - 1);
            var newer = points.get(i);
            float olderLife = life(older);
            float newerLife = life(newer);
            vertex(vertices, matrix, camera, older, from, olderLife, color);
            vertex(vertices, matrix, camera, older, to, olderLife, color);
            vertex(vertices, matrix, camera, newer, to, newerLife, color);
            vertex(vertices, matrix, camera, newer, from, newerLife, color);
        }
    }

    private void vertex(VertexConsumer vertices, Matrix4f matrix, Vec3 camera, Point point, float side, float life,
                        int color) {
        float lift = point.height() * (position.get() + side * height.get()) / 100;
        var base = point.position().subtract(camera);
        vertices.addVertex(matrix, (float) base.x, (float) base.y + lift, (float) base.z)
                .setColor(shader() ? color : ARGB.multiplyAlpha(color, OPACITY * life));
    }

    private record Point(Vec3 position, float height, double time) {
    }
}
