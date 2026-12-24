package cc.swelink.utils.world;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class BedScanner {
    private static final int SCAN_TICKS = 20;
    private static final int SECTION_BLOCKS = 4096;
    private final Map<BlockPos, Bed> beds = new HashMap<>();
    private int ticks;

    public Collection<Bed> beds() {
        return beds.values();
    }

    public void clear() {
        beds.clear();
    }

    public void tick(Minecraft client) {
        if (client.level == null) return;
        beds.entrySet().removeIf(bed -> client.level.getBlockState(bed.getKey()) != bed.getValue().state());
        scan(client, client.level);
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
            if (section.hasOnlyAir() || !section.maybeHas(BedScanner::isFoot)) continue;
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
        beds.put(pos, new Bed(pos, headPos, state, parts, parts.stream().reduce(AABB::minmax).orElseThrow()));
    }

    private static List<AABB> parts(ClientLevel level, BlockPos pos, BlockState state) {
        return state.getShape(level, pos).move(pos).toAabbs();
    }

    private static boolean isFoot(BlockState state) {
        return state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.FOOT;
    }

    public record Bed(BlockPos foot, BlockPos head, BlockState state, List<AABB> parts, AABB bounds) {
    }
}
