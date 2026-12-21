package cc.swelink.systems.modules.player.multiactions.mode;

import cc.swelink.systems.modules.player.multiactions.MultiActionsModule;

import net.minecraft.client.Minecraft;

public abstract class MultiActionsMode {
    protected final MultiActionsModule module;
    private final String name;

    protected MultiActionsMode(MultiActionsModule module, String name) {
        this.module = module;
        this.name = name;
    }

    public final String name() {
        return name;
    }

    public abstract void click(Minecraft client);

    public boolean attackWhileUsing(Minecraft client, Runnable attack) {
        return false;
    }

    public boolean holdsWhileAttacking() {
        return false;
    }
}
