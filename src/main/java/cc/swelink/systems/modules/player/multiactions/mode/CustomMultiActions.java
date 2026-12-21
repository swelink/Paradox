package cc.swelink.systems.modules.player.multiactions.mode;

import cc.swelink.mixin.MinecraftAttackInvoker;
import cc.swelink.systems.modules.player.multiactions.MultiActionsModule;

import net.minecraft.client.Minecraft;

public final class CustomMultiActions extends MultiActionsMode {
    public CustomMultiActions(MultiActionsModule module) {
        super(module, "Custom");
    }

    @Override
    public void click(Minecraft client) {
        ((MinecraftAttackInvoker) client).paradox$attack();
    }

    @Override
    public boolean holdsWhileAttacking() {
        return true;
    }
}
