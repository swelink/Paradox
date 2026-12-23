package cc.swelink.systems.modules.combat.autototem;

import cc.swelink.utils.player.AttributeSwap;
import cc.swelink.utils.player.Gameplay;
import cc.swelink.utils.player.InventoryUtils;
import cc.swelink.utils.player.SlotSelection;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.item.Items;

import java.util.function.IntSupplier;

final class HotbarTotem {
    private static final int RESPONSE_TICKS = 20;
    private int originalSlot = -1;
    private long ticks;
    private long switchTick = -1;
    private long swapTick = -1;
    private long restoreTick;
    private volatile long responseTick;

    void advance() {
        ticks++;
    }

    void popped() {
        responseTick = 0;
    }

    boolean busy(Minecraft client) {
        if (holdsTotem(client.player)) responseTick = 0;
        return ticks < responseTick || originalSlot >= 0 && Gameplay.canAct(client);
    }

    boolean available(Minecraft client) {
        var inventory = client.player.getInventory();
        return ticks >= responseTick && Gameplay.canAct(client)
                && (!SlotSelection.isOwned() || SlotSelection.owns(this, inventory))
                && InventoryUtils.findHotbar(inventory, Items.TOTEM_OF_UNDYING) >= 0;
    }

    boolean update(Minecraft client, boolean needed, IntSupplier switchDelay, int swapBackDelay, boolean silent) {
        if (originalSlot >= 0) return updateHeld(client, swapBackDelay);
        if (!needed) {
            switchTick = -1;
            return false;
        }
        if (switchTick < 0) switchTick = ticks + switchDelay.getAsInt();
        if (ticks < switchTick) return false;
        switchTick = -1;
        return begin(client, silent);
    }

    void reset(Minecraft client) {
        restoreSlot(client);
        switchTick = -1;
        swapTick = -1;
        responseTick = 0;
    }

    private boolean updateHeld(Minecraft client, int swapBackDelay) {
        if (swapTick < 0) {
            if (ticks >= restoreTick) restoreSlot(client);
            return false;
        }
        if (ticks < swapTick) return false;
        swapTick = -1;
        restoreTick = ticks + swapBackDelay;
        return swapHands(client);
    }

    private boolean begin(Minecraft client, boolean silent) {
        var inventory = client.player.getInventory();
        if (client.player.getMainHandItem().is(Items.TOTEM_OF_UNDYING)) return swapHands(client);
        if (!SlotSelection.begin(this, inventory, silent)) return false;
        originalSlot = inventory.getSelectedSlot();
        AttributeSwap.swap(client, InventoryUtils.findHotbar(inventory, Items.TOTEM_OF_UNDYING));
        swapTick = ticks + 1;
        return false;
    }

    private boolean swapHands(Minecraft client) {
        var player = client.player;
        if (!Gameplay.canAct(client) || holdsTotem(player) || !player.getMainHandItem().is(Items.TOTEM_OF_UNDYING)) return false;
        responseTick = ticks + RESPONSE_TICKS;
        player.connection.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                BlockPos.ZERO, Direction.DOWN));
        return true;
    }

    private void restoreSlot(Minecraft client) {
        if (originalSlot < 0) return;
        if (client.player != null && SlotSelection.owns(this, client.player.getInventory())) AttributeSwap.swap(client, originalSlot);
        SlotSelection.complete(this, -1);
        originalSlot = -1;
    }

    private static boolean holdsTotem(LocalPlayer player) {
        return player.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
    }
}
