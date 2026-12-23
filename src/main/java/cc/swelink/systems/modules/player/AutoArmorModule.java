package cc.swelink.systems.modules.player;

import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.player.AttributeSwap;
import cc.swelink.utils.player.Gameplay;
import cc.swelink.utils.player.InventoryActionSettings;
import cc.swelink.utils.player.InventoryActions;
import cc.swelink.utils.player.ItemUse;
import cc.swelink.utils.player.SlotSelection;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.List;

public final class AutoArmorModule extends Module {
    private final boolean Bypass = true;

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private final IntSetting switchDelay = addSetting(new IntSetting("Switch delay", 1, 0, 20));
    private final IntSetting equipDelay = addSetting(new IntSetting("Equip delay", 1, 0, 20));
    private final IntSetting swapBackDelay = addSetting(new IntSetting("Swap back delay", 2, 1, 20));
    private final BooleanSetting silentSwap = addSetting(new BooleanSetting("Silent swap", false));
    private final InventoryActionSettings inventorySettings = new InventoryActionSettings(this::addSetting, "Silent inventory", true,
            InventoryActionSettings.GRIM, 100, true, () -> true);
    private final InventoryActions actions = new InventoryActions(inventorySettings, false);
    private int originalSlot = -1;
    private long ticks;
    private long useTick = -1;
    private long restoreTick;
    private long foundTick = -1;
    private boolean removed;

    public AutoArmorModule() {
        super("AutoArmor", "Equips better armor from your inventory", Category.PLAYER);
    }

    @Override
    protected void onDisable() {
        var client = Minecraft.getInstance();
        actions.cancel(client);
        restoreSlot(client);
        useTick = -1;
        foundTick = -1;
        removed = false;
    }

    @Override
    public void tick(Minecraft client) {
        if (client.player == null || client.gameMode == null) return;
        if (!actions.free(client) || !actions.active() && (originalSlot >= 0 || !removed && busy(client))) {
            actions.cancel(client);
            return;
        }
        var source = storedSource(client.player);
        boolean removing = source != null && source.index < InventoryMenu.INV_SLOT_START;
        if (actions.update(client, source == null ? List.of() : List.of(source), 0, ContainerInput.QUICK_MOVE)) removed = removing;
    }

    @Override
    public void tickInput(Minecraft client) {
        ticks++;
        var player = client.player;
        if (player == null || client.level == null || client.gameMode == null) return;
        if (originalSlot >= 0) {
            if (useTick >= 0) {
                if (ticks >= useTick) use(client);
            } else if (ticks >= restoreTick) {
                restoreSlot(client);
            }
            return;
        }
        if (actions.active() || !Gameplay.focused(client) || busy(client) || player.isSpectator()) return;
        for (var slot : SLOTS) {
            int hotbar = bestSlot(player, slot);
            if (!Inventory.isHotbarSlot(hotbar)) continue;
            if (foundTick < 0) foundTick = ticks;
            if (ticks - foundTick >= switchDelay.get() && equip(client, hotbar)) foundTick = -1;
            return;
        }
        foundTick = -1;
    }

    private static Slot storedSource(LocalPlayer player) {
        Slot source = null;
        for (var slot : SLOTS) {
            int found = bestSlot(player, slot);
            if (Inventory.isHotbarSlot(found)) return null;
            if (found < 0 || source != null) continue;
            var worn = player.inventoryMenu.getSlot(InventoryMenu.ARMOR_SLOT_START + EquipmentSlot.HEAD.getIndex() - slot.getIndex());
            if (!worn.hasItem()) source = player.inventoryMenu.getSlot(found);
            else if (player.getInventory().getFreeSlot() >= 0) source = worn;
        }
        return source;
    }

    private void use(Minecraft client) {
        useTick = -1;
        restoreTick = ticks + swapBackDelay.get();
        var player = client.player;
        var equippable = player.getMainHandItem().get(DataComponents.EQUIPPABLE);
        if (equippable == null || busy(client) || !Gameplay.focused(client)) return;
        ItemUse.useHeld(client, InteractionHand.MAIN_HAND);
    }

    private boolean equip(Minecraft client, int hotbar) {
        var inventory = client.player.getInventory();
        if (hotbar != inventory.getSelectedSlot()) {
            if (!SlotSelection.begin(this, inventory, silentSwap.get())) return false;
            originalSlot = inventory.getSelectedSlot();
            AttributeSwap.swap(client, hotbar);
            if (equipDelay.get() > 0) {
                useTick = ticks + equipDelay.get();
                return true;
            }
            restoreTick = ticks + swapBackDelay.get();
        }
        return ItemUse.useHeld(client, InteractionHand.MAIN_HAND);
    }

    private static int bestSlot(LocalPlayer player, EquipmentSlot slot) {
        var worn = player.getItemBySlot(slot);
        if (worn.is(Items.ELYTRA) || !player.isCreative() && EnchantmentHelper.has(worn, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)) {
            return -1;
        }
        var inventory = player.getInventory();
        double best = score(worn, slot);
        int found = -1;
        for (int index = 0; index < Inventory.INVENTORY_SIZE; index++) {
            var stack = inventory.getItem(index);
            var equippable = stack.get(DataComponents.EQUIPPABLE);
            if (equippable == null || equippable.slot() != slot || !equippable.swappable() || stack.is(Items.ELYTRA)) continue;
            double score = score(stack, slot);
            if (score > best) {
                best = score;
                found = index;
            }
        }
        return found;
    }

    private static double score(ItemStack stack, EquipmentSlot slot) {
        if (stack.isEmpty()) return 0;
        double[] total = {0};
        stack.forEachModifier(slot, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ARMOR) || attribute.equals(Attributes.ARMOR_TOUGHNESS)) total[0] += modifier.amount();
        });
        if (total[0] <= 0) return 0;
        for (var entry : stack.getEnchantments().entrySet()) {
            if (entry.getKey().is(Enchantments.PROTECTION)) total[0] += entry.getIntValue();
        }
        return total[0];
    }

    private void restoreSlot(Minecraft client) {
        if (originalSlot < 0) return;
        var player = client.player;
        if (player != null && SlotSelection.owns(this, player.getInventory())) AttributeSwap.swap(client, originalSlot);
        SlotSelection.complete(this, -1);
        originalSlot = -1;
    }

    private static boolean busy(Minecraft client) {
        var player = client.player;
        return player.isUsingItem() || player.isHandsBusy() || client.gameMode.isDestroying();
    }
}
