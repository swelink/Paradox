package cc.swelink.systems.modules.player;

import cc.swelink.events.EventHandler;
import cc.swelink.events.PreTickEvent;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.player.Gameplay;
import cc.swelink.utils.player.SlotSelection;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class AutoToolModule extends Module {
    private final boolean Bypass = true;

    private static final float WRONG_TOOL = 0.3f;
    private final IntSetting switchDelay = addSetting(new IntSetting("Switch delay", 1, 0, 20));
    private final IntSetting swapBackDelay = addSetting(new IntSetting("Swap back delay", 2, 1, 20));
    private final BooleanSetting silentSwap = addSetting(new BooleanSetting("Silent swap", true));
    private int originalSlot = -1;
    private int toolSlot = -1;
    private int miningTicks;
    private int idleTicks;

    public AutoToolModule() {
        super("AutoTool", "Swaps to the best tool", Category.PLAYER);
    }

    @Override
    protected void onEnable() {
        reset();
    }

    @Override
    protected void onDisable() {
        release(Minecraft.getInstance().player);
        reset();
    }

    @EventHandler(priority = 70)
    private void onPreTick(PreTickEvent event) {
        update(event.client());
    }

    private void update(Minecraft client) {
        var player = client.player;
        if (toolSlot >= 0 && !holdingTool(player)) release(player);
        if (mining(client)) {
            idleTicks = 0;
            if (miningTicks++ >= switchDelay.get()) swap(player, target(client));
            return;
        }
        miningTicks = 0;
        if (toolSlot >= 0 && ++idleTicks >= swapBackDelay.get() && !player.isUsingItem()) release(player);
    }

    private static boolean mining(Minecraft client) {
        if (!Gameplay.canAct(client) || !client.options.keyAttack.isDown() || !client.mouseHandler.isMouseGrabbed()
                || client.player.isUsingItem() || client.player.isHandsBusy() || client.player.hasInfiniteMaterials()
                || client.hitResult == null || client.hitResult.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        var state = target(client);
        return !state.isAir() && state.getDestroySpeed(client.level, ((BlockHitResult) client.hitResult).getBlockPos()) > 0;
    }

    private static BlockState target(Minecraft client) {
        return client.level.getBlockState(((BlockHitResult) client.hitResult).getBlockPos());
    }

    private void swap(LocalPlayer player, BlockState state) {
        var inventory = player.getInventory();
        int selected = inventory.getSelectedSlot();
        int best = bestSlot(player, state);
        if (best == selected || !SlotSelection.begin(this, inventory, silentSwap.get())) return;
        if (originalSlot < 0) originalSlot = selected;
        SlotSelection.select(this, inventory, best);
        toolSlot = best;
    }

    private static int bestSlot(LocalPlayer player, BlockState state) {
        var inventory = player.getInventory();
        int best = inventory.getSelectedSlot();
        float bestSpeed = speed(player, inventory.getItem(best), state);
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            float speed = speed(player, inventory.getItem(slot), state);
            if (speed <= bestSpeed) continue;
            best = slot;
            bestSpeed = speed;
        }
        return best;
    }

    private static float speed(LocalPlayer player, ItemStack stack, BlockState state) {
        float speed = stack.getDestroySpeed(state);
        int efficiency = efficiency(player, stack);
        if (speed > 1 && efficiency > 0) speed += efficiency * efficiency + 1;
        return state.requiresCorrectToolForDrops() && !stack.isCorrectToolForDrops(state) ? speed * WRONG_TOOL : speed;
    }

    private static int efficiency(LocalPlayer player, ItemStack stack) {
        var holder = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(Enchantments.EFFICIENCY);
        return holder.map(enchantment -> EnchantmentHelper.getItemEnchantmentLevel(enchantment, stack)).orElse(0);
    }

    private boolean holdingTool(LocalPlayer player) {
        return player != null && SlotSelection.owns(this, player.getInventory())
                && player.getInventory().getSelectedSlot() == toolSlot;
    }

    private void release(LocalPlayer player) {
        SlotSelection.complete(this, holdingTool(player) ? originalSlot : -1);
        originalSlot = toolSlot = -1;
    }

    private void reset() {
        originalSlot = toolSlot = -1;
        miningTicks = idleTicks = 0;
    }
}
