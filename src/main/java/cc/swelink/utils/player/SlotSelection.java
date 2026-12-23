package cc.swelink.utils.player;

import cc.swelink.mixin.MultiPlayerGameModeInvoker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class SlotSelection {
    private static Object owner;
    private static Inventory inventory;
    private static int shownSlot = -1;
    private static boolean silent;

    private SlotSelection() {
    }

    public static void resetForInventory(Inventory current) {
        if (inventory != current) {
            owner = null;
            inventory = null;
        }
    }

    public static boolean begin(Object requestedOwner, Inventory requestedInventory) {
        return begin(requestedOwner, requestedInventory, false);
    }

    public static boolean begin(Object requestedOwner, Inventory requestedInventory, boolean silentSwap) {
        if (requestedOwner == null || requestedInventory == null) {
            return false;
        }
        if (inventory != requestedInventory) {
            owner = null;
            inventory = null;
        }
        if (owner != null && owner != requestedOwner) {
            return false;
        }
        if (owner == null) shownSlot = requestedInventory.getSelectedSlot();
        silent = silentSwap;
        owner = requestedOwner;
        inventory = requestedInventory;
        return true;
    }

    public static boolean owns(Object requestedOwner, Inventory requestedInventory) {
        return owner == requestedOwner && inventory == requestedInventory;
    }

    public static int shownSlot(Inventory current, int selected) {
        return hidden(current) ? shownSlot : selected;
    }

    public static ItemStack shownItem(Inventory current, ItemStack selected) {
        return hidden(current) ? current.getItem(shownSlot) : selected;
    }

    public static ItemStack shownItem(LivingEntity entity, ItemStack selected) {
        return entity instanceof LocalPlayer player ? shownItem(player.getInventory(), selected) : selected;
    }

    public static boolean concealed(Inventory current) {
        return hidden(current) && current.getSelectedSlot() != shownSlot;
    }

    private static boolean hidden(Inventory current) {
        return silent && owner != null && inventory == current && Inventory.isHotbarSlot(shownSlot);
    }

    public static boolean isOwned() {
        return owner != null;
    }

    public static boolean select(Object requestedOwner, Inventory requestedInventory, int slot) {
        if (!owns(requestedOwner, requestedInventory) || !Inventory.isHotbarSlot(slot)) {
            return false;
        }
        requestedInventory.setSelectedSlot(slot);
        return true;
    }

    public static void complete(Object requestedOwner, int restoreSlot) {
        if (owner != requestedOwner) {
            return;
        }
        if (inventory != null && Inventory.isHotbarSlot(restoreSlot)) {
            inventory.setSelectedSlot(restoreSlot);
        }
        owner = null;
        inventory = null;
    }

    public static void syncCarriedItem(Minecraft client) {
        if (client.player != null && client.level != null && client.gameMode != null) {
            ((MultiPlayerGameModeInvoker) client.gameMode).paradox$syncSelectedSlot();
        }
    }
}
