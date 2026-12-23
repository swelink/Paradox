package cc.swelink.systems.modules.render;

import cc.swelink.events.EventHandler;
import cc.swelink.events.OverlayRenderEvent;
import cc.swelink.events.WorldRenderEvent;
import cc.swelink.renderer.AccentSettings;
import cc.swelink.renderer.CombatLagRenderer;
import cc.swelink.renderer.EspProjection;
import cc.swelink.renderer.Renderer2D;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.PercentSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.render.esp.mode.GlowEsp;
import cc.swelink.systems.modules.render.esp.mode.TwoDEsp;
import cc.swelink.utils.render.GlowSettings;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class BedEspModule extends Module {
    private final boolean Bypass = true;

    private static final String TWO_D = "2D";
    private static final String GLOW = "Glow";
    private static final String BOX = "Box";
    private static final int SCAN_TICKS = 20;
    private static final int SECTION_BLOCKS = 4096;
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", TWO_D, TWO_D, GLOW, BOX));
    private final AccentSettings colors = new AccentSettings(this::addSetting);
    private final IntSetting thickness = addSetting(new IntSetting("Box width", 1, 1, 4));
    private final PercentSetting fill = addSetting(new PercentSetting("Box fill", 10));
    private final GlowSettings glow = new GlowSettings(this::addSetting, () -> selected(GLOW), 12);
    private final PercentSetting opacity = addSetting(new PercentSetting("Box opacity", 18));
    private final Map<BlockPos, Bed> beds = new HashMap<>();
    private int ticks;

    public BedEspModule() {
        super("BedESP", "Highlights beds", Category.RENDER);
        thickness.visibleWhen(() -> selected(TWO_D));
        fill.visibleWhen(() -> selected(TWO_D));
        opacity.visibleWhen(() -> selected(BOX));
    }

    @Override
    protected void onDisable() {
        beds.clear();
    }

    @Override
    public void tick(Minecraft client) {
        if (client.level == null) return;
        beds.entrySet().removeIf(bed -> client.level.getBlockState(bed.getKey()) != bed.getValue().state());
        scan(client, client.level);
    }

    public boolean glowActive() {
        return isEnabled() && selected(GLOW);
    }

    public void configureGlow(PostChain chain) {
        if (chain != null) glow.configure(chain, 0xFFFFFF);
    }

    @EventHandler
    private void onWorldRender(WorldRenderEvent event) {
        if (!selected(TWO_D)) submit(event);
    }

    @EventHandler(priority = 20)
    private void onOverlayRender(OverlayRenderEvent event) {
        if (selected(TWO_D)) render(event.client(), event.graphics());
    }

    private boolean selected(String choice) {
        return mode.get().equals(choice);
    }

    private void scan(Minecraft client, ClientLevel level) {
        int radius = client.options.getEffectiveRenderDistance();
        int slice = ticks++ % SCAN_TICKS;
        var center = client.player.chunkPosition();
        for (int x = center.x() - radius; x <= center.x() + radius; x++) {
            if (Math.floorMod(x, SCAN_TICKS) != slice) continue;
            for (int z = center.z() - radius; z <= center.z() + radius; z++) {
                var chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk != null) scan(level, chunk, x << 4, z << 4);
            }
        }
    }

    private void scan(ClientLevel level, LevelChunk chunk, int chunkX, int chunkZ) {
        var sections = chunk.getSections();
        for (int index = 0; index < sections.length; index++) {
            var section = sections[index];
            if (section.hasOnlyAir() || !section.maybeHas(BedEspModule::isFoot)) continue;
            int sectionY = level.getSectionYFromSectionIndex(index) << 4;
            for (int block = 0; block < SECTION_BLOCKS; block++) {
                int x = block & 15;
                int y = block >> 8;
                int z = block >> 4 & 15;
                var state = section.getBlockState(x, y, z);
                if (isFoot(state)) add(level, new BlockPos(chunkX + x, sectionY + y, chunkZ + z), state);
            }
        }
    }

    private void add(ClientLevel level, BlockPos pos, BlockState state) {
        var parts = new ArrayList<>(parts(level, pos, state));
        var headPos = pos.relative(state.getValue(BedBlock.FACING));
        var head = level.getBlockState(headPos);
        if (head.getBlock() instanceof BedBlock) parts.addAll(parts(level, headPos, head));
        beds.put(pos, new Bed(state, parts, parts.stream().reduce(AABB::minmax).orElseThrow()));
    }

    private static List<AABB> parts(ClientLevel level, BlockPos pos, BlockState state) {
        return state.getShape(level, pos).move(pos).toAabbs();
    }

    private static boolean isFoot(BlockState state) {
        return state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.FOOT;
    }

    private void submit(WorldRenderEvent event) {
        var state = event.state();
        if (Minecraft.getInstance().gui.hud.isHidden() || state.cameraRenderState.isPanoramicMode) return;
        int color = colors.primary();
        for (var bed : beds.values()) {
            if (selected(BOX)) {
                CombatLagRenderer.drawBox(bed.bounds(), ARGB.multiplyAlpha(color, opacity.get() / 100f), event.pose(), state,
                        event.collector());
                continue;
            }
            int glowColor = GlowEsp.color(color, bed.bounds().getCenter());
            for (var part : bed.parts()) CombatLagRenderer.outlineBox(part, glowColor, event.pose(), state, event.collector());
        }
    }

    private void render(Minecraft client, GuiGraphicsExtractor graphics) {
        if (client.level == null || client.gui.hud.isHidden()) return;
        var camera = client.gameRenderer.mainCamera();
        var matrix = camera.getViewRotationProjectionMatrix(new Matrix4f());
        try (var renderer = new Renderer2D(graphics)) {
            for (var bed : beds.values()) {
                var bounds = EspProjection.project(bed.bounds(), camera.position(), matrix, graphics.guiWidth(), graphics.guiHeight());
                if (bounds != null) TwoDEsp.drawFrame(renderer, bounds.x(), bounds.y(), bounds.width(), bounds.height(),
                        colors.primary(), fill.get(), thickness.get());
            }
        }
    }

    private record Bed(BlockState state, List<AABB> parts, AABB bounds) {
    }
}
