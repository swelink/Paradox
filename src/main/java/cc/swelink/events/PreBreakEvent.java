package cc.swelink.events;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public final class PreBreakEvent extends CancellableEvent {
    private final Minecraft client;
    private final BlockPos pos;
    private final Direction direction;

    public PreBreakEvent(Minecraft client, BlockPos pos, Direction direction) {
        this.client = client;
        this.pos = pos;
        this.direction = direction;
    }

    public Minecraft client() {
        return client;
    }

    public BlockPos pos() {
        return pos;
    }

    public Direction direction() {
        return direction;
    }
}
