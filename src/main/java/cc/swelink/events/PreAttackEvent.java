package cc.swelink.events;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

public final class PreAttackEvent extends CancellableEvent {
    private final Minecraft client;
    private final Entity target;

    public PreAttackEvent(Minecraft client, Entity target) {
        this.client = client;
        this.target = target;
    }

    public Minecraft client() {
        return client;
    }

    public Entity target() {
        return target;
    }
}
