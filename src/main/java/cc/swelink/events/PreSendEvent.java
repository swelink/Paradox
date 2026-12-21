package cc.swelink.events;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;

public final class PreSendEvent extends CancellableEvent {
    private final Minecraft client;
    private final Packet<?> packet;

    public PreSendEvent(Minecraft client, Packet<?> packet) {
        this.client = client;
        this.packet = packet;
    }

    public Minecraft client() {
        return client;
    }

    public Packet<?> packet() {
        return packet;
    }
}
