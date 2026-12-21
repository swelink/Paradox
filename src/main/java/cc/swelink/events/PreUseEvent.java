package cc.swelink.events;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;

public final class PreUseEvent extends CancellableEvent {
    private final Minecraft client;
    private final InteractionHand hand;
    private final HitResult hit;

    public PreUseEvent(Minecraft client, InteractionHand hand, HitResult hit) {
        this.client = client;
        this.hand = hand;
        this.hit = hit;
    }

    public Minecraft client() {
        return client;
    }

    public InteractionHand hand() {
        return hand;
    }

    public HitResult hit() {
        return hit;
    }
}
