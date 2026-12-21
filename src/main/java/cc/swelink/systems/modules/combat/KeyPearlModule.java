package cc.swelink.systems.modules.combat;

import cc.swelink.Paradox;
import cc.swelink.events.EventHandler;
import cc.swelink.events.PreTickEvent;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.player.Gameplay;
import cc.swelink.utils.player.InventoryUtils;
import cc.swelink.utils.player.ItemUse;
import cc.swelink.utils.player.SlotSelection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;

public final class KeyPearlModule extends Module {
    private final boolean Bypass = true;

    private final IntSetting throwDelay = addSetting(new IntSetting("Throw delay", 1, 0, 20));
    private final IntSetting switchBackDelay = addSetting(new IntSetting("Swap back delay", 1, 1, 20));
    private final BooleanSetting silentSwap = addSetting(new BooleanSetting("Silent swap", false));
    private int originalSlot = -1;
    private int selectedSlot = -1;
    private boolean thrown;
    private int readyTick;

    public KeyPearlModule() {
        super("KeyPearl", "Switch to an ender pearl, throw it where you look, then switch back.", Category.PLAYER);
    }

    @Override
    protected void onEnable() {
        var client = Minecraft.getInstance();
        var player = client.player;
        originalSlot = selectedSlot = -1;
        thrown = false;
        if (!valid(client)) {
            setEnabled(false);
            return;
        }
        var inventory = player.getInventory();
        int slot = player.getMainHandItem().is(Items.ENDER_PEARL) ? inventory.getSelectedSlot()
                : InventoryUtils.findHotbar(inventory, Items.ENDER_PEARL);
        if (slot < 0 || player.getCooldowns().isOnCooldown(inventory.getItem(slot))
                || !SlotSelection.begin(this, inventory, silentSwap.get())) {
            setEnabled(false);
            return;
        }
        originalSlot = inventory.getSelectedSlot();
        selectedSlot = slot;
        if (!SlotSelection.select(this, inventory, selectedSlot)) {
            setEnabled(false);
            return;
        }
        SlotSelection.syncCarriedItem(client);
        readyTick = player.tickCount + throwDelay.get();
    }

    @Override
    protected void onDisable() {
        var client = Minecraft.getInstance();
        boolean restore = ownsSlot(client.player);
        SlotSelection.complete(this, restore ? originalSlot : -1);
        if (restore) SlotSelection.syncCarriedItem(client);
        originalSlot = selectedSlot = -1;
    }

    @Override
    public void tickInput(Minecraft client) {
        var player = client.player;
        if (!valid(client) || !ownsSlot(player)) {
            setEnabled(false);
            return;
        }
        if (player.tickCount < readyTick) return;
        if (thrown) {
            setEnabled(false);
            return;
        }
        var stack = player.getMainHandItem();
        if (!stack.is(Items.ENDER_PEARL) || player.getCooldowns().isOnCooldown(stack)) {
            setEnabled(false);
            return;
        }
        Paradox.ROTATIONS.holdLocalRotation(client, false);
        if (!ItemUse.useHeld(client, InteractionHand.MAIN_HAND)) {
            setEnabled(false);
            return;
        }
        thrown = true;
        readyTick = player.tickCount + Math.max(1, switchBackDelay.get());
    }

    private boolean valid(Minecraft client) {
        return ItemUse.canUse(client.player) && Gameplay.focused(client);
    }

    private boolean ownsSlot(LocalPlayer player) {
        return player != null && SlotSelection.owns(this, player.getInventory())
                && player.getInventory().getSelectedSlot() == selectedSlot;
    }

    @EventHandler(priority = 80)
    private void onPreTick(PreTickEvent event) {
        if (!valid(event.client()) || !ownsSlot(event.client().player)) setEnabled(false);
    }
}
