package cc.swelink.renderer;

import cc.swelink.Paradox;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;

public final class GlowParticles {
    public enum Shape {
        STAR("Star"),
        FIREFLY("Firefly"),
        TRIANGLE("Triangle"),
        SQUARE("Square"),
        DIAMOND("Diamond"),
        HEXAGON("Hexagon");

        public final String title;
        private final RenderType renderType;

        Shape(String title) {
            this.title = title;
            Identifier id = Paradox.id("icons/hud/" + name().toLowerCase() + ".png");
            renderType = RenderType.create("paradox_glow_" + name().toLowerCase(),
                    RenderSetup.builder(RenderPipeline.builder()
                            .withLocation(Paradox.id("pipeline/glow_" + name().toLowerCase()))
                            .withVertexShader(Identifier.withDefaultNamespace("core/position_tex_color"))
                            .withFragmentShader(Paradox.id("core/target_crosshair"))
                            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                            .withPrimitiveTopology(PrimitiveTopology.QUADS)
                            .withDepthStencilState(Optional.empty()).withCull(false)
                            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).build())
                            .withTexture("Sampler0", id,
                                    () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
                            .createRenderSetup());
        }

        public static String[] titles() {
            return Arrays.stream(values()).map(shape -> shape.title).toArray(String[]::new);
        }

        public static Shape named(String title) {
            for (Shape shape : values()) if (shape.title.equals(title)) return shape;
            return STAR;
        }
    }

    private static final float LIFETIME = 2.2f;
    private static final float FADE_START = 0.65f;
    private static final float POP_TIME = 0.12f;
    private static final float DRAG = 1.5f;
    private static final double SURFACE_GAP = 0.01;

    private final List<Particle> particles = new ArrayList<>();
    private final FrameClock clock = new FrameClock();
    private ClientLevel level;

    public void spawn(ClientLevel world, Vec3 start, int amount, float speed, float size, float gravity,
                      List<Shape> shapes) {
        spawn(world, start, amount, speed, size, gravity, shapes, () -> 0);
    }

    public void spawn(ClientLevel world, Vec3 start, int amount, float speed, float size, float gravity,
                      List<Shape> shapes, IntSupplier colors) {
        if (shapes.isEmpty()) return;
        if (level != world) {
            particles.clear();
            level = world;
        }
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < amount; i++) {
            double yaw = random.nextDouble(Math.PI * 2);
            double pitch = Math.asin(random.nextDouble(-0.4, 1));
            var direction = new Vec3(Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch),
                    Math.sin(yaw) * Math.cos(pitch));
            particles.add(new Particle(shapes.get(random.nextInt(shapes.size())), start,
                    direction.scale(speed * random.nextFloat(0.5f, 1.2f)), gravity,
                    LIFETIME * random.nextFloat(0.75f, 1.25f), random.nextFloat((float) Math.PI * 2),
                    random.nextFloat(-6, 6), size * random.nextFloat(0.7f, 1.2f) / 2, colors.getAsInt()));
        }
    }

    public void clear() {
        particles.clear();
        clock.reset();
    }

    public void submit(PoseStack pose, LevelRenderState state, SubmitNodeCollector collector) {
        float delta = clock.nextDelta();
        if (particles.isEmpty()) {
            clock.reset();
            return;
        }
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null || client.level != level) {
            particles.clear();
            return;
        }
        float damping = (float) Math.exp(-DRAG * delta);
        particles.removeIf(particle -> {
            particle.age += delta;
            if (!particle.grounded) move(client, particle, delta, damping);
            return particle.age >= particle.lifetime;
        });
        if (particles.isEmpty() || state.cameraRenderState.isPanoramicMode) return;
        var camera = state.cameraRenderState.pos;
        var rightVector = new Vector3f(1, 0, 0).rotate(state.cameraRenderState.orientation);
        var upVector = new Vector3f(0, 1, 0).rotate(state.cameraRenderState.orientation);
        int theme = ThemeColors.primary();
        for (Shape shape : Shape.values()) {
            collector.submitCustomGeometry(pose, shape.renderType, (transform, vertices) -> {
                var matrix = transform.pose();
                for (var particle : particles) {
                    if (particle.shape != shape) continue;
                    float progress = particle.age / particle.lifetime;
                    float fade = 1 - FrameClock.smoothStep(
                            Math.clamp((progress - FADE_START) / (1 - FADE_START), 0, 1));
                    float half = particle.radius * FrameClock.smoothStep(Math.min(particle.age / POP_TIME, 1));
                    if (half <= 0) continue;
                    var center = particle.position.subtract(camera);
                    float cos = (float) Math.cos(particle.rotation) * half;
                    float sin = (float) Math.sin(particle.rotation) * half;
                    var right = new Vector3f(rightVector).mul(cos).add(new Vector3f(upVector).mul(sin));
                    var up = new Vector3f(upVector).mul(cos).sub(new Vector3f(rightVector).mul(sin));
                    int tint = ARGB.multiplyAlpha(particle.color == 0 ? theme : particle.color, fade);
                    corner(vertices, matrix, center, right, up, -1, 1, 0, 0, tint);
                    corner(vertices, matrix, center, right, up, -1, -1, 0, 1, tint);
                    corner(vertices, matrix, center, right, up, 1, -1, 1, 1, tint);
                    corner(vertices, matrix, center, right, up, 1, 1, 1, 0, tint);
                }
            });
        }
    }

    private static void move(Minecraft client, Particle particle, float delta, float damping) {
        particle.velocity = particle.velocity.scale(damping).add(0, -particle.gravity * delta, 0);
        particle.rotation += particle.spin * delta;
        var foot = new Vec3(0, particle.radius, 0);
        var from = particle.position.subtract(foot);
        var to = from.add(particle.velocity.scale(delta));
        var hit = client.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                client.player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            particle.position = to.add(foot);
            return;
        }
        var normal = Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i());
        particle.position = hit.getLocation().add(normal.scale(SURFACE_GAP)).add(foot);
        if (hit.getDirection() == Direction.UP) {
            particle.grounded = true;
            particle.velocity = Vec3.ZERO;
            return;
        }
        particle.velocity = particle.velocity.subtract(normal.scale(particle.velocity.dot(normal))).scale(0.5);
    }

    private static void corner(VertexConsumer vertices, Matrix4f matrix, Vec3 center, Vector3f right, Vector3f up,
                               float x, float y, float u, float v, int color) {
        vertices.addVertex(matrix, (float) center.x + right.x * x + up.x * y,
                (float) center.y + right.y * x + up.y * y,
                (float) center.z + right.z * x + up.z * y).setColor(color).setUv(u, v);
    }

    private static final class Particle {
        private final Shape shape;
        private Vec3 position;
        private Vec3 velocity;
        private final float gravity;
        private final float lifetime;
        private float rotation;
        private final float spin;
        private final float radius;
        private float age;
        private boolean grounded;
        private final int color;

        private Particle(Shape shape, Vec3 position, Vec3 velocity, float gravity, float lifetime, float rotation,
                         float spin, float radius, int color) {
            this.shape = shape;
            this.position = position;
            this.velocity = velocity;
            this.gravity = gravity;
            this.lifetime = lifetime;
            this.rotation = rotation;
            this.spin = spin;
            this.radius = radius;
            this.color = color;
        }
    }
}
