package cc.swelink.systems.modules.player;

import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.player.InventoryActionSettings;
import cc.swelink.utils.player.InventoryActions;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.Objects;

public final class RefillModule extends Module {
    private final boolean Bypass = true;

    private final InventoryActionSettings inventorySettings = new InventoryActionSettings(this::addSetting, "Silent", true,
            InventoryActionSettings.GRIM, 100, true, () -> true);
    private final InventoryActions actions = new InventoryActions(inventorySettings, false);
    private final ItemStack[] remembered = new ItemStack[Inventory.getSelectionSize()];
    private LocalPlayer owner;

    public RefillModule() {
        super("Refill", "Refills empty hotbar slots from your inventory", Category.PLAYER);
    }

    @Override
    protected void onEnable() {
        owner = null;
    }

    @Override
    protected void onDisable() {
        actions.cancel(Minecraft.getInstance());
    }

    @Override
    public void tick(Minecraft client) {
        var player = client.player;
        if (player == null) return;
        if (player != owner) {
            owner = player;
            Arrays.fill(remembered, null);
        }
        boolean free = actions.free(client);
        remember(player, free);
        if (!free || !actions.active() && busy(client)) {
            actions.cancel(client);
            return;
        }
        int slot = emptied(player);
        actions.update(client, InventoryActions.stored(player, stack -> slot >= 0 && same(stack, remembered[slot])), slot);
    }

    private void remember(LocalPlayer player, boolean forget) {
        for (int slot = 0; slot < remembered.length; slot++) {
            var stack = player.getInventory().getItem(slot);
            if (!stack.isEmpty()) {
                if (!same(stack, remembered[slot])) remembered[slot] = stack.copyWithCount(1);
            } else if (forget && !refillable(player, slot)) {
                remembered[slot] = null;
            }
        }
    }

    private int emptied(LocalPlayer player) {
        for (int slot = 0; slot < remembered.length; slot++) {
            if (player.getInventory().getItem(slot).isEmpty() && refillable(player, slot)) return slot;
        }
        return -1;
    }

    private boolean refillable(LocalPlayer player, int slot) {
        return remembered[slot] != null && !InventoryActions.stored(player, stack -> same(stack, remembered[slot])).isEmpty();
    }

    private static boolean same(ItemStack stack, ItemStack wanted) {
        return wanted != null && stack.is(wanted.getItem())
                && Objects.equals(stack.get(DataComponents.POTION_CONTENTS), wanted.get(DataComponents.POTION_CONTENTS));
    }

    private static boolean busy(Minecraft client) {
        var player = client.player;
        return player.isUsingItem() || player.isHandsBusy() || client.gameMode.isDestroying();
    }
}
