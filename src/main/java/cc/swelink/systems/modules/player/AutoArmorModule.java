package cc.swelink.systems.modules.player;

import cc.swelink.mixin.LocalPlayerInputAccess;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.player.AttributeSwap;
import cc.swelink.utils.player.Gameplay;
import cc.swelink.utils.player.SlotSelection;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

public final class AutoArmorModule extends Module {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private final ModeSetting swapMode = addSetting(new ModeSetting("Swap mode", "Vanilla", "Vanilla", "Click"));
    private final IntSetting switchDelay = addSetting(new IntSetting("Switch delay", 1, 0, 20));
    private final IntSetting swapBackDelay = addSetting(new IntSetting("Swap back delay", 2, 1, 20));
    private int originalSlot = -1;
    private long ticks;
    private long useTick = -1;
    private long restoreTick;
    private long nextSwap;

    public AutoArmorModule() {
        super("AutoArmor", "Equips better armor from your hotbar", Category.PLAYER);
        swapBackDelay.visibleWhen(() -> !clickMode());
    }

    @Override
    protected void onDisable() {
        restoreSlot(Minecraft.getInstance());
        useTick = -1;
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
        if (ticks < nextSwap || !Gameplay.focused(client) || busy(client) || player.isSpectator()) return;
        for (var slot : SLOTS) {
            int hotbar = bestSlot(player, slot);
            if (hotbar < 0) continue;
            if (equip(client, slot, hotbar)) nextSwap = ticks + switchDelay.get() + 1;
            return;
        }
    }

    private void use(Minecraft client) {
        useTick = -1;
        restoreTick = ticks + swapBackDelay.get();
        var player = client.player;
        var equippable = player.getMainHandItem().get(DataComponents.EQUIPPABLE);
        if (equippable == null || busy(client) || !Gameplay.focused(client)) return;
        useHeld(client);
    }

    private boolean equip(Minecraft client, EquipmentSlot slot, int hotbar) {
        var player = client.player;
        var inventory = player.getInventory();
        if (clickMode() && hotbar != inventory.getSelectedSlot()) {
            if (!quiet(player) || player.containerMenu != player.inventoryMenu) return false;
            int menuSlot = InventoryMenu.ARMOR_SLOT_START + EquipmentSlot.HEAD.getIndex() - slot.getIndex();
            client.gameMode.handleContainerInput(player.inventoryMenu.containerId, menuSlot, hotbar, ContainerInput.SWAP, player);
            return true;
        }
        if (hotbar != inventory.getSelectedSlot()) {
            if (!SlotSelection.begin(this, inventory)) return false;
            originalSlot = inventory.getSelectedSlot();
            AttributeSwap.swap(client, hotbar);
            if (switchDelay.get() > 0) {
                useTick = ticks + switchDelay.get();
                return true;
            }
            restoreTick = ticks + swapBackDelay.get();
        }
        return useHeld(client);
    }

    private static boolean useHeld(Minecraft client) {
        var player = client.player;
        var animation = player.getMainHandItem().getInteractAnimation();
        if (!(client.gameMode.useItem(player, InteractionHand.MAIN_HAND) instanceof InteractionResult.Success success)) return false;
        if (success.swingSource() == InteractionResult.SwingSource.PREDICTED) player.swing(InteractionHand.MAIN_HAND, animation, false);
        player.itemUsed(InteractionHand.MAIN_HAND);
        return true;
    }

    private static int bestSlot(LocalPlayer player, EquipmentSlot slot) {
        var worn = player.getItemBySlot(slot);
        if (worn.is(Items.ELYTRA) || !player.isCreative() && EnchantmentHelper.has(worn, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)) {
            return -1;
        }
        var inventory = player.getInventory();
        double best = score(worn, slot);
        int found = -1;
        for (int hotbar = 0; hotbar < Inventory.getSelectionSize(); hotbar++) {
            var stack = inventory.getItem(hotbar);
            var equippable = stack.get(DataComponents.EQUIPPABLE);
            if (equippable == null || equippable.slot() != slot || !equippable.swappable() || stack.is(Items.ELYTRA)) continue;
            double score = score(stack, slot);
            if (score > best) {
                best = score;
                found = hotbar;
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

    private boolean clickMode() {
        return swapMode.get().equals("Click");
    }

    private static boolean quiet(LocalPlayer player) {
        var sent = ((LocalPlayerInputAccess) player).paradox$lastSentInput();
        return !player.isSprinting() && !player.isShiftKeyDown() && !sent.shift()
                && !sent.forward() && !sent.backward() && !sent.left() && !sent.right();
    }
}
