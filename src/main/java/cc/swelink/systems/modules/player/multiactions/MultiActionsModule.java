package cc.swelink.systems.modules.player.multiactions;

import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.player.multiactions.mode.CustomMultiActions;
import cc.swelink.systems.modules.player.multiactions.mode.GrimMultiActions;
import cc.swelink.systems.modules.player.multiactions.mode.MultiActionsMode;
import cc.swelink.utils.player.Gameplay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;

import java.util.List;

public final class MultiActionsModule extends Module {
    private final boolean Bypass = true;

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Grim", "Grim", "Custom"));
    private final BooleanSetting shield = addSetting(new BooleanSetting("Shield", true));
    private final BooleanSetting eat = addSetting(new BooleanSetting("Eat", true));
    private final GrimMultiActions grim = new GrimMultiActions(this);
    private final List<MultiActionsMode> modes = List.of(grim, new CustomMultiActions(this));

    public MultiActionsModule() {
        super("MultiActions", "Hits while eating or blocking", Category.PLAYER);
    }

    @Override
    public void tickInput(Minecraft client) {
        var player = client.player;
        if (player == null || client.gameMode == null || Gameplay.inMenu(client) || player.isSpectator()) return;
        if (!player.isUsingItem() || !applies(player) || player.isHandsBusy()) return;
        if (!client.options.keyAttack.consumeClick()) return;
        while (client.options.keyAttack.consumeClick()) {
        }
        active().click(client);
    }

    public boolean attackWhileUsing(Minecraft client, Runnable attack) {
        var player = client.player;
        if (!isEnabled() || player == null || !player.isUsingItem() || !applies(player)) return false;
        return active().attackWhileUsing(client, attack);
    }

    public boolean holdsWhileAttacking(LocalPlayer player) {
        return isEnabled() && player.isUsingItem() && applies(player) && active().holdsWhileAttacking();
    }

    private MultiActionsMode active() {
        for (var multiActionsMode : modes) {
            if (mode.get().equals(multiActionsMode.name())) return multiActionsMode;
        }
        return grim;
    }

    private boolean applies(LocalPlayer player) {
        var stack = player.getUseItem();
        if (stack.has(DataComponents.BLOCKS_ATTACKS)) return shield.get();
        if (stack.has(DataComponents.CONSUMABLE)) return eat.get();
        return false;
    }
}
