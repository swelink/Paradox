package cc.swelink.systems.modules.combat.autototem;

import cc.swelink.events.EventHandler;
import cc.swelink.events.IncomingPacketEvent;
import cc.swelink.events.TargetRefreshEvent;
import cc.swelink.mixin.EntityEventPacketAccessor;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.combat.autototem.mode.AutoTotemMode;
import cc.swelink.systems.modules.combat.autototem.mode.NormalAutoTotem;
import cc.swelink.systems.modules.combat.autototem.mode.TotemGuardAutoTotem;
import cc.swelink.utils.player.InventoryActionSettings;
import cc.swelink.utils.player.InventoryActions;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;

import java.util.List;

public final class AutoTotemModule extends Module implements InventoryActions.Timing {
    private final boolean Bypass = true;

    private static final byte TOTEM_POP = 35;
    private static final int SWAP_PRIORITY = -100;
    private static final long TICK_NANOS = 50_000_000L;
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", NormalAutoTotem.NAME, NormalAutoTotem.NAME, "TotemGuard"));
    private final BooleanSetting offhand = addSetting(new BooleanSetting("Offhand", true));
    private final IntSetting hotbarSlot = addSetting(new IntSetting("Hotbar slot", 0, 0, 9) {
        @Override
        protected String formatValue(int value) {
            return value == 0 ? "Off" : Integer.toString(value);
        }
    }.bounded());
    private final IntSetting switchDelay = addSetting(new IntSetting("Switch delay", 1, 0, 20));
    private final IntSetting swapBackDelay = addSetting(new IntSetting("Swap back delay", 2, 1, 20));
    private final BooleanSetting silentSwap = addSetting(new BooleanSetting("Silent swap", false));
    private final InventoryActionSettings inventory = new InventoryActionSettings(this::addSetting, "Silent", false,
            InventoryActionSettings.NORMAL, 100, true, () -> mode.get().equals(NormalAutoTotem.NAME));
    private final NormalAutoTotem normal = new NormalAutoTotem(this, inventory);
    private final TotemGuardAutoTotem totemGuard = new TotemGuardAutoTotem(this);
    private final List<AutoTotemMode> modes = List.of(normal, totemGuard);
    private final InventoryActions actions = new InventoryActions(this, true);
    private final HotbarTotem hotbar = new HotbarTotem();

    public AutoTotemModule() {
        super("AutoTotem", "Puts a totem in offhand or slot", Category.COMBAT);
        switchDelay.visibleWhen(() -> offhand.get() && mode.get().equals(NormalAutoTotem.NAME));
        swapBackDelay.visibleWhen(offhand::get);
        silentSwap.visibleWhen(offhand::get);
        for (var totemMode : modes) {
            for (var setting : totemMode.settings()) {
                addSetting(setting);
            }
        }
    }

    @Override
    protected void onDisable() {
        var client = Minecraft.getInstance();
        actions.cancel(client);
        hotbar.reset(client);
    }

    @Override
    public void tick(Minecraft client) {
        hotbar.advance();
        int destination = client.player == null || hotbar.busy(client) || swapsFromHotbar(client) ? -1 : destination(client.player);
        var totems = destination < 0 ? List.<Slot>of() : totems(client.player, destination);
        if (actions.update(client, totems, destination)) totemGuard.recordInterval();
    }

    public boolean selected(AutoTotemMode candidate) {
        return mode.get().equals(candidate.name());
    }

    @Override
    public boolean silent() {
        return inventory.silent();
    }

    @Override
    public boolean grim() {
        return inventory.grim();
    }

    @Override
    public boolean guarded() {
        return selected(totemGuard);
    }

    @Override
    public long hoverWait() {
        return selectedMode().hoverWait();
    }

    @Override
    public long closeDelayNanos() {
        return selectedMode().closeDelayNanos();
    }

    @Override
    public int pool(int count) {
        return selectedMode().pool(count);
    }

    @Override
    public boolean mouseMovement() {
        return selectedMode().mouseMovement();
    }

    @Override
    public boolean lockMouse() {
        return selectedMode().lockMouse();
    }

    @Override
    public int mouseSpeed() {
        return inventory.mouseSpeed();
    }

    @EventHandler(priority = SWAP_PRIORITY)
    private void onTargetRefresh(TargetRefreshEvent event) {
        swapFromHotbar(event.client());
    }

    @EventHandler
    private void onIncoming(IncomingPacketEvent event) {
        var player = Minecraft.getInstance().player;
        if (player != null && event.packet() instanceof ClientboundEntityEventPacket entityEvent
                && entityEvent.getEventId() == TOTEM_POP
                && ((EntityEventPacketAccessor) entityEvent).paradox$entityId() == player.getId()) {
            totemGuard.popped();
            hotbar.popped();
        }
    }

    private void swapFromHotbar(Minecraft client) {
        if (client.player == null) return;
        if (hotbar.update(client, swapsFromHotbar(client), this::switchTicks, swapBackDelay.get(), silentSwap.get())) {
            totemGuard.recordInterval();
        }
    }

    private boolean swapsFromHotbar(Minecraft client) {
        return !actions.active() && destination(client.player) == Inventory.SLOT_OFFHAND && hotbar.available(client);
    }

    private int switchTicks() {
        return selected(totemGuard) ? (int) Math.ceilDiv(totemGuard.hoverWait(), TICK_NANOS) : switchDelay.get();
    }

    private AutoTotemMode selectedMode() {
        return selected(totemGuard) ? totemGuard : normal;
    }

    private int destination(LocalPlayer player) {
        if (offhand.get() && !player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) return Inventory.SLOT_OFFHAND;
        int hotbar = hotbarSlot.get() - 1;
        return hotbar >= 0 && !player.getInventory().getItem(hotbar).is(Items.TOTEM_OF_UNDYING) ? hotbar : -1;
    }

    private static List<Slot> totems(LocalPlayer player, int destination) {
        var inventory = player.getInventory();
        return player.inventoryMenu.slots.stream().filter(slot -> {
            int index = slot.getContainerSlot();
            return slot.container == inventory && index >= 0 && index < Inventory.INVENTORY_SIZE && index != destination
                    && slot.getItem().is(Items.TOTEM_OF_UNDYING) && slot.mayPickup(player)
                    && slot.mayPlace(inventory.getItem(destination));
        }).toList();
    }
}
