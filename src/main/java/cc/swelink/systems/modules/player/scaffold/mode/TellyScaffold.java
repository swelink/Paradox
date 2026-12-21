package cc.swelink.systems.modules.player.scaffold.mode;

import cc.swelink.systems.modules.player.scaffold.ScaffoldModule;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class TellyScaffold extends ScaffoldMode {
    public TellyScaffold(ScaffoldModule module) {
        super(module, "Telly");
    }

    @Override
    public boolean forwardPhase(Minecraft client, LocalPlayer player) {
        return player.onGround() || module.airTicks() <= module.straightTicks();
    }

    @Override
    public boolean placing(Minecraft client, LocalPlayer player) {
        return !forwardPhase(client, player);
    }

    @Override
    public boolean autoJump(Minecraft client, LocalPlayer player) {
        return true;
    }
}
