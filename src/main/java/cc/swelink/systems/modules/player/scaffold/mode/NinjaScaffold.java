package cc.swelink.systems.modules.player.scaffold.mode;

import cc.swelink.systems.modules.player.scaffold.ScaffoldModule;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class NinjaScaffold extends ScaffoldMode {
    private static final double EDGE = 0.05;

    public NinjaScaffold(ScaffoldModule module) {
        super(module, "Ninja");
    }

    @Override
    public boolean placing(Minecraft client, LocalPlayer player) {
        return player.isCrouching();
    }

    @Override
    public boolean keepsY(boolean keepY) {
        return false;
    }

    @Override
    public boolean edgeSneak(LocalPlayer player) {
        return module.nearEdge(player, EDGE);
    }
}
